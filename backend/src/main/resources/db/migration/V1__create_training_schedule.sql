-- 创建全新的训练安排模块表（不覆盖旧表）
CREATE TABLE IF NOT EXISTS t_training_schedule (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  schedule_name VARCHAR(100) NOT NULL,
  description VARCHAR(500),
  start_date DATE,
  end_date DATE,
  status TINYINT DEFAULT 1,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user_id (user_id),
  INDEX idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_training_schedule_item (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  schedule_id BIGINT NOT NULL,
  action_id BIGINT NOT NULL,
  training_day TINYINT NOT NULL COMMENT '1-7: 周一到周日',
  planned_sets INT DEFAULT 3,
  planned_reps INT DEFAULT 10,
  planned_weight DECIMAL(6,2) DEFAULT 0.00,
  sort_order INT DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_schedule_id (schedule_id),
  INDEX idx_action_id (action_id),
  INDEX idx_training_day (training_day)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
