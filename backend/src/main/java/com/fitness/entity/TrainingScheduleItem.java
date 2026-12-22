package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 训练安排动作明细（阶段2扩展）
 */
@Data
@TableName("t_training_schedule_item")
public class TrainingScheduleItem {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long scheduleId;
    private Long actionId;
    private String actionNameSnapshot;
    private Integer trainingDay;
    private Integer plannedSets;
    private Integer plannedReps;
    private BigDecimal plannedWeight;
    private Integer sortOrder;
    private Integer comboType;
    private Long comboGroupId;
    private Integer restSeconds;
    private String comboConfigJson;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
