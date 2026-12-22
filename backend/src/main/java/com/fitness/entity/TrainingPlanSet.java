package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.Date;

@Data
@TableName("t_training_plan_set")
public class TrainingPlanSet {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long scheduleId;
    private Long scheduleItemId;
    private Integer setNo;
    private BigDecimal plannedWeight;
    private Integer plannedReps;
    /** 0待执行 1有效完成 2永久放弃 */
    private Integer status;
    private Long effectiveSetRecordId;
    private Date abandonedAt;
    private Integer isRemoved;
    private Date removedAt;
    private Date createTime;
    private Date updateTime;
}
