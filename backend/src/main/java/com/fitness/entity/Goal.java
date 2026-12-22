package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.util.Date;

/**
 * 健身目标实体
 */
@Data
@TableName("t_goal")
public class Goal {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    private String description;

    private String type;

    private Double targetValue;

    private Double currentValue;

    private Date deadline;

    private Integer status;
    private Integer goalType;
    private Long actionId;
    private Double startValue;
    private Integer targetSessions;
    private Integer periodType;
    private String legacyType;
    private Date lastCalculatedAt;
    private Date achievedAt;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}