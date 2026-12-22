package com.fitness.dto;

import lombok.Data;

import java.util.List;

/**
 * 开始训练 DTO
 */
@Data
public class StartSessionDTO {
    /** 关联安排，可为空（自由训练） */
    private Long scheduleId;
    /** yyyy-MM-dd，默认今天 */
    private String sessionDate;
    /** 安排中的训练日 1-7；不传则按日期星期或全部动作 */
    private Integer trainingDay;
    /** 自由训练动作 ID 列表（scheduleId 为空时必填） */
    private List<Long> actionIds;
    private String note;
}
