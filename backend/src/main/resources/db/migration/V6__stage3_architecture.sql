-- V6: Stage 3 architecture (QA only until formal approval)
-- MySQL 5.6 compatible, idempotent, additive only.
DROP PROCEDURE IF EXISTS fitlife_add_column;
DROP PROCEDURE IF EXISTS fitlife_add_index;
DELIMITER //
CREATE PROCEDURE fitlife_add_column(IN tbl VARCHAR(64), IN col VARCHAR(64), IN ddl VARCHAR(500))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=tbl AND COLUMN_NAME=col) THEN
    SET @s = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN `', col, '` ', ddl);
    PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
  END IF;
END//
CREATE PROCEDURE fitlife_add_index(IN tbl VARCHAR(64), IN idx VARCHAR(64), IN cols VARCHAR(500))
BEGIN
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS
                 WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=tbl AND INDEX_NAME=idx) THEN
    SET @s = CONCAT('ALTER TABLE `', tbl, '` ADD INDEX `', idx, '` (', cols, ')');
    PREPARE st FROM @s; EXECUTE st; DEALLOCATE PREPARE st;
  END IF;
END//
DELIMITER ;

CALL fitlife_add_column('t_user','training_goal','VARCHAR(50) NULL');
CALL fitlife_add_column('t_user','experience_level','VARCHAR(20) NULL');
CALL fitlife_add_column('t_user','available_equipment','VARCHAR(255) NULL');
CALL fitlife_add_column('t_user','weekly_frequency','TINYINT NULL');
CALL fitlife_add_column('t_user','reminder_enabled','TINYINT NOT NULL DEFAULT 1');

CALL fitlife_add_column('t_training_schedule','schedule_type','TINYINT NOT NULL DEFAULT 0 COMMENT ''0legacy/1specific''');
CALL fitlife_add_column('t_training_schedule','schedule_date','DATE NULL');
CALL fitlife_add_column('t_training_schedule','is_archived','TINYINT NOT NULL DEFAULT 0');
CALL fitlife_add_column('t_training_schedule','legacy_status','TINYINT NULL');
CALL fitlife_add_column('t_training_schedule','completed_at','DATETIME NULL');
CALL fitlife_add_column('t_training_schedule','skipped_at','DATETIME NULL');
CALL fitlife_add_column('t_training_schedule','status_changed_at','DATETIME NULL');

CALL fitlife_add_column('t_training_session','total_seconds','INT NULL');
CALL fitlife_add_column('t_training_session','rest_seconds','INT NULL');

CALL fitlife_add_column('t_training_session_action','is_extra','TINYINT NOT NULL DEFAULT 0');

CALL fitlife_add_column('t_training_set_record','plan_set_id','BIGINT NULL');
CALL fitlife_add_column('t_training_set_record','attempt_no','INT NOT NULL DEFAULT 1');
CALL fitlife_add_column('t_training_set_record','skipped','TINYINT NOT NULL DEFAULT 0');
CALL fitlife_add_column('t_training_set_record','actual_rest_seconds','INT NULL');
CALL fitlife_add_column('t_training_set_record','corrected_at','DATETIME NULL');
CALL fitlife_add_column('t_training_set_record','correction_count','INT NOT NULL DEFAULT 0');
CALL fitlife_add_column('t_training_set_record','version','INT NOT NULL DEFAULT 0');

CALL fitlife_add_column('t_goal','goal_type','TINYINT NULL');
CALL fitlife_add_column('t_goal','action_id','BIGINT NULL');
CALL fitlife_add_column('t_goal','start_value','DECIMAL(10,2) NULL');
CALL fitlife_add_column('t_goal','target_sessions','INT NULL');
CALL fitlife_add_column('t_goal','period_type','TINYINT NULL');
CALL fitlife_add_column('t_goal','legacy_type','VARCHAR(50) NULL');
CALL fitlife_add_column('t_goal','last_calculated_at','DATETIME NULL');
CALL fitlife_add_column('t_goal','achieved_at','DATETIME NULL');

CREATE TABLE IF NOT EXISTS t_training_plan_set (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  schedule_id BIGINT NOT NULL,
  schedule_item_id BIGINT NOT NULL,
  set_no INT NOT NULL,
  planned_weight DECIMAL(6,2) NULL,
  planned_reps INT NULL,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0pending/1effective completed/2abandoned',
  effective_set_record_id BIGINT NULL,
  abandoned_at DATETIME NULL,
  is_removed TINYINT NOT NULL DEFAULT 0,
  removed_at DATETIME NULL,
  create_time DATETIME NULL,
  update_time DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_plan_item_set (schedule_item_id, set_no),
  KEY idx_plan_schedule (schedule_id, status, is_removed)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_body_weight (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  weight DECIMAL(5,2) NOT NULL,
  record_date DATE NULL,
  date_known TINYINT NOT NULL DEFAULT 1,
  source TINYINT NOT NULL DEFAULT 0,
  note VARCHAR(255) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME NULL,
  update_time DATETIME NULL,
  PRIMARY KEY (id),
  KEY idx_weight_user_date (user_id, date_known, record_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS t_training_reminder (
  id BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  schedule_id BIGINT NULL,
  title VARCHAR(100) NULL,
  content VARCHAR(255) NULL,
  remind_time DATETIME NOT NULL,
  priority TINYINT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 0 COMMENT '0pending/1done/2closed',
  last_notified_at DATETIME NULL,
  handled_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  create_time DATETIME NULL,
  update_time DATETIME NULL,
  PRIMARY KEY (id),
  KEY idx_reminder_user_status (user_id, status, remind_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- old state mapping; only legacy period rows
UPDATE t_training_schedule SET legacy_status=status, status_changed_at=NOW()
WHERE legacy_status IS NULL AND schedule_type=0;
UPDATE t_training_schedule SET is_archived=1, archived_time=COALESCE(archived_time,NOW()), status=0
WHERE legacy_status=4 AND is_archived=0;
UPDATE t_training_schedule SET status=CASE legacy_status
  WHEN 0 THEN 0 WHEN 1 THEN 1 WHEN 2 THEN 1 WHEN 3 THEN 2 WHEN 4 THEN 0 ELSE 0 END
WHERE is_archived=0 AND legacy_status IS NOT NULL;

-- session paused state
UPDATE t_training_session SET status=3 WHERE paused=1 AND status=0;
UPDATE t_training_session SET total_seconds=COALESCE(duration_seconds,0)+COALESCE(paused_seconds,0)
WHERE total_seconds IS NULL;

-- goals legacy type only
UPDATE t_goal SET legacy_type=type WHERE legacy_type IS NULL AND goal_type IS NULL;

-- plan sets backfill
INSERT INTO t_training_plan_set(user_id,schedule_id,schedule_item_id,set_no,planned_weight,planned_reps,status,is_removed,create_time)
SELECT s.user_id,s.id,i.id,n.n,i.planned_weight,i.planned_reps,0,0,NOW()
FROM t_training_schedule_item i
JOIN t_training_schedule s ON s.id=i.schedule_id
JOIN (SELECT 1 n UNION ALL SELECT 2 UNION ALL SELECT 3 UNION ALL SELECT 4 UNION ALL SELECT 5
      UNION ALL SELECT 6 UNION ALL SELECT 7 UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10
      UNION ALL SELECT 11 UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
      UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19 UNION ALL SELECT 20
      UNION ALL SELECT 21 UNION ALL SELECT 22 UNION ALL SELECT 23 UNION ALL SELECT 24 UNION ALL SELECT 25
      UNION ALL SELECT 26 UNION ALL SELECT 27 UNION ALL SELECT 28 UNION ALL SELECT 29 UNION ALL SELECT 30) n
  ON n.n <= COALESCE(i.planned_sets,0)
WHERE i.deleted=0 AND s.deleted=0
  AND NOT EXISTS (SELECT 1 FROM t_training_plan_set p WHERE p.schedule_item_id=i.id AND p.set_no=n.n);

-- best-effort map existing attempts
UPDATE t_training_set_record r
JOIN t_training_plan_set p ON p.schedule_item_id=r.schedule_item_id AND p.set_no=r.set_index
SET r.plan_set_id=p.id, r.attempt_no=r.id
WHERE r.plan_set_id IS NULL AND r.schedule_item_id IS NOT NULL;

UPDATE t_training_plan_set p
JOIN (SELECT plan_set_id, MIN(id) first_id FROM t_training_set_record
      WHERE plan_set_id IS NOT NULL AND completed=1 GROUP BY plan_set_id) x ON x.plan_set_id=p.id
SET p.effective_set_record_id=x.first_id, p.status=1
WHERE p.status=0;

CALL fitlife_add_index('t_training_set_record','uk_plan_attempt','plan_set_id, attempt_no');
CALL fitlife_add_index('t_training_session','idx_session_schedule','schedule_id');
CALL fitlife_add_index('t_training_schedule','idx_sched_user_date','user_id, schedule_date');
CALL fitlife_add_index('t_goal','idx_goal_user_type','user_id, goal_type');

-- body weight migration, date unknown preserved
INSERT INTO t_body_weight(user_id,weight,record_date,date_known,source,note,deleted,create_time)
SELECT u.id,u.weight,NULL,0,1,'迁移自 t_user.weight，原日期未知',0,NOW()
FROM t_user u
WHERE u.weight IS NOT NULL
  AND u.deleted=0
  AND NOT EXISTS (SELECT 1 FROM t_body_weight b WHERE b.user_id=u.id AND b.deleted=0);

DROP PROCEDURE IF EXISTS fitlife_add_column;
DROP PROCEDURE IF EXISTS fitlife_add_index;
