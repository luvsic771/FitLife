package com.fitness.controller;

import com.fitness.dto.Result;
import com.fitness.entity.TrainingRecord;
import com.fitness.service.impl.TrainingRecordServiceImpl;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.annotation.RequestAttribute;

import javax.annotation.Resource;

/**
 * 训练记录控制器
 */
@RestController
@RequestMapping("/api/record")
public class TrainingRecordController {

    @Resource
    private TrainingRecordServiceImpl trainingRecordService;

    @PostMapping("/create")
    public Result<Object> addRecord(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody TrainingRecord record) {
        record.setUserId(currentUserId);
        // planId and scheduleId are optional - allow free training
        return trainingRecordService.addRecord(record);
    }

    @PutMapping("/update")
    public Result<Object> updateRecord(@RequestAttribute("currentUserId") Long currentUserId, @RequestBody TrainingRecord record) {
        record.setUserId(currentUserId);
        return trainingRecordService.updateRecord(record);
    }

    @DeleteMapping("/delete/{id}")
    public Result<Object> deleteRecord(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingRecordService.deleteRecord(currentUserId, id);
    }

    @GetMapping("/list/{planId}")
    public Result<Object> listRecords(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long planId) {
        return trainingRecordService.listRecords(currentUserId, planId);
    }

    @GetMapping("/range")
    public Result<Object> listRecordsByDateRange(@RequestAttribute("currentUserId") Long currentUserId,
                                                  @RequestParam String startDate,
                                                  @RequestParam String endDate) {
        return trainingRecordService.listRecordsByDateRange(currentUserId, startDate, endDate);
    }
}