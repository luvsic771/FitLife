package com.fitness.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.math.BigDecimal;
import java.util.Date;

@Data
@TableName("t_body_weight")
public class BodyWeight {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private BigDecimal weight;
    private Date recordDate;
    private Integer dateKnown;
    private Integer source;
    private String note;
    @TableLogic
    private Integer deleted;
    private Date createTime;
    private Date updateTime;
}
