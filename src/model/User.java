package model;

import java.util.Locale;

public abstract class User {
    private final int id;
    private final String name, email, department;

    protected User(int id, String name, String email, String department) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Enter a name.");
        if (email == null || !email.contains("@") || !email.contains("."))
            throw new IllegalArgumentException("Invalid email address");
        if (department == null || department.isBlank()) throw new IllegalArgumentException("Enter a department.");
        this.id = id;
        this.name = name.trim();
        this.email = email.trim().toLowerCase(Locale.ENGLISH);
        this.department = department.trim().toUpperCase(Locale.ENGLISH);
    }

    public int id() { return id; }
    public String name() { return name; }
    public String email() { return email; }
    public String department() { return department; }
}
