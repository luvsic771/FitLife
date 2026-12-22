package com.fitness.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 训练安排保存 DTO（阶段2）
 */
@Data
public class ScheduleSaveDTO {
    private String scheduleName;
    private String description;
    private String trainingGoal;
    private String scheduleDate;
    private String startDate;
    private String endDate;
    private Integer periodWeeks;
    private Integer weeklyFrequency;
    private Integer status;
    private Integer isPrimary;
    private String remark;
    private List<ScheduleItemDTO> items;
}
