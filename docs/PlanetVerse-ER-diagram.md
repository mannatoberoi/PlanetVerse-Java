# PlanetVerse Z1 database

[README](../README.md) · [MySQL table definitions](../z1.sql) · [Registration and roster queries](../src/dao/RegistrationDAO.java)

Each row in **registrations** links one student to one event. The roster reads contact information from **students** and attendance from **registrations**. **team_members** tracks who has joined a team before its registration is confirmed.

## Entity relationships

```mermaid
erDiagram
    events ||--o{ event_departments : allows
    events ||--o{ event_organizers : assigns
    organizers ||--o{ event_organizers : serves
    events ||--o{ teams : hosts
    students ||--o{ teams : leads
    teams ||--o{ team_members : includes
    students ||--o{ team_members : joins
    students ||--o{ registrations : holds
    events ||--o{ registrations : receives
    teams |o--o{ registrations : groups

    students {
        int id PK
        varchar name
        varchar email UK
        varchar department
        binary salt
        binary digest
    }
    organizers {
        int id PK
        varchar name
        varchar email UK
        varchar department
        binary salt
        binary digest
    }
    events {
        int id PK
        varchar name
        varchar category
        varchar venue
        date event_date
        int capacity
        int team_size
        boolean dl
    }
    event_departments {
        int event_id PK, FK
        varchar department PK
    }
    event_organizers {
        int event_id PK, FK
        int organizer_id PK, FK
        enum duty
        varchar exclusive_duty "Generated"
    }
    teams {
        int id PK
        int event_id FK
        varchar name
        int leader_id FK
        char code UK
    }
    team_members {
        int event_id PK, FK
        int student_id PK, FK
        int team_id FK
    }
    registrations {
        int id PK
        int event_id FK
        int student_id FK
        int team_id FK "NULL for individual registration"
        boolean attendance "NULL until marked"
        timestamp registered_at
    }
```

The diagram shows database relationships. PK means primary key, FK means foreign key and UK means unique key. Multiple PK fields form one composite key. The application creates each event with a main organizer and at least one department entry in a single transaction.

## How the application uses the tables

| Operation | Reads | Writes |
|---|---|---|
| Create event | Existing organizer ID | One event, its department rules and its main organizer assignment |
| Register individually | Student department, allowed departments, existing registrations, membership and capacity | One registration linked to the student and event |
| Create or join team | Same eligibility and seat checks, plus team code and current members when joining | Team and membership records. The final join inserts a registration for every member |
| Open roster | Organizer assignment for access, registrations filtered by event, student profiles and optional team details | None |
| Mark attendance | Main organizer assignment and confirmed registration for that event | Updates the existing registration's attendance to true or false |
| Unregister | Event and signed-in student's confirmed registration | Deletes the individual registration or the team and its dependent rows |

## Keys and rules

- **Eligibility and DL** — One row per allowed department, or a single `ALL` row. The application matches department names. The event's `dl` flag records availability for everyone and has no effect on eligibility.
- **Assignments** — The pair `(event_id, organizer_id)` permits one role per person per event. The unique pair `(event_id, exclusive_duty)` limits each event to one main organizer. The schema retains a legacy `ATTENDANCE` value. The CLI no longer assigns it, and only `MAIN` can mark attendance.
- **Teams** — The composite foreign key `(event_id, team_id)` references `teams(event_id, id)` in both membership and registration records. It prevents linking a team to the wrong event. The membership primary key prevents joining two teams for the same event.
- **Registration** — A unique `(event_id, student_id)` pair prevents duplicate registration. The presence of a registration row means confirmed. Free seats equal capacity minus the number of registrations for that event.
- **Attendance** — `NULL` means unmarked, `TRUE` means present and `FALSE` means absent. A correction overwrites the previous value. Deleting a team cascades to its memberships and registrations, including attendance. Student profiles remain intact.
