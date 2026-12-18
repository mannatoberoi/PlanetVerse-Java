package service;

import dao.StudentDAO;
import model.*;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.*;

public final class StudentService {
    private final StudentDAO accounts;
    private final boolean admin;

    StudentService(StudentDAO accounts, boolean admin) {
        this.accounts = accounts;
        this.admin = admin;
    }

    private void requireAdmin() {
        if (!admin) throw new IllegalArgumentException("Access denied.");
    }

    public void account(boolean student, int id, String name, String email, String dept, char[] password)
            throws SQLException {
        try {
            requireAdmin();
            User user = student ? new Student(id,name,email,dept) : new Organizer(id,name,email,dept);
            if (password.length == 0) throw new IllegalArgumentException("Enter a password.");
            byte[] salt = new byte[16];
            new SecureRandom().nextBytes(salt);
            accounts.save(user, salt, AuthenticationService.hash(password,salt));
        } finally { Arrays.fill(password,'\0'); }
    }

    public List<String> directory(boolean students) throws SQLException {
        requireAdmin();
        return accounts.directory(students);
    }
}
