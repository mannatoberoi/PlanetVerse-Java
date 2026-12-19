package main;

import concurrency.EventThreadManager;
import exception.AuthenticationException;
import java.io.Console;
import java.sql.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import service.EventService;
import service.AuthenticationService;
import service.AuthenticationService.Role;

public class PlanetVerseApp {
    private static final Console console = System.console();

    private static String ask(String label) {
        String line = console.readLine("%s > ", label);
        if (line == null) throw new NoSuchElementException();
        return line.trim();
    }

    private static char[] password() {
        char[] secret = console.readPassword("Password > ");
        if (secret == null) throw new NoSuchElementException();
        return secret;
    }

    private static int number(String prompt) {
        try { return Integer.parseInt(ask(prompt)); }
        catch (NumberFormatException e) { throw new IllegalArgumentException("Enter a whole number."); }
    }

    private static boolean yes(String prompt) {
        while (true) {
            String value=ask(prompt+" (Y/N)").toUpperCase();
            if (value.equals("Y") || value.equals("YES")) return true;
            if (value.equals("N") || value.equals("NO")) return false;
        }
    }

    private static void show(List<String> rows) {
        if (rows.isEmpty()) System.out.println("No records.");
        rows.forEach(System.out::println);
    }

    private static void error(Exception e) {
        if (e instanceof SQLIntegrityConstraintViolationException)
            System.out.println("Check IDs, duplicate email or existing role assignment.");
        else System.out.println(e.getMessage());
    }

    public static void main(String[] args) {
        if (console == null) {
            System.err.println("Run PlanetVerse in an interactive terminal, such as the VS Code integrated terminal.");
            return;
        }
        try (EventThreadManager pipeline = new EventThreadManager()) {
            AuthenticationService auth = new AuthenticationService(pipeline);
            try {
                auth.setup();
                while (true) {
                    try {
                        System.out.println("\nPlanetVerse\n1. Admin\n2. Student\n3. Organizer\n0. Exit");
                        int choice=number("Login");
                        if (choice==0) return;
                        if (choice<1 || choice>3) continue;
                        Role role=Role.values()[choice-1];
                        int id;
                        if (role == Role.ADMIN) {
                            id = 0;
                        } else {
                            id = number("ID");
                        }
                        char[] secret = password();
                        EventService app = auth.login(role, id, secret);
                        session(app, role);
                    } catch (AuthenticationException e) {
                        System.out.println(e.getMessage());
                    } catch (IllegalArgumentException | SQLException e) { error(e); }
                }
            } finally {
                auth.close();
            }
        } catch (NoSuchElementException end) {
            System.out.println("Session closed.");
        } catch (Exception e) {
            System.err.println("Z1 startup failed. Check MySQL credentials and ensure the database and tables exist.");
            error(e);
            System.exit(1);
        }
    }

    private static void session(EventService app,Role role) throws SQLException {
        while (true) {
            try {
                System.out.println("\n"+role+"\n1. View events");
                if (role==Role.ADMIN) System.out.println("2. Add student\n3. Add organizer\n4. View students\n5. View organizers\n"
                        +"6. Create event\n7. Participants & attendance");
                if (role==Role.STUDENT) System.out.println("2. Profile & registrations\n"
                        +"3. Register for Event\n4. Unregister");
                if (role==Role.ORGANIZER) System.out.println("2. Manage assigned event");
                System.out.println("0. Logout");
                int choice=number("Choice");
                if (choice==0) return;
                if (choice==1) show(app.list());
                else if (role==Role.ADMIN) admin(app,choice);
                else if (role==Role.STUDENT) student(app,choice);
                else if (choice==2) organizer(app,number("Event ID"));
            } catch (SQLException | IllegalArgumentException | DateTimeParseException e) { error(e); }
        }
    }

