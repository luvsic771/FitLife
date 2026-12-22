package com.fitness.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 逐组保存 DTO
 */
@Data
public class SetSaveDTO {
    private Long id;
    private Long sessionActionId;
    private Long actionId;
    private Integer setIndex;
    private BigDecimal plannedWeight;
    private Integer plannedReps;
    private BigDecimal actualWeight;
    private Integer actualReps;
    private Integer weightType;
    private Integer completed;
    private Integer restSeconds;
    private String note;
}
