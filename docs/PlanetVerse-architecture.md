# PlanetVerse event registration

[README](../README.md) · [ER diagram](PlanetVerse-ER-diagram.md) · [Concurrency test](../src/main/TestZ1.java)

## From the console to MySQL

1. The console calls `AuthenticationService.login()`. The service verifies the password using the existing hash format and returns an authenticated `EventService` session.
2. The admin uses `StudentService` to create or list accounts. Both profile types inherit from `User`. `StudentDAO` reads and writes the two account tables.
3. `EventService` checks permissions and coordinates changes across `EventDAO` and `RegistrationDAO`. Each transaction uses one shared `DBConnection` for all its SQL statements. A queued request opens its own connection.
4. The CLI displays results and handles invalid input. A failed login raises the checked `AuthenticationException`.

## One worker per event

At startup, `AuthenticationService.setup()` initializes the schema through `DBConnection` and reads the event IDs through `EventDAO`. For each ID, `EventThreadManager` starts a named thread with its own FIFO queue. Admin creation starts a worker after the event commits. An event added from another CLI is picked up when accessed. Repeated calls for the same event reuse the existing worker.

```mermaid
flowchart TD
    CLI[Student CLI] --> Validate[Check event, department and registration]
    Validate -->|Create team or early join| Members[(MySQL team membership)]
    Validate -->|Individual or final join| Route[EventThreadManager]
    CLI -->|Cancel confirmed registration| Route
    Route --> Q1[Queue 101]
    Route --> Q2[Queue 102]
    Q1 --> W1[Worker 101]
    Q2 --> W2[Worker 102]
    W1 --> DB[(MySQL transaction)]
    W2 --> DB
```

## Example with three members

1. The leader creates a team. The CLI session writes the team and leader membership directly to MySQL.
2. A second student joins using the code. The session inserts the membership directly. The team has no registrations or reserved seats.
3. The third student joins. The session verifies that the existing two members plus this student meet the required size. It releases its database lock before queueing a single request containing the team ID and the authenticated final student.
4. The event worker opens a separate connection, rechecks membership and capacity, then inserts the last membership and all three registrations in one transaction. If seats ran out, the original two members remain and no registrations are inserted.

## What runs concurrently

The producer adds a `FutureTask` to the event queue. The consumer waits when idle, removes requests in FIFO order and executes one at a time. The CLI waits for the result. Distinct event threads can run concurrently. Closing the manager drains accepted work and joins the threads.

Each CLI process still has its own embedded backend. Direct membership updates bypass the queue, and separate CLI windows have independent workers. MySQL event row locks coordinate both cases.

Run `main.TestZ1` using the isolated database instructions in the README. It checks startup and newly created workers, parallel work on different events, last-seat races, and team formation while a worker is busy.