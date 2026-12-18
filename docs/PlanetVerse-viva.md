# PlanetVerse viva guide

Start with one student, ID 42, trying to register for event 10. At every method ask who called it, what data it receives, which thread runs it, and what comes back. These IDs are examples.

## First pass through all 18 Java files

Read the indicated methods first. Follow the full registration path on your second pass.

| Order | File | What to explain aloud |
|---|---|---|
| 1 | [PlanetVerseApp.java](../src/main/PlanetVerseApp.java) | Read main and session first. Mark the two separate menu loops. Trace student option 2 before studying option 3. |
| 2 | [User.java](../src/model/User.java) | Abstract parent with private final fields, a protected constructor, validation and accessors. Email becomes lowercase and department uppercase. |
| 3 | [Student.java](../src/model/Student.java) | A concrete User. The constructor calls super to reuse validation. |
| 4 | [Organizer.java](../src/model/Organizer.java) | Shares the same fields. An organizer's duty depends on the event. |
| 5 | [Event.java](../src/model/Event.java) | A class representing event details during creation. Explain capacity, team size, duty leave (dl) and allowed departments. |
| 6 | [DBConnection.java](../src/database/DBConnection.java) | open connects through JDBC. setup executes the schema. prepare binds parameters. update returns an affected-row count. rows formats output, first and number read single values. Study transaction last. |
| 7 | [AuthenticationException.java](../src/exception/AuthenticationException.java) | Custom checked exception. Both incorrect passwords and unknown accounts produce the same message. |
| 8 | [AuthenticationService.java](../src/service/AuthenticationService.java) | setup starts workers. login verifies credentials and returns an EventService. close releases the main connection. |
| 9 | [StudentDAO.java](../src/dao/StudentDAO.java) | credentials reads salt and digest. save selects a table by user type. directory also lists organizer assignments. DAO means Data Access Object. |
| 10 | [StudentService.java](../src/service/StudentService.java) | Admin-only creation and listing for both account types. Generates a random salt, hashes the password and clears the input array in finally. |
| 11 | [EventService.java](../src/service/EventService.java) | Read the constructor, only, accounts, list, mine and create. Then read duty, assign, roster, participant and mark. Save register and cancel for pass two. |
| 12 | [EventDAO.java](../src/dao/EventDAO.java) | ids supplies startup IDs. insert saves the event, department rows and MAIN assignment. Compare teamSize with lock true and false. |
| 13 | [RegistrationDAO.java](../src/dao/RegistrationDAO.java) | Group methods into profile and attendance, eligibility and seats, team formation, confirmation and deletion. Find which table each method changes. |
| 14 | [EventThreadManager.java](../src/concurrency/EventThreadManager.java) | Draw the workers map. Trace startEvent, Worker, processEvent and close. |
| 15 | [EnrollmentProducer.java](../src/concurrency/EnrollmentProducer.java) | produce passes a Runnable to the queue on the calling thread. |
| 16 | [EnrollmentRequestQueue.java](../src/concurrency/EnrollmentRequestQueue.java) | Trace an empty take, a put, a successful take and a close. |
| 17 | [EnrollmentConsumer.java](../src/concurrency/EnrollmentConsumer.java) | run repeats take and task.run until take returns null or waiting is interrupted. |
| 18 | [TestZ1.java](../src/main/TestZ1.java) | Read main as a demo script. Then study testWorkers, testFormation, testLastSeat and race. |

Use [README](../README.md) for setup. The lib folder contains the MySQL JDBC driver. The out folder holds compiled output. Study the source in src. Use the [class diagram](PlanetVerse-class-diagram.md), [ER diagram](PlanetVerse-ER-diagram.md), [architecture](PlanetVerse-architecture.md) and [test evidence](PlanetVerse-Test-Evidence.md) for revision.

## Startup and the two menus

1. main creates one manager named pipeline. AuthenticationService receives that same manager and opens a database connection.
2. auth.setup runs [z1.sql](../z1.sql) and loads the existing event IDs. Each ID gets a worker before login. An empty events table means zero event workers.
3. Login choice 2 selects Role.values()[1], which is STUDENT because enum order is ADMIN, STUDENT, ORGANIZER. Admin uses ID 0 and PV_ADMIN_PASSWORD. Students and organizers enter IDs. The service retrieves a salt and digest, hashes the supplied password using PBKDF2 and compares the result.
4. Read the three login steps in main.

```java
char[] secret = password();
EventService app = auth.login(role, id, secret);
session(app, role);
```

