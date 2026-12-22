package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.util.Date;

/**
 * 训练安排实体（阶段2扩展）
 */
@Data
@TableName("t_training_schedule")
public class TrainingSchedule {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String scheduleName;
    private String description;
    private String trainingGoal;
    private Date startDate;
    private Date endDate;
    private Integer periodWeeks;
    private Integer weeklyFrequency;
    /** 0未开始 1进行中 2已完成 3部分完成 4已跳过 */
    private Integer status;
    private Integer scheduleType;
    private Date scheduleDate;
    private Integer isArchived;
    private Integer legacyStatus;
    private Date completedAt;
    private Date skippedAt;
    private Date statusChangedAt;
    private Integer isPrimary;
    private Long sourceTemplateId;
    private Long sourceScheduleId;
    /** 是否提前结束 */
    private Integer earlyEnd;
    private Date earlyEndTime;
    private Date archivedTime;
    private String remark;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
