-- HireTrack Step 4: additive company legal identity, review audit and private document metadata.
-- Existing company rows are preserved. Added company fields remain NULL for existing records.

ALTER TABLE companies
  ADD COLUMN legal_name VARCHAR(200) NULL AFTER company_name,
  ADD COLUMN legal_form ENUM('PRIVATE_LIMITED', 'PUBLIC_LIMITED', 'LIMITED_LIABILITY_PARTNERSHIP',
    'PARTNERSHIP', 'SOLE_PROPRIETORSHIP', 'OTHER') NULL AFTER legal_name,
  ADD COLUMN cin_llpin VARCHAR(21) NULL AFTER legal_form,
  ADD COLUMN gstin VARCHAR(15) NULL AFTER cin_llpin,
  ADD COLUMN official_business_email VARCHAR(254) NULL AFTER gstin,
  ADD COLUMN registered_address TEXT NULL AFTER official_business_email,
  ADD COLUMN incorporation_date DATE NULL AFTER registered_address,
  ADD COLUMN reviewed_by BIGINT NULL AFTER verification_status,
  ADD COLUMN reviewed_at DATETIME NULL AFTER reviewed_by,
  ADD COLUMN review_reason VARCHAR(2000) NULL AFTER reviewed_at,
  ADD CONSTRAINT uq_companies_cin_llpin UNIQUE (cin_llpin),
  ADD CONSTRAINT uq_companies_gstin UNIQUE (gstin),
  ADD CONSTRAINT fk_companies_reviewer FOREIGN KEY (reviewed_by) REFERENCES users (id)
    ON UPDATE CASCADE ON DELETE SET NULL,
  ADD CONSTRAINT ck_companies_cin_llpin_format CHECK (cin_llpin IS NULL OR cin_llpin REGEXP '^[A-Z0-9]{7}([A-Z0-9]{14})?$'),
  ADD CONSTRAINT ck_companies_gstin_format CHECK (gstin IS NULL OR gstin REGEXP '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][A-Z0-9]Z[A-Z0-9]$');

CREATE TABLE company_verification_documents (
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
