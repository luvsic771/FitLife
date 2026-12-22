package com.fitness.dto;

import lombok.Data;

/**
 * 结束训练 DTO
 */
@Data
public class FinishSessionDTO {
    private String note;
    private Integer durationSeconds;
    private String endReason;
}
