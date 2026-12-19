package dao;

import database.DBConnection;
import model.Event;
import java.sql.SQLException;
import java.util.List;

public final class EventDAO {
    private final DBConnection db;
    public EventDAO(DBConnection db) { this.db = db; }

    public List<Integer> ids() throws SQLException {
        return db.rows("SELECT id FROM events").stream().map(Integer::valueOf).toList();
    }

    public void insert(Event e) throws SQLException {
        db.update("INSERT INTO events(id,name,category,venue,event_date,capacity,team_size,dl) VALUES (?,?,?,?,?,?,?,?)",
                e.id(),e.name(),e.type(),e.venue(),e.date(),e.capacity(),e.teamSize(),e.dl());
        for (String d:e.departments())
            db.update("INSERT INTO event_departments VALUES (?,?)",e.id(),d);
        assign(e.id(),e.mainOrganizer(),"MAIN");
    }

    public String duty(int event,int organizer) throws SQLException {
        return db.firstRow("SELECT duty FROM event_organizers WHERE event_id=? AND organizer_id=?",event,organizer);
    }

    public void assign(int event,int organizer,String job) throws SQLException {
        db.update("INSERT INTO event_organizers(event_id,organizer_id,duty) VALUES (?,?,?)",event,organizer,job);
    }

    public List<String> staff(int event) throws SQLException {
        return db.rows("SELECT o.id,o.name,a.duty FROM event_organizers a JOIN organizers o ON o.id=a.organizer_id "
                +"WHERE event_id=? ORDER BY a.duty,o.name",event);
    }

    public int teamSize(int event, boolean lock) throws SQLException {
        String size=db.firstRow("SELECT team_size FROM events WHERE id=?"+(lock?" FOR UPDATE":""),event);
        if (size.isEmpty()) throw new IllegalArgumentException("Unknown event.");
        return Integer.parseInt(size);
    }

    private static final String DETAILS =
        "SELECT e.id,e.name,category,venue,event_date,IF(team_size=1,'Individual',CONCAT('Team of ',team_size)),"
        +"IF(dl,'DL YES','DL NO'),CONCAT('Departments ',(SELECT GROUP_CONCAT(department ORDER BY department) "
        +"FROM event_departments WHERE event_id=e.id)),CONCAT('Free ',capacity-(SELECT COUNT(*) FROM registrations "
        +"WHERE event_id=e.id),'/',capacity) ";

    public List<String> list(Integer organizer) throws SQLException {
        if (organizer!=null) return db.rows(DETAILS+",a.duty FROM events e LEFT JOIN event_organizers a "
                +"ON a.event_id=e.id AND a.organizer_id=? ORDER BY event_date",organizer);
        return db.rows(DETAILS+"FROM events e ORDER BY event_date");
    }

    public String preview(int event) throws SQLException {
        String details=db.firstRow(DETAILS+"FROM events e WHERE id=?",event);
        if (details.isEmpty()) throw new IllegalArgumentException("Unknown event.");
        return details;
    }

}
