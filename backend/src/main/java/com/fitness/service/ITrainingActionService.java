package com.fitness.service;

import com.fitness.entity.TrainingAction;
import com.fitness.dto.Result;

public interface ITrainingActionService {

    Result<Object> addAction(TrainingAction action);

    Result<Object> updateAction(TrainingAction action);

    Result<Object> deleteAction(Long userId, Long id);

    Result<Object> listActions(Long userId);

    Result<Object> searchActions(Long userId, String keyword);
}