package com.fitness.module.template.service;

import com.fitness.dto.Result;
import com.fitness.module.template.dto.GenerateScheduleDTO;
import com.fitness.module.template.dto.TemplateSaveDTO;

/**
 * 训练模板服务（阶段1）
 */
public interface ITrainingTemplateService {

    /** 模板列表：type=system/personal/all */
    Result<Object> listTemplates(Long userId, String type, String keyword);

    /** 模板详情（含动作明细） */
    Result<Object> getTemplateDetail(Long userId, Long id);

    /** 创建个人模板 */
    Result<Object> createTemplate(Long userId, TemplateSaveDTO dto);

    /** 编辑个人模板（整体替换动作明细） */
    Result<Object> updateTemplate(Long userId, Long id, TemplateSaveDTO dto);

    /** 逻辑删除个人模板（不影响已生成安排/历史记录） */
    Result<Object> deleteTemplate(Long userId, Long id);

    /** 复制模板（系统模板或本人模板）为个人副本 */
    Result<Object> copyTemplate(Long userId, Long id, String newName);

    /** 按目标/经验/器械/频率做规则推荐 */
    Result<Object> recommend(Long userId, String goal, Integer experience, String equipment, Integer weeklyFrequency);

    /** 动作替换候选（同目标肌群/类型/器械） */
    Result<Object> replaceCandidates(Long userId, Long templateId, Long itemId);

    /** 应用动作替换（仅个人模板） */
    Result<Object> replaceItem(Long userId, Long templateId, Long itemId, Long targetActionId);

    /** 从模板生成训练安排（schedule + schedule_item，事务） */
    Result<Object> generateSchedule(Long userId, Long templateId, GenerateScheduleDTO dto);
}
