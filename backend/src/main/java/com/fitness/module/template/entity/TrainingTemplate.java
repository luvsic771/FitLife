package com.fitness.module.template.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.util.Date;

/**
 * 训练模板实体（阶段1）
 */
@Data
@TableName("t_training_template")
public class TrainingTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 个人模板归属；系统模板为 NULL */
    private Long userId;

    /** 1=系统预设 2=个人 */
    private Integer templateType;

    private String name;

    private String description;

    private String trainingGoal;

    /** 1初学者 2中级 3高级 */
    private Integer experienceLevel;

    private String equipment;

    private Integer weeklyFrequency;

    /** 1轻松 2适中 3较高 */
    private Integer difficulty;

    private String difficultyReason;

    private Long sourceTemplateId;

    private Integer isSystem;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
