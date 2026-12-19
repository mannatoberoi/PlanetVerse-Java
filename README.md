# PlanetVerse Z1

PlanetVerse is a Java command-line application for university seminars, hackathons, workshops and labs. Students register with an existing profile. Each event's main organizer gets a live participant list and records attendance in MySQL.

[Class diagram](docs/PlanetVerse-class-diagram.md) · [Test evidence](docs/PlanetVerse-Test-Evidence.md) · [Registration architecture](docs/PlanetVerse-architecture.md) · [Database ER diagram](docs/PlanetVerse-ER-diagram.md) · [MySQL schema](z1.sql) · [CLI source](src/main/PlanetVerseApp.java)

## Backend structure

| Package | Responsibility |
|---|---|
| [main](src/main) | Console menus and the standalone integration test |
| [model](src/model) | Student and Organizer inherit profile validation from User. Event validates the registration rules. |
| [service](src/service) | AuthenticationService verifies logins. StudentService manages accounts. EventService coordinates permissions, registrations and attendance. |
| [dao](src/dao) | StudentDAO handles both account tables. EventDAO handles events and staff. RegistrationDAO handles teams, seats and rosters. |
| [database](src/database) | DBConnection opens JDBC connections, prepares statements and manages commit and rollback. |
| [concurrency](src/concurrency) | One FIFO queue and consumer per event in each CLI process |
| [exception](src/exception) | AuthenticationException reports a failed login |

## Why PlanetVerse?

| University workflow | How Z1 handles it |
|---|---|
| Students fill in the same name, email and department on every registration form. | An admin creates the profile once. After signing in, a student chooses the event and confirms. Only team registration needs a team name or code. |
| Organizers collect form responses, download Excel files and copy contact details into attendance sheets. | The main organizer opens the event roster. Z1 joins confirmed registrations to student profiles, so the list includes current email addresses without a separate spreadsheet. |
| Paper sign-in sheets can contain duplicate entries or signatures made on someone else's behalf. | The main organizer checks who arrived, enters each student's ID and marks Y or N. Z1 accepts only confirmed participants for that event. Entering an ID again corrects the same record. |
| Students need to know whether a seminar is open to their department and whether it offers duty leave. | Everyone can see the permitted departments, free seats, registration mode and DL availability. Z1 checks the student's stored department when they register. |

The organizer still verifies physical presence. Z1 records that decision and has no independent identity check or attendance edit history.

## Run on Windows or macOS

Use an interactive terminal such as the VS Code integrated terminal. The CLI requires `System.console()` for hidden password entry. The Debug Console and redirected input are unsupported.

Use a recent JDK, MySQL 8 and MySQL Connector/J in `lib/`. Set these environment variables in the terminal that runs the app.

| Variable | Purpose |
|---|---|
| `DB_USER`, `DB_PASSWORD` | MySQL credentials for application queries |
| `PV_ADMIN_PASSWORD` | Admin console password |

[PasswordUtil.java](docs/util/PasswordUtil.java) handles password hashing and verification. Include it when compiling the application.

From the project root on macOS use the following commands.

```sh
javac -encoding UTF-8 -cp "lib/*" -d out -sourcepath "src:docs" src/main/*.java
java -cp "out:lib/*" main.PlanetVerseApp
```

On Windows use these commands from the project root.

```bat
javac -encoding UTF-8 -cp "lib/*" -d out -sourcepath "src;docs" src\main\*.java
java -cp "out;lib/*" main.PlanetVerseApp
```

The app connects to `jdbc:mysql://localhost:3306/planetverse_z1`. If the tables already exist, skip database setup. For a new installation, run the following once in the MySQL client from the project root with an account that can create databases and tables.

```sql
CREATE DATABASE IF NOT EXISTS planetverse_z1;
USE planetverse_z1;
SOURCE z1.sql
```

Normal startup loads existing event IDs without executing [z1.sql](z1.sql). The application URL is set directly in `DBConnection.open()`. Only TestZ1 uses the `Z1_DB_URL` system property.

## From event creation to attendance

1. **Admin** creates student and organizer accounts, then selects **6. Create event**. Enter the event details, participant capacity, fixed team size, DL flag, eligible departments and main organizer ID. Use team size `1` for individual registration. Capacity must be a positive multiple of team size.
2. **Student** opens **1. View events**. For example, a seminar listed for `CSE, IT` accepts students from either department. Other students can see it, but registration will be rejected. `ALL` allows every department. **DL NO** still permits registration. Z1 displays availability only and does not grant leave.
3. **Student** selects **3. Register for Event** and enters the event ID. Individual events go directly to confirmation. Team events offer **Create team** or **Join team**. Use **2. Profile & registrations** to check the result.
4. **Main organizer** opens **2. Manage assigned event**, enters the event ID and selects **2. View registered students**. The list shows student ID, name, email, department, team, leader status and attendance for that event. The summary counts confirmed, present, absent and unmarked participants.
5. **Main organizer** chooses **1. Mark attendance** for the selected event. Enter a student ID, verify the displayed details and answer **Y** or **N**. Press Enter at the next ID prompt to finish. Students who haven't been checked remain unmarked.

## Who can read and write data?

| Role | Can read | Can write |
|---|---|---|
| Admin | All events, all student accounts (option 4), all organizers and their roles (option 5), any event roster and attendance (option 7) | Create accounts and events, select the main organizer and set DL availability |
| Student | All event listings, own profile, registrations, attendance and team details | Register, create or join a team, unregister |
| Main organizer | All event listings, assigned event staff and the full roster for events they lead | Assign staff and mark or correct attendance for events they lead |
| Other event staff | All event listings and staff assignments for their own events | No roster or attendance changes |

The admin's student directory includes students who have never registered for an event. An event roster includes only confirmed participants. Technical, logistics, marketing and volunteer assignments identify responsibilities and give no access to participant contact details.

## Teams, seats and cancellation

Under **Manage assigned event**, select **3. View event staff** to see everyone including the main organizer. **4. Assign staff** adds a supporting role.

Java uses the first eight hexadecimal characters of a random UUID as the uppercase team code. MySQL enforces uniqueness. If a code is taken, the app tries up to two more codes. Older 12-character codes still work. Joining requires the event ID and matching code.

- The leader creates a team and shares its code. Each member signs in and joins individually. Incomplete teams reserve no seats and cannot be dissolved in Z1.
- Z1 starts one FIFO queue and worker thread per event at startup and when an admin creates an event. Team creation and early joins go directly to MySQL. When the team reaches its required size, one queued task saves the final member and registers everyone in one transaction. An event row lock serializes competing requests. Full events reject registrations without a waitlist.
- **4. Unregister** removes an individual registration. For a confirmed team, any member can cancel the whole team. This releases the seats and deletes the associated attendance, including previously marked entries. Student profiles remain.

## Integration tests

After compiling, run [TestZ1](src/main/TestZ1.java) in PowerShell. The test creates a fresh local database, runs `z1.sql` there and leaves synthetic records for inspection. The MySQL account needs permission to create databases and tables.

```powershell
java "-DZ1_DB_URL=jdbc:mysql://localhost:3306/planetverse_z1_test_$([DateTime]::UtcNow.Ticks)?createDatabaseIfNotExist=true" -cp "out;lib/*" main.TestZ1
```

The tests cover organizer permissions, eligibility, duplicate registrations, attendance corrections, cancellation and two teams competing for the last seats.

Developed by the [PlanetVerse-Java team](https://github.com/mannatoberoi/PlanetVerse-Java).
