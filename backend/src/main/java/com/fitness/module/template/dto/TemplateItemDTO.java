package com.fitness.module.template.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 模板动作明细 DTO（创建/编辑模板时提交）
 */
@Data
public class TemplateItemDTO {
    private Long actionId;
    private Integer trainingDay;
    private Integer plannedSets;
    private Integer plannedReps;
    private BigDecimal plannedWeight;
    private Integer sortOrder;
}
