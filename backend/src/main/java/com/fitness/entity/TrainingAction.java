package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.util.Date;

/**
 * 训练动作实体
 */
@Data
@TableName("t_training_action")
public class TrainingAction {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String name;

    private String category;

    private String muscleGroup;

    private String equipment;

    private String description;

    private String videoUrl;

    private String imageUrl;

    private Integer isPublic;

    /** 0单侧 1双侧 2杠铃 3自重 */
    private Integer actionType;

    /** 0普通 1单侧哑铃 2双侧哑铃 3杠铃 4自重 */
    private Integer weightType;

    /** 1启用 0停用 */
    private Integer isActive;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}