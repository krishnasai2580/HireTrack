-- Admin-reviewed password reset requests with 15-minute temporary credentials.
-- Review and back up an existing deployment before applying. This file is not run by the application.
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
    ((status = 'PENDING' AND reviewed_by IS NULL AND reviewed_at IS NULL AND review_reason IS NULL
        AND temporary_credential_expires_at IS NULL AND temporary_credential_consumed_at IS NULL
        AND temporary_credential_invalidated_at IS NULL AND completed_at IS NULL)
      OR (status = 'APPROVED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NULL AND temporary_credential_expires_at IS NOT NULL
        AND temporary_credential_consumed_at IS NULL AND completed_at IS NULL)
      OR (status = 'REJECTED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NOT NULL AND temporary_credential_expires_at IS NULL
        AND temporary_credential_consumed_at IS NULL AND temporary_credential_invalidated_at IS NULL
        AND completed_at IS NULL)
      OR (status = 'COMPLETED' AND reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL
        AND review_reason IS NULL AND temporary_credential_expires_at IS NOT NULL
        AND temporary_credential_consumed_at IS NOT NULL AND temporary_credential_invalidated_at IS NULL
        AND completed_at IS NOT NULL)),
  CONSTRAINT fk_password_reset_requests_user
    FOREIGN KEY (user_id) REFERENCES users (id) ON UPDATE RESTRICT ON DELETE RESTRICT,
  CONSTRAINT fk_password_reset_requests_reviewer
    FOREIGN KEY (reviewed_by) REFERENCES users (id) ON UPDATE RESTRICT ON DELETE RESTRICT,
  INDEX idx_password_reset_requests_user_requested (user_id, requested_at),
  INDEX idx_password_reset_requests_status_requested (status, requested_at),
  INDEX idx_password_reset_requests_reviewer (reviewed_by, reviewed_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

ALTER TABLE users
  ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN temporary_password_expires_at DATETIME NULL,
  ADD COLUMN temporary_password_request_id BIGINT NULL,
  ADD COLUMN auth_version BIGINT NOT NULL DEFAULT 0,
  ADD INDEX idx_users_temporary_password_request (temporary_password_request_id),
  ADD CONSTRAINT fk_users_temporary_password_request
    FOREIGN KEY (temporary_password_request_id) REFERENCES password_reset_requests (id)
    ON UPDATE RESTRICT ON DELETE RESTRICT;
