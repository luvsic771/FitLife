package com.fitness.service;

import com.fitness.dto.Result;
import com.fitness.dto.ScheduleItemDTO;
import com.fitness.dto.ScheduleSaveDTO;

/**
 * 训练安排服务（阶段2）
 */
public interface ITrainingScheduleService {
    Result<Object> listSchedules(Long userId, Integer status, String keyword);

    Result<Object> getScheduleDetail(Long userId, Long id);

    Result<Object> createSchedule(Long userId, ScheduleSaveDTO dto);

    Result<Object> updateSchedule(Long userId, Long id, ScheduleSaveDTO dto);

    Result<Object> deleteSchedule(Long userId, Long id);

    Result<Object> copySchedule(Long userId, Long id, String newName);

    Result<Object> changeStatus(Long userId, Long id, String action);

    Result<Object> addItem(Long userId, Long scheduleId, ScheduleItemDTO dto);

    Result<Object> updateItem(Long userId, Long scheduleId, Long itemId, ScheduleItemDTO dto);

    Result<Object> deleteItem(Long userId, Long scheduleId, Long itemId);

    Result<Object> getScheduleItemsByDay(Long userId, Long scheduleId, Integer trainingDay);

    Result<Object> getCalendar(Long userId, String startDate, String endDate);

    Result<Object> getToday(Long userId);
}
