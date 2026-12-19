-- HireTrack Phase 2A schema for MySQL 8.0.
-- This script creates the schema and tables only.
-- It does not start a Windows service, create a MySQL account, grant privileges,
-- insert sample data, or delete existing data.
--
-- Passwords must be stored as a strong one-way hash by the application.
-- The users.password_hash column must never hold a plaintext password.

CREATE TABLE users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  full_name VARCHAR(160) NOT NULL,
  email VARCHAR(254) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  phone VARCHAR(30) NULL,
  role ENUM('STUDENT', 'RECRUITER', 'ADMIN') NOT NULL,
  account_status ENUM('ACTIVE', 'PENDING', 'SUSPENDED', 'DISABLED') NOT NULL DEFAULT 'ACTIVE',
  must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
  temporary_password_expires_at DATETIME NULL,
  temporary_password_request_id BIGINT NULL,
  auth_version BIGINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_users_email UNIQUE (email),
  INDEX idx_users_role_status (role, account_status),
  INDEX idx_users_temporary_password_request (temporary_password_request_id)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_profiles (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  profile_category ENUM('CURRENT_STUDENT', 'GRADUATE_JOB_SEEKER') NULL,
  profile_category_changed_at DATETIME NULL,
  registration_number VARCHAR(64) NULL,
  department VARCHAR(120) NULL,
  graduation_year INT NULL,
  cgpa DECIMAL(5,2) NULL,
  resume_url VARCHAR(2048) NULL,
  resume_storage_key VARCHAR(36) NULL,
  resume_original_filename VARCHAR(255) NULL,
  resume_content_type VARCHAR(100) NULL,
  resume_file_size BIGINT NULL,
  resume_checksum VARCHAR(64) NULL,
  bio TEXT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_student_profiles_user UNIQUE (user_id),
  CONSTRAINT uq_student_profiles_registration UNIQUE (registration_number),
  CONSTRAINT uq_student_profiles_resume_storage_key UNIQUE (resume_storage_key),
  CONSTRAINT ck_student_profiles_cgpa CHECK (cgpa IS NULL OR cgpa >= 0),
  CONSTRAINT ck_student_profiles_resume_metadata_complete CHECK (
    (resume_storage_key IS NULL AND resume_original_filename IS NULL AND resume_content_type IS NULL
      AND resume_file_size IS NULL AND resume_checksum IS NULL)
    OR (resume_storage_key IS NOT NULL AND resume_original_filename IS NOT NULL
      AND resume_content_type = 'application/pdf' AND resume_file_size > 0 AND resume_checksum IS NOT NULL)
  ),
  CONSTRAINT fk_student_profiles_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_student_profiles_department_year (department, graduation_year)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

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
    ON DELETE RESTRICT,
  CONSTRAINT fk_student_verification_requests_reviewer
    FOREIGN KEY (reviewed_by) REFERENCES users (id)
    ON DELETE RESTRICT,
  CONSTRAINT ck_student_verification_year CHECK (submitted_graduation_year > 0),
  CONSTRAINT uq_student_verification_one_pending UNIQUE (pending_student_profile_id),
  CONSTRAINT ck_student_verification_review_state CHECK (
    (status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL)
    OR (status <> 'PENDING' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
  ),
  CONSTRAINT ck_student_verification_reason CHECK (
    status NOT IN ('REJECTED', 'NEEDS_RESUBMISSION')
    OR (review_reason IS NOT NULL AND CHAR_LENGTH(TRIM(review_reason)) > 0)
  ),
  INDEX idx_student_verification_status_submitted (status, submitted_at),
  INDEX idx_student_verification_student_submitted (student_profile_id, submitted_at, id),
  INDEX idx_student_verification_reviewer (reviewed_by)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE student_verification_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  verification_request_id BIGINT NOT NULL,
  document_type ENUM('COLLEGE_ID', 'DEGREE_CERTIFICATE', 'PROVISIONAL_CERTIFICATE', 'FINAL_MARKSHEET') NOT NULL,
  storage_key VARCHAR(512) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  file_size BIGINT NOT NULL,
  checksum VARCHAR(64) NOT NULL,
  uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_student_verification_document_type UNIQUE (verification_request_id, document_type),
  CONSTRAINT uq_student_verification_storage_key UNIQUE (storage_key),
  CONSTRAINT fk_student_verification_documents_request
    FOREIGN KEY (verification_request_id) REFERENCES student_verification_requests (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT ck_student_verification_document_size CHECK (file_size > 0),
  CONSTRAINT ck_student_verification_document_checksum CHECK (CHAR_LENGTH(checksum) = 64),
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
  attempt_count INT NOT NULL DEFAULT 0,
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
  CONSTRAINT ck_student_email_otp_consumed_verified CHECK (verified_at IS NULL OR consumed_at IS NOT NULL),
  INDEX idx_student_email_otp_lookup (student_profile_id, registered_email, created_at),
  INDEX idx_student_email_otp_expiry (expires_at, consumed_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
CREATE TABLE companies (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company_name VARCHAR(180) NOT NULL,
  legal_name VARCHAR(200) NULL,
  legal_form ENUM('PRIVATE_LIMITED', 'PUBLIC_LIMITED', 'LIMITED_LIABILITY_PARTNERSHIP',
    'PARTNERSHIP', 'SOLE_PROPRIETORSHIP', 'OTHER') NULL,
  cin_llpin VARCHAR(21) NULL,
  gstin VARCHAR(15) NULL,
  official_business_email VARCHAR(254) NULL,
  registered_address TEXT NULL,
  incorporation_date DATE NULL,
  description TEXT NULL,
  website VARCHAR(2048) NULL,
  industry VARCHAR(120) NULL,
  location VARCHAR(180) NULL,
  verification_status ENUM('PENDING', 'VERIFIED', 'REJECTED') NOT NULL DEFAULT 'PENDING',
  reviewed_by BIGINT NULL,
  reviewed_at DATETIME NULL,
  review_reason VARCHAR(2000) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_companies_cin_llpin UNIQUE (cin_llpin),
  CONSTRAINT uq_companies_gstin UNIQUE (gstin),
  CONSTRAINT fk_companies_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE SET NULL,
  CONSTRAINT ck_companies_cin_llpin_format CHECK (cin_llpin IS NULL OR cin_llpin REGEXP '^[A-Z0-9]{7}([A-Z0-9]{14})?$'),
  CONSTRAINT ck_companies_gstin_format CHECK (gstin IS NULL OR gstin REGEXP '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$'),
  INDEX idx_companies_name (company_name),
  INDEX idx_companies_verification (verification_status)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE company_verification_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company_id BIGINT NOT NULL,
  document_type ENUM('CERTIFICATE_OF_INCORPORATION', 'LLP_REGISTRATION_CERTIFICATE', 'GST_CERTIFICATE',
    'REGISTERED_ADDRESS_PROOF', 'AUTHORIZATION_LETTER', 'OTHER') NOT NULL,
  storage_key VARCHAR(36) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  file_size BIGINT NOT NULL,
  checksum VARCHAR(64) NOT NULL,
  uploaded_by BIGINT NOT NULL,
  uploaded_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_company_verification_storage_key UNIQUE (storage_key),
  CONSTRAINT fk_company_verification_documents_company FOREIGN KEY (company_id) REFERENCES companies (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  CONSTRAINT fk_company_verification_documents_uploader FOREIGN KEY (uploaded_by) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT ck_company_verification_document_size CHECK (file_size > 0 AND file_size <= 10485760),
  CONSTRAINT ck_company_verification_document_checksum CHECK (checksum REGEXP '^[0-9a-f]{64}$'),
  INDEX idx_company_verification_documents_company (company_id, uploaded_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE recruiter_profiles (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  company_id BIGINT NOT NULL,
  designation VARCHAR(120) NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_recruiter_profiles_user UNIQUE (user_id),
  CONSTRAINT fk_recruiter_profiles_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  CONSTRAINT fk_recruiter_profiles_company
    FOREIGN KEY (company_id) REFERENCES companies (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  INDEX idx_recruiter_profiles_company (company_id)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE jobs (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  description TEXT NOT NULL,
  location VARCHAR(180) NULL,
  employment_type ENUM('FULL_TIME', 'PART_TIME', 'INTERNSHIP', 'CONTRACT') NOT NULL,
  minimum_cgpa DECIMAL(5,2) NULL,
  graduation_year INT NULL,
  application_deadline DATETIME NULL,
  job_status ENUM('DRAFT', 'OPEN', 'CLOSED', 'CANCELLED') NOT NULL DEFAULT 'DRAFT',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT ck_jobs_minimum_cgpa CHECK (minimum_cgpa IS NULL OR minimum_cgpa >= 0),
  CONSTRAINT fk_jobs_company
    FOREIGN KEY (company_id) REFERENCES companies (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  INDEX idx_jobs_company_status (company_id, job_status),
  INDEX idx_jobs_status_deadline (job_status, application_deadline),
  INDEX idx_jobs_graduation_year (graduation_year)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE job_skills (
  id BIGINT NOT NULL AUTO_INCREMENT,
  job_id BIGINT NOT NULL,
  skill_name VARCHAR(100) NOT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_job_skills_job_name UNIQUE (job_id, skill_name),
  CONSTRAINT fk_job_skills_job
    FOREIGN KEY (job_id) REFERENCES jobs (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_job_skills_name (skill_name)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE applications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  student_id BIGINT NOT NULL,
  job_id BIGINT NOT NULL,
  resume_url VARCHAR(2048) NULL,
  application_status ENUM(
    'APPLIED',
    'UNDER_REVIEW',
    'SHORTLISTED',
    'INTERVIEW_SCHEDULED',
    'SELECTED',
    'REJECTED'
  ) NOT NULL DEFAULT 'APPLIED',
  applied_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_applications_student_job UNIQUE (student_id, job_id),
  CONSTRAINT fk_applications_student
    FOREIGN KEY (student_id) REFERENCES student_profiles (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_applications_job
    FOREIGN KEY (job_id) REFERENCES jobs (id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  INDEX idx_applications_job_status (job_id, application_status),
  INDEX idx_applications_student_applied (student_id, applied_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE interviews (
  id BIGINT NOT NULL AUTO_INCREMENT,
  application_id BIGINT NOT NULL,
  interview_date DATETIME NOT NULL,
  interview_mode ENUM('ONLINE', 'IN_PERSON', 'PHONE') NOT NULL,
  meeting_link VARCHAR(2048) NULL,
  interview_status ENUM('SCHEDULED', 'COMPLETED', 'CANCELLED', 'RESCHEDULED') NOT NULL DEFAULT 'SCHEDULED',
  remarks TEXT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT fk_interviews_application
    FOREIGN KEY (application_id) REFERENCES applications (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_interviews_application_date (application_id, interview_date),
  INDEX idx_interviews_status_date (interview_status, interview_date)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE notifications (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  title VARCHAR(180) NOT NULL,
  message TEXT NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT fk_notifications_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_notifications_user_read_created (user_id, is_read, created_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE password_reset_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  token_hash VARCHAR(64) NOT NULL,
  expires_at DATETIME NOT NULL,
  attempt_count INT NOT NULL DEFAULT 0,
  consumed_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_password_reset_token_hash UNIQUE (token_hash),
  CONSTRAINT ck_password_reset_attempt_count CHECK (attempt_count >= 0),
  CONSTRAINT fk_password_reset_tokens_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_password_reset_user_created (user_id, created_at),
  INDEX idx_password_reset_expiry (expires_at, consumed_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE password_reset_requests (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  requested_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  reviewed_by BIGINT NULL,
  reviewed_at DATETIME NULL,
  review_reason VARCHAR(1000) NULL,
  temporary_credential_expires_at DATETIME NULL,
  temporary_credential_consumed_at DATETIME NULL,
  temporary_credential_invalidated_at DATETIME NULL,
  completed_at DATETIME NULL,
  pending_user_id BIGINT GENERATED ALWAYS AS
    (CASE WHEN status = 'PENDING' THEN user_id ELSE NULL END) STORED,
  PRIMARY KEY (id),
  CONSTRAINT uq_password_reset_requests_pending_user UNIQUE (pending_user_id),
  CONSTRAINT ck_password_reset_request_status CHECK
    (status IN ('PENDING', 'APPROVED', 'REJECTED', 'COMPLETED')),
  CONSTRAINT ck_password_reset_request_review_state CHECK
    ((status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL
        AND review_reason IS NULL AND temporary_credential_expires_at IS NULL
        AND temporary_credential_consumed_at IS NULL AND temporary_credential_invalidated_at IS NULL AND completed_at IS NULL)
      OR (status = 'APPROVED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NULL AND temporary_credential_expires_at IS NOT NULL
        AND temporary_credential_consumed_at IS NULL AND completed_at IS NULL)
      OR (status = 'REJECTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NOT NULL AND temporary_credential_expires_at IS NULL
        AND temporary_credential_consumed_at IS NULL AND temporary_credential_invalidated_at IS NULL AND completed_at IS NULL)
      OR (status = 'COMPLETED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NULL AND temporary_credential_expires_at IS NOT NULL
        AND temporary_credential_consumed_at IS NOT NULL AND temporary_credential_invalidated_at IS NULL AND completed_at IS NOT NULL)),
  CONSTRAINT fk_password_reset_requests_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_password_reset_requests_reviewer
    FOREIGN KEY (reviewed_by) REFERENCES users (id)
    ON UPDATE RESTRICT ON DELETE RESTRICT,
  INDEX idx_password_reset_requests_user_requested (user_id, requested_at),
  INDEX idx_password_reset_requests_status_requested (status, requested_at),
  INDEX idx_password_reset_requests_reviewer (reviewed_by, reviewed_at)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE users
  ADD CONSTRAINT fk_users_temporary_password_request
    FOREIGN KEY (temporary_password_request_id) REFERENCES password_reset_requests (id)
    ON UPDATE RESTRICT ON DELETE RESTRICT;

