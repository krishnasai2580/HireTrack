-- HireTrack Phase 1: student verification data model.
-- Apply only after database/schema.sql has created the referenced base tables.
-- This migration is additive. It does not alter existing tables or backfill students.
-- Uploaded files stay in private storage; storage_key is an opaque identifier, not a public URL.

USE hiretrack_db;

-- NULL preserves category for every existing student until they choose one.
ALTER TABLE student_profiles
  ADD COLUMN profile_category ENUM('CURRENT_STUDENT', 'GRADUATE_JOB_SEEKER') NULL
  AFTER user_id;

CREATE TABLE student_verification_requests (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_profile_id BIGINT NOT NULL,
  profile_category ENUM('CURRENT_STUDENT', 'GRADUATE_JOB_SEEKER') NOT NULL,
  institution_name VARCHAR(200) NOT NULL,
  verified_personal_email VARCHAR(254) NOT NULL,
  submitted_registration_number VARCHAR(64) NOT NULL,
  submitted_department VARCHAR(120) NOT NULL,
  submitted_graduation_year INT NOT NULL,
  email_verified_at DATETIME NOT NULL,
  status ENUM('PENDING', 'VERIFIED', 'REJECTED', 'NEEDS_RESUBMISSION') NOT NULL DEFAULT 'PENDING',
  -- MySQL has no partial unique indexes. This nullable generated key allows
  -- history rows but permits only one PENDING request per student.
  pending_student_profile_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN status = 'PENDING' THEN student_profile_id ELSE NULL END) STORED,
  submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_by BIGINT NULL,
  reviewed_at DATETIME NULL,
  review_reason TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT fk_student_verification_requests_student
    FOREIGN KEY (student_profile_id) REFERENCES student_profiles (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_student_verification_requests_reviewer
    FOREIGN KEY (reviewed_by) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT ck_student_verification_year
    CHECK (submitted_graduation_year > 0),
  CONSTRAINT uq_student_verification_one_pending UNIQUE (pending_student_profile_id),
  CONSTRAINT ck_student_verification_review_state
    CHECK (
      (status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL)
      OR (status <> 'PENDING' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
    ),
  CONSTRAINT ck_student_verification_reason
    CHECK (status NOT IN ('REJECTED', 'NEEDS_RESUBMISSION')
      OR (review_reason IS NOT NULL AND CHAR_LENGTH(TRIM(review_reason)) > 0)),
  INDEX idx_student_verification_status_submitted (status, submitted_at),
  INDEX idx_student_verification_student_submitted (student_profile_id, submitted_at, id),
  INDEX idx_student_verification_reviewer (reviewed_by)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_verification_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  verification_request_id BIGINT NOT NULL,
  document_type ENUM(
    'COLLEGE_ID',
    'DEGREE_CERTIFICATE',
    'PROVISIONAL_CERTIFICATE',
    'FINAL_MARKSHEET'
  ) NOT NULL,
  storage_key VARCHAR(512) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  file_size BIGINT UNSIGNED NOT NULL,
  checksum VARCHAR(64) NOT NULL,
  uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_student_verification_document_type
    UNIQUE (verification_request_id, document_type),
  CONSTRAINT uq_student_verification_storage_key UNIQUE (storage_key),
  CONSTRAINT fk_student_verification_documents_request
    FOREIGN KEY (verification_request_id) REFERENCES student_verification_requests (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT ck_student_verification_document_size CHECK (file_size > 0),
  CONSTRAINT ck_student_verification_document_checksum
    CHECK (CHAR_LENGTH(checksum) = 64),
  INDEX idx_student_verification_documents_uploaded (verification_request_id, uploaded_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_email_otp_challenges (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_profile_id BIGINT NOT NULL,
  registered_email VARCHAR(254) NOT NULL,
  otp_verifier VARCHAR(64) NOT NULL,
  expires_at DATETIME NOT NULL,
  attempt_count INT UNSIGNED NOT NULL DEFAULT 0,
  consumed_at DATETIME NULL,
  verified_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT fk_student_email_otp_challenges_student
    FOREIGN KEY (student_profile_id) REFERENCES student_profiles (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  CONSTRAINT ck_student_email_otp_attempt_count CHECK (attempt_count >= 0),
  CONSTRAINT ck_student_email_otp_verifier_length CHECK (CHAR_LENGTH(otp_verifier) = 64),
  CONSTRAINT ck_student_email_otp_expiry CHECK (expires_at > created_at),
  CONSTRAINT ck_student_email_otp_consumed_verified
    CHECK (verified_at IS NULL OR consumed_at IS NOT NULL),
  INDEX idx_student_email_otp_lookup (student_profile_id, registered_email, created_at),
  INDEX idx_student_email_otp_expiry (expires_at, consumed_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
