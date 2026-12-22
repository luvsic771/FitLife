package com.fitness.module.template.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingAction;
import com.fitness.entity.TrainingSchedule;
import com.fitness.entity.TrainingScheduleItem;
import com.fitness.mapper.TrainingActionMapper;
import com.fitness.mapper.TrainingScheduleItemMapper;
import com.fitness.mapper.TrainingScheduleMapper;
import com.fitness.module.template.dto.GenerateScheduleDTO;
import com.fitness.module.template.dto.TemplateItemDTO;
import com.fitness.module.template.dto.TemplateSaveDTO;
import com.fitness.module.template.entity.TrainingTemplate;
import com.fitness.module.template.entity.TrainingTemplateItem;
import com.fitness.module.template.mapper.TrainingTemplateItemMapper;
import com.fitness.module.template.mapper.TrainingTemplateMapper;
import com.fitness.module.template.service.ITrainingTemplateService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.Assert;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 训练模板服务实现（阶段1）
 */
@Service
public class TrainingTemplateServiceImpl implements ITrainingTemplateService {

    private static final int TYPE_SYSTEM = 1;
    private static final int TYPE_PERSONAL = 2;

    @Resource
    private TrainingTemplateMapper trainingTemplateMapper;
    @Resource
    private TrainingTemplateItemMapper trainingTemplateItemMapper;
    @Resource
    private TrainingActionMapper trainingActionMapper;
    @Resource
    private TrainingScheduleMapper trainingScheduleMapper;
    @Resource
    private TrainingScheduleItemMapper trainingScheduleItemMapper;

    // ------------------------------------------------------------ 列表 / 详情

    @Override
    public Result<Object> listTemplates(Long userId, String type, String keyword) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<TrainingTemplate> wrapper = new QueryWrapper<>();
        wrapper.eq("deleted", 0);
        if ("system".equalsIgnoreCase(type)) {
            wrapper.eq("template_type", TYPE_SYSTEM);
        } else if ("personal".equalsIgnoreCase(type)) {
            wrapper.eq("template_type", TYPE_PERSONAL).eq("user_id", userId);
        } else {
            wrapper.and(w -> w.eq("template_type", TYPE_SYSTEM)
                    .or(x -> x.eq("template_type", TYPE_PERSONAL).eq("user_id", userId)));
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.and(w -> w.like("name", keyword.trim()).or().like("description", keyword.trim()));
        }
        wrapper.orderByAsc("template_type").orderByDesc("id");
        List<TrainingTemplate> templates = trainingTemplateMapper.selectList(wrapper);
        List<Long> ids = templates.stream().map(TrainingTemplate::getId).collect(Collectors.toList());
        Map<Long, List<TrainingTemplateItem>> itemMap = loadItemsByTemplateIds(ids);
        Map<Long, TrainingAction> actionMap = loadActionsForItems(itemMap.values().stream()
                .flatMap(List::stream).collect(Collectors.toList()));

