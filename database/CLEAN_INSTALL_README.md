# HireTrack clean-install database

`clean-install.sql` builds the complete HireTrack schema for a **brand-new, empty database**. It creates tables and constraints only; it does not create a MySQL account, grant permissions, or add sample data.

## Requirements

- MySQL Server **8.0.44** (the clean-install SQL was tested on this version).
- A MySQL account authorized to create a database and its tables.
- A separate, newly created database with no existing HireTrack data.

## Create and initialize a new database

1. Choose a new database name. Do not use a database that already contains HireTrack or other application data.
2. In MySQL Workbench, connect to the intended MySQL server and run a `CREATE DATABASE` statement for that new name. For example:

   ```sql
   CREATE DATABASE hiretrack_clean
     CHARACTER SET utf8mb4
     COLLATE utf8mb4_0900_ai_ci;
   ```

3. Select the new database as the active schema in Workbench.
4. Open `clean-install.sql` in Workbench and execute it with that schema selected. Alternatively, from a terminal, pass the new database name to the MySQL client and redirect the script into it:

   ```powershell
   mysql -u YOUR_DATABASE_USER -p hiretrack_clean < database/clean-install.sql
   ```

   The `-p` option prompts for the password; do not put a password in the command. Run the command from the project root, or adjust the script path if running elsewhere.

5. Confirm that the expected tables were created in the new database before configuring the application to use it.

## Important safety notes

- **Never run `clean-install.sql` against an existing database.** It uses ordinary `CREATE TABLE` statements and will fail if its tables already exist; do not use this script to upgrade or repair an installation.
- Do **not** run the Phase 1–7 migrations after this clean install. This script already includes those schema requirements; applying the migrations afterward would attempt to add objects that are already present.
- Existing deployments require separately reviewed, version-appropriate migrations. Back up the target database and follow the reviewed migration plan for that deployment.
- Keep application credentials out of SQL files, source control, and command text. Configure them through the approved secret/environment-variable mechanism.

## Included schema

The script creates the 14 tables required by the current HireTrack application, including student verification and OTP, company verification, recruiter/job/application/interview/notification data, resume metadata, and password-reset tokens. Its table order places referenced parent tables before dependent tables. The proposed script passed the isolated MySQL 8.0.44 DDL test and Hibernate schema validation; the existing `hiretrack_db` is not a target for this procedure.
