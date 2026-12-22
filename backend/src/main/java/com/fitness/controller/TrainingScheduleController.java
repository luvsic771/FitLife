package com.fitness.controller;

import com.fitness.dto.Result;
import com.fitness.dto.ScheduleItemDTO;
import com.fitness.dto.ScheduleSaveDTO;
import com.fitness.service.impl.TrainingScheduleServiceImpl;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.Map;

/**
 * 训练安排控制器（阶段2）
 */
@RestController
@RequestMapping("/api/training-schedules")
public class TrainingScheduleController {

    @Resource
    private TrainingScheduleServiceImpl trainingScheduleService;

    @GetMapping
    public Result<Object> list(@RequestAttribute("currentUserId") Long currentUserId,
                               @RequestParam(required = false) Integer status,
                               @RequestParam(required = false) String keyword) {
        return trainingScheduleService.listSchedules(currentUserId, status, keyword);
    }

    @GetMapping("/calendar")
    public Result<Object> calendar(@RequestAttribute("currentUserId") Long currentUserId,
                                   @RequestParam(required = false) String startDate,
                                   @RequestParam(required = false) String endDate) {
        return trainingScheduleService.getCalendar(currentUserId, startDate, endDate);
    }

    @GetMapping("/today")
    public Result<Object> today(@RequestAttribute("currentUserId") Long currentUserId) {
        return trainingScheduleService.getToday(currentUserId);
    }

    @GetMapping("/{id}")
    public Result<Object> detail(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.getScheduleDetail(currentUserId, id);
    }

    @PostMapping
    public Result<Object> create(@RequestAttribute("currentUserId") Long currentUserId,
                                 @RequestBody ScheduleSaveDTO dto) {
        return trainingScheduleService.createSchedule(currentUserId, dto);
    }

    @PutMapping("/{id}")
    public Result<Object> update(@RequestAttribute("currentUserId") Long currentUserId,
                                 @PathVariable Long id,
                                 @RequestBody ScheduleSaveDTO dto) {
        return trainingScheduleService.updateSchedule(currentUserId, id, dto);
    }

    @DeleteMapping("/{id}")
    public Result<Object> delete(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.deleteSchedule(currentUserId, id);
    }

    @PostMapping("/{id}/reschedule")
    public Result<Object> reschedule(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id, @RequestBody java.util.Map<String,Object> body) {
        return trainingScheduleService.reschedule(currentUserId, id, body);
    }

    @PostMapping("/{id}/copy")
    public Result<Object> copy(@RequestAttribute("currentUserId") Long currentUserId,
                               @PathVariable Long id,
                               @RequestBody(required = false) Map<String, Object> body) {
        String name = body == null || body.get("name") == null ? null : String.valueOf(body.get("name"));
        return trainingScheduleService.copySchedule(currentUserId, id, name);
    }

    @PostMapping("/{id}/pause")
    public Result<Object> pause(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "pause");
    }

    @PostMapping("/{id}/resume")
    public Result<Object> resume(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "resume");
    }

    @PostMapping("/{id}/complete")
    public Result<Object> complete(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "complete");
    }

    @PostMapping("/{id}/archive")
    public Result<Object> archive(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "archive");
    }

    @GetMapping("/{id}/plan-sets")
    public Result<Object> planSets(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.getPlanSets(currentUserId, id);
    }

    @PostMapping("/{id}/plan-sets")
    public Result<Object> addPlanSet(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id, @RequestBody java.util.Map<String,Object> body) {
        return trainingScheduleService.addPlanSet(currentUserId, id, body);
    }

    @PutMapping("/{id}/plan-sets/order")
    public Result<Object> orderPlanSets(@RequestAttribute("currentUserId") Long currentUserId,
                                       @PathVariable Long id, @RequestBody java.util.Map<String,Object> body) {
        return trainingScheduleService.reorderPlanSets(currentUserId, id, body);
    }

    @PutMapping("/{id}/plan-sets/{planSetId}")
    public Result<Object> updatePlanSet(@RequestAttribute("currentUserId") Long currentUserId,
                                        @PathVariable Long id, @PathVariable Long planSetId,
                                        @RequestBody java.util.Map<String,Object> body) {
        return trainingScheduleService.updatePlanSet(currentUserId, id, planSetId, body);
    }

    @PostMapping("/{id}/plan-sets/{planSetId}/abandon")
    public Result<Object> abandonPlanSet(@RequestAttribute("currentUserId") Long currentUserId,
                                         @PathVariable Long id, @PathVariable Long planSetId) {
        return trainingScheduleService.abandonPlanSet(currentUserId, id, planSetId);
    }

    @PostMapping("/{id}/plan-sets/{planSetId}/remove")
    public Result<Object> removePlanSet(@RequestAttribute("currentUserId") Long currentUserId,
                                        @PathVariable Long id, @PathVariable Long planSetId) {
        return trainingScheduleService.removePlanSet(currentUserId, id, planSetId);
    }

    @PostMapping("/{id}/unarchive")
    public Result<Object> unarchive(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "unarchive");
    }

    @PostMapping("/{id}/skip")
    public Result<Object> skip(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "skip");
    }

    @PostMapping("/{id}/early-end")
    public Result<Object> earlyEnd(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingScheduleService.changeStatus(currentUserId, id, "early-end");
    }

    @PostMapping("/{id}/items")
    public Result<Object> addItem(@RequestAttribute("currentUserId") Long currentUserId,
                                  @PathVariable Long id,
                                  @RequestBody ScheduleItemDTO dto) {
        return trainingScheduleService.addItem(currentUserId, id, dto);
    }

    @PutMapping("/{id}/items/{itemId}")
    public Result<Object> updateItem(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id,
                                     @PathVariable Long itemId,
                                     @RequestBody ScheduleItemDTO dto) {
        return trainingScheduleService.updateItem(currentUserId, id, itemId, dto);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public Result<Object> deleteItem(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id,
                                     @PathVariable Long itemId) {
        return trainingScheduleService.deleteItem(currentUserId, id, itemId);
    }

    @PutMapping("/{id}/items/order")
    public Result<Object> reorderItems(@RequestAttribute("currentUserId") Long currentUserId,
                                       @PathVariable Long id,
                                       @RequestBody java.util.Map<String,Object> body) {
        return trainingScheduleService.reorderItems(currentUserId, id, body);
    }

    @GetMapping("/{id}/items-by-day")
    public Result<Object> getItemsByDay(@RequestAttribute("currentUserId") Long currentUserId,
                                        @PathVariable Long id,
                                        @RequestParam(required = false) Integer trainingDay) {
        return trainingScheduleService.getScheduleItemsByDay(currentUserId, id, trainingDay);
    }
}
