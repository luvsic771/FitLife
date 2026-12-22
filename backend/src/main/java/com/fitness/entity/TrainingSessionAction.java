package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 训练会话动作实体（阶段2）
 */
@Data
@TableName("t_training_session_action")
public class TrainingSessionAction {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long sessionId;
    private Long actionId;
    private Long scheduleItemId;
    private Integer sortOrder;
    private Integer plannedSets;
    private Integer plannedReps;
    private BigDecimal plannedWeight;
    private Integer restSeconds;
    /** 0未开始 1进行中 2已完成 */
    private Integer status;
    private Integer isExtra;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