If login throws, session never starts. On success, app holds the role, me (42), database, DAOs and shared manager. The second role argument tells session which menu to print. The service independently enforces permissions. A future simplification could expose app.role() and let session take only app.

The name EventService describes its operations. AuthenticationService.login verifies identity. EventService uses that identity to authorize and carry out event operations. The CLI controls the menu. For student 42, mine() uses me = 42 to query current data. The profile and registration rows live in MySQL. After logout the next login creates a new service while the manager stays shared.

5. session prints the menu each time. Option 1 always calls app.list(). Option 0 returns to login. Other choices go to a handler. Handler return takes you back to session.

| Role | Choices after login |
|---|---|
| Admin | 2/3 create a student/organizer through addAccount and accounts().account. 4/5 list accounts. 6 creates an event. 7 previews it and shows its roster. |
| Student | 2 calls mine for the current user's profile and registrations. 3 previews and confirms registration. 4 previews and asks for cancellation confirmation. |
| Organizer | 2 asks for an event ID. duty checks assignment. Support staff see staff details. MAIN can mark attendance, view participants, view staff or assign staff. |

**Quick trace** — student option 2 calls app.mine(), which checks only(STUDENT) and calls registrations.mine(me). The DAO queries MySQL and returns a list of strings. show prints each row. No event queue is involved. This is the simplest example of the CLI, service, DAO and database working together.

## Event creation and Java syntax

Admin option 6 calls create. Event is a regular class with a constructor and accessors like id(). Its fields are final so validated values stay consistent. Editing a saved event would require an authorized service operation and an SQL UPDATE. Changing an object alone cannot update a row.

Capacity 12 and team size 3 work. Capacity 10 and team size 3 leave a remainder and trigger an exception. The constructor copies departments into a LinkedHashSet to remove duplicates in insertion order and wraps the copy as unmodifiable.

Locale.ENGLISH makes case conversion independent of the computer's default language. For example, " it " becomes "IT" after trim and uppercase. Turkish uppercasing can turn i into a dotted capital I. Consistent casing matters when comparing stored codes. ALL must appear alone.

EventDAO.insert writes events, event_departments and event_organizers in one transaction. If the organizer ID is missing, the foreign key fails and the earlier writes roll back. After commit, create starts the worker.

## Second pass through registration

```text
Caller                                            Event worker
student -> register -> preliminary checks
processEvent -> FutureTask -> produce -> put  --> take removes the task
task.get waits                                    task.run executes the lambda
                                                  open worker connection
                                                  registerDirect -> transaction
                                                  lock, recheck, insert, commit
print result  <---------------------------------- FutureTask stores result
```

1. Student 42 selects 3, enters 10, sees preview and confirms. For a solo event the action is INDIVIDUAL and the input is empty. The student ID comes from me.
2. register checks the role, event size and action. eventSize also calls startEvent. Inside synchronized startEvent, containsKey checks for an existing worker. Only a missing ID causes construction and put. Without the lock, two callers could both see a missing ID and start separate threads for it. rejection checks existing registration or membership, department and available seats. A failed check can return a message before enqueueing.
3. The lambda is a Callable<String>, a piece of work that can return a string or throw. FutureTask wraps it so the queue can store it as a Runnable and the caller can retrieve its result. The manager releases its synchronized block before waiting on get, allowing other callers to submit.
4. The consumer removes the task before running it. The worker opens a separate connection for this operation. The new EventService uses the same role and student ID with a null pipeline and calls registerDirect. The worker closes that connection when done.
5. Inside transaction, teamSize(event,true) selects the event row FOR UPDATE. The service repeats the checks because seats may have changed while the task waited. available equals capacity minus the count of registrations. registerStudent inserts one row. Commit makes it permanent. SQL or runtime exceptions cause rollback. A normal refusal like "Event full." returns without inserting.
6. FutureTask captures the result or failure. get returns the string or throws ExecutionException. The manager unwraps SQL and runtime failures. If the caller is interrupted while waiting, it keeps waiting for the accepted operation and restores the interrupt flag afterward.

### Draw this for the viva

```text
workers.get(10) -> producer 10 -> queue 10 [A, B] -> event-10 runs A then B
workers.get(20) -> producer 20 -> queue 20 [C]    -> event-20 can run C meanwhile
```

The ordering is the order of insertion into each queue. A student who opens the menu first has no guaranteed priority. With one seat left, two requests may both pass the preliminary check. A commits first. B then sees zero available seats. If B arrives later, it may fail before queueing.

