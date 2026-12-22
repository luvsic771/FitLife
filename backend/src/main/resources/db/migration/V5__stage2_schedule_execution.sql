-- ============================================================
-- V5: 阶段2 训练安排生命周期 + 训练执行（会话/逐组）+ 记录兼容扩展
-- 兼容 MySQL 5.6.21；幂等（列/索引存在性检查）；只新增，不删除历史数据
-- 说明：为满足阶段2“安排+执行”范围，本脚本合并设计中阶段2/5 的 V5、V7、V8 内容，
--       原 V6（单日调整）、V9（PR）等仍留后续阶段。
-- 执行前建议备份；禁止 DROP/TRUNCATE 业务表。
-- ============================================================

DROP PROCEDURE IF EXISTS fitlife_add_column;
DROP PROCEDURE IF EXISTS fitlife_add_index;

DELIMITER //
CREATE PROCEDURE fitlife_add_column(IN p_table VARCHAR(64), IN p_col VARCHAR(64), IN p_ddl VARCHAR(500))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND COLUMN_NAME = p_col
  ) THEN
    SET @fitlife_sql = p_ddl;
    PREPARE fitlife_stmt FROM @fitlife_sql;
    EXECUTE fitlife_stmt;
    DEALLOCATE PREPARE fitlife_stmt;
  END IF;
END//

CREATE PROCEDURE fitlife_add_index(IN p_table VARCHAR(64), IN p_index VARCHAR(64), IN p_ddl VARCHAR(500))
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = p_table AND INDEX_NAME = p_index
  ) THEN
    SET @fitlife_sql = p_ddl;
    PREPARE fitlife_stmt FROM @fitlife_sql;
    EXECUTE fitlife_stmt;
    DEALLOCATE PREPARE fitlife_stmt;
  END IF;
END//
DELIMITER ;

-- ---------- 1. 训练安排扩展 ----------
CALL fitlife_add_column('t_training_schedule', 'training_goal', 'ALTER TABLE t_training_schedule ADD COLUMN training_goal VARCHAR(50) NULL COMMENT ''训练目标''');
CALL fitlife_add_column('t_training_schedule', 'period_weeks', 'ALTER TABLE t_training_schedule ADD COLUMN period_weeks TINYINT DEFAULT 1 COMMENT ''周期周数 1-4''');
CALL fitlife_add_column('t_training_schedule', 'weekly_frequency', 'ALTER TABLE t_training_schedule ADD COLUMN weekly_frequency TINYINT NULL COMMENT ''每周训练频率''');
CALL fitlife_add_column('t_training_schedule', 'is_primary', 'ALTER TABLE t_training_schedule ADD COLUMN is_primary TINYINT NOT NULL DEFAULT 0 COMMENT ''是否主安排''');
CALL fitlife_add_column('t_training_schedule', 'source_template_id', 'ALTER TABLE t_training_schedule ADD COLUMN source_template_id BIGINT NULL COMMENT ''来源模板''');
CALL fitlife_add_column('t_training_schedule', 'source_schedule_id', 'ALTER TABLE t_training_schedule ADD COLUMN source_schedule_id BIGINT NULL COMMENT ''复制来源安排''');
CALL fitlife_add_column('t_training_schedule', 'early_end', 'ALTER TABLE t_training_schedule ADD COLUMN early_end TINYINT NOT NULL DEFAULT 0 COMMENT ''是否提前结束''');
CALL fitlife_add_column('t_training_schedule', 'early_end_time', 'ALTER TABLE t_training_schedule ADD COLUMN early_end_time DATETIME NULL COMMENT ''提前结束时间''');
CALL fitlife_add_column('t_training_schedule', 'archived_time', 'ALTER TABLE t_training_schedule ADD COLUMN archived_time DATETIME NULL COMMENT ''归档时间''');
CALL fitlife_add_column('t_training_schedule', 'deleted', 'ALTER TABLE t_training_schedule ADD COLUMN deleted TINYINT NOT NULL DEFAULT 0 COMMENT ''逻辑删除''');
CALL fitlife_add_column('t_training_schedule', 'remark', 'ALTER TABLE t_training_schedule ADD COLUMN remark VARCHAR(255) NULL COMMENT ''备注''');
CALL fitlife_add_index('t_training_schedule', 'idx_is_primary', 'CREATE INDEX idx_is_primary ON t_training_schedule (is_primary)');
CALL fitlife_add_index('t_training_schedule', 'idx_deleted', 'CREATE INDEX idx_deleted ON t_training_schedule (deleted)');
CALL fitlife_add_index('t_training_schedule', 'idx_source_template_id', 'CREATE INDEX idx_source_template_id ON t_training_schedule (source_template_id)');

