package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.util.Date;

/**
 * 训练记录实体
 */
@Data
@TableName("t_training_record")
public class TrainingRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private Long planId;

    private Long actionId;

    private Long planActionId;

    private Long scheduleId;

    private Long scheduleItemId;

    private Long sessionId;

    /** 0历史聚合 1会话汇总 2手动/自由训练 */
    private Integer sourceType;

    private String scheduleNameSnapshot;

    private String actionNameSnapshot;

    private Integer weightType;

    private Integer completed;

    private Integer durationSeconds;

    private Date recordDate;

    private Integer sets;

    private Integer reps;

    private Double weight;

    private String note;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}