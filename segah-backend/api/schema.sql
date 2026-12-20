-- سه‌گاه (Segah) - MySQL Schema (UTF8MB4 / InnoDB) - 17 Tables
SET NAMES utf8mb4;

CREATE TABLE IF NOT EXISTS segah_squad (
  id VARCHAR(32) PRIMARY KEY,
  name VARCHAR(100) NOT NULL DEFAULT 'سه‌گاه',
  daily_group_goal_minutes INT NOT NULL DEFAULT 480,
  weekly_pact TEXT NOT NULL,
  state_version BIGINT NOT NULL DEFAULT 1,
  updated_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_members (
  id VARCHAR(40) PRIMARY KEY,
  slot INT NOT NULL UNIQUE,
  name VARCHAR(80) NOT NULL,
  theme_id VARCHAR(32) NOT NULL DEFAULT 'classic_light',
  avatar_emoji VARCHAR(16) NOT NULL DEFAULT '📚',
  avatar_url MEDIUMTEXT NULL,
  avatar_bg_color VARCHAR(16) NOT NULL DEFAULT '',
  avatar_frame VARCHAR(24) NOT NULL DEFAULT 'simple',
  status_text VARCHAR(160) NOT NULL DEFAULT '',
  bio TEXT NULL,
  favorite_subject_id VARCHAR(40) NOT NULL DEFAULT '',
  study_style VARCHAR(24) NOT NULL DEFAULT 'flexible',
  major_goal VARCHAR(120) NOT NULL DEFAULT '',
  motto VARCHAR(160) NOT NULL DEFAULT '',
  daily_goal_minutes INT NOT NULL DEFAULT 180,
  is_studying TINYINT(1) NOT NULL DEFAULT 0,
  studying_subject_id VARCHAR(40) NOT NULL DEFAULT '',
  studying_started_at BIGINT NOT NULL DEFAULT 0
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_users (
  id VARCHAR(40) PRIMARY KEY,
  member_id VARCHAR(40) NOT NULL UNIQUE,
  username VARCHAR(50) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  is_admin TINYINT(1) NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL,
  CONSTRAINT fk_segah_users_member FOREIGN KEY (member_id) REFERENCES segah_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_sessions (
  token_hash CHAR(64) PRIMARY KEY,
  user_id VARCHAR(40) NOT NULL,
  expires_at BIGINT NOT NULL,
  created_at BIGINT NOT NULL,
  INDEX idx_segah_sessions_user (user_id),
  CONSTRAINT fk_segah_sessions_user FOREIGN KEY (user_id) REFERENCES segah_users(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_login_attempts (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  ip_address VARCHAR(64) NOT NULL,
  username VARCHAR(50) NOT NULL DEFAULT '',
  attempted_at BIGINT NOT NULL,
  INDEX idx_segah_login_ip_time (ip_address, attempted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_subjects (
  id VARCHAR(40) PRIMARY KEY,
  name VARCHAR(80) NOT NULL,
  color_hex VARCHAR(16) NOT NULL DEFAULT '#0F766E',
  icon_emoji VARCHAR(16) NOT NULL DEFAULT '📘',
  is_default TINYINT(1) NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_study_logs (
  id VARCHAR(40) PRIMARY KEY,
  member_id VARCHAR(40) NOT NULL,
  subject_id VARCHAR(40) NOT NULL,
  minutes INT NOT NULL,
  log_date CHAR(10) NOT NULL,
  started_at BIGINT NOT NULL DEFAULT 0,
  note TEXT NULL,
  routine_id VARCHAR(40) NULL,
  created_at BIGINT NOT NULL,
  INDEX idx_segah_logs_member_date (member_id, log_date),
  CONSTRAINT fk_segah_logs_member FOREIGN KEY (member_id) REFERENCES segah_members(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_routines (
  id VARCHAR(40) PRIMARY KEY,
  title VARCHAR(140) NOT NULL,
  scope VARCHAR(16) NOT NULL DEFAULT 'group',
  owner_id VARCHAR(40) NOT NULL,
  subject_id VARCHAR(40) NOT NULL DEFAULT '',
  target_minutes INT NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_routine_checkins (
  id VARCHAR(40) PRIMARY KEY,
  routine_id VARCHAR(40) NOT NULL,
  member_id VARCHAR(40) NOT NULL,
  checkin_date CHAR(10) NOT NULL,
  auto_log_id VARCHAR(40) NULL,
  UNIQUE KEY uq_routine_member_date (routine_id, member_id, checkin_date),
  CONSTRAINT fk_segah_rc_routine FOREIGN KEY (routine_id) REFERENCES segah_routines(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_tasks (
  id VARCHAR(40) PRIMARY KEY,
  member_id VARCHAR(40) NOT NULL,
  title VARCHAR(160) NOT NULL,
  task_date CHAR(10) NOT NULL,
  subject_id VARCHAR(40) NOT NULL DEFAULT '',
  planned_minutes INT NOT NULL DEFAULT 0,
  is_done TINYINT(1) NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL,
  INDEX idx_segah_tasks_date (task_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_squad_rules (
  id VARCHAR(40) PRIMARY KEY,
  title VARCHAR(180) NOT NULL,
  rule_type VARCHAR(8) NOT NULL DEFAULT 'do',
  target_member_id VARCHAR(40) NULL,
  created_by VARCHAR(40) NOT NULL,
  created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_rule_checkins (
  id VARCHAR(40) PRIMARY KEY,
  rule_id VARCHAR(40) NOT NULL,
  member_id VARCHAR(40) NOT NULL,
  checkin_date CHAR(10) NOT NULL,
  status VARCHAR(16) NOT NULL,
  UNIQUE KEY uq_rule_member_date (rule_id, member_id, checkin_date),
  CONSTRAINT fk_segah_rulec_rule FOREIGN KEY (rule_id) REFERENCES segah_squad_rules(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_personal_rules (
  id VARCHAR(40) PRIMARY KEY,
  member_id VARCHAR(40) NOT NULL,
  title VARCHAR(180) NOT NULL,
  rule_type VARCHAR(8) NOT NULL DEFAULT 'do',
  checked_dates_json TEXT NOT NULL,
  created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_notes (
  id VARCHAR(40) PRIMARY KEY,
  author_id VARCHAR(40) NOT NULL,
  subject_id VARCHAR(40) NOT NULL DEFAULT '',
  title VARCHAR(160) NOT NULL,
  content TEXT NOT NULL,
  link_url VARCHAR(500) NOT NULL DEFAULT '',
  is_pinned TINYINT(1) NOT NULL DEFAULT 0,
  starred_by_json TEXT NOT NULL,
  created_at BIGINT NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_messages (
  id VARCHAR(40) PRIMARY KEY,
  sender_id VARCHAR(40) NOT NULL,
  text_body TEXT NOT NULL,
  reply_to_id VARCHAR(40) NULL,
  link_url VARCHAR(500) NOT NULL DEFAULT '',
  link_title VARCHAR(180) NOT NULL DEFAULT '',
  message_type VARCHAR(16) NOT NULL DEFAULT 'text',
  created_at BIGINT NOT NULL,
  INDEX idx_segah_messages_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_reactions (
  id VARCHAR(40) PRIMARY KEY,
  target_type VARCHAR(16) NOT NULL,
  target_id VARCHAR(40) NOT NULL,
  member_id VARCHAR(40) NOT NULL,
  emoji VARCHAR(16) NOT NULL,
  UNIQUE KEY uq_react (target_type, target_id, member_id, emoji)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS segah_notifications (
  id VARCHAR(40) PRIMARY KEY,
  recipient_id VARCHAR(40) NOT NULL,
  actor_id VARCHAR(40) NOT NULL DEFAULT '',
  notif_type VARCHAR(24) NOT NULL,
  title VARCHAR(140) NOT NULL,
  body TEXT NOT NULL,
  is_read TINYINT(1) NOT NULL DEFAULT 0,
  created_at BIGINT NOT NULL,
  INDEX idx_segah_notifs_rec (recipient_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
