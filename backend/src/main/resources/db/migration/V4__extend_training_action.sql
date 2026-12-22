-- ============================================================
-- V4: 扩展训练动作表（阶段1）
-- 兼容 MySQL 5.6.21（ALTER 不支持 IF NOT EXISTS，执行前必须预检）
-- 预检 SQL：
--   SELECT COLUMN_NAME FROM information_schema.COLUMNS
--   WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='t_training_action'
--     AND COLUMN_NAME IN ('action_type','weight_type','is_active');
-- 若已存在则跳过对应语句。
-- ============================================================

ALTER TABLE t_training_action
  ADD COLUMN action_type TINYINT NOT NULL DEFAULT 1 COMMENT '0单侧 1双侧 2杠铃 3自重',
  ADD COLUMN weight_type TINYINT NOT NULL DEFAULT 0 COMMENT '0普通 1单侧哑铃 2双侧哑铃 3杠铃 4自重',
  ADD COLUMN is_active TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用';

CREATE INDEX idx_action_type ON t_training_action (action_type);
CREATE INDEX idx_is_active ON t_training_action (is_active);