-- ---------- 2. 安排明细扩展 ----------
CALL fitlife_add_column('t_training_schedule_item', 'action_name_snapshot', 'ALTER TABLE t_training_schedule_item ADD COLUMN action_name_snapshot VARCHAR(100) NULL COMMENT ''动作名称快照''');
CALL fitlife_add_column('t_training_schedule_item', 'combo_type', 'ALTER TABLE t_training_schedule_item ADD COLUMN combo_type TINYINT NOT NULL DEFAULT 0 COMMENT ''0普通 1超级组 2递减组 3循环''');
CALL fitlife_add_column('t_training_schedule_item', 'combo_group_id', 'ALTER TABLE t_training_schedule_item ADD COLUMN combo_group_id BIGINT NULL COMMENT ''组合分组''');
CALL fitlife_add_column('t_training_schedule_item', 'rest_seconds', 'ALTER TABLE t_training_schedule_item ADD COLUMN rest_seconds INT DEFAULT 0 COMMENT ''组间休息秒''');
CALL fitlife_add_column('t_training_schedule_item', 'combo_config_json', 'ALTER TABLE t_training_schedule_item ADD COLUMN combo_config_json TEXT NULL COMMENT ''组合参数JSON''');
CALL fitlife_add_column('t_training_schedule_item', 'deleted', 'ALTER TABLE t_training_schedule_item ADD COLUMN deleted TINYINT NOT NULL DEFAULT 0 COMMENT ''逻辑删除''');
CALL fitlife_add_index('t_training_schedule_item', 'idx_combo_group_id', 'CREATE INDEX idx_combo_group_id ON t_training_schedule_item (combo_group_id)');
CALL fitlife_add_index('t_training_schedule_item', 'idx_deleted', 'CREATE INDEX idx_deleted ON t_training_schedule_item (deleted)');

-- ---------- 3. 训练记录兼容扩展 ----------
CALL fitlife_add_column('t_training_record', 'session_id', 'ALTER TABLE t_training_record ADD COLUMN session_id BIGINT NULL COMMENT ''关联训练会话''');
CALL fitlife_add_column('t_training_record', 'source_type', 'ALTER TABLE t_training_record ADD COLUMN source_type TINYINT NOT NULL DEFAULT 0 COMMENT ''0历史聚合 1会话汇总 2手动/自由''');
CALL fitlife_add_column('t_training_record', 'schedule_name_snapshot', 'ALTER TABLE t_training_record ADD COLUMN schedule_name_snapshot VARCHAR(100) NULL COMMENT ''安排名称快照''');
CALL fitlife_add_column('t_training_record', 'action_name_snapshot', 'ALTER TABLE t_training_record ADD COLUMN action_name_snapshot VARCHAR(100) NULL COMMENT ''动作名称快照''');
CALL fitlife_add_column('t_training_record', 'weight_type', 'ALTER TABLE t_training_record ADD COLUMN weight_type TINYINT NOT NULL DEFAULT 0 COMMENT ''重量口径快照''');
CALL fitlife_add_column('t_training_record', 'completed', 'ALTER TABLE t_training_record ADD COLUMN completed TINYINT DEFAULT 1 COMMENT ''是否完成''');
CALL fitlife_add_column('t_training_record', 'duration_seconds', 'ALTER TABLE t_training_record ADD COLUMN duration_seconds INT NULL COMMENT ''会话时长''');
CALL fitlife_add_index('t_training_record', 'idx_session_id', 'CREATE INDEX idx_session_id ON t_training_record (session_id)');
CALL fitlife_add_index('t_training_record', 'idx_source_type', 'CREATE INDEX idx_source_type ON t_training_record (source_type)');
CALL fitlife_add_index('t_training_record', 'idx_user_date', 'CREATE INDEX idx_user_date ON t_training_record (user_id, record_date)');

