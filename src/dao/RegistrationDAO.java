package dao;

import database.DBConnection;
import java.sql.SQLException;
import java.util.List;

public final class RegistrationDAO {
    private final DBConnection db;
    public RegistrationDAO(DBConnection db) { this.db = db; }

    private static final String ATTENDANCE =
        "CASE r.attendance WHEN 1 THEN 'Present' WHEN 0 THEN 'Absent' ELSE 'Not marked' END ";

    public List<String> roster(int event) throws SQLException {
        List<String> report=db.rows("SELECT p.id,p.name,p.email,p.department,t.name,"
                +"IF(t.leader_id=p.id,'Leader',''),"+ATTENDANCE
                +"FROM registrations r JOIN students p ON p.id=r.student_id LEFT JOIN teams t ON t.id=r.team_id "
                +"WHERE r.event_id=? ORDER BY t.id,p.id",event);
        report.add(db.firstRow("SELECT CONCAT('Confirmed ',COUNT(*),' | Present ',COUNT(IF(attendance=1,1,NULL)),"
                +"' | Absent ',COUNT(IF(attendance=0,1,NULL)),' | Not marked ',COUNT(*)-COUNT(attendance)) "
                +"FROM registrations WHERE event_id=?",event));
        return report;
    }

    public String participant(int event,int student) throws SQLException {
        String row=db.firstRow("SELECT p.name,p.department,t.name,"+ATTENDANCE+"FROM registrations r "
                +"JOIN students p ON p.id=r.student_id LEFT JOIN teams t ON t.id=r.team_id WHERE r.event_id=? AND p.id=?",event,student);
        if (row.isEmpty()) throw new IllegalArgumentException("No confirmed registration.");
        return row;
    }

    public boolean mark(int me,int event,int student,boolean present) throws SQLException {
        return db.update("UPDATE registrations r JOIN event_organizers a ON a.event_id=r.event_id "
                +"SET r.attendance=? WHERE r.event_id=? AND r.student_id=? AND a.organizer_id=? AND a.duty='MAIN'",
                present,event,student,me)==1;
    }

    public List<String> mine(int me) throws SQLException {
        List<String> result=db.rows("SELECT id,name,email,department FROM students WHERE id=?",me);
        result.addAll(db.rows("SELECT e.id,e.name,'CONFIRMED',CONCAT(IF(e.dl,'DL YES','DL NO'),"
                +"CASE r.attendance WHEN 1 THEN ' | Attendance: Present' WHEN 0 THEN ' | Attendance: Absent' ELSE '' END) "
                +"FROM registrations r JOIN events e ON e.id=r.event_id WHERE student_id=?",me));
        result.addAll(db.rows("SELECT e.id,e.name,IF(e.dl,'DL YES','DL NO'),t.name,CONCAT('Code ',t.code),IF(t.leader_id=?,'Leader','Member'),"
                +"CONCAT(COUNT(*),'/',e.team_size),GROUP_CONCAT(p.name ORDER BY p.id SEPARATOR ', ') "
                +"FROM team_members m JOIN teams t ON t.id=m.team_id JOIN events e ON e.id=t.event_id "
                +"JOIN students p ON p.id=m.student_id WHERE t.id IN (SELECT team_id FROM team_members WHERE student_id=?) "
                +"GROUP BY e.id,t.id",me,me));
        return result;
    }

    public boolean alreadyJoined(int event,int student) throws SQLException {
        return !db.firstRow("SELECT id FROM registrations WHERE event_id=? AND student_id=?",event,student).isEmpty()
                || !db.firstRow("SELECT team_id FROM team_members WHERE event_id=? AND student_id=?",event,student).isEmpty();
    }

    public boolean eligible(int event,int student) throws SQLException {
        return !db.firstRow("SELECT d.department FROM event_departments d JOIN students p ON p.id=? "
                +"WHERE d.event_id=? AND (d.department='ALL' OR d.department=p.department)",student,event).isEmpty();
    }

    public int available(int event) throws SQLException {
        return db.number("SELECT capacity-(SELECT COUNT(*) FROM registrations WHERE event_id=?) FROM events WHERE id=?",event,event);
    }

    public void createTeam(int event,String name,int leader,String code) throws SQLException {
        db.update("INSERT INTO teams(event_id,name,leader_id,code) VALUES (?,?,?,?)",event,name,leader,code);
    }

    public Integer teamId(int event,String code) throws SQLException {
        String id=db.firstRow("SELECT id FROM teams WHERE event_id=? AND code=?",event,code);
        return id.isEmpty() ? null : Integer.valueOf(id);
    }

    public int memberCount(int event,int team) throws SQLException {
        return db.number("SELECT COUNT(*) FROM team_members WHERE event_id=? AND team_id=?",event,team);
    }

    public void addMember(int event,int student,int team) throws SQLException {
        db.update("INSERT INTO team_members(event_id,student_id,team_id) VALUES (?,?,?)",event,student,team);
    }

    public void registerStudent(int event,int student) throws SQLException {
        db.update("INSERT INTO registrations(event_id,student_id) VALUES (?,?)",event,student);
    }

    public int registerTeam(int team) throws SQLException {
        return db.update("INSERT INTO registrations(event_id,student_id,team_id) "
                +"SELECT event_id,student_id,team_id FROM team_members WHERE team_id=?",team);
    }

    public int removeStudent(int event,int student) throws SQLException {
        return db.update("DELETE FROM registrations WHERE event_id=? AND student_id=?",event,student);
    }

    public int removeTeam(int event,int student) throws SQLException {
        return db.update("DELETE t FROM teams t JOIN registrations r ON r.team_id=t.id "
                +"WHERE t.event_id=? AND r.student_id=?",event,student);
    }
}
