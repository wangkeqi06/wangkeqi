ALTER TABLE user
  ADD COLUMN status TINYINT NOT NULL DEFAULT 1 AFTER role,
  ADD COLUMN update_time DATETIME NULL AFTER create_time,
  ADD COLUMN delete_time DATETIME NULL AFTER update_time;

CREATE INDEX idx_user_status ON user (status);

CREATE TABLE user_login_audit (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  mail VARCHAR(128) NULL,
  ip VARCHAR(64) NULL,
  user_agent VARCHAR(500) NULL,
  success TINYINT NOT NULL,
  message VARCHAR(255) NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  KEY idx_login_audit_mail_time (mail, create_time),
  KEY idx_login_audit_user_time (user_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

