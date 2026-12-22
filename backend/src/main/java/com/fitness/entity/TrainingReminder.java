package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.util.Date;

@Data
@TableName("t_training_reminder")
public class TrainingReminder {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private Long scheduleId;
    private String title;
    private String content;
    private Date remindTime;
    private Integer priority;
    private Integer enabled;
    /** 0待处理 1完成 2关闭 */
    private Integer status;
    private Date lastNotifiedAt;
    private Date handledAt;
    @TableLogic
    private Integer deleted;
    private Date createTime;
    private Date updateTime;
}
