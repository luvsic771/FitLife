package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 逐组训练记录实体（阶段2）
 */
@Data
@TableName("t_training_set_record")
public class TrainingSetRecord {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long sessionId;
    private Long sessionActionId;
    private Long actionId;
    private Long scheduleId;
    private Long scheduleItemId;
    private Integer setIndex;
    private BigDecimal plannedWeight;
    private Integer plannedReps;
    private BigDecimal actualWeight;
    private Integer actualReps;
    private Integer weightType;
    private Integer completed;
    private Date completedTime;
    private Long planSetId;
    private Integer attemptNo;
    private Integer skipped;
    private Integer actualRestSeconds;
    private Date correctedAt;
    private Integer correctionCount;
    private Integer version;
    private Integer restSeconds;
    private String note;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
