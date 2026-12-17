-- HireTrack Phase 5: invalidate prior student verification when category changes.
-- Additive only. Do not run against the live database without an approved backup/release plan.
-- Existing profile categories and verification history are preserved.

USE hiretrack_db;

ALTER TABLE student_profiles
  ADD COLUMN profile_category_changed_at DATETIME NULL
  AFTER profile_category;
