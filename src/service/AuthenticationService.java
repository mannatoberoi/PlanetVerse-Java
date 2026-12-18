package service;

import concurrency.EventThreadManager;
import dao.EventDAO;
import dao.StudentDAO;
import database.DBConnection;
import exception.AuthenticationException;
import java.security.*;
import java.sql.SQLException;
import java.util.Arrays;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class AuthenticationService implements AutoCloseable {
    public enum Role { ADMIN, STUDENT, ORGANIZER }

    private final DBConnection db;
    private final EventThreadManager pipeline;

    public AuthenticationService(EventThreadManager pipeline) throws SQLException {
        this.db = DBConnection.open();
        this.pipeline = pipeline;
    }

    public void setup() throws Exception {
        db.setup();
        if (pipeline != null) {
            for (int id : new EventDAO(db).ids()) pipeline.startEvent(id);
        }
    }

    @Override
    public void close() throws SQLException { db.close(); }

    static byte[] hash(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, 600000, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Password hashing unavailable", e);
        } finally {
            spec.clearPassword();
        }
    }

    public EventService login(Role role, int id, char[] password) throws SQLException, AuthenticationException {
        try {
            boolean valid;
            if (role == Role.ADMIN) {
                String secret = System.getenv("PV_ADMIN_PASSWORD");
                valid = secret != null && !secret.isBlank() && Arrays.equals(secret.toCharArray(), password);
            } else {
                var credentials = new StudentDAO(db).credentials(role == Role.STUDENT, id);
                valid = credentials != null && MessageDigest.isEqual(credentials.digest(), hash(password, credentials.salt()));
            }
            if (!valid) throw new AuthenticationException();
            return new EventService(db, role, id, pipeline);
        } finally {
            Arrays.fill(password, '\0');
        }
    }
}
