CREATE TABLE IF NOT EXISTS sys_user (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(64) NOT NULL UNIQUE,
  display_name VARCHAR(64) NOT NULL,
  password_hash VARCHAR(100) NOT NULL,
  role_code VARCHAR(32) NOT NULL DEFAULT 'user',
  auth_source VARCHAR(16) NOT NULL DEFAULT 'local',
  external_id VARCHAR(64) NULL,
  status TINYINT NOT NULL DEFAULT 1,
  must_change_password TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  last_login_at DATETIME NULL
);
CREATE TABLE IF NOT EXISTS sys_role (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(64) NOT NULL,
  description VARCHAR(255)
);
CREATE TABLE IF NOT EXISTS sys_user_role (
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (user_id, role_id)
);
CREATE TABLE IF NOT EXISTS login_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  username VARCHAR(64) NOT NULL,
  success TINYINT NOT NULL,
  ip VARCHAR(64),
  user_agent VARCHAR(255),
  message VARCHAR(255),
  login_at DATETIME NOT NULL
);
CREATE TABLE IF NOT EXISTS qa_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  username VARCHAR(64) NOT NULL,
  conversation_id VARCHAR(64),
  session_id VARCHAR(64),
  server_session_id VARCHAR(64),
  question TEXT NOT NULL,
  answer MEDIUMTEXT,
  citations_json MEDIUMTEXT,
  model VARCHAR(64),
  prompt_tokens INT,
  completion_tokens INT,
  total_tokens INT,
  first_token_rt INT,
  tokens_per_sec DECIMAL(10,2),
  cost_ms INT,
  status VARCHAR(16) NOT NULL,
  error_msg VARCHAR(500),
  created_at DATETIME NOT NULL,
  finished_at DATETIME NULL,
  deleted_flag TINYINT NOT NULL DEFAULT 0,
  deleted_by BIGINT NULL,
  deleted_by_username VARCHAR(64) NULL,
  deleted_at DATETIME NULL
);