        List<Map<String, Object>> result = new ArrayList<>();
        for (TrainingTemplate t : templates) {
            List<TrainingTemplateItem> items = itemMap.getOrDefault(t.getId(), Collections.emptyList());
            result.add(buildSummary(t, items, actionMap));
        }
        return Result.success(result);
    }

    @Override
    public Result<Object> getTemplateDetail(Long userId, Long id) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(id, "模板ID不能为空");
        TrainingTemplate template = trainingTemplateMapper.selectById(id);
        if (template == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (!isVisible(template, userId)) {
            return Result.error(403, "无权限查看该训练模板");
        }
        List<TrainingTemplateItem> items = loadItems(id);
        Map<Long, TrainingAction> actionMap = loadActionsForItems(items);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("template", buildSummary(template, items, actionMap));
        List<Map<String, Object>> itemViews = new ArrayList<>();
        for (TrainingTemplateItem item : items) {
            itemViews.add(buildItemView(item, actionMap.get(item.getActionId())));
        }
        data.put("items", itemViews);
        return Result.success(data);
    }

    // ------------------------------------------------------------ 个人模板 CRUD

    @Override
    @Transactional
    public Result<Object> createTemplate(Long userId, TemplateSaveDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(dto, "模板内容不能为空");
        String error = validateTemplateBasic(dto);
        if (error != null) {
            return Result.error(400, error);
        }
        List<TrainingTemplateItem> items = new ArrayList<>();
        String itemError = buildItems(userId, dto.getItems(), items);
        if (itemError != null) {
            return Result.error(400, itemError);
        }

        TrainingTemplate template = new TrainingTemplate();
        template.setUserId(userId);
        template.setTemplateType(TYPE_PERSONAL);
        template.setIsSystem(0);
        applyBasicFields(template, dto);
        template.setSourceTemplateId(null);
        trainingTemplateMapper.insert(template);

        for (TrainingTemplateItem item : items) {
            item.setTemplateId(template.getId());
            trainingTemplateItemMapper.insert(item);
        }
        return Result.success(buildSummary(template, items, loadActionsForItems(items)));
    }

    @Override
    @Transactional
    public Result<Object> updateTemplate(Long userId, Long id, TemplateSaveDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(id, "模板ID不能为空");
        Assert.notNull(dto, "模板内容不能为空");
        TrainingTemplate existing = trainingTemplateMapper.selectById(id);
        if (existing == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (existing.getTemplateType() != null && existing.getTemplateType() == TYPE_SYSTEM) {
            return Result.error(403, "系统预设模板不可直接修改，请先复制为个人模板");
        }
        if (!userId.equals(existing.getUserId())) {
            return Result.error(403, "无权限修改该训练模板");
        }
        String error = validateTemplateBasic(dto);
        if (error != null) {
            return Result.error(400, error);
        }
        List<TrainingTemplateItem> items = new ArrayList<>();
        String itemError = buildItems(userId, dto.getItems(), items);
        if (itemError != null) {
            return Result.error(400, itemError);
        }

        applyBasicFields(existing, dto);
        trainingTemplateMapper.updateById(existing);
        // 逻辑删除旧明细后插入新明细（事务）
        trainingTemplateItemMapper.delete(new QueryWrapper<TrainingTemplateItem>()
                .eq("template_id", existing.getId()));
        for (TrainingTemplateItem item : items) {
            item.setTemplateId(existing.getId());
            trainingTemplateItemMapper.insert(item);
        }
        return Result.success(buildSummary(existing, items, loadActionsForItems(items)));
    }

    @Override
    @Transactional
    public Result<Object> deleteTemplate(Long userId, Long id) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(id, "模板ID不能为空");
        TrainingTemplate existing = trainingTemplateMapper.selectById(id);
        if (existing == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (existing.getTemplateType() != null && existing.getTemplateType() == TYPE_SYSTEM) {
            return Result.error(403, "系统预设模板不可删除");
        }
        if (!userId.equals(existing.getUserId())) {
            return Result.error(403, "无权限删除该训练模板");
        }
        // 逻辑删除模板与明细；不级联删除训练安排或历史记录
        trainingTemplateItemMapper.delete(new QueryWrapper<TrainingTemplateItem>()
                .eq("template_id", existing.getId()));
        trainingTemplateMapper.deleteById(existing.getId());
        return Result.success();
    }

    @Override
    @Transactional
    public Result<Object> copyTemplate(Long userId, Long id, String newName) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(id, "模板ID不能为空");
        TrainingTemplate source = trainingTemplateMapper.selectById(id);
        if (source == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (!isVisible(source, userId)) {
            return Result.error(403, "无权限复制该训练模板");
        }
        String name = (newName == null || newName.trim().isEmpty())
                ? source.getName() + "（副本）" : newName.trim();
        if (name.length() > 100) {
            name = name.substring(0, 100);
        }
        TrainingTemplate copy = new TrainingTemplate();
        copy.setUserId(userId);
        copy.setTemplateType(TYPE_PERSONAL);
        copy.setIsSystem(0);
        copy.setSourceTemplateId(source.getId());
        copy.setName(name);
        copy.setDescription(source.getDescription());
        copy.setTrainingGoal(source.getTrainingGoal());
        copy.setExperienceLevel(source.getExperienceLevel());
        copy.setEquipment(source.getEquipment());
        copy.setWeeklyFrequency(source.getWeeklyFrequency());
        copy.setDifficulty(source.getDifficulty());
        copy.setDifficultyReason(source.getDifficultyReason());
        trainingTemplateMapper.insert(copy);

        List<TrainingTemplateItem> sourceItems = loadItems(source.getId());
        for (TrainingTemplateItem src : sourceItems) {
            TrainingTemplateItem item = new TrainingTemplateItem();
            item.setTemplateId(copy.getId());
            item.setActionId(src.getActionId());
            item.setActionNameSnapshot(src.getActionNameSnapshot());
            item.setTrainingDay(src.getTrainingDay());
            item.setPlannedSets(src.getPlannedSets());
            item.setPlannedReps(src.getPlannedReps());
            item.setPlannedWeight(src.getPlannedWeight());
            item.setSortOrder(src.getSortOrder());
            item.setComboType(src.getComboType());
            item.setComboGroupId(src.getComboGroupId());
            item.setRestSeconds(src.getRestSeconds());
            item.setComboConfigJson(src.getComboConfigJson());
            trainingTemplateItemMapper.insert(item);
        }
        return Result.success(buildSummary(copy, loadItems(copy.getId()), null));
    }

    // ------------------------------------------------------------ 推荐

    @Override
    public Result<Object> recommend(Long userId, String goal, Integer experience, String equipment, Integer weeklyFrequency) {
        Assert.notNull(userId, "用户ID不能为空");
        String reqGoal = (goal == null || goal.trim().isEmpty()) ? "增肌" : goal.trim();
        int reqExp = experience == null ? 1 : experience;
        int reqFreq = weeklyFrequency == null ? 3 : weeklyFrequency;
        Set<String> reqEquip = splitEquipment(equipment);

        QueryWrapper<TrainingTemplate> wrapper = new QueryWrapper<>();
        wrapper.eq("deleted", 0);
        wrapper.and(w -> w.eq("template_type", TYPE_SYSTEM)
                .or(x -> x.eq("template_type", TYPE_PERSONAL).eq("user_id", userId)));
        List<TrainingTemplate> templates = trainingTemplateMapper.selectList(wrapper);

        List<Map<String, Object>> scored = new ArrayList<>();
        for (TrainingTemplate t : templates) {
            int score = 0;
            List<String> reasons = new ArrayList<>();
            Map<String, Object> matched = new LinkedHashMap<>();

            boolean goalMatch = reqGoal.equals(t.getTrainingGoal());
            matched.put("goal", goalMatch);
            if (goalMatch) {
                score += 3;
                reasons.add("训练目标匹配：" + reqGoal);
            } else {
                reasons.add("训练目标为 " + safe(t.getTrainingGoal()) + "，与目标 " + reqGoal + " 不完全一致");
            }

            int exp = t.getExperienceLevel() == null ? 1 : t.getExperienceLevel();
            if (exp <= reqExp) {
                score += 2;
                matched.put("experience", true);
                reasons.add("难度适合当前经验：" + experienceLabel(reqExp) + "（模板面向" + experienceLabel(exp) + "）");
            } else if (exp == reqExp + 1) {
                score += 1;
                matched.put("experience", false);
                reasons.add("模板难度略高于当前经验（" + experienceLabel(exp) + "），可作为进阶选择");
            } else {
                score -= 1;
                matched.put("experience", false);
                reasons.add("模板面向" + experienceLabel(exp) + "，明显高于当前经验");
            }

            Set<String> tplEquip = splitEquipment(t.getEquipment());
            if (reqEquip.isEmpty()) {
                matched.put("equipment", true);
                reasons.add("未提供器械条件，按模板完整性排序");
            } else {
                Set<String> intersection = new HashSet<>(tplEquip);
                intersection.retainAll(reqEquip);
                if (intersection.containsAll(tplEquip) && !tplEquip.isEmpty()) {
                    score += 2;
                    matched.put("equipment", true);
                    reasons.add("所需器械均可用：" + String.join("、", tplEquip));
                } else if (!intersection.isEmpty()) {
                    score += 1;
                    matched.put("equipment", false);
                    reasons.add("部分器械可用：" + String.join("、", intersection));
                } else {
                    score -= 2;
                    matched.put("equipment", false);
                    reasons.add("所需器械与可用条件不匹配");
                }
            }

            int freq = t.getWeeklyFrequency() == null ? 3 : t.getWeeklyFrequency();
            int diff = Math.abs(freq - reqFreq);
            matched.put("frequency", diff == 0);
            if (diff == 0) {
                score += 2;
                reasons.add("训练频率正好匹配：" + freq + "天/周");
            } else if (diff == 1) {
                score += 1;
                reasons.add("训练频率接近：" + freq + "天/周（目标" + reqFreq + "天/周）");
            } else {
                score -= 1;
                reasons.add("训练频率差异较大：" + freq + "天/周（目标" + reqFreq + "天/周）");
            }

            List<TrainingTemplateItem> items = loadItems(t.getId());
            Map<String, Object> summary = buildSummary(t, items, null);
            summary.put("score", score);
            summary.put("reasons", reasons);
            summary.put("matched", matched);
            scored.add(summary);
        }
        scored.sort((a, b) -> Integer.compare((Integer) b.get("score"), (Integer) a.get("score")));
        return Result.success(scored);
    }

    // ------------------------------------------------------------ 动作替换

    @Override
    public Result<Object> replaceCandidates(Long userId, Long templateId, Long itemId) {
        Assert.notNull(userId, "用户ID不能为空");
        Result<Object> editable = requireEditablePersonal(userId, templateId);
        if (editable != null) {
            return editable;
        }
        TrainingTemplateItem item = trainingTemplateItemMapper.selectById(itemId);
        if (item == null || !templateId.equals(item.getTemplateId())) {
            return Result.error(404, "模板动作不存在");
        }
        TrainingAction current = trainingActionMapper.selectById(item.getActionId());
        if (current == null) {
            return Result.error(409, "原动作已不存在，请直接编辑模板动作");
        }

        QueryWrapper<TrainingAction> wrapper = visibleActiveActions(userId);
        wrapper.eq("muscle_group", current.getMuscleGroup());
        wrapper.ne("id", current.getId());
        wrapper.last("LIMIT 20");
        List<TrainingAction> candidates = trainingActionMapper.selectList(wrapper);

        List<Map<String, Object>> views = new ArrayList<>();
        if (!candidates.isEmpty()) {
            for (TrainingAction a : candidates) {
                views.add(buildCandidate(a, current, "同目标肌群：" + safe(current.getMuscleGroup())));
            }
        } else {
            QueryWrapper<TrainingAction> fallback = visibleActiveActions(userId);
            if (current.getCategory() != null) {
                fallback.eq("category", current.getCategory());
            }
            fallback.ne("id", current.getId());
            fallback.last("LIMIT 20");
            for (TrainingAction a : trainingActionMapper.selectList(fallback)) {
                views.add(buildCandidate(a, current, "同动作分类：" + safe(current.getCategory())));
            }
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("currentAction", actionView(current));
        data.put("candidates", views);
        if (views.isEmpty()) {
            data.put("hint", "未找到合适的替换动作，可直接编辑模板或先新增动作");
        }
        return Result.success(data);
    }

    @Override
    @Transactional
    public Result<Object> replaceItem(Long userId, Long templateId, Long itemId, Long targetActionId) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(targetActionId, "目标动作ID不能为空");
        Result<Object> editable = requireEditablePersonal(userId, templateId);
        if (editable != null) {
            return editable;
        }
        TrainingTemplateItem item = trainingTemplateItemMapper.selectById(itemId);
        if (item == null || !templateId.equals(item.getTemplateId())) {
            return Result.error(404, "模板动作不存在");
        }
        TrainingAction target = trainingActionMapper.selectById(targetActionId);
        if (target == null || Integer.valueOf(1).equals(target.getDeleted())) {
            return Result.error(404, "目标动作不存在");
        }
        if (!isActionVisible(target, userId)) {
            return Result.error(403, "无权限使用该动作");
        }
        if (target.getIsActive() != null && target.getIsActive() == 0) {
            return Result.error(409, "目标动作已停用");
        }
        item.setActionId(target.getId());
        item.setActionNameSnapshot(target.getName());
        trainingTemplateItemMapper.updateById(item);
        return Result.success(buildItemView(item, target));
    }

    // ------------------------------------------------------------ 模板生成安排

    @Override
    @Transactional
    public Result<Object> generateSchedule(Long userId, Long templateId, GenerateScheduleDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(templateId, "模板ID不能为空");
        Assert.notNull(dto, "生成参数不能为空");
        TrainingTemplate template = trainingTemplateMapper.selectById(templateId);
        if (template == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (!isVisible(template, userId)) {
            return Result.error(403, "无权限使用该训练模板");
        }
        List<TrainingTemplateItem> items = loadItems(templateId);
        if (items.isEmpty()) {
            return Result.error(409, "模板没有动作明细，无法生成训练安排");
        }

        // 动作映射校验：任一动作不存在/停用/不可见则整体失败，不产生残缺安排
        List<String> missing = new ArrayList<>();
        Map<Long, TrainingAction> actionMap = new HashMap<>();
        for (TrainingTemplateItem item : items) {
            TrainingAction action = trainingActionMapper.selectById(item.getActionId());
            if (action == null || Integer.valueOf(1).equals(action.getDeleted())
                    || (action.getIsActive() != null && action.getIsActive() == 0)
                    || !isActionVisible(action, userId)) {
                missing.add(item.getActionNameSnapshot() != null
                        ? item.getActionNameSnapshot() : ("动作ID " + item.getActionId()));
            } else {
                actionMap.put(action.getId(), action);
            }
        }
        if (!missing.isEmpty()) {
            return Result.error(409, "模板动作映射失败，请修正后再试：" + String.join("、", missing));
        }

        int periodWeeks = dto.getPeriodWeeks() == null ? 1 : dto.getPeriodWeeks();
        if (periodWeeks < 1 || periodWeeks > 4) {
            return Result.error(400, "训练周期必须为 1-4 周");
        }
        Date startDate;
        Date endDate;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setLenient(false);
            startDate = sdf.parse(dto.getStartDate());
            if (dto.getEndDate() != null && !dto.getEndDate().trim().isEmpty()) {
                endDate = sdf.parse(dto.getEndDate());
            } else {
                Calendar cal = Calendar.getInstance();
                cal.setTime(startDate);
                cal.add(Calendar.DAY_OF_YEAR, periodWeeks * 7 - 1);
                endDate = cal.getTime();
            }
        } catch (Exception e) {
            return Result.error(400, "日期格式不正确，应为 yyyy-MM-dd");
        }
        if (endDate.before(startDate)) {
            return Result.error(400, "结束日期不能早于开始日期");
        }

        String scheduleName = dto.getName() == null || dto.getName().trim().isEmpty()
                ? template.getName() : dto.getName().trim();
        if (scheduleName.length() > 100) {
            return Result.error(400, "安排名称不能超过 100 个字符");
        }
        String description = dto.getDescription();
        if (description == null || description.trim().isEmpty()) {
            description = template.getDescription();
        }
        if (description != null && description.length() > 500) {
            description = description.substring(0, 500);
        }

        // 重复提交保护：同一用户、同名、同起止日期的安排视为重复提交
        QueryWrapper<TrainingSchedule> duplicate = new QueryWrapper<>();
        duplicate.eq("user_id", userId)
                .eq("schedule_name", scheduleName)
                .eq("start_date", startDate)
                .eq("end_date", endDate);
        if (trainingScheduleMapper.selectCount(duplicate) > 0) {
            return Result.error(409, "已存在同名同周期的训练安排，请勿重复提交");
        }

        TrainingSchedule schedule = new TrainingSchedule();
        schedule.setUserId(userId);
        schedule.setScheduleName(scheduleName);
        schedule.setDescription(description);
        schedule.setTrainingGoal(template.getTrainingGoal());
        schedule.setStartDate(startDate);
        schedule.setEndDate(endDate);
        schedule.setPeriodWeeks(periodWeeks);
        schedule.setWeeklyFrequency(template.getWeeklyFrequency());
        schedule.setStatus(1);
        schedule.setIsPrimary(0);
        schedule.setSourceTemplateId(template.getId());
        schedule.setEarlyEnd(0);
        trainingScheduleMapper.insert(schedule);

        for (TrainingTemplateItem item : items) {
            TrainingScheduleItem target = new TrainingScheduleItem();
            target.setScheduleId(schedule.getId());
            target.setActionId(item.getActionId());
            target.setActionNameSnapshot(item.getActionNameSnapshot());
            target.setTrainingDay(item.getTrainingDay());
            target.setPlannedSets(item.getPlannedSets());
            target.setPlannedReps(item.getPlannedReps());
            target.setPlannedWeight(item.getPlannedWeight());
            target.setSortOrder(item.getSortOrder());
            target.setRestSeconds(item.getRestSeconds());
            trainingScheduleItemMapper.insert(target);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("scheduleId", schedule.getId());
        data.put("scheduleName", scheduleName);
        data.put("itemCount", items.size());
        data.put("periodWeeks", periodWeeks);
        data.put("startDate", dto.getStartDate());
        data.put("endDate", new SimpleDateFormat("yyyy-MM-dd").format(endDate));
        data.put("templateId", template.getId());
        return Result.success(data);
    }

    // ------------------------------------------------------------ 内部工具

    private String validateTemplateBasic(TemplateSaveDTO dto) {
        if (dto.getName() == null || dto.getName().trim().isEmpty()) {
            return "模板名称不能为空";
        }
        if (dto.getName().trim().length() > 100) {
            return "模板名称不能超过 100 个字符";
        }
        if (dto.getDescription() != null && dto.getDescription().length() > 500) {
            return "模板描述不能超过 500 个字符";
        }
        if (dto.getEquipment() != null && dto.getEquipment().length() > 255) {
            return "器械描述不能超过 255 个字符";
        }
        if (dto.getDifficultyReason() != null && dto.getDifficultyReason().length() > 255) {
            return "难度原因不能超过 255 个字符";
        }
        if (dto.getWeeklyFrequency() != null && (dto.getWeeklyFrequency() < 1 || dto.getWeeklyFrequency() > 7)) {
            return "每周训练频率必须为 1-7 天";
        }
        if (dto.getDifficulty() != null && (dto.getDifficulty() < 1 || dto.getDifficulty() > 3)) {
            return "难度取值为 1-3";
        }
        if (dto.getExperienceLevel() != null && (dto.getExperienceLevel() < 1 || dto.getExperienceLevel() > 3)) {
            return "经验等级取值为 1-3";
        }
        return null;
    }

    private void applyBasicFields(TrainingTemplate template, TemplateSaveDTO dto) {
        template.setName(dto.getName().trim());
        template.setDescription(dto.getDescription());
        template.setTrainingGoal(dto.getTrainingGoal());
        template.setExperienceLevel(dto.getExperienceLevel());
        template.setEquipment(dto.getEquipment());
        template.setWeeklyFrequency(dto.getWeeklyFrequency());
        template.setDifficulty(dto.getDifficulty());
        template.setDifficultyReason(dto.getDifficultyReason());
    }

    private String buildItems(Long userId, List<TemplateItemDTO> dtos, List<TrainingTemplateItem> out) {
        if (dtos == null) {
            return null;
        }
        int index = 0;
        for (TemplateItemDTO dto : dtos) {
            index++;
            if (dto.getActionId() == null) {
                return "第 " + index + " 个动作未选择动作";
            }
            TrainingAction action = trainingActionMapper.selectById(dto.getActionId());
            if (action == null) {
                return "第 " + index + " 个动作不存在（ID " + dto.getActionId() + "）";
            }
            if (!isActionVisible(action, userId)) {
                return "第 " + index + " 个动作无权限使用（ID " + dto.getActionId() + "）";
            }
            if (action.getIsActive() != null && action.getIsActive() == 0) {
                return "第 " + index + " 个动作已停用（" + action.getName() + "）";
            }
            int day = dto.getTrainingDay() == null ? 1 : dto.getTrainingDay();
            if (day < 1 || day > 7) {
                return "第 " + index + " 个动作训练日必须为 1-7";
            }
            int sets = dto.getPlannedSets() == null ? 3 : dto.getPlannedSets();
            int reps = dto.getPlannedReps() == null ? 10 : dto.getPlannedReps();
            BigDecimal weight = dto.getPlannedWeight() == null ? BigDecimal.ZERO : dto.getPlannedWeight();
            if (sets < 0 || reps < 0 || weight.compareTo(BigDecimal.ZERO) < 0) {
                return "第 " + index + " 个动作参数不能为负数";
            }
            TrainingTemplateItem item = new TrainingTemplateItem();
            item.setActionId(action.getId());
            item.setActionNameSnapshot(action.getName());
            item.setTrainingDay(day);
            item.setPlannedSets(sets);
            item.setPlannedReps(reps);
            item.setPlannedWeight(weight.setScale(2, RoundingMode.HALF_UP));
            item.setSortOrder(dto.getSortOrder() == null ? index : dto.getSortOrder());
            item.setComboType(0);
            item.setRestSeconds(0);
            out.add(item);
        }
        return null;
    }

    private Result<Object> requireEditablePersonal(Long userId, Long templateId) {
        TrainingTemplate template = trainingTemplateMapper.selectById(templateId);
        if (template == null) {
            return Result.error(404, "训练模板不存在");
        }
        if (template.getTemplateType() != null && template.getTemplateType() == TYPE_SYSTEM) {
            return Result.error(403, "系统预设模板不可直接修改，请先复制为个人模板");
        }
        if (!userId.equals(template.getUserId())) {
            return Result.error(403, "无权限修改该训练模板");
        }
        return null;
    }

    private boolean isVisible(TrainingTemplate template, Long userId) {
        if (template.getTemplateType() != null && template.getTemplateType() == TYPE_SYSTEM) {
            return true;
        }
        return userId != null && userId.equals(template.getUserId());
    }

    private boolean isActionVisible(TrainingAction action, Long userId) {
        if (action.getIsPublic() != null && action.getIsPublic() == 1) {
            return true;
        }
        return userId != null && userId.equals(action.getUserId());
    }

    private QueryWrapper<TrainingAction> visibleActiveActions(Long userId) {
        QueryWrapper<TrainingAction> wrapper = new QueryWrapper<>();
        wrapper.eq("deleted", 0).eq("is_active", 1);
        wrapper.and(w -> w.eq("is_public", 1).or().eq("user_id", userId));
        return wrapper;
    }

    private List<TrainingTemplateItem> loadItems(Long templateId) {
        return trainingTemplateItemMapper.selectList(new QueryWrapper<TrainingTemplateItem>()
                .eq("template_id", templateId)
                .eq("deleted", 0)
                .orderByAsc("training_day")
                .orderByAsc("sort_order")
                .orderByAsc("id"));
    }

    private Map<Long, List<TrainingTemplateItem>> loadItemsByTemplateIds(List<Long> templateIds) {
        Map<Long, List<TrainingTemplateItem>> map = new LinkedHashMap<>();
        if (templateIds == null || templateIds.isEmpty()) {
            return map;
        }
        List<TrainingTemplateItem> items = trainingTemplateItemMapper.selectList(
                new QueryWrapper<TrainingTemplateItem>()
                        .in("template_id", templateIds)
                        .eq("deleted", 0)
                        .orderByAsc("training_day")
                        .orderByAsc("sort_order")
                        .orderByAsc("id"));
        for (TrainingTemplateItem item : items) {
            map.computeIfAbsent(item.getTemplateId(), k -> new ArrayList<>()).add(item);
        }
        return map;
    }

    private Map<Long, TrainingAction> loadActionsForItems(List<TrainingTemplateItem> items) {
        Map<Long, TrainingAction> map = new HashMap<>();
        if (items == null || items.isEmpty()) {
            return map;
        }
        List<Long> ids = items.stream().map(TrainingTemplateItem::getActionId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) {
            return map;
        }
        for (TrainingAction a : trainingActionMapper.selectBatchIds(ids)) {
            map.put(a.getId(), a);
        }
        return map;
    }

    private Map<String, Object> buildSummary(TrainingTemplate t, List<TrainingTemplateItem> items,
                                             Map<Long, TrainingAction> actionMap) {
        Map<Long, TrainingAction> actions = actionMap == null ? loadActionsForItems(items) : actionMap;
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", t.getId());
        map.put("userId", t.getUserId());
        map.put("templateType", t.getTemplateType());
        map.put("isSystem", t.getIsSystem());
        map.put("name", t.getName());
        map.put("description", t.getDescription());
        map.put("trainingGoal", t.getTrainingGoal());
        map.put("experienceLevel", t.getExperienceLevel());
        map.put("experienceLabel", experienceLabel(t.getExperienceLevel()));
        map.put("equipment", t.getEquipment());
        map.put("weeklyFrequency", t.getWeeklyFrequency());
        map.put("difficulty", t.getDifficulty());
        map.put("difficultyLabel", difficultyLabel(t.getDifficulty()));
        map.put("difficultyReason", t.getDifficultyReason());
        map.put("sourceTemplateId", t.getSourceTemplateId());
        map.put("createTime", t.getCreateTime());
        map.put("updateTime", t.getUpdateTime());
        map.put("itemCount", items == null ? 0 : items.size());
        map.put("actionCount", items == null ? 0 : (int) items.stream()
                .map(TrainingTemplateItem::getActionId).filter(Objects::nonNull).distinct().count());
        map.put("trainingDays", items == null ? Collections.emptyList() : items.stream()
                .map(TrainingTemplateItem::getTrainingDay).filter(Objects::nonNull)
                .distinct().sorted().collect(Collectors.toList()));
        Set<String> muscles = new LinkedHashSet<>();
        if (items != null) {
            for (TrainingTemplateItem item : items) {
                TrainingAction a = actions.get(item.getActionId());
                if (a != null && a.getMuscleGroup() != null) {
                    muscles.add(a.getMuscleGroup());
                }
            }
        }
        map.put("muscleGroups", new ArrayList<>(muscles));
        return map;
    }

    private Map<String, Object> buildItemView(TrainingTemplateItem item, TrainingAction action) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", item.getId());
        map.put("templateId", item.getTemplateId());
        map.put("actionId", item.getActionId());
        map.put("actionName", action != null ? action.getName() : item.getActionNameSnapshot());
        map.put("actionNameSnapshot", item.getActionNameSnapshot());
        map.put("muscleGroup", action != null ? action.getMuscleGroup() : null);
        map.put("equipment", action != null ? action.getEquipment() : null);
        map.put("actionType", action != null ? action.getActionType() : null);
        map.put("weightType", action != null ? action.getWeightType() : null);
        map.put("trainingDay", item.getTrainingDay());
        map.put("plannedSets", item.getPlannedSets());
        map.put("plannedReps", item.getPlannedReps());
        map.put("plannedWeight", item.getPlannedWeight());
        map.put("sortOrder", item.getSortOrder());
        map.put("missing", action == null);
        return map;
    }

    private Map<String, Object> buildCandidate(TrainingAction a, TrainingAction current, String baseReason) {
        Map<String, Object> map = actionView(a);
        List<String> reasons = new ArrayList<>();
        reasons.add(baseReason);
        if (Objects.equals(a.getActionType(), current.getActionType())) {
            reasons.add("动作类型一致");
        }
        if (Objects.equals(a.getEquipment(), current.getEquipment())) {
            reasons.add("器械一致：" + safe(a.getEquipment()));
        }
        map.put("reasons", reasons);
        return map;
    }

    private Map<String, Object> actionView(TrainingAction a) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", a.getId());
        map.put("name", a.getName());
        map.put("category", a.getCategory());
        map.put("muscleGroup", a.getMuscleGroup());
        map.put("equipment", a.getEquipment());
        map.put("actionType", a.getActionType());
        map.put("weightType", a.getWeightType());
        return map;
    }

    private Set<String> splitEquipment(String equipment) {
        Set<String> set = new LinkedHashSet<>();
        if (equipment == null || equipment.trim().isEmpty()) {
            return set;
        }
        for (String s : equipment.split("[,，、/]")) {
            String v = s.trim();
            if (!v.isEmpty()) {
                set.add(v);
            }
        }
        return set;
    }

    private String experienceLabel(Integer level) {
        if (level == null) return "未知";
        switch (level) {
            case 1: return "初学者";
            case 2: return "中级";
            case 3: return "高级";
            default: return "未知";
        }
    }

    private String difficultyLabel(Integer difficulty) {
        if (difficulty == null) return "未标注";
        switch (difficulty) {
            case 1: return "轻松";
            case 2: return "适中";
            case 3: return "较高";
            default: return "未标注";
        }
    }

    private String safe(String value) {
        return value == null ? "未填写" : value;
    }
}
