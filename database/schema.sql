-- Society Portal database schema (MySQL 8).
-- The Java server runs this file automatically on startup, so you normally
-- do not need to run it by hand. Every statement is safe to run again.
-- Note: the server splits this file on semicolons, so do not put semicolons
-- inside comments.

CREATE TABLE IF NOT EXISTS admins (
  id            INT AUTO_INCREMENT PRIMARY KEY,
  username      VARCHAR(50)  NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_login    DATETIME     NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS visitors (
  id            INT AUTO_INCREMENT PRIMARY KEY,
  visitor_name  VARCHAR(100) NOT NULL,
  phone         VARCHAR(20)  NULL,
  purpose       VARCHAR(40)  NOT NULL,
  block         VARCHAR(10)  NOT NULL,
  room          VARCHAR(10)  NOT NULL,
  resident_name VARCHAR(100) NULL,
  vehicle_no    VARCHAR(20)  NULL,
  people_count  INT          NOT NULL DEFAULT 1,
  notes         VARCHAR(255) NULL,
  entry_time    DATETIME     NOT NULL,
  exit_time     DATETIME     NULL,
  added_by      VARCHAR(50)  NOT NULL,
  INDEX idx_visitors_entry (entry_time),
  INDEX idx_visitors_block_room (block, room),
  INDEX idx_visitors_exit (exit_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS events (
  id          INT AUTO_INCREMENT PRIMARY KEY,
  title       VARCHAR(150) NOT NULL,
  description TEXT         NULL,
  event_date  DATE         NOT NULL,
  start_time  TIME         NULL,
  end_time    TIME         NULL,
  location    VARCHAR(150) NULL,
  created_by  VARCHAR(50)  NOT NULL,
  created_at  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_events_date (event_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
