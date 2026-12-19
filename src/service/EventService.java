package service;

import concurrency.EventThreadManager;
import dao.*;
import database.DBConnection;
import model.Event;
import service.AuthenticationService.Role;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;
import static service.AuthenticationService.Role.*;

public final class EventService {
    private final DBConnection db;
    private final EventDAO events;
    private final RegistrationDAO registrations;
    private final Role role;
    private final int me;
    private final EventThreadManager pipeline;

    EventService(DBConnection db, Role role, int id, EventThreadManager pipeline) {
        this.db=db;
        this.role=role;
        this.me=id;
        this.pipeline=pipeline;
        events=new EventDAO(db);
        registrations=new RegistrationDAO(db);
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    private void only(Role expected) { require(role==expected,"Access denied."); }

    public StudentService accounts() {
        return new StudentService(new StudentDAO(db),role==ADMIN);
    }

    public void create(int event,String name,String type,String venue,LocalDate date,int capacity,
                       int size,boolean dl,String departments,int main) throws SQLException {
        only(ADMIN);
        Event details=new Event(event,name,type,venue,date,capacity,size,dl,
                new LinkedHashSet<>(Arrays.asList(departments.split(",",-1))),main);
        db.begin();
        try {
            events.insert(details);
            db.commit();
        } catch (SQLException | RuntimeException error) {
            db.rollback();
            throw error;
        }
        if (pipeline!=null) pipeline.startEvent(event);
    }

    public String duty(int event) throws SQLException {
        only(ORGANIZER);
        String value=events.duty(event,me);
        require(!value.isEmpty(),"You are not assigned to this event.");
        return value;
    }

    public void assign(int event,int organizer,String job) throws SQLException {
        require(duty(event).equals("MAIN"),"Only the main organizer can assign staff.");
        require(Set.of("TECHNICAL","LOGISTICS","MARKETING","VOLUNTEER").contains(job),"Invalid role.");
        events.assign(event,organizer,job);
    }

    public List<String> staff(int event) throws SQLException {
        if (role!=ADMIN) duty(event);
        return events.staff(event);
    }

    private int eventSize(int event) throws SQLException {
        int size=events.teamSize(event,false);
        if (pipeline!=null) pipeline.startEvent(event);
        return size;
    }

    public boolean isTeamEvent(int event) throws SQLException { return eventSize(event)>1; }

    public List<String> list() throws SQLException { return events.list(role==ORGANIZER ? me : null); }

    public String preview(int event) throws SQLException { return events.preview(event); }

    public List<String> roster(int event) throws SQLException {
        require(role==ADMIN || duty(event).equals("MAIN"),"No roster access.");
        return registrations.roster(event);
    }

    public String participant(int event,int student) throws SQLException {
        require(duty(event).equals("MAIN"),"Only the main organizer can mark attendance.");
        return registrations.participant(event,student);
    }

    public void mark(int event,int student,boolean present) throws SQLException {
        only(ORGANIZER);
        require(registrations.mark(me,event,student,present),"No registration or attendance permission.");
    }

    public List<String> mine() throws SQLException {
        only(STUDENT);
        return registrations.mine(me);
    }

    public enum Action { INDIVIDUAL, CREATE, JOIN }

    private String createTeam(int event,String name) throws SQLException {
        for (int attempt=1; ; attempt++) {
            String code=UUID.randomUUID().toString().substring(0,8).toUpperCase();
            try {
                registrations.createTeam(event,name,me,code);
                return code;
            } catch (SQLIntegrityConstraintViolationException e) {
                // Retry only MySQL duplicate-key collisions on the generated code.
                if (e.getErrorCode()!=1062 || attempt>=3) throw e;
            }
        }
    }

    private String rejection(int event,int size) throws SQLException {
        if (registrations.alreadyJoined(event,me)) return "Already registered or in a team for this event.";
        if (!registrations.eligible(event,me)) return "Department not eligible.";
        return registrations.available(event)<size ? "Event full." : null;
    }

    // A complete request identifies the existing team plus the authenticated final member.
    private record Formation(String message, Integer team) {}

    private Formation formTeam(int event,Action action,String input) throws SQLException {
        db.begin();
        try {
            Formation result = prepareTeam(event, action, input);
            db.commit();
            return result;
        } catch (SQLException | RuntimeException error) {
            db.rollback();
            throw error;
        }
    }

    private Formation prepareTeam(int event, Action action, String input) throws SQLException {
        int size=events.teamSize(event,true);
        String error=rejection(event,size);
        if (error!=null) return new Formation(error,null);
        String code=action==Action.CREATE ? createTeam(event,input) : input.trim().toUpperCase();
        Integer team=registrations.teamId(event,code);
        if (team==null) return new Formation("Invalid team code for this event.",null);
        int count=registrations.memberCount(event,team);
        if (count>=size) return new Formation("Team already complete.",null);
        // Release the database lock before waiting for the event worker.
        if (count+1==size) return new Formation(null,team);
        registrations.addMember(event,me,team);
        return new Formation("Members "+(count+1)+"/"+size+" | No seats reserved | Code "+code,null);
    }

    public String register(int event,Action action,String input) throws SQLException {
        only(STUDENT);
        int size=eventSize(event);
        require((size==1)==(action==Action.INDIVIDUAL),"Wrong registration mode.");
        if (action==Action.CREATE && input.isBlank()) return "Enter a team name.";
        Integer team;
        if (size>1) {
            Formation result=formTeam(event,action,input);
            if (result.message()!=null) return result.message();
            team=result.team();
        } else {
            String error=rejection(event,size);
            if (error!=null) return error;
            team=null;
        }
        if (pipeline==null) return registerDirect(event,team);
        return pipeline.processEvent(event,()->{
            DBConnection worker = db.openWorker();
            try {
                return new EventService(worker,role,me,null).registerDirect(event,team);
            } finally {
                worker.close();
            }
        });
    }

    private String registerDirect(int event,Integer team) throws SQLException {
        db.begin();
        try {
            String result = registerMembers(event, team);
            db.commit();
            return result;
        } catch (SQLException | RuntimeException error) {
            db.rollback();
            throw error;
        }
    }

    private String registerMembers(int event, Integer team) throws SQLException {
        int size=events.teamSize(event,true);
        String error=rejection(event,size);
        if (error!=null) return error;
        if (team==null) {
            registrations.registerStudent(event,me);
            return "CONFIRMED";
        }
        int count=registrations.memberCount(event,team);
        if (count!=size-1) return "Team membership changed. Check the team code.";
        registrations.addMember(event,me,team);
        int inserted=registrations.registerTeam(team);
        require(inserted==size,"Team incomplete.");
        return "CONFIRMED for all "+size+" members";
    }

    public String cancel(int event) throws SQLException {
        only(STUDENT);
        eventSize(event);
        if (pipeline!=null) return pipeline.processEvent(event,()->{
            DBConnection worker = db.openWorker();
            try {
                return new EventService(worker,role,me,null).cancelDirect(event);
            } finally {
                worker.close();
            }
        });
        return cancelDirect(event);
    }

    private String cancelDirect(int event) throws SQLException {
        db.begin();
        try {
            String result = removeRegistration(event);
            db.commit();
            return result;
        } catch (SQLException | RuntimeException error) {
            db.rollback();
            throw error;
        }
    }

    private String removeRegistration(int event) throws SQLException {
        int size=events.teamSize(event,true);
        if (size==1) {
            if (registrations.removeStudent(event,me)==0)
                return "No confirmed registration.";
        } else {
            // Only a confirmed member can dissolve their team. Cascades include attendance.
            if (registrations.removeTeam(event,me)==0) return "No confirmed team.";
        }
        return "Cancelled. Seats released: "+size;
    }
}
