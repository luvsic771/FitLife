package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fitness.utils.DateUtil;
import lombok.Data;

import java.util.Date;

/**
 * 用户实体
 */
@Data
@TableName("t_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String nickname;

    private String avatar;

    private Integer gender;

    private Double height;

    private Double weight;

    private Integer age;

    private String phone;

    private String email;
    private String trainingGoal;
    private String experienceLevel;
    private String availableEquipment;
    private Integer weeklyFrequency;
    private Integer reminderEnabled;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}