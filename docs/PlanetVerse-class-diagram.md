# PlanetVerse Z1 classes

[Architecture](PlanetVerse-architecture.md) | [Database diagram](PlanetVerse-ER-diagram.md)

```mermaid
classDiagram
    PlanetVerseApp --> EventThreadManager : starts and closes
    PlanetVerseApp --> AuthenticationService : authenticates
    AuthenticationService ..> AuthenticationException : throws on failed login
    PlanetVerseApp ..> AuthenticationException : catches
    AuthenticationException --|> Exception
    AuthenticationService ..> EventService : creates session
    AuthenticationService --> StudentDAO : looks up credentials
    AuthenticationService --> EventDAO : lists event IDs
    AuthenticationService --> EventThreadManager : starts existing events
    PlanetVerseApp --> EventService : uses session
    EventService ..> StudentService : provides account operations
    StudentService --> StudentDAO : saves profiles
    StudentService ..> Student : creates
    StudentService ..> Organizer : creates
    Student --|> User
    Organizer --|> User
    EventService ..> Event : validates event details
    EventService --> EventDAO : events and assignments
    EventService --> RegistrationDAO : registration and attendance
    EventService --> EventThreadManager : submits seat changes
    EventThreadManager "1" *-- "0..*" Worker : one per event
    Worker *-- EnrollmentProducer
    Worker *-- EnrollmentRequestQueue
    Worker *-- Thread
    Thread --> EnrollmentConsumer : runs
    EnrollmentProducer --> EnrollmentRequestQueue : put
    EnrollmentConsumer --> EnrollmentRequestQueue : take
    EnrollmentConsumer ..|> Runnable
    StudentDAO --> DBConnection
    EventDAO --> DBConnection
    RegistrationDAO --> DBConnection
    DBConnection --> Connection : JDBC
```

`Worker` is a private class inside `EventThreadManager`. Each producer and consumer pair shares one synchronized queue. The calling session waits for the result of its own Java `FutureTask`.

[The integration test](../src/main/TestZ1.java) runs separately from the CLI.