-- ---------- 4. 训练会话 ----------
CREATE TABLE IF NOT EXISTS t_training_session (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  session_date DATE NOT NULL COMMENT '训练日期',
  schedule_id BIGINT NULL COMMENT '关联安排，空为自由训练',
  start_time DATETIME NULL,
  end_time DATETIME NULL,
  duration_seconds INT DEFAULT 0 COMMENT '训练时长',
  paused TINYINT NOT NULL DEFAULT 0 COMMENT '暂停标记',
  paused_seconds INT DEFAULT 0 COMMENT '累计暂停秒',
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0进行中 1已完成 2已中断',
  note VARCHAR(500) NULL,
  end_reason VARCHAR(255) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_user_date (user_id, session_date),
  INDEX idx_schedule_id (schedule_id),
  INDEX idx_status (status),
  INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='训练会话';

CREATE TABLE IF NOT EXISTS t_training_session_action (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  session_id BIGINT NOT NULL,
  action_id BIGINT NOT NULL,
  schedule_item_id BIGINT NULL,
  sort_order INT DEFAULT 0,
  planned_sets INT NULL,
  planned_reps INT NULL,
  planned_weight DECIMAL(6,2) NULL,
  rest_seconds INT DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0未开始 1进行中 2已完成',
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_session_id (session_id),
  INDEX idx_action_id (action_id),
  INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='训练会话动作';

CREATE TABLE IF NOT EXISTS t_training_set_record (
  id BIGINT AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  session_id BIGINT NOT NULL,
  session_action_id BIGINT NOT NULL,
  action_id BIGINT NOT NULL,
  schedule_id BIGINT NULL,
  schedule_item_id BIGINT NULL,
  set_index INT NOT NULL DEFAULT 1,
  planned_weight DECIMAL(6,2) NULL,
  planned_reps INT NULL,
  actual_weight DECIMAL(6,2) NULL,
  actual_reps INT NULL,
  weight_type TINYINT NOT NULL DEFAULT 0,
  completed TINYINT NOT NULL DEFAULT 0,
  completed_time DATETIME NULL,
  rest_seconds INT DEFAULT 0,
  note VARCHAR(255) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX idx_session_id (session_id),
  INDEX idx_session_action_id (session_action_id),
  INDEX idx_user_action (user_id, action_id),
  INDEX idx_completed (completed),
  INDEX idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='逐组训练记录';

-- ---------- 5. 存量回填（只填空值，不覆盖业务数据） ----------
UPDATE t_training_schedule SET period_weeks = 1 WHERE period_weeks IS NULL;
UPDATE t_training_schedule SET is_primary = 0 WHERE is_primary IS NULL;
UPDATE t_training_schedule SET early_end = 0 WHERE early_end IS NULL;
UPDATE t_training_schedule SET deleted = 0 WHERE deleted IS NULL;

UPDATE t_training_record SET source_type = 0 WHERE source_type IS NULL;
UPDATE t_training_record SET completed = 1 WHERE completed IS NULL;

UPDATE t_training_record r
JOIN t_training_action a ON a.id = r.action_id
SET r.action_name_snapshot = a.name
WHERE (r.action_name_snapshot IS NULL OR r.action_name_snapshot = '');

UPDATE t_training_record r
JOIN t_training_schedule s ON s.id = r.schedule_id
SET r.schedule_name_snapshot = s.schedule_name
WHERE r.schedule_id IS NOT NULL AND (r.schedule_name_snapshot IS NULL OR r.schedule_name_snapshot = '');

DROP PROCEDURE IF EXISTS fitlife_add_column;
DROP PROCEDURE IF EXISTS fitlife_add_index;
