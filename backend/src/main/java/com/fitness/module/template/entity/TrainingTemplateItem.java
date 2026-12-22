package com.fitness.module.template.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 训练模板动作明细实体（阶段1）
 */
@Data
@TableName("t_training_template_item")
public class TrainingTemplateItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long templateId;

    private Long actionId;

    private String actionNameSnapshot;

    /** 1-7 周内训练日 */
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
