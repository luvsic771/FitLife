package com.fitness.service;

import com.fitness.entity.TrainingRecord;
import com.fitness.dto.Result;

public interface ITrainingRecordService {

    Result<Object> addRecord(TrainingRecord record);

    Result<Object> updateRecord(TrainingRecord record);

    Result<Object> deleteRecord(Long userId, Long id);

    Result<Object> listRecords(Long userId, Long planId);

    Result<Object> listRecordsByDateRange(Long userId, String startDate, String endDate);
}