package com.fitness.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 安排动作 DTO（阶段2）
 */
@Data
public class ScheduleItemDTO {
    private Long id;
    private Long actionId;
    private Integer trainingDay;
    private Integer plannedSets;
    private Integer plannedReps;
    private BigDecimal plannedWeight;
    private Integer sortOrder;
    private Integer restSeconds;
}
