package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Date;

/**
 * 训练会话实体（阶段2）
 */
@Data
@TableName("t_training_session")
public class TrainingSession {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Date sessionDate;
    private Long scheduleId;
    private Date startTime;
    private Date endTime;
    private Integer durationSeconds;
    private Integer paused;
    private Integer pausedSeconds;
    /** 本次暂停开始时间（用于累计暂停秒数） */
    private Date pauseStartTime;
    /** 0进行中 1已完成 2已中断 3已暂停 */
    private Integer status;
    private Integer totalSeconds;
    private Integer restSeconds;
    private String note;
    private String endReason;

    @TableLogic
    private Integer deleted;

    @TableField(fill = FieldFill.INSERT)
    private Date createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Date updateTime;
}
