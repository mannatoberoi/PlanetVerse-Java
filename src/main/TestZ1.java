package main;

import database.DBConnection;
import service.EventService;
import service.AuthenticationService;
import concurrency.EventThreadManager;
import exception.AuthenticationException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDate;
import java.util.concurrent.*;
import static service.AuthenticationService.Role.*;
import static service.EventService.Action.*;

public class TestZ1 {
    private static String testUrl;

    interface Attempt { void run() throws Exception; }

    static void check(boolean ok) {
        if (!ok) throw new AssertionError();
    }

    static void rejects(Attempt action) throws Exception {
        try { action.run(); }
        catch (IllegalArgumentException | java.sql.SQLIntegrityConstraintViolationException expected) { return; }
        throw new AssertionError("Expected refusal");
    }

    static boolean race(EventThreadManager pipeline,int id, String code, CyclicBarrier gate) throws Exception {
        try (AuthenticationService db=new AuthenticationService(pipeline, DBConnection.open(testUrl))) {
            EventService member=db.login(STUDENT,id,"test-only".toCharArray());
            gate.await(10,TimeUnit.SECONDS);
            String result=member.register(20,JOIN,code);
            if (result.equals("Event full.")) return false;
            check(result.startsWith("CONFIRMED"));
            return true;
        }
    }

    static void testWorkers(EventThreadManager pipeline) throws Exception {
        ExecutorService callers=Executors.newFixedThreadPool(2);
        CyclicBarrier gate=new CyclicBarrier(2);
        java.util.Set<String> names=ConcurrentHashMap.newKeySet();
        try {
            java.util.List<Future<String>> results=new java.util.ArrayList<>();
            for (int event : new int[]{10,20}) {
                results.add(callers.submit(()->pipeline.processEvent(event,()->{
                    gate.await(5,TimeUnit.SECONDS);
                    return Thread.currentThread().getName();
                })));
            }
            for (Future<String> result:results) names.add(result.get(10,TimeUnit.SECONDS));
            check(names.equals(java.util.Set.of("event-10","event-20")));
            System.out.println("Concurrent workers: "+names);
        } finally { callers.shutdownNow(); }
    }

    static void testFormation(EventService admin, EventService[] users, EventThreadManager pipeline) throws Exception {
        admin.create(30,"Demo","Lab","Room",LocalDate.now(),3,3,false,"ALL",6);
        ExecutorService caller=Executors.newSingleThreadExecutor();
        CountDownLatch busy=new CountDownLatch(1), release=new CountDownLatch(1);
        Future<String> blocker=caller.submit(()->pipeline.processEvent(30,()->{
            busy.countDown();
            return release.await(10,TimeUnit.SECONDS) ? "released" : "timeout";
        }));
        String invite;
        try {
            check(busy.await(5,TimeUnit.SECONDS));
            invite=code(users[1].register(30,CREATE,"Three"));
            check(users[2].register(30,JOIN,invite).contains("2/3"));
            check(!blocker.isDone() && admin.roster(30).size()==1);
        } finally {
            release.countDown();
            caller.shutdown();
        }
        check(blocker.get().equals("released"));
        check(users[3].register(30,JOIN,invite).equals("CONFIRMED for all 3 members"));
        check(admin.roster(30).size()==4);
        System.out.println("Team creation and early joins bypassed the busy worker. Full team confirmed.");
    }

    static void testLastSeat(EventService admin,EventThreadManager pipeline) throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(2);
        try (AuthenticationService first=new AuthenticationService(pipeline, DBConnection.open(testUrl)); AuthenticationService second=new AuthenticationService(pipeline, DBConnection.open(testUrl))) {
            EventService a=first.login(STUDENT,1,"test-only".toCharArray());
            EventService b=second.login(STUDENT,2,"test-only".toCharArray());
            for (int round=0; round<20; round++) {
                CyclicBarrier gate=new CyclicBarrier(2);
                Future<String> left=pool.submit(()->{
                    gate.await(10,TimeUnit.SECONDS);
                    return a.register(10,INDIVIDUAL,"");
                });
                Future<String> right=pool.submit(()->{
                    gate.await(10,TimeUnit.SECONDS);
                    return b.register(10,INDIVIDUAL,"");
                });
                String x=left.get(20,TimeUnit.SECONDS), y=right.get(20,TimeUnit.SECONDS);
                check((x.equals("CONFIRMED") && y.equals("Event full."))
                        || (y.equals("CONFIRMED") && x.equals("Event full.")));
                // The roster includes one summary line after the participant rows.
                check(admin.roster(10).size()==2);
                EventService winner=x.equals("CONFIRMED") ? a : b;
                check(winner.cancel(10).startsWith("Cancelled"));
            }
            System.out.println((pipeline==null?"Direct JDBC":"Queued")+" 20/20 last-seat races passed: one confirmed, one rejected.");
        } finally { pool.shutdownNow(); }
    }

    static String code(String message) {
        String value=message.substring(message.lastIndexOf(' ')+1);
        check(value.matches("[A-F0-9]{8}"));
        return value;
    }

    public static void main(String[] args) throws Exception {
        String url = System.getProperty("Z1_DB_URL");
        if (url==null || !url.matches("jdbc:mysql://localhost:3306/planetverse_z1_test_[0-9]+[?]createDatabaseIfNotExist=true"))
            throw new IllegalStateException("Use a new local test database as documented.");
        testUrl = url;
        // Only the isolated test database needs a fresh schema.
        try (Connection connection = DriverManager.getConnection(url, System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
             Statement statement = connection.createStatement()) {
            for (String sql : Files.readString(Path.of("z1.sql")).split(";")) {
                if (!sql.isBlank()) statement.execute(sql);
            }
        }
        try (EventThreadManager pipeline=new EventThreadManager(); AuthenticationService db=new AuthenticationService(pipeline, DBConnection.open(testUrl))) {
            db.setup();
            EventService admin=db.login(ADMIN,0,System.getenv("PV_ADMIN_PASSWORD").toCharArray());
            check(admin.accounts().directory(true).isEmpty() && admin.accounts().directory(false).isEmpty());
            EventService[] users=new EventService[9];
            for(int i=1;i<=8;i++) {
                admin.accounts().account(i<=5,i,"User "+i,"u"+i+"@example.edu",i==5?"ME":"IT","test-only".toCharArray());
                users[i]=db.login(i<=5?STUDENT:ORGANIZER,i,"test-only".toCharArray());
            }
            try {
                db.login(STUDENT,1,"incorrect".toCharArray());
                throw new AssertionError("Incorrect password accepted");
            } catch (AuthenticationException expected) {
                check(expected.getMessage().equals("Login failed."));
            }
            rejects(()->users[1].accounts().directory(true));
            rejects(()->users[6].accounts().account(true,9,"Test","test@example.edu","IT","p".toCharArray()));
            rejects(()->admin.accounts().account(true,9,"Other","U1@example.edu","IT","p".toCharArray()));
            rejects(()->admin.accounts().account(false,6,"Other","other@example.edu","IT","p".toCharArray()));
            check(admin.accounts().directory(true).size()==5);
            rejects(()->admin.create(10,"Talk","Seminar","Hall",LocalDate.now(),3,2,false,"ALL",6));
            rejects(()->admin.create(10,"Talk","Seminar","Hall",LocalDate.now(),1,1,false,"ALL,IT",6));
            rejects(()->admin.create(10,"Talk","Seminar","Hall",LocalDate.now(),1,1,false,"IT",999));
            check(admin.list().isEmpty()); // Missing organizer rolls back event and department inserts.
            admin.create(10,"Talk","Seminar","Hall",LocalDate.now(),1,1,false,"CSE, IT",6);
            testLastSeat(admin,null);
            testLastSeat(admin,pipeline);
            rejects(()->users[1].register(10,CREATE,"Wrong mode"));
            admin.create(20,"Code","Lab","Lab",LocalDate.now(),2,2,true,"ALL",6);
            testWorkers(pipeline);
            try (EventThreadManager startup=new EventThreadManager(); AuthenticationService restarted=new AuthenticationService(startup, DBConnection.open(testUrl))) {
                restarted.setup();
                testWorkers(startup);
            }
            EventService main=users[6], staff=users[7];
            main.assign(10,7,"TECHNICAL");
            var directory=admin.accounts().directory(false);
            check(directory.size()==3 && directory.get(0).contains("10 Talk (MAIN), 20 Code (MAIN)")
                    && directory.get(1).contains("10 Talk (TECHNICAL)") && directory.get(2).contains("Unassigned"));
            rejects(()->main.assign(10,8,"ATTENDANCE"));
            rejects(()->main.assign(10,6,"TECHNICAL"));
            rejects(()->staff.assign(10,8,"MARKETING"));
            main.assign(10,8,"MARKETING");
            rejects(()->users[8].roster(10));
            rejects(()->staff.roster(20));
            check(staff.list().toString().contains("DL YES") && admin.preview(10).contains("DL NO"));
            check(main.preview(20).contains("DL YES"));
            var staffList=main.staff(10);
            check(main.list().size()==2 && staffList.size()==3);
            check(staffList.containsAll(java.util.List.of("6 | User 6 | MAIN","7 | User 7 | TECHNICAL","8 | User 8 | MARKETING")));
            check(!users[1].isTeamEvent(10) && users[1].isTeamEvent(20));
            check(users[5].register(10,INDIVIDUAL,"").equals("Department not eligible."));
            check(users[1].preview(10).contains("DL NO"));
            users[1].register(10,INDIVIDUAL,"");
            check(users[1].mine().contains("10 | Talk | CONFIRMED | DL NO"));
            check(users[1].register(10,INDIVIDUAL,"").startsWith("Already registered"));
            check(users[2].register(10,INDIVIDUAL,"").equals("Event full."));
            rejects(()->staff.mark(10,1,true));
            rejects(()->staff.participant(10,1));
            rejects(()->admin.mark(10,1,true));
            rejects(()->main.mark(10,2,true));
            main.mark(10,1,true);
            check(main.participant(10,1).contains("Present"));
            main.mark(10,1,false);
            check(users[1].mine().toString().contains("Absent"));
            check(main.roster(10).toString().contains("@example.edu"));
            rejects(()->staff.roster(10));
            users[1].cancel(10);
            check(users[1].cancel(10).equals("No confirmed registration."));
            check(users[1].register(20,CREATE," ").equals("Enter a team name."));
            check(users[1].register(20,JOIN,"bad").startsWith("Invalid team code"));
            users[2].register(10,INDIVIDUAL,"");
            String a=code(users[1].register(20,CREATE,"Team A"));
            check(users[1].mine().toString().contains("DL YES"));
            check(main.roster(10).toString().contains("u2@example.edu")
                    && !main.roster(10).toString().contains("u1@example.edu"));
            String b=code(users[2].register(20,CREATE,"Team B"));
            check(users[1].register(20,JOIN,b).startsWith("Already registered"));
            check(users[2].cancel(20).equals("No confirmed team."));
            check(admin.roster(20).size()==1 && users[1].mine().toString().contains(a));
            ExecutorService pool=Executors.newFixedThreadPool(2);
            try {
                CyclicBarrier gate=new CyclicBarrier(2);
                Future<Boolean> first=pool.submit(()->race(pipeline,3,a,gate));
                Future<Boolean> second=pool.submit(()->race(pipeline,4,b,gate));
                boolean won=first.get();
                check(won!=second.get() && admin.roster(20).size()==3);
                int member=won?3:4;
                main.mark(20,member,true);
                users[member].cancel(20);
                check(admin.roster(20).size()==1 && users[won?1:2].mine().size()==(won?1:2));
                check(admin.roster(10).toString().contains("u2@example.edu"));
                users[won?4:3].register(20,JOIN,won?b:a);
                users[won?2:1].cancel(20);
                check(admin.roster(20).size()==1);
            } finally { pool.shutdownNow(); }
            testFormation(admin,users,pipeline);
            System.out.println("Z1 integration checks passed.");
        }
    }
}