**Why synchronize?** The manager protects worker lookup and submission against shutdown. Each queue separately protects its ArrayDeque. An idle worker calls wait(), releasing the queue monitor. put adds a task and calls notifyAll(). The awakened worker reacquires the monitor and checks the while condition again. It runs the task outside the queue lock, so another caller can enqueue during execution.

**Why lock in MySQL too?** Two application processes have separate maps and queues. The event row lock coordinates transactions following this protocol across connections. The unique key on event and student prevents duplicate registrations. It cannot enforce total capacity by itself.

### Team of three

| Action | Data change | Worker |
|---|---|---|
| A creates a team | Creates a teams row and adds A to team_members. Returns a code. | Bypassed |
| B joins with the code | Adds B to team_members. Still zero seats reserved. | Bypassed |
| C joins | formTeam detects the final member and returns a team ID, releasing the transaction lock before waiting. | Queued for confirmation |
| Confirmation succeeds | Rechecks capacity and membership, adds C and inserts three registrations together. | Same event worker |
| A confirmed member cancels | Deletes the team. Cascading deletes remove members and registrations including attendance. | Same event worker |

If the remaining seats disappear before C gets confirmed, the team can be refused. The current cancel path requires a confirmed team. An incomplete team cannot be dissolved through that option. Individual cancellation deletes only the student's registration.

## Exceptions and input

Use the VS Code integrated terminal on Windows or macOS. If System.console() is null, main prints instructions and returns before connecting. readPassword hides typing and returns char[]. The services clear the array in finally.

### Exception hierarchy

```text
Throwable
|-- Error
|   +-- AssertionError (test failure)
+-- Exception
    |-- AuthenticationException (custom)
    |-- SQLException
    |   +-- SQLNonTransientException
    |       +-- SQLIntegrityConstraintViolationException
    |-- InterruptedException
    |-- ExecutionException
    |-- GeneralSecurityException
    +-- RuntimeException
        |-- IllegalArgumentException
        |   +-- NumberFormatException
        |-- IllegalStateException
        |-- NoSuchElementException
        +-- DateTimeException
            +-- DateTimeParseException
```

Read each indentation as "extends". Checked exceptions here must be caught or declared. RuntimeException and Error and their subclasses are unchecked. A catch for SQLException also matches its descendants, so addAccount places the specific constraint handler first. In number, a parsing failure becomes an IllegalArgumentException with a clearer message. In ask and password, null means input ended and triggers NoSuchElementException, which main catches to end the session.

throw new creates and throws an exception now. throws declares possible failures to the caller. catch handles one. finally runs during normal return or exception propagation.

| Group | Examples and response |
|---|---|
| Input and rules | IllegalArgumentException for invalid capacity or denied access. number catches NumberFormatException and gives a friendlier message. DateTimeParseException covers malformed dates. |
| Login | AuthenticationException is project-defined and checked. Return to the login prompt. |
| Database | SQLException is checked. SQLIntegrityConstraintViolationException is its more specific subtype. Account creation can explain a duplicate. Team code generation retries MySQL error 1062 up to three total attempts. |
| Input termination and worker lifecycle | java.util.NoSuchElementException signals exhausted input here. IllegalStateException can indicate a closed queue. InterruptedException concerns waiting threads. Each needs its own response. |

Centralize repeated display logic in error(Exception) where appropriate. Keep specific handling where the recovery differs. Login failure, retrying a generated code and ending input are distinct decisions.

## Finish with tests and shutdown

One interactive CLI waits for each response. To see simultaneous callers, read TestZ1. testWorkers uses a barrier that requires two workers to reach the same point. testLastSeat runs 20 races each with direct JDBC and queued registration. race tests two teams competing for capacity. testFormation deliberately occupies a worker while early joins proceed. Use the README's fresh test database instructions for the full integration test.

For a debugger walkthrough, break at startEvent, register, produce, take, task.run, registerDirect and commit. Inspect the thread name, event ID and me. Use thread-only suspension so the other thread can progress.

Logout keeps workers alive. Exit closes resources in reverse declaration order. AuthenticationService closes the main connection. The manager stops accepting work, closes queues and wakes waiters. Consumers drain accepted tasks, take returns null when closed and empty, and join waits for each worker to finish.

**Practice aloud** — Explain why a worker can be alive while idle, why a team code does not guarantee seats, why the service checks the role again, and why get waits outside the synchronized block.
