package com.fitness.controller;

import com.fitness.dto.FinishSessionDTO;
import com.fitness.dto.Result;
import com.fitness.dto.SetSaveDTO;
import com.fitness.dto.StartSessionDTO;
import com.fitness.service.impl.TrainingSessionServiceImpl;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;

/**
 * 训练会话控制器（阶段2）
 */
@RestController
@RequestMapping("/api/training-sessions")
public class TrainingSessionController {

    @Resource
    private TrainingSessionServiceImpl trainingSessionService;

    @PostMapping
    public Result<Object> start(@RequestAttribute("currentUserId") Long currentUserId,
                                @RequestBody StartSessionDTO dto) {
        return trainingSessionService.startSession(currentUserId, dto);
    }

    @GetMapping
    public Result<Object> list(@RequestAttribute("currentUserId") Long currentUserId,
                               @RequestParam(required = false) String startDate,
                               @RequestParam(required = false) String endDate,
                               @RequestParam(required = false) Integer status) {
        return trainingSessionService.listSessions(currentUserId, startDate, endDate, status);
    }

    @GetMapping("/active")
    public Result<Object> active(@RequestAttribute("currentUserId") Long currentUserId) {
        return trainingSessionService.getActiveSession(currentUserId);
    }

    @GetMapping("/{id}")
    public Result<Object> detail(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingSessionService.getSessionDetail(currentUserId, id);
    }

    @PostMapping("/{id}/sets")
    public Result<Object> addSet(@RequestAttribute("currentUserId") Long currentUserId,
                                 @PathVariable Long id,
                                 @RequestBody SetSaveDTO dto) {
        return trainingSessionService.saveSet(currentUserId, id, dto);
    }

    @PutMapping("/{id}/sets/{setId}")
    public Result<Object> updateSet(@RequestAttribute("currentUserId") Long currentUserId,
                                    @PathVariable Long id,
                                    @PathVariable Long setId,
                                    @RequestBody SetSaveDTO dto) {
        dto.setId(setId);
        return trainingSessionService.saveSet(currentUserId, id, dto);
    }

    @DeleteMapping("/{id}/sets/{setId}")
    public Result<Object> deleteSet(@RequestAttribute("currentUserId") Long currentUserId,
                                    @PathVariable Long id,
                                    @PathVariable Long setId) {
        return trainingSessionService.deleteSet(currentUserId, id, setId);
    }

    @PostMapping("/{id}/sets/{setId}/complete")
    public Result<Object> completeSet(@RequestAttribute("currentUserId") Long currentUserId,
                                      @PathVariable Long id, @PathVariable Long setId,
                                      @RequestBody com.fitness.dto.SetSaveDTO dto) {
        dto.setId(setId);
        dto.setCompleted(1);
        return trainingSessionService.saveSet(currentUserId, id, dto);
    }

    @PostMapping("/{id}/sets/{setId}/skip")
    public Result<Object> skipSet(@RequestAttribute("currentUserId") Long currentUserId,
                                  @PathVariable Long id, @PathVariable Long setId) {
        return trainingSessionService.skipSet(currentUserId, id, setId);
    }

    @PostMapping("/{id}/sets/{setId}/abandon")
    public Result<Object> abandonSet(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id, @PathVariable Long setId) {
        return trainingSessionService.abandonSet(currentUserId, id, setId);
    }

    @PatchMapping("/{id}/sets/{setId}/actual")
    public Result<Object> correctSet(@RequestAttribute("currentUserId") Long currentUserId,
                                     @PathVariable Long id, @PathVariable Long setId,
                                     @RequestBody java.util.Map<String, Object> body) {
        return trainingSessionService.correctSet(currentUserId, id, setId, body);
    }

    @GetMapping("/{id}/actions/{sessionActionId}/replace-candidates")
    public Result<Object> replaceCandidates(@RequestAttribute("currentUserId") Long currentUserId,
                                            @PathVariable Long id, @PathVariable Long sessionActionId) {
        return trainingSessionService.replaceCandidates(currentUserId, id, sessionActionId);
    }

    @PutMapping("/{id}/actions/{sessionActionId}/replace")
    public Result<Object> replaceAction(@RequestAttribute("currentUserId") Long currentUserId,
                                        @PathVariable Long id, @PathVariable Long sessionActionId,
                                        @RequestBody java.util.Map<String,Object> body) {
        Long newActionId = body.get("newActionId") == null ? null : Long.valueOf(String.valueOf(body.get("newActionId")));
        return trainingSessionService.replaceAction(currentUserId, id, sessionActionId, newActionId);
    }

    @PostMapping("/{id}/pause")
    public Result<Object> pause(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingSessionService.pauseSession(currentUserId, id);
    }

    @PostMapping("/{id}/resume")
    public Result<Object> resume(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingSessionService.resumeSession(currentUserId, id);
    }

    @PostMapping("/{id}/finish")
    public Result<Object> finish(@RequestAttribute("currentUserId") Long currentUserId,
                                 @PathVariable Long id,
                                 @RequestBody(required = false) FinishSessionDTO dto) {
        return trainingSessionService.finishSession(currentUserId, id, dto);
    }

    @PostMapping("/{id}/interrupt")
    public Result<Object> interrupt(@RequestAttribute("currentUserId") Long currentUserId,
                                    @PathVariable Long id,
                                    @RequestBody(required = false) FinishSessionDTO dto) {
        return trainingSessionService.interruptSession(currentUserId, id, dto);
    }
}
