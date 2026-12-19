package service;

import concurrency.EventThreadManager;
import dao.EventDAO;
import dao.StudentDAO;
import database.DBConnection;
import exception.AuthenticationException;
import java.sql.SQLException;
import java.util.Arrays;

public final class AuthenticationService implements AutoCloseable {
    public enum Role { ADMIN, STUDENT, ORGANIZER }

    private final DBConnection db;
    private final EventThreadManager pipeline;

    public AuthenticationService(EventThreadManager pipeline) throws SQLException {
        this(pipeline, DBConnection.open());
    }

    public AuthenticationService(EventThreadManager pipeline, DBConnection db) {
        this.db = db;
        this.pipeline = pipeline;
    }

    public void setup() throws SQLException {
        if (pipeline != null) {
            for (int id : new EventDAO(db).ids()) pipeline.startEvent(id);
        }
    }

    @Override
    public void close() throws SQLException { db.close(); }

    public EventService login(Role role, int id, char[] password) throws SQLException, AuthenticationException {
        try {
            boolean valid;
            if (role == Role.ADMIN) {
                String secret = System.getenv("PV_ADMIN_PASSWORD");
                valid = secret != null && !secret.isBlank() && Arrays.equals(secret.toCharArray(), password);
            } else {
                StudentDAO accounts = new StudentDAO(db);
                valid = accounts.verifyPassword(role == Role.STUDENT, id, password);
            }
            if (!valid) throw new AuthenticationException();
            return new EventService(db, role, id, pipeline);
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}
