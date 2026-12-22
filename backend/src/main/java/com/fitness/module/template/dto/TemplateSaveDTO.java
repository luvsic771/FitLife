package com.fitness.module.template.dto;

import lombok.Data;

import java.util.List;

/**
 * 训练模板创建/编辑 DTO
 */
@Data
public class TemplateSaveDTO {
    private String name;
    private String description;
    private String trainingGoal;
    private Integer experienceLevel;
    private String equipment;
    private Integer weeklyFrequency;
    private Integer difficulty;
    private String difficultyReason;
    private List<TemplateItemDTO> items;
}
