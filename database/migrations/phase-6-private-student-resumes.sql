-- HireTrack Phase 6: private student resume metadata.
-- Additive only. This migration is intentionally not executed against any live database.
USE hiretrack_db;

ALTER TABLE student_profiles
  ADD COLUMN resume_storage_key VARCHAR(36) NULL,
  ADD COLUMN resume_original_filename VARCHAR(255) NULL,
  ADD COLUMN resume_content_type VARCHAR(100) NULL,
  ADD COLUMN resume_file_size BIGINT NULL,
  ADD COLUMN resume_checksum CHAR(64) NULL,
  ADD CONSTRAINT uq_student_profiles_resume_storage_key UNIQUE (resume_storage_key),
  ADD CONSTRAINT ck_student_profiles_resume_metadata_complete CHECK (
    (resume_storage_key IS NULL AND resume_original_filename IS NULL AND resume_content_type IS NULL
      AND resume_file_size IS NULL AND resume_checksum IS NULL)
    OR (resume_storage_key IS NOT NULL AND resume_original_filename IS NOT NULL
      AND resume_content_type = 'application/pdf' AND resume_file_size > 0 AND resume_checksum IS NOT NULL)
  );
