package com.fitness.controller;

import com.fitness.dto.Result;
import com.fitness.entity.TrainingAction;
import com.fitness.service.impl.TrainingActionServiceImpl;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestAttribute;

import javax.annotation.Resource;

/**
 * 训练动作控制器
 */
@RestController
@RequestMapping("/api/action")
public class TrainingActionController {

    @Resource
    private TrainingActionServiceImpl trainingActionService;

    @PostMapping("/create")
    public Result<Object> addAction(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody TrainingAction action) {
        action.setUserId(currentUserId);
        return trainingActionService.addAction(action);
    }

    @PutMapping("/update")
    public Result<Object> updateAction(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody TrainingAction action) {
        action.setUserId(currentUserId);
        if (action.getId() == null) {
            return Result.error(400, "动作ID不能为空");
        }
        return trainingActionService.updateAction(action);
    }

    @PutMapping("/update/{id}")
    public Result<Object> updateActionById(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id, @RequestBody TrainingAction action) {
        action.setId(id);
        action.setUserId(currentUserId);
        return trainingActionService.updateAction(action);
    }

    @DeleteMapping("/delete/{id}")
    public Result<Object> deleteAction(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingActionService.deleteAction(currentUserId, id);
    }

    @GetMapping("/list")
    public Result<Object> listActions(@RequestAttribute("currentUserId") Long currentUserId) {
        return trainingActionService.listActions(currentUserId);
    }

    @GetMapping("/search")
    public Result<Object> searchActions(@RequestAttribute("currentUserId") Long currentUserId,
                                       @RequestParam(value = "keyword", required = false) String keyword,
                                       @RequestParam(value = "name", required = false) String name,
                                       @RequestParam(value = "category", required = false) String category,
                                       @RequestParam(value = "muscleGroup", required = false) String muscleGroup,
                                       @RequestParam(value = "equipment", required = false) String equipment) {
        String q = keyword;
        if (q == null || q.trim().isEmpty()) {
            if (name != null && !name.trim().isEmpty()) q = name;
            else if (category != null && !category.trim().isEmpty()) q = category;
            else if (muscleGroup != null && !muscleGroup.trim().isEmpty()) q = muscleGroup;
            else if (equipment != null && !equipment.trim().isEmpty()) q = equipment;
        }
        return trainingActionService.searchActions(currentUserId, q);
    }
}