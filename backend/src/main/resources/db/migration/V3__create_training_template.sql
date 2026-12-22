-- ============================================================
-- V3: 创建训练模板表（阶段1）
-- 兼容 MySQL 5.6.21；仅新建表，不修改旧表/旧数据
-- 执行前检查：SHOW TABLES LIKE 't_training_template%';
-- ============================================================

CREATE TABLE IF NOT EXISTS t_training_template (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL COMMENT '个人模板归属；系统模板为NULL',
  template_type TINYINT NOT NULL DEFAULT 2 COMMENT '1=系统预设 2=个人',
  name VARCHAR(100) NOT NULL COMMENT '模板名称',
  description VARCHAR(500) NULL COMMENT '模板描述',
  training_goal VARCHAR(50) NULL COMMENT '训练目标',
  experience_level TINYINT NULL COMMENT '1初学者 2中级 3高级',
  equipment VARCHAR(255) NULL COMMENT '所需器械',
  weekly_frequency TINYINT NULL COMMENT '每周训练频率',
  difficulty TINYINT NULL COMMENT '1轻松 2适中 3较高',
  difficulty_reason VARCHAR(255) NULL COMMENT '难度原因',
  source_template_id BIGINT NULL COMMENT '复制来源模板ID',
  is_system TINYINT NOT NULL DEFAULT 0 COMMENT '是否系统模板',
  deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user_id (user_id),
  INDEX idx_template_type (template_type),
  INDEX idx_training_goal (training_goal),
  INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='训练模板';

CREATE TABLE IF NOT EXISTS t_training_template_item (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  template_id BIGINT NOT NULL COMMENT '模板ID',
  action_id BIGINT NOT NULL COMMENT '真实动作ID',
  action_name_snapshot VARCHAR(100) NULL COMMENT '动作名称快照',
  training_day TINYINT NOT NULL DEFAULT 1 COMMENT '1-7 周内训练日',
  planned_sets INT DEFAULT 3 COMMENT '计划组数',
  planned_reps INT DEFAULT 10 COMMENT '计划次数',
  planned_weight DECIMAL(6,2) DEFAULT 0.00 COMMENT '建议重量',
  sort_order INT DEFAULT 0 COMMENT '动作顺序',
  combo_type TINYINT NOT NULL DEFAULT 0 COMMENT '0普通 1超级组 2递减组 3循环',
  combo_group_id BIGINT NULL COMMENT '组合分组标识',
  rest_seconds INT DEFAULT 0 COMMENT '组间休息秒',
  combo_config_json TEXT NULL COMMENT '组合参数JSON',
  deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除',
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_template_id (template_id),
  INDEX idx_action_id (action_id),
  INDEX idx_training_day (training_day),
  INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='训练模板动作明细';
