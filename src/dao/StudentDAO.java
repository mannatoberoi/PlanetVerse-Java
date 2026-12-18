package dao;

import database.DBConnection;
import model.Student;
import model.User;
import java.sql.*;
import java.util.List;

/** Account data for student and organizer profiles, which share the same columns. */
public final class StudentDAO {
    private final DBConnection db;
    public StudentDAO(DBConnection db) { this.db = db; }

    public record Credentials(byte[] salt, byte[] digest) {}

    public Credentials credentials(boolean student, int id) throws SQLException {
        String table = student ? "students" : "organizers";
        try (PreparedStatement p = db.prepare("SELECT salt,digest FROM "+table+" WHERE id=?",id);
             ResultSet r = p.executeQuery()) {
            return r.next() ? new Credentials(r.getBytes(1), r.getBytes(2)) : null;
        }
    }

    public void save(User user, byte[] salt, byte[] digest) throws SQLException {
        String table = user instanceof Student ? "students" : "organizers";
        db.update("INSERT INTO "+table+" (id,name,email,department,salt,digest) VALUES (?,?,?,?,?,?)",
                user.id(),user.name(),user.email(),user.department(),salt,digest);
    }

    public List<String> directory(boolean students) throws SQLException {
        if (students) return db.rows("SELECT id,name,email,department FROM students ORDER BY id");
        return db.rows("SELECT o.id,o.name,o.email,o.department,"
                +"COALESCE(GROUP_CONCAT(CONCAT(e.id,' ',e.name,' (',a.duty,')') ORDER BY e.id SEPARATOR ', '),'Unassigned') "
                +"FROM organizers o LEFT JOIN event_organizers a ON a.organizer_id=o.id "
                +"LEFT JOIN events e ON e.id=a.event_id GROUP BY o.id ORDER BY o.id");
    }

}
