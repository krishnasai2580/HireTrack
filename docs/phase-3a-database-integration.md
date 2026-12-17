# Phase 3A: MySQL database setup and integration verification

**Inspection date:** 2026-12-15  
**Status:** BLOCKED; user-confirmed Windows listener is not visible from this execution session

This document records the read-only environment inspection. No Windows service, environment variable, database, table, user, or existing record was changed. The backend was not started because MySQL is not accepting connections and no process-level database/JWT configuration is present.

## Environment verification

| Item | Status | Details |
| --- | --- | --- |
| Java | PASS | Java and javac 21.0.13.1 at `C:\Users\Krishna sai\Documents\Codex\.devtools\HireTrack\jdk-21\jdk-21.0.13.1+2` |
| Maven | PASS | Maven 3.10.3 at `C:\Users\Krishna sai\Documents\Codex\.devtools\HireTrack\maven\apache-maven-3.10.3`; reports Java 21.0.13.1 |
| MySQL Server | PASS (installed) | Server and client executables found; version 8.0.44 |
| MySQL Workbench | PASS (installed) | Executable found; version 8.0.44 |
| MySQL service | USER-REPORTED PASS | The user reports Windows Services shows `MySQL80` Running with Automatic startup. This execution session cannot independently query the service. |
| MySQL server process | USER-REPORTED PASS; SESSION BLOCKED | The user reports PID 6632 is `mysqld`. In this execution session PID 6632 and any `mysqld` process are not visible. |
| Port 3306 | USER-REPORTED PASS; SESSION FAIL | The user reports `Test-NetConnection` succeeded and `netstat` showed port 3306 listening. In this execution session, `netstat`, `Get-NetTCPConnection`, and a TCP socket check found no listener on `127.0.0.1:3306`. |
| MySQL client | PASS | `C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe`, version 8.0.44. `mysqladmin.exe` is also installed at the same path, version 8.0.44. |
| Postman | NOT FOUND at default path | `C:\Program Files\Postman\Postman.exe` is absent. `curl.exe` is available for later API checks. |
| Java/Maven persistent variables | NOT CONFIGURED | `JAVA_HOME`, `MAVEN_HOME` and `NODE_HOME` were absent from the current process and user environment. Full executable paths work for verification. |

No environment-variable values or credentials were displayed. At initial inspection, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`, and `JWT_EXPIRATION_MS` were absent in both the current process and user environment. Current recheck again found no process- or user-level `DB_URL`, `DB_USERNAME`, or `DB_PASSWORD`; neither `.env` nor `backend/.env` exists, and no standard MySQL login-path file was found. No credential file was opened. The example properties show `DB_URL` defaults to `jdbc:mysql://localhost:3306/hiretrack_db`, `DB_USERNAME` defaults to `hiretrack_app`, and `DB_PASSWORD` must be configured privately.

## Schema and application configuration

`database/schema.sql` exists and was inspected. It uses `CREATE DATABASE IF NOT EXISTS hiretrack_db` and `CREATE TABLE IF NOT EXISTS`; it does not drop objects or delete records. The nine declared tables are `users`, `student_profiles`, `companies`, `recruiter_profiles`, `jobs`, `job_skills`, `applications`, `interviews`, and `notifications`.

Because the MySQL server is unreachable from this execution context and no locally configured database credentials are available, the actual `hiretrack_db` database and its table structure could not be queried in this recheck. `mysqladmin --no-defaults --protocol=tcp --host=127.0.0.1 --port=3306 ping` failed with error 2003 / Windows socket error 10060 (could not connect). Authentication was not reached, so this is not an authentication failure. No credential was supplied or printed, and no schema was applied.

### Current live database verification checklist

| Object | Status |
| --- | --- |
| `hiretrack_db` database exists | BLOCKED; not queried |
| `users` | BLOCKED; table metadata unavailable |
| `student_profiles` | BLOCKED; table metadata unavailable |
| `companies` | BLOCKED; table metadata unavailable |
| `recruiter_profiles` | BLOCKED; table metadata unavailable |
| `jobs` | BLOCKED; table metadata unavailable |
| `job_skills` | BLOCKED; table metadata unavailable |
| `applications` | BLOCKED; table metadata unavailable |
| `interviews` | BLOCKED; table metadata unavailable |
| `notifications` | BLOCKED; table metadata unavailable |
| Columns, indexes, constraints compared with schema | BLOCKED; live metadata unavailable |

The SQL schema declares these nine tables, but that does not establish their presence in the live database. No schema mismatches can be confirmed or ruled out yet.

`backend/src/main/resources/application.properties` defaults the JDBC URL to `jdbc:mysql://localhost:3306/hiretrack_db` and the username to `hiretrack_app`; the password is read from `DB_PASSWORD`. `spring.jpa.hibernate.ddl-auto=none`, so Hibernate will not create or alter tables automatically. JWT configuration reads `JWT_SECRET` and `JWT_EXPIRATION_MS` (default 900000 ms); no JWT secret was configured for the current process. `.env.example` contains placeholders only and is not loaded automatically by Spring Boot.

## Startup and integration checks

| Check | Status | Reason |
| --- | --- | --- |
| Backend startup and Hibernate validation | BLOCKED | MySQL port 3306 is not listening; required JWT secret is absent. |
| Health endpoint | NOT TESTED | Backend was not started. |
| Database existence and nine-table validation | BLOCKED | Cannot connect to MySQL. |
| Registration, duplicate registration, validation, and BCrypt persistence | NOT TESTED | Requires backend and database. |
| Login and account-status checks against persisted accounts | NOT TESTED | Requires backend and database. |
| JWT-protected API and student ownership checks | NOT TESTED live | Unit/security-chain tests passed in Phase 2E; API integration requires a running backend and database. |
| Recruiter/admin workflows | NOT TESTED | No live connection or safely verified provisioned accounts. No privileged accounts were created. |
| Database-backed tests | NOT TESTED | No dedicated test database was verified; no destructive tests were run. |

Previously, Phase 2E backend verification completed with 32 passing tests, 0 failures, and 0 skipped. Those tests are not MySQL integration tests.

## How to continue locally

The user reports that the Windows host's port test succeeds and PID 6632 is `mysqld`, but this execution session cannot see that listener or PID. In the same PowerShell session where the port test succeeds, open the MySQL client with an interactive password prompt (replace the username only if your locally configured app account uses a different name):

```powershell
& 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe' --protocol=TCP --host=127.0.0.1 --port=3306 --user=hiretrack_app --password
```

Type the password only at the hidden prompt. Do not put it in the command and do not share it. After login, these read-only queries check the database and table list:

```sql
SELECT SCHEMA_NAME
FROM information_schema.SCHEMATA
WHERE SCHEMA_NAME = 'hiretrack_db';

SHOW TABLES FROM hiretrack_db;
```

An empty schema query means the database name was not found for the authenticated server account; an authentication error means database existence remains unknown. Do not run the schema file. If authentication succeeds, collect read-only `information_schema.COLUMNS`, `STATISTICS`, `TABLE_CONSTRAINTS`, `KEY_COLUMN_USAGE`, and `REFERENTIAL_CONSTRAINTS` metadata for the nine expected tables to compare columns, indexes, primary/foreign keys, and constraints.

No DB credentials are currently configured in this execution session. The project defaults to `DB_URL=jdbc:mysql://localhost:3306/hiretrack_db` and `DB_USERNAME=hiretrack_app`; `DB_PASSWORD` must be configured privately for backend use. Never put real credentials in source control or paste them into chat. Configure a local JWT secret separately before starting Spring Boot; see `phase-2e-authentication.md` for generating it without displaying it.
