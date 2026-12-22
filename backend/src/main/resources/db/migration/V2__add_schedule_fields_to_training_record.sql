-- MySQL 5.6 兼容迁移脚本：添加训练安排关联字段到训练记录表
-- 使用 SHOW 命令检查字段是否存在，如不存在再添加

-- 检查并添加 schedule_id 字段
-- 请在 SQLyog 中执行以下语句（逐条执行，失败可忽略）：

-- 1. 添加 schedule_id 字段
ALTER TABLE t_training_record
    ADD COLUMN schedule_id BIGINT NULL COMMENT '关联训练安排ID';

-- 2. 添加 schedule_item_id 字段
ALTER TABLE t_training_record
    ADD COLUMN schedule_item_id BIGINT NULL COMMENT '关联训练安排明细ID';

-- 3. 创建索引（如果字段存在）
CREATE INDEX idx_schedule_id ON t_training_record (schedule_id);

CREATE INDEX idx_schedule_item_id ON t_training_record (schedule_item_id);

-- 验证语句（执行后运行以下查看结果）：
-- SHOW COLUMNS FROM t_training_record WHERE Field IN ('schedule_id', 'schedule_item_id');
-- SHOW INDEX FROM t_training_record WHERE Key_name IN ('idx_schedule_id', 'idx_schedule_item_id');