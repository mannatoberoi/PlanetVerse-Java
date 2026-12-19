package dao;

import database.DBConnection;
import model.Student;
import model.User;
import util.PasswordUtil;
import java.sql.*;
import java.util.List;

/** Account data for student and organizer profiles, which share the same columns. */
public final class StudentDAO {
    private final DBConnection db;

    public StudentDAO(DBConnection db) {
        this.db = db;
    }

    public boolean verifyPassword(boolean student, int id, char[] password) throws SQLException {
        String sql;
        if (student) {
            sql = "SELECT salt, digest FROM students WHERE id = ?";
        } else {
            sql = "SELECT salt, digest FROM organizers WHERE id = ?";
        }

        try (PreparedStatement statement = db.prepare(sql)) {
            statement.setInt(1, id);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return false;
                }
                byte[] salt = result.getBytes("salt");
                byte[] digest = result.getBytes("digest");
                return PasswordUtil.matches(password, salt, digest);
            }
        }
    }

    public void save(User user, char[] password) throws SQLException {
        byte[] salt = PasswordUtil.generateSalt();
        byte[] digest = PasswordUtil.hash(password, salt);

        String sql;
        if (user instanceof Student) {
            sql = "INSERT INTO students ";
        } else {
            sql = "INSERT INTO organizers ";
        }
        sql += "(id, name, email, department, salt, digest) VALUES (?, ?, ?, ?, ?, ?)";

        try (PreparedStatement statement = db.prepare(sql)) {
            statement.setInt(1, user.id());
            statement.setString(2, user.name());
            statement.setString(3, user.email());
            statement.setString(4, user.department());
            statement.setBytes(5, salt);
            statement.setBytes(6, digest);
            statement.executeUpdate();
        }
    }

    public List<String> directory(boolean students) throws SQLException {
        if (students) {
            return db.rows("SELECT id, name, email, department FROM students ORDER BY id");
        }

        // Show each organizer once, including all their event duties.
        String sql = """
                SELECT o.id, o.name, o.email, o.department,
                       COALESCE(
                           GROUP_CONCAT(CONCAT(e.id, ' ', e.name, ' (', a.duty, ')')
            
                           ORDER BY e.id SEPARATOR ', '),
                           'Unassigned'
                       )
                FROM organizers o
                LEFT JOIN event_organizers a ON a.organizer_id = o.id
                LEFT JOIN events e ON e.id = a.event_id
                GROUP BY o.id
                ORDER BY o.id
                """;
        return db.rows(sql);
    }
}
