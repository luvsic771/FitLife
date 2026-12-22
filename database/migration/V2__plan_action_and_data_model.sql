-- 数据库迁移草案 V2：计划动作明细与数据模型扩展
-- 说明：本文件仅为草案，不执行。仅针对 fitness_management 数据库设计。
-- 兼容 MySQL 5.6.21

USE fitness_management;

-- 1. 新增计划动作明细表
CREATE TABLE IF NOT EXISTS t_plan_action (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    plan_id BIGINT NOT NULL,
    action_id BIGINT NOT NULL,
    planned_sets INT DEFAULT 3,
    planned_reps INT DEFAULT 10,
    planned_weight DECIMAL(6,2) DEFAULT 0.00,
    sort_order INT DEFAULT 0,
    remark VARCHAR(255),
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_plan_id (plan_id),
    INDEX idx_action_id (action_id),
    INDEX idx_plan_action (plan_id, action_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 2. t_training_action 新增 is_public
ALTER TABLE t_training_action
    ADD COLUMN IF NOT EXISTS is_public TINYINT DEFAULT 0 COMMENT '是否公共动作：0-私有，1-公共';

-- 旧数据兼容：将现有动作初始化为私有
UPDATE t_training_action SET is_public = 0 WHERE is_public IS NULL;

-- 3. t_training_record 新增 plan_action_id
ALTER TABLE t_training_record
    ADD COLUMN IF NOT EXISTS plan_action_id BIGINT NULL COMMENT '关联计划动作明细ID';

CREATE INDEX IF NOT EXISTS idx_plan_action_id ON t_training_record (plan_action_id);

-- 旧数据兼容：plan_action_id 保持 NULL，由应用层向后兼容

-- 4. t_training_plan 新增 version、snapshot_json
ALTER TABLE t_training_plan
    ADD COLUMN IF NOT EXISTS version INT DEFAULT 1 COMMENT '计划版本号',
    ADD COLUMN IF NOT EXISTS snapshot_json TEXT COMMENT '计划快照(JSON)';

UPDATE t_training_plan SET version = 1 WHERE version IS NULL;

-- 注意事项（人工处理）：
-- 1. 不要为旧计划自动生成 t_plan_action 明细
-- 2. 如果需要基于计划明细统计完成率，需人工补充或由用户重新编辑计划
-- 3. 公共动作的定义需由管理员明确，不要批量设置为公共
-- 4. plan_action_id 为空的旧记录将通过 plan_id+action_id 匹配
