package com.fitness.module.template.dto;

import lombok.Data;

/**
 * 从模板生成训练安排 DTO
 */
@Data
public class GenerateScheduleDTO {
    private String name;
    private String description;
    /** yyyy-MM-dd */
    private String startDate;
    /** yyyy-MM-dd，可选；未传时按 periodWeeks 计算 */
    private String endDate;
    /** 1-4 周 */
    private Integer periodWeeks;
}
