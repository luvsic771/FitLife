package com.fitness.module.template.controller;

import com.fitness.dto.Result;
import com.fitness.module.template.dto.GenerateScheduleDTO;
import com.fitness.module.template.dto.TemplateSaveDTO;
import com.fitness.module.template.service.ITrainingTemplateService;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.Map;

/**
 * 训练模板控制器（阶段1，新接口）
 * 统一前缀 /api/training-templates；旧 /api/templates 仅保留只读兼容。
 */
@RestController
@RequestMapping("/api/training-templates")
public class TrainingTemplateController {

    @Resource
    private ITrainingTemplateService trainingTemplateService;

    @GetMapping
    public Result<Object> list(@RequestAttribute("currentUserId") Long currentUserId,
                               @RequestParam(required = false) String type,
                               @RequestParam(required = false) String keyword) {
        return trainingTemplateService.listTemplates(currentUserId, type, keyword);
    }

    @GetMapping("/recommendations")
    public Result<Object> recommendations(@RequestAttribute("currentUserId") Long currentUserId,
                                          @RequestParam(required = false) String goal,
                                          @RequestParam(required = false) Integer experience,
                                          @RequestParam(required = false) String equipment,
                                          @RequestParam(required = false) Integer weeklyFrequency) {
        return trainingTemplateService.recommend(currentUserId, goal, experience, equipment, weeklyFrequency);
    }

    @GetMapping("/{id}")
    public Result<Object> detail(@RequestAttribute("currentUserId") Long currentUserId, @PathVariable Long id) {
        return trainingTemplateService.getTemplateDetail(currentUserId, id);
    }

    @PostMapping
    public Result<Object> create(@RequestAttribute("currentUserId") Long currentUserId,
                                 @RequestBody TemplateSaveDTO dto) {
        return trainingTemplateService.createTemplate(currentUserId, dto);
    }

    @PutMapping("/{id}")
    public Result<Object> update(@RequestAttribute("currentUserId") Long currentUserId,
                                 @PathVariable Long id,
                                 @RequestBody TemplateSaveDTO dto) {
        return trainingTemplateService.updateTemplate(currentUserId, id, dto);
    }

    @DeleteMapping("/{id}")
    public Result<Object> delete(@RequestAttribute("currentUserId") Long currentUserId,
                                 @PathVariable Long id) {
        return trainingTemplateService.deleteTemplate(currentUserId, id);
    }

    @PostMapping("/{id}/copy")
    public Result<Object> copy(@RequestAttribute("currentUserId") Long currentUserId,
                               @PathVariable Long id,
                               @RequestBody(required = false) Map<String, Object> body) {
        String name = body == null || body.get("name") == null ? null : String.valueOf(body.get("name"));
        return trainingTemplateService.copyTemplate(currentUserId, id, name);
    }

    @GetMapping("/{id}/items/{itemId}/replace-candidates")
    public Result<Object> replaceCandidates(@RequestAttribute("currentUserId") Long currentUserId,
                                            @PathVariable Long id,
                                            @PathVariable Long itemId) {
        return trainingTemplateService.replaceCandidates(currentUserId, id, itemId);
    }

    @PostMapping("/{id}/items/{itemId}/replace")
    public Result<Object> replaceItem(@RequestAttribute("currentUserId") Long currentUserId,
                                      @PathVariable Long id,
                                      @PathVariable Long itemId,
                                      @RequestBody Map<String, Object> body) {
        if (body == null || body.get("actionId") == null) {
            return Result.error(400, "目标动作ID不能为空");
        }
        Long targetActionId;
        try {
            targetActionId = Long.valueOf(String.valueOf(body.get("actionId")));
        } catch (NumberFormatException e) {
            return Result.error(400, "目标动作ID格式不正确");
        }
        return trainingTemplateService.replaceItem(currentUserId, id, itemId, targetActionId);
    }

    @PostMapping("/{id}/generate-schedule")
    public Result<Object> generateSchedule(@RequestAttribute("currentUserId") Long currentUserId,
                                           @PathVariable Long id,
                                           @RequestBody GenerateScheduleDTO dto) {
        return trainingTemplateService.generateSchedule(currentUserId, id, dto);
    }
}
