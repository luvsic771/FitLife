package com.fitness.controller;

import com.fitness.dto.Result;
import com.fitness.entity.Goal;
import com.fitness.service.impl.GoalServiceImpl;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestAttribute;

import javax.annotation.Resource;

/**
 * 健身目标控制器（阶段2：补齐归属校验）
 */
@RestController
@RequestMapping("/api/goal")
public class GoalController {

    @Resource
    private GoalServiceImpl goalService;

    @PostMapping("/create")
    public Result<Object> createGoal(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody Goal goal) {
        goal.setUserId(currentUserId);
        return goalService.createGoal(goal);
    }

    @PutMapping("/update")
    public Result<Object> updateGoal(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody Goal goal) {
        goal.setUserId(currentUserId);
        return goalService.updateGoal(goal);
    }

    @DeleteMapping("/delete/{id}")
    public Result<Object> deleteGoal(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return goalService.deleteGoal(currentUserId, id);
    }

    @GetMapping("/list")
    public Result<Object> listGoals(@RequestAttribute("currentUserId") Long currentUserId) {
        return goalService.listGoals(currentUserId);
    }

    @PutMapping("/classify/{id}")
    public Result<Object> classify(@RequestAttribute("currentUserId") Long currentUserId,
                                   @PathVariable Long id, @RequestBody Goal body) {
        return goalService.classify(currentUserId, id, body);
    }

    @PutMapping("/progress/{id}")
    public Result<Object> updateProgress(@RequestAttribute("currentUserId") Long currentUserId,
                                         @PathVariable Long id,
                                         @RequestParam Double currentValue) {
        return goalService.updateProgress(currentUserId, id, currentValue);
    }
}
