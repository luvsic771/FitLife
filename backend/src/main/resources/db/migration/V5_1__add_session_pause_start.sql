-- V5.1: 训练会话暂停开始时间（用于累计 paused_seconds）
-- 兼容 MySQL 5.6.21，幂等
DROP PROCEDURE IF EXISTS fitlife_add_pause_start;
DELIMITER //
CREATE PROCEDURE fitlife_add_pause_start()
BEGIN
  IF NOT EXISTS (
    SELECT 1 FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 't_training_session'
      AND COLUMN_NAME = 'pause_start_time'
  ) THEN
    ALTER TABLE t_training_session
      ADD COLUMN pause_start_time DATETIME NULL COMMENT '本次暂停开始时间';
  END IF;
END//
DELIMITER ;
CALL fitlife_add_pause_start();
DROP PROCEDURE IF EXISTS fitlife_add_pause_start;
