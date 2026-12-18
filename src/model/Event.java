package model;

import java.time.LocalDate;
import java.util.*;

public class Event {
    private final int id;
    private final String name;
    private final String type;
    private final String venue;
    private final LocalDate date;
    private final int capacity;
    private final int teamSize;
    private final boolean dl;
    private final Set<String> departments;
    private final int mainOrganizer;

    public Event(int id, String name, String type, String venue, LocalDate date,
                    int capacity, int teamSize, boolean dl, Set<String> departments, int mainOrganizer) {
        if (id <= 0 || name.isBlank() || type.isBlank() || venue.isBlank())
            throw new IllegalArgumentException("Invalid event details.");
        if (teamSize <= 0 || capacity <= 0 || capacity % teamSize != 0)
            throw new IllegalArgumentException("Capacity must be a positive multiple of team size.");
        Set<String> allowed = new LinkedHashSet<>();
        for (String d : departments) allowed.add(d.trim().toUpperCase(Locale.ENGLISH));
        if (allowed.isEmpty() || allowed.contains("") || (allowed.contains("ALL") && allowed.size() > 1))
            throw new IllegalArgumentException("Use ALL or a department list.");
        this.id = id;
        this.name = name;
        this.type = type;
        this.venue = venue;
        this.date = date;
        this.capacity = capacity;
        this.teamSize = teamSize;
        this.dl = dl;
        this.departments = Collections.unmodifiableSet(allowed);
        this.mainOrganizer = mainOrganizer;
    }

    public int id() { return id; }
    public String name() { return name; }
    public String type() { return type; }
    public String venue() { return venue; }
    public LocalDate date() { return date; }
    public int capacity() { return capacity; }
    public int teamSize() { return teamSize; }
    public boolean dl() { return dl; }
    public Set<String> departments() { return departments; }
    public int mainOrganizer() { return mainOrganizer; }
}
