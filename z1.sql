CREATE TABLE IF NOT EXISTS students (
 id INT PRIMARY KEY, name VARCHAR(120) NOT NULL, email VARCHAR(254) NOT NULL UNIQUE,
 department VARCHAR(64) NOT NULL, salt BINARY(16) NOT NULL, digest BINARY(32) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS organizers LIKE students;

CREATE TABLE IF NOT EXISTS events (
 id INT PRIMARY KEY, name VARCHAR(150) NOT NULL, category VARCHAR(80) NOT NULL,
 venue VARCHAR(150) NOT NULL, event_date DATE NOT NULL,
 capacity INT NOT NULL, team_size INT NOT NULL, dl BOOLEAN NOT NULL,
 CHECK (team_size > 0 AND capacity > 0 AND MOD(capacity,team_size)=0)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS event_departments (
 event_id INT, department VARCHAR(64), PRIMARY KEY(event_id,department),
 FOREIGN KEY(event_id) REFERENCES events(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS event_organizers (
 event_id INT, organizer_id INT,
 duty ENUM('MAIN','ATTENDANCE','TECHNICAL','LOGISTICS','MARKETING','VOLUNTEER') NOT NULL,
 exclusive_duty VARCHAR(12) GENERATED ALWAYS AS
 (CASE WHEN duty IN ('MAIN','ATTENDANCE') THEN duty END) STORED,
 PRIMARY KEY(event_id,organizer_id), UNIQUE(event_id,exclusive_duty),
 FOREIGN KEY(event_id) REFERENCES events(id),
 FOREIGN KEY(organizer_id) REFERENCES organizers(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS teams (
 id INT AUTO_INCREMENT PRIMARY KEY, event_id INT NOT NULL, name VARCHAR(100) NOT NULL,
 leader_id INT NOT NULL, code CHAR(12) NOT NULL UNIQUE, UNIQUE(event_id,id),
 FOREIGN KEY(event_id) REFERENCES events(id),
 FOREIGN KEY(leader_id) REFERENCES students(id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS team_members (
 event_id INT, student_id INT, team_id INT NOT NULL,
 PRIMARY KEY(event_id,student_id),
 FOREIGN KEY(student_id) REFERENCES students(id),
 FOREIGN KEY(event_id,team_id) REFERENCES teams(event_id,id) ON DELETE CASCADE
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS registrations (
 id INT AUTO_INCREMENT PRIMARY KEY, event_id INT NOT NULL, student_id INT NOT NULL,
 team_id INT, attendance BOOLEAN DEFAULT NULL, registered_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
 UNIQUE(event_id,student_id),
 FOREIGN KEY(event_id) REFERENCES events(id),
 FOREIGN KEY(student_id) REFERENCES students(id),
 FOREIGN KEY(event_id,team_id) REFERENCES teams(event_id,id) ON DELETE CASCADE
) ENGINE=InnoDB;
