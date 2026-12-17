-- HireTrack Phase 2A schema for MySQL 8.0.
-- This script creates the schema and tables only.
-- It does not start a Windows service, create a MySQL account, grant privileges,
-- insert sample data, or delete existing data.
--
-- Passwords must be stored as a strong one-way hash by the application.
-- The users.password_hash column must never hold a plaintext password.

CREATE DATABASE IF NOT EXISTS hiretrack_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE hiretrack_db;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT,
  full_name VARCHAR(160) NOT NULL,
  email VARCHAR(254) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  phone VARCHAR(30) NULL,
  role ENUM('STUDENT', 'RECRUITER', 'ADMIN') NOT NULL,
  account_status ENUM('ACTIVE', 'PENDING', 'SUSPENDED', 'DISABLED') NOT NULL DEFAULT 'ACTIVE',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  CONSTRAINT uq_users_email UNIQUE (email),
  INDEX idx_users_role_status (role, account_status)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS student_profiles (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  registration_number VARCHAR(64) NULL,
  department VARCHAR(120) NULL,
  graduation_year INT NULL,
  cgpa DECIMAL(5,2) NULL,
  resume_url VARCHAR(2048) NULL,
  bio TEXT NULL,
  PRIMARY KEY (id),
  CONSTRAINT uq_student_profiles_user UNIQUE (user_id),
  CONSTRAINT uq_student_profiles_registration UNIQUE (registration_number),
  CONSTRAINT ck_student_profiles_cgpa CHECK (cgpa IS NULL OR cgpa >= 0),
  CONSTRAINT fk_student_profiles_user
    FOREIGN KEY (user_id) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE CASCADE,
  INDEX idx_student_profiles_department_year (department, graduation_year)
) ENGINE=InnoDB
  DEFAULT CHARACTER SET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS companies (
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

CREATE TABLE IF NOT EXISTS company_verification_documents (
  id BIGINT NOT NULL AUTO_INCREMENT,
  company_id BIGINT NOT NULL,
  document_type ENUM('CERTIFICATE_OF_INCORPORATION', 'LLP_REGISTRATION_CERTIFICATE', 'GST_CERTIFICATE',
    'REGISTERED_ADDRESS_PROOF', 'AUTHORIZATION_LETTER', 'OTHER') NOT NULL,
  storage_key CHAR(36) NOT NULL,
  original_filename VARCHAR(255) NOT NULL,
  content_type VARCHAR(100) NOT NULL,
  file_size BIGINT UNSIGNED NOT NULL,
  checksum CHAR(64) NOT NULL,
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

CREATE TABLE IF NOT EXISTS recruiter_profiles (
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

CREATE TABLE IF NOT EXISTS jobs (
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

CREATE TABLE IF NOT EXISTS job_skills (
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

CREATE TABLE IF NOT EXISTS applications (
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

CREATE TABLE IF NOT EXISTS interviews (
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

CREATE TABLE IF NOT EXISTS notifications (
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

CREATE TABLE IF NOT EXISTS password_reset_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  token_hash CHAR(64) NOT NULL,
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