    private static void addAccount(EventService app,boolean student) {
        String type=student?"Student":"Organizer";
        int id=number(type+" ID");
        String name=ask("Name");
        while (name.isBlank()) name=ask("Name is required. Enter name");
        String email=ask("Email");
        while (!email.contains("@") || !email.contains(".")) email=ask("Enter a valid email");
        String dept=ask("Department");
        while (dept.isBlank()) dept=ask("Enter a department");
        System.out.println("Leave password blank to cancel.");
        char[] secret=password();
        if (secret.length==0) {
            System.out.println("Cancelled. Account not saved.");
            return;
        }
        try {
            app.accounts().account(student,id,name,email,dept,secret);
            System.out.println(type+" saved. ID "+id+" | "+name+" | "+email+" | "+dept);
        } catch (SQLIntegrityConstraintViolationException e) {
            System.out.println(type+" not saved. ID or email already exists.");
        } catch (SQLException | IllegalArgumentException e) {
            System.out.println(type+" could not be saved. "+e.getMessage());
        }
    }

    private static void admin(EventService app,int choice) throws SQLException {
        switch (choice) {
            case 2: case 3:
                addAccount(app,choice==2);
                break;
            case 4: case 5:
                List<String> accounts=app.accounts().directory(choice==4);
                System.out.println("\n"+(choice==4?"Students":"Organizers")+" ("+accounts.size()+")");
                if (accounts.isEmpty()) System.out.println("No accounts saved yet. Use option "+(choice==4?2:3)+" to add one.");
                else {
                    System.out.println("ID | Name | Email | Department"+(choice==5?" | Events and roles":""));
                    show(accounts);
                }
                break;
            case 6:
                app.create(number("Event ID"),ask("Name"),ask("Type"),ask("Venue"),
                        LocalDate.parse(ask("Date YYYY-MM-DD")),number("Participant capacity"),
                        number("Team size (1 for individual)"),yes("Duty leave offered?"),
                        ask("Departments (ALL or comma-separated)"),number("Main organizer ID"));
                System.out.println("Event created.");
                break;
            case 7:
                int event=number("Event ID");
                System.out.println(app.preview(event));
                showRoster(app,event);
                break;
            default: System.out.println("Invalid choice.");
        }
    }

    private static void student(EventService app,int choice) throws SQLException {
        if (choice==2) { show(app.mine()); return; }
        if (choice!=3 && choice!=4) return;
        int event=number("Event ID");
        System.out.println(app.preview(event));
        if (choice==4) {
            if (yes("Cancel registration? For teams this deletes the entire team and all members' registrations"))
                System.out.println(app.cancel(event));
            return;
        }
        EventService.Action action=EventService.Action.INDIVIDUAL;
        String input="";
        if (app.isTeamEvent(event)) {
            System.out.println("\n1. Create team\n2. Join team\n0. Back");
            switch (number("Choice")) {
                case 0: return;
                case 1: action=EventService.Action.CREATE; input=ask("Team name"); break;
                case 2: action=EventService.Action.JOIN; input=ask("Team code"); break;
                default: System.out.println("Invalid choice."); return;
            }
        }
        if (yes("Confirm?")) System.out.println(app.register(event,action,input));
    }

    private static void showRoster(EventService app,int event) throws SQLException {
        List<String> rows=app.roster(event);
        System.out.println("\nRegistered students\nID | Name | Email | Department | Team | Role | Attendance");
        show(rows);
    }

    private static void organizer(EventService app,int event) throws SQLException {
        String job=app.duty(event);
        System.out.println(app.preview(event));
        if (!job.equals("MAIN")) {
            show(app.staff(event));
            return;
        }
        System.out.println("\n1. Mark attendance\n2. View registered students"
                +"\n3. View event staff\n4. Assign staff\n0. Back");
        int choice=number("Choice");
        if (choice==2) showRoster(app,event);
        if (choice==3) show(app.staff(event));
        if (choice==4) {
            app.assign(event,number("Organizer ID"),ask("TECHNICAL\nLOGISTICS\nMARKETING\nVOLUNTEER\nRole")
                    .toUpperCase());
            System.out.println("Assigned.");
        }
        if (choice==1) {
            while (true) {
                String input=ask("Student ID (Enter to finish)");
                if (input.isEmpty()) return;
                int id=Integer.parseInt(input);
                try {
                    System.out.println(app.participant(event,id));
                    app.mark(event,id,yes("Present?"));
                    System.out.println("Saved.");
                } catch (IllegalArgumentException e) { error(e); }
            }
        }
    }
}
