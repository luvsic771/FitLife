-- 个人健身管理系统最终数据库初始化脚本
-- 创建时间: 2026-10-31
-- 数据库版本: MySQL 5.6.21
-- 说明：本脚本用于全新初始化 fitness_management 数据库，不包含 DROP TABLE 等删除操作

CREATE DATABASE IF NOT EXISTS fitness_management DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE fitness_management;

-- 用户表
CREATE TABLE IF NOT EXISTS t_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    nickname VARCHAR(50),
    avatar VARCHAR(255),
    gender TINYINT DEFAULT 0,
    height DECIMAL(5,2),
    weight DECIMAL(5,2),
    age INT,
    phone VARCHAR(20),
    email VARCHAR(100),
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 训练动作表
CREATE TABLE IF NOT EXISTS t_training_action (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    category VARCHAR(50),
    muscle_group VARCHAR(50),
    equipment VARCHAR(50),
    description TEXT,
    video_url VARCHAR(255),
    image_url VARCHAR(255),
    is_public TINYINT DEFAULT 0 COMMENT '是否公共动作：0-私有，1-公共',
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id),
    INDEX idx_name (name),
    INDEX idx_is_public (is_public)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 训练计划表
CREATE TABLE IF NOT EXISTS t_training_plan (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    description TEXT,
    goal VARCHAR(100),
    duration_weeks INT,
    status TINYINT DEFAULT 0,
    version INT DEFAULT 1 COMMENT '计划版本号',
    snapshot_json TEXT COMMENT '计划快照(JSON)',
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 计划动作明细表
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

-- 训练记录表
CREATE TABLE IF NOT EXISTS t_training_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    plan_id BIGINT NOT NULL,
    action_id BIGINT NOT NULL,
    plan_action_id BIGINT NULL COMMENT '关联计划动作明细ID',
    record_date DATETIME DEFAULT CURRENT_TIMESTAMP,
    sets INT,
    reps INT,
    weight DECIMAL(6,2),
    note TEXT,
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id),
    INDEX idx_plan_id (plan_id),
    INDEX idx_action_id (action_id),
    INDEX idx_plan_action_id (plan_action_id),
    INDEX idx_record_date (record_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 健身目标表
CREATE TABLE IF NOT EXISTS t_goal (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(100) NOT NULL,
    description TEXT,
    type VARCHAR(50),
    target_value DECIMAL(10,2),
    current_value DECIMAL(10,2) DEFAULT 0,
    deadline DATE,
    status TINYINT DEFAULT 0,
    deleted TINYINT DEFAULT 0,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_user_id (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
