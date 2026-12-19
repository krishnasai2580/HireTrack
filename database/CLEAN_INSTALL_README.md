# HireTrack clean-install database

`clean-install.sql` builds the complete HireTrack schema for a **newly created, empty database**. Execute the script only after creating that database and selecting it in MySQL Workbench. It creates tables and constraints only; it does not create a MySQL account, grant permissions, or add sample data.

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
4. Open `clean-install.sql` in Workbench and execute the script with the newly created, empty database selected as the active schema. Do not execute it against an existing database.

5. Confirm that the expected tables were created in the new database before configuring the application to use it.

## Important safety notes

- **Never run `clean-install.sql` against an existing database.** It uses ordinary `CREATE TABLE` statements and will fail if its tables already exist; do not use this script to upgrade or repair an installation.
- Do **not** run any Phase 1–8 migration after this clean install. This script already includes those schema requirements; applying the migrations afterward would attempt to add objects that are already present.
- Existing databases require their appropriate, individually reviewed migration history. Do not use the fresh-install script to upgrade an existing database. Back up the target database and verify its actual schema before selecting or applying migrations.
- Keep application credentials out of SQL files, source control, and command text. Configure them through the approved secret/environment-variable mechanism.

## Included schema

`clean-install.sql` is the authoritative fresh-install script for the current HireTrack application. It creates 15 tables, including the Phase 8 Admin-managed password-reset request schema. Its table order places referenced parent tables before dependent tables. The script passed the isolated MySQL 8.0.44 DDL test and Hibernate schema validation.

`schema.sql` is an older, partial schema and is **not** the complete current installation schema. Do not use it as a substitute for `clean-install.sql`.
