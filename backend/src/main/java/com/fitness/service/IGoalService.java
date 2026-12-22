package com.fitness.service;

import com.fitness.entity.Goal;
import com.fitness.dto.Result;

public interface IGoalService {

    Result<Object> createGoal(Goal goal);

    Result<Object> updateGoal(Goal goal);

    Result<Object> deleteGoal(Long userId, Long id);

    Result<Object> listGoals(Long userId);

    Result<Object> updateProgress(Long userId, Long id, Double currentValue);
}
