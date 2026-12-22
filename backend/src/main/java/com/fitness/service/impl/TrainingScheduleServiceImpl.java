package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fitness.dto.Result;
import com.fitness.dto.ScheduleItemDTO;
import com.fitness.dto.ScheduleSaveDTO;
import com.fitness.entity.TrainingAction;
import com.fitness.entity.TrainingSchedule;
import com.fitness.entity.TrainingScheduleItem;
import com.fitness.entity.TrainingPlanSet;
import com.fitness.entity.TrainingSession;
import com.fitness.mapper.TrainingActionMapper;
import com.fitness.mapper.TrainingScheduleItemMapper;
import com.fitness.mapper.TrainingScheduleMapper;
import com.fitness.mapper.TrainingSessionMapper;
import com.fitness.service.ITrainingScheduleService;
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
 * 训练安排服务实现（阶段2）
 */
@Service
public class TrainingScheduleServiceImpl implements ITrainingScheduleService {

    private static final String[] STATUS_LABELS = {"未开始", "进行中", "已完成", "部分完成", "已跳过"};

    @Resource
    private TrainingScheduleMapper trainingScheduleMapper;
    @Resource
    private TrainingScheduleItemMapper trainingScheduleItemMapper;
    @Resource
    private TrainingActionMapper trainingActionMapper;
    @Resource
    private TrainingSessionMapper trainingSessionMapper;
    @Resource
    private TrainingPlanSetService planSetService;
    @Resource
    private com.fitness.mapper.TrainingPlanSetMapper trainingPlanSetMapper;

    @Override
    public Result<Object> listSchedules(Long userId, Integer status, String keyword) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<TrainingSchedule> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        if (status != null) {
            wrapper.eq("status", status);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            wrapper.like("schedule_name", keyword.trim());
        }
        wrapper.orderByDesc("is_primary").orderByDesc("id");
        List<TrainingSchedule> list = trainingScheduleMapper.selectList(wrapper);
        if (list.isEmpty()) {
            return Result.success(Collections.emptyList());
        }
        List<Long> ids = list.stream().map(TrainingSchedule::getId).collect(Collectors.toList());
        Map<Long, List<TrainingScheduleItem>> itemMap = loadItems(ids);
        Map<Long, Map<String,Object>> summaries = planSetService.summaries(ids);
        List<Map<String, Object>> result = new ArrayList<>();
        for (TrainingSchedule s : list) {
            List<TrainingScheduleItem> items = itemMap.getOrDefault(s.getId(), Collections.emptyList());
            result.add(buildSummary(s, items, summaries.get(s.getId())));
        }
        return Result.success(result);
    }

    @Override
    public Result<Object> getScheduleDetail(Long userId, Long id) {
        Assert.notNull(userId, "用户ID不能为空");
        TrainingSchedule schedule = trainingScheduleMapper.selectById(id);
        if (schedule == null || !userId.equals(schedule.getUserId())) {
            return Result.error(404, "训练安排不存在");
        }
        List<TrainingScheduleItem> items = loadItemsOne(id);
        Map<Long, TrainingAction> actionMap = loadActions(items);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("schedule", buildSummary(schedule, items));
        List<Map<String, Object>> views = new ArrayList<>();
        for (TrainingScheduleItem item : items) {
            views.add(buildItemView(item, actionMap.get(item.getActionId())));
        }
        data.put("items", views);
        data.put("weeklyPlan", buildWeeklyPlan(items, actionMap));
        planSetService.ensurePlanSets(id);
        data.put("planSets", planSetService.list(id));
        data.put("planSummary", planSetService.summary(id));
        return Result.success(data);
    }

    @Override
    @Transactional
    public Result<Object> createSchedule(Long userId, ScheduleSaveDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(dto, "安排内容不能为空");
        String error = validateSchedule(dto);
        if (error != null) {
            return Result.error(400, error);
        }
        List<TrainingScheduleItem> items = new ArrayList<>();
        String itemError = buildItems(userId, dto.getItems(), items);
        if (itemError != null) {
            return Result.error(400, itemError);
        }
        TrainingSchedule schedule = new TrainingSchedule();
        schedule.setUserId(userId);
        applyFields(schedule, dto);
        schedule.setStatus(0);
        schedule.setEarlyEnd(0);
        schedule.setIsPrimary(dto.getIsPrimary() != null && dto.getIsPrimary() == 1 ? 1 : 0);
        schedule.setSourceTemplateId(null);
        schedule.setSourceScheduleId(null);
        if (schedule.getIsPrimary() == 1) {
            clearPrimary(userId, null);
        }
        trainingScheduleMapper.insert(schedule);
        for (TrainingScheduleItem item : items) {
            item.setScheduleId(schedule.getId());
            trainingScheduleItemMapper.insert(item);
        }
        planSetService.ensurePlanSets(schedule.getId());
        return Result.success(buildSummary(schedule, items));
    }

    @Override
    @Transactional
    public Result<Object> updateSchedule(Long userId, Long id, ScheduleSaveDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(id, "安排ID不能为空");
        Assert.notNull(dto, "安排内容不能为空");
        TrainingSchedule existing = trainingScheduleMapper.selectById(id);
        if (existing == null || !userId.equals(existing.getUserId())) {
            return Result.error(404, "训练安排不存在");
        }
        if (existing.getIsArchived() != null && existing.getIsArchived() == 1) {
            return Result.error(409, "已归档安排不可编辑");
        }
        Long sessionCount = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("schedule_id", id));
        if (sessionCount != null && sessionCount > 0) {
            return Result.error(409, "该安排已有训练会话，基础信息/动作明细不可整体编辑；请使用剩余计划组操作");
        }
        String error = validateSchedule(dto);
        if (error != null) {
            return Result.error(400, error);
        }
        applyFields(existing, dto);
        if (dto.getIsPrimary() != null) {
            existing.setIsPrimary(dto.getIsPrimary() == 1 ? 1 : 0);
            if (existing.getIsPrimary() == 1) {
                clearPrimary(userId, id);
            }
        }
        trainingScheduleMapper.updateById(existing);

        if (dto.getItems() != null) {
            List<TrainingScheduleItem> items = new ArrayList<>();
            String itemError = buildItems(userId, dto.getItems(), items);
            if (itemError != null) {
                return Result.error(400, itemError);
            }
            trainingScheduleItemMapper.delete(new QueryWrapper<TrainingScheduleItem>().eq("schedule_id", id));
            for (TrainingScheduleItem item : items) {
                item.setScheduleId(id);
                trainingScheduleItemMapper.insert(item);
            }
            planSetService.ensurePlanSets(id);
        }
        return Result.success(buildSummary(existing, loadItemsOne(id)));
    }

    @Transactional
    public Result<Object> reschedule(Long userId, Long id, Map<String,Object> body) {
        TrainingSchedule existing = trainingScheduleMapper.selectById(id);
        if (existing == null || !userId.equals(existing.getUserId())) return Result.error(404, "训练安排不存在");
        if (existing.getIsArchived() != null && existing.getIsArchived() == 1) return Result.error(409, "已归档安排不可改期");
        Long sessionCount = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("schedule_id", id));
        if (sessionCount != null && sessionCount > 0) return Result.error(409, "已有训练会话的安排不可改期");
        String ds = body == null || body.get("scheduleDate") == null ? null : String.valueOf(body.get("scheduleDate"));
        Date d = parseDate(ds);
        if (d == null) return Result.error(400, "日期格式必须为 yyyy-MM-dd");
        existing.setScheduleType(1);
        existing.setScheduleDate(d);
        existing.setStartDate(d);
        existing.setEndDate(d);
        trainingScheduleMapper.updateById(existing);
        return Result.success(buildSummary(existing, loadItemsOne(id)));
    }

    @Override
    @Transactional
    public Result<Object> deleteSchedule(Long userId, Long id) {
        Assert.notNull(userId, "用户ID不能为空");
        TrainingSchedule existing = trainingScheduleMapper.selectById(id);
        if (existing == null) {
            return Result.error(404, "训练安排不存在");
        }
        if (!userId.equals(existing.getUserId())) {
            return Result.error(403, "无权限删除该训练安排");
        }
        // 逻辑删除安排与明细；训练记录/会话不级联删除
        trainingScheduleItemMapper.delete(new QueryWrapper<TrainingScheduleItem>().eq("schedule_id", id));
        trainingScheduleMapper.deleteById(id);
        return Result.success();
    }

    @Override
    @Transactional
    public Result<Object> copySchedule(Long userId, Long id, String newName) {
        Assert.notNull(userId, "用户ID不能为空");
        TrainingSchedule source = trainingScheduleMapper.selectById(id);
        if (source == null || !userId.equals(source.getUserId())) {
            return Result.error(404, "训练安排不存在");
        }
        String name = (newName == null || newName.trim().isEmpty())
                ? source.getScheduleName() + "（副本）" : newName.trim();
        if (name.length() > 100) {
            name = name.substring(0, 100);
        }
        TrainingSchedule copy = new TrainingSchedule();
        copy.setUserId(userId);
        copy.setScheduleName(name);
        copy.setDescription(source.getDescription());
        copy.setTrainingGoal(source.getTrainingGoal());
        copy.setStartDate(source.getStartDate());
        copy.setEndDate(source.getEndDate());
        copy.setPeriodWeeks(source.getPeriodWeeks());
        copy.setWeeklyFrequency(source.getWeeklyFrequency());
        copy.setStatus(0);
        copy.setIsPrimary(0);
        copy.setSourceTemplateId(source.getSourceTemplateId());
        copy.setSourceScheduleId(source.getId());
        copy.setEarlyEnd(0);
        copy.setRemark(source.getRemark());
        copy.setScheduleType(source.getScheduleType());
        copy.setScheduleDate(source.getScheduleDate());
        trainingScheduleMapper.insert(copy);
        for (TrainingScheduleItem src : loadItemsOne(id)) {
            TrainingScheduleItem item = new TrainingScheduleItem();
            item.setScheduleId(copy.getId());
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
            trainingScheduleItemMapper.insert(item);
        }
        planSetService.ensurePlanSets(copy.getId());
        return Result.success(buildSummary(copy, loadItemsOne(copy.getId())));
    }

    @Override
    @Transactional
    public Result<Object> changeStatus(Long userId, Long id, String action) {
        Assert.notNull(userId, "用户ID不能为空");
        TrainingSchedule schedule = trainingScheduleMapper.selectById(id);
        if (schedule == null || !userId.equals(schedule.getUserId())) {
            return Result.error(404, "训练安排不存在");
        }
        Date now = new Date();
        Long active = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>()
                .eq("schedule_id", id).in("status", 0, 3));
        switch (action == null ? "" : action) {
            case "archive":
                if (schedule.getIsArchived() != null && schedule.getIsArchived() == 1) return Result.success(buildSummary(schedule, loadItemsOne(id)));
                if (active != null && active > 0) return Result.error(409, "存在进行中/暂停会话，不能归档");
                schedule.setIsArchived(1);
                schedule.setArchivedTime(now);
                schedule.setIsPrimary(0);
                break;
            case "unarchive":
                if (schedule.getIsArchived() == null || schedule.getIsArchived() == 0) return Result.success(buildSummary(schedule, loadItemsOne(id)));
                schedule.setIsArchived(0);
                schedule.setArchivedTime(null);
                trainingScheduleMapper.updateById(schedule);
                planSetService.recomputeSchedule(id);
                return Result.success(buildSummary(schedule, loadItemsOne(id)));
            case "skip":
                if (schedule.getIsArchived() != null && schedule.getIsArchived() == 1) return Result.error(409, "已归档安排不可跳过");
                int st = schedule.getStatus() == null ? 0 : schedule.getStatus();
                if (st == 2 || st == 4) return Result.error(409, "已完成/已跳过的安排不可再跳过");
                if (active != null && active > 0) return Result.error(409, "请先结束或中断当前会话");
                schedule.setStatus(4);
                schedule.setSkippedAt(now);
                schedule.setIsPrimary(0);
                break;
            case "pause": case "resume": case "complete": case "early-end":
                return Result.error(410, "旧安排状态接口已废弃，请使用会话状态/归档/跳过");
            default:
                return Result.error(400, "不支持的状态操作");
        }
        schedule.setStatusChangedAt(now);
        trainingScheduleMapper.updateById(schedule);
        return Result.success(buildSummary(schedule, loadItemsOne(id)));
    }

    @Transactional
    public Result<Object> addPlanSet(Long userId, Long scheduleId, Map<String,Object> body) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingSchedule schedule = trainingScheduleMapper.selectById(scheduleId);
        if (schedule.getIsArchived()!=null && schedule.getIsArchived()==1) return Result.error(409,"已归档安排不可编辑");
        Long active = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("schedule_id",scheduleId).in("status",0,3));
        if (active!=null && active>0) return Result.error(409,"存在进行中/暂停会话，请先结束");
        Long itemId = body.get("scheduleItemId")==null?null:Long.valueOf(String.valueOf(body.get("scheduleItemId")));
        TrainingScheduleItem item = itemId==null?null:trainingScheduleItemMapper.selectById(itemId);
        if (item==null || !scheduleId.equals(item.getScheduleId())) return Result.error(404,"安排动作不存在");
        int setNo = item.getPlannedSets()==null?0:item.getPlannedSets() + 1;
        TrainingPlanSet p = new TrainingPlanSet();
        p.setUserId(userId); p.setScheduleId(scheduleId); p.setScheduleItemId(itemId); p.setSetNo(setNo);
        p.setPlannedWeight(body.get("plannedWeight")==null?item.getPlannedWeight():new BigDecimal(String.valueOf(body.get("plannedWeight"))));
        p.setPlannedReps(body.get("plannedReps")==null?item.getPlannedReps():Integer.valueOf(String.valueOf(body.get("plannedReps"))));
        p.setStatus(0); p.setIsRemoved(0); p.setCreateTime(new Date());
        trainingPlanSetMapper.insert(p);
        item.setPlannedSets(setNo); trainingScheduleItemMapper.updateById(item);
        planSetService.recomputeSchedule(scheduleId);
        return Result.success(planSetService.summary(scheduleId));
    }

    @Transactional
    public Result<Object> updatePlanSet(Long userId, Long scheduleId, Long planSetId, Map<String,Object> body) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingPlanSet p = trainingPlanSetMapper.selectById(planSetId);
        if (p==null || !scheduleId.equals(p.getScheduleId())) return Result.error(404,"计划组不存在");
        if (p.getStatus()!=null && p.getStatus()!=0) return Result.error(409,"已完成/已放弃计划组不可修改");
        if (body.get("plannedWeight")!=null) p.setPlannedWeight(new BigDecimal(String.valueOf(body.get("plannedWeight"))));
        if (body.get("plannedReps")!=null) p.setPlannedReps(Integer.valueOf(String.valueOf(body.get("plannedReps"))));
        p.setUpdateTime(new Date()); trainingPlanSetMapper.updateById(p);
        return Result.success(p);
    }

    @Transactional
    public Result<Object> reorderItems(Long userId, Long scheduleId, Map<String,Object> body) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        Object ids = body.get("itemIds");
        if (!(ids instanceof List)) return Result.error(400,"itemIds不能为空");
        List<?> list=(List<?>)ids; int order=1;
        for (Object o:list) {
            Long id=Long.valueOf(String.valueOf(o));
            TrainingScheduleItem item=trainingScheduleItemMapper.selectById(id);
            if (item!=null && scheduleId.equals(item.getScheduleId())) {
                item.setSortOrder(order++); trainingScheduleItemMapper.updateById(item);
            }
        }
        return Result.success(loadItemsOne(scheduleId));
    }

    @Transactional
    public Result<Object> reorderPlanSets(Long userId, Long scheduleId, Map<String,Object> body) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        Object idsObj = body == null ? null : body.get("planSetIds");
        if (!(idsObj instanceof List) || ((List<?>) idsObj).isEmpty()) return Result.error(400, "planSetIds不能为空");
        List<Long> desired = new ArrayList<>();
        for (Object o : (List<?>) idsObj) desired.add(Long.valueOf(String.valueOf(o)));
        List<TrainingPlanSet> all = trainingPlanSetMapper.selectList(new QueryWrapper<TrainingPlanSet>()
                .eq("schedule_id", scheduleId).orderByAsc("schedule_item_id").orderByAsc("set_no"));
        Map<Long,TrainingPlanSet> byId = new LinkedHashMap<>();
        for (TrainingPlanSet p : all) byId.put(p.getId(), p);
        for (Long id : desired) {
            TrainingPlanSet p = byId.get(id);
            if (p == null) return Result.error(400, "计划组不属于该安排");
            if (p.getStatus() != null && p.getStatus() != 0) return Result.error(409, "只能排序未执行计划组");
        }
        // two-phase update avoids unique(schedule_item_id,set_no) collisions
        int temp = 1000000;
        for (TrainingPlanSet p : all) {
            p.setSetNo(temp++);
            trainingPlanSetMapper.updateById(p);
        }
        Map<Long,Integer> desiredOrder = new LinkedHashMap<>();
        for (int i = 0; i < desired.size(); i++) desiredOrder.put(desired.get(i), i);
        Map<Long,List<TrainingPlanSet>> groups = new LinkedHashMap<>();
        for (TrainingPlanSet p : all) groups.computeIfAbsent(p.getScheduleItemId(), k -> new ArrayList<>()).add(p);
        for (List<TrainingPlanSet> group : groups.values()) {
            group.sort((a,b) -> {
                Integer oa = desiredOrder.get(a.getId()), ob = desiredOrder.get(b.getId());
                if (oa != null || ob != null) {
                    if (oa == null) return 1;
                    if (ob == null) return -1;
                    return oa - ob;
                }
                return Integer.compare(a.getSetNo(), b.getSetNo());
            });
            int no = 1;
            for (TrainingPlanSet p : group) { p.setSetNo(no++); trainingPlanSetMapper.updateById(p); }
        }
        planSetService.recomputeSchedule(scheduleId);
        return Result.success(planSetService.list(scheduleId));
    }

    public Result<Object> getPlanSets(Long userId, Long scheduleId) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        planSetService.ensurePlanSets(scheduleId);
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("planSets", planSetService.list(scheduleId));
        data.put("summary", planSetService.summary(scheduleId));
        return Result.success(data);
    }

    @Transactional
    public Result<Object> abandonPlanSet(Long userId, Long scheduleId, Long planSetId) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingPlanSet p = trainingPlanSetMapper.selectById(planSetId);
        if (p == null || !scheduleId.equals(p.getScheduleId())) return Result.error(404, "计划组不存在");
        if (!planSetService.abandon(planSetId, userId)) return Result.error(409, "计划组已完成/已放弃/已移除");
        planSetService.recomputeSchedule(scheduleId);
        return Result.success(planSetService.summary(scheduleId));
    }

    @Transactional
    public Result<Object> removePlanSet(Long userId, Long scheduleId, Long planSetId) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingPlanSet p = trainingPlanSetMapper.selectById(planSetId);
        if (p == null || !scheduleId.equals(p.getScheduleId())) return Result.error(404, "计划组不存在");
        Long active = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>()
                .eq("schedule_id", scheduleId).in("status", 0, 3));
        if (active != null && active > 0) return Result.error(409, "存在进行中/暂停会话，不能移除计划组");
        if (!planSetService.remove(planSetId, userId)) return Result.error(409, "计划组不可移除");
        planSetService.recomputeSchedule(scheduleId);
        return Result.success(planSetService.summary(scheduleId));
    }

    @Override
    @Transactional
    public Result<Object> addItem(Long userId, Long scheduleId, ScheduleItemDTO dto) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        if (dto == null) return Result.error(400, "动作内容不能为空");
        TrainingScheduleItem item = new TrainingScheduleItem();
        String error = fillItem(userId, dto, item);
        if (error != null) return Result.error(400, error);
        item.setScheduleId(scheduleId);
        item.setSortOrder(dto.getSortOrder() != null ? dto.getSortOrder() : nextSortOrder(scheduleId));
        trainingScheduleItemMapper.insert(item);
        planSetService.ensurePlanSets(scheduleId);
        return Result.success(buildItemView(item, trainingActionMapper.selectById(item.getActionId())));
    }

    @Override
    @Transactional
    public Result<Object> updateItem(Long userId, Long scheduleId, Long itemId, ScheduleItemDTO dto) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingScheduleItem item = trainingScheduleItemMapper.selectById(itemId);
        if (item == null || !scheduleId.equals(item.getScheduleId())) {
            return Result.error(404, "安排动作不存在");
        }
        if (dto == null) return Result.error(400, "动作内容不能为空");
        String error = fillItem(userId, dto, item);
        if (error != null) return Result.error(400, error);
        if (dto.getSortOrder() != null) item.setSortOrder(dto.getSortOrder());
        trainingScheduleItemMapper.updateById(item);
        return Result.success(buildItemView(item, trainingActionMapper.selectById(item.getActionId())));
    }

    @Override
    @Transactional
    public Result<Object> deleteItem(Long userId, Long scheduleId, Long itemId) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        TrainingScheduleItem item = trainingScheduleItemMapper.selectById(itemId);
        if (item != null && scheduleId.equals(item.getScheduleId())) {
            trainingScheduleItemMapper.deleteById(itemId);
        }
        return Result.success();
    }

    @Override
    public Result<Object> getScheduleItemsByDay(Long userId, Long scheduleId, Integer trainingDay) {
        Result<Object> owned = requireOwned(userId, scheduleId);
        if (owned != null) return owned;
        QueryWrapper<TrainingScheduleItem> qw = new QueryWrapper<>();
        qw.eq("schedule_id", scheduleId);
        if (trainingDay != null) qw.eq("training_day", trainingDay);
        qw.orderByAsc("sort_order").orderByAsc("id");
        List<TrainingScheduleItem> items = trainingScheduleItemMapper.selectList(qw);
        Map<Long, TrainingAction> actionMap = loadActions(items);
        List<Map<String, Object>> views = items.stream()
                .map(i -> buildItemView(i, actionMap.get(i.getActionId())))
                .collect(Collectors.toList());
        return Result.success(views);
    }

    @Override
    public Result<Object> getCalendar(Long userId, String startDate, String endDate) {
        Assert.notNull(userId, "用户ID不能为空");
        Date start = parseDate(startDate);
        Date end = parseDate(endDate);
        if (start == null) start = truncate(new Date());
        if (end == null) end = addDays(start, 6);
        if (end.before(start)) return Result.error(400, "结束日期不能早于开始日期");
        if (daysBetween(start, end) > 62) return Result.error(400, "日历范围不能超过 62 天");

        final Date startQ = start; final Date endQ = end;
        QueryWrapper<TrainingSchedule> sw = new QueryWrapper<>();
        sw.eq("user_id", userId).in("status", Arrays.asList(0, 1, 2, 3, 4))
                .and(w -> w.le("start_date", endQ).ge("end_date", startQ)
                        .or().le("schedule_date", endQ).ge("schedule_date", startQ));
        List<TrainingSchedule> schedules = trainingScheduleMapper.selectList(sw);
        Map<Long, List<TrainingScheduleItem>> itemMap = loadItems(
                schedules.stream().map(TrainingSchedule::getId).collect(Collectors.toList()));
        Map<Long, TrainingAction> actionMap = loadActions(itemMap.values().stream()
                .flatMap(List::stream).collect(Collectors.toList()));

        QueryWrapper<TrainingSession> qw = new QueryWrapper<>();
        qw.eq("user_id", userId).ge("session_date", start).le("session_date", end);
        Map<String, TrainingSession> sessionMap = new LinkedHashMap<>();
        for (TrainingSession s : trainingSessionMapper.selectList(qw)) {
            sessionMap.put(fmt(s.getSessionDate()), s);
        }

        List<Map<String, Object>> days = new ArrayList<>();
        Calendar cal = Calendar.getInstance();
        cal.setTime(start);
        while (!truncate(cal.getTime()).after(end)) {
            Date d = truncate(cal.getTime());
            int weekday = isoWeekday(d);
            List<Map<String, Object>> tasks = new ArrayList<>();
            for (TrainingSchedule s : schedules) {
                if (s.getStartDate() == null || s.getEndDate() == null) continue;
                boolean specific = s.getScheduleType()!=null && s.getScheduleType()==1;
                if (specific) {
                    if (s.getScheduleDate()==null || truncate(s.getScheduleDate()).getTime()!=d.getTime()) continue;
                } else {
                    if (s.getStartDate()==null || s.getEndDate()==null) continue;
                    if (d.before(truncate(s.getStartDate())) || d.after(truncate(s.getEndDate()))) continue;
                }
                List<TrainingScheduleItem> dayItems = itemMap.getOrDefault(s.getId(), Collections.emptyList())
                        .stream().filter(i -> specific || (i.getTrainingDay() != null && i.getTrainingDay() == weekday))
                        .collect(Collectors.toList());
                if (dayItems.isEmpty()) continue;
                Map<String, Object> task = new LinkedHashMap<>();
                task.put("scheduleId", s.getId());
                task.put("scheduleName", s.getScheduleName());
                task.put("status", s.getStatus());
                task.put("statusLabel", statusLabel(s.getStatus()));
                task.put("displayStatus", s.getIsArchived()!=null && s.getIsArchived()==1 ? "已归档" : statusLabel(s.getStatus()));
                task.put("scheduleType", s.getScheduleType());
                task.put("isArchived", s.getIsArchived());
                task.put("itemCount", dayItems.size());
                task.put("actionNames", dayItems.stream()
                        .map(i -> actionMap.containsKey(i.getActionId()) ? actionMap.get(i.getActionId()).getName() : i.getActionNameSnapshot())
                        .collect(Collectors.toList()));
                tasks.add(task);
            }
            String key = fmt(d);
            TrainingSession session = sessionMap.get(key);
            Map<String, Object> day = new LinkedHashMap<>();
            day.put("date", key);
            day.put("weekday", weekday);
            day.put("tasks", tasks);
            day.put("hasPlan", !tasks.isEmpty());
            day.put("hasSession", session != null);
            if (session != null) {
                Map<String, Object> sm = new LinkedHashMap<>();
                sm.put("id", session.getId());
                sm.put("status", session.getStatus());
                sm.put("statusLabel", sessionStatusLabel(session.getStatus()));
                sm.put("scheduleId", session.getScheduleId());
                day.put("session", sm);
            }
            days.add(day);
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return Result.success(days);
    }

    @Override
    public Result<Object> getToday(Long userId) {
        String today = fmt(new Date());
        Result<Object> calendar = getCalendar(userId, today, today);
        if (calendar.getCode() != 200) return calendar;
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> days = (List<Map<String, Object>>) calendar.getData();
        return Result.success(days.isEmpty() ? null : days.get(0));
    }

    // ------------------------------------------------------------ 内部辅助

    private Result<Object> requireOwned(Long userId, Long scheduleId) {
        TrainingSchedule schedule = trainingScheduleMapper.selectById(scheduleId);
        if (schedule == null) return Result.error(404, "训练安排不存在");
        if (!userId.equals(schedule.getUserId())) return Result.error(403, "无权限操作该训练安排");
        return null;
    }

    private String validateSchedule(ScheduleSaveDTO dto) {
        if (dto.getScheduleName() == null || dto.getScheduleName().trim().isEmpty()) {
            return "安排名称不能为空";
        }
        if (dto.getScheduleName().trim().length() > 100) return "安排名称不能超过 100 个字符";
        Date scheduleDate = parseDate(dto.getScheduleDate());
        if (scheduleDate == null && parseDate(dto.getStartDate()) == null) return "安排日期不能为空或格式不正确";
        Date start = scheduleDate != null ? scheduleDate : parseDate(dto.getStartDate());
        Date end = parseDate(dto.getEndDate());
        if (end != null && end.before(start)) return "结束日期不能早于开始日期";
        if (dto.getPeriodWeeks() != null && (dto.getPeriodWeeks() < 1 || dto.getPeriodWeeks() > 4)) {
            return "训练周期必须为 1-4 周";
        }
        if (dto.getWeeklyFrequency() != null && (dto.getWeeklyFrequency() < 1 || dto.getWeeklyFrequency() > 7)) {
            return "每周训练频率必须为 1-7 天";
        }
        if (dto.getDescription() != null && dto.getDescription().length() > 500) return "描述不能超过 500 个字符";
        return null;
    }

    private void applyFields(TrainingSchedule schedule, ScheduleSaveDTO dto) {
        schedule.setScheduleName(dto.getScheduleName().trim());
        schedule.setDescription(dto.getDescription());
        schedule.setTrainingGoal(dto.getTrainingGoal());
        Date scheduleDate = parseDate(dto.getScheduleDate());
        if (scheduleDate != null) {
            schedule.setScheduleType(1);
            schedule.setScheduleDate(scheduleDate);
            schedule.setStartDate(scheduleDate);
            schedule.setEndDate(scheduleDate);
            schedule.setPeriodWeeks(1);
            schedule.setWeeklyFrequency(1);
            schedule.setRemark(dto.getRemark());
            return;
        }
        schedule.setScheduleType(0);
        Date start = parseDate(dto.getStartDate());
        Date end = parseDate(dto.getEndDate());
        int weeks = dto.getPeriodWeeks() == null ? 1 : dto.getPeriodWeeks();
        if (end == null) {
            end = addDays(start, weeks * 7 - 1);
        }
        schedule.setStartDate(start);
        schedule.setEndDate(end);
        schedule.setPeriodWeeks(weeks);
        schedule.setWeeklyFrequency(dto.getWeeklyFrequency());
        schedule.setRemark(dto.getRemark());
    }

    private String buildItems(Long userId, List<ScheduleItemDTO> dtos, List<TrainingScheduleItem> out) {
        if (dtos == null) return null;
        int index = 0;
        for (ScheduleItemDTO dto : dtos) {
            index++;
            TrainingScheduleItem item = new TrainingScheduleItem();
            String error = fillItem(userId, dto, item);
            if (error != null) return "第 " + index + " 个动作：" + error;
            item.setSortOrder(dto.getSortOrder() == null ? index : dto.getSortOrder());
            out.add(item);
        }
        return null;
    }

    private String fillItem(Long userId, ScheduleItemDTO dto, TrainingScheduleItem item) {
        if (dto.getActionId() == null) return "动作不能为空";
        TrainingAction action = trainingActionMapper.selectById(dto.getActionId());
        if (action == null) return "动作不存在";
        if (action.getIsActive() != null && action.getIsActive() == 0) return "动作已停用";
        boolean visible = (action.getIsPublic() != null && action.getIsPublic() == 1)
                || (userId != null && userId.equals(action.getUserId()));
        if (!visible) return "无权限使用该动作";
        int day = dto.getTrainingDay() == null ? 1 : dto.getTrainingDay();
        if (day < 1 || day > 7) return "训练日必须为 1-7";
        int sets = dto.getPlannedSets() == null ? 3 : dto.getPlannedSets();
        int reps = dto.getPlannedReps() == null ? 10 : dto.getPlannedReps();
        BigDecimal weight = dto.getPlannedWeight() == null ? BigDecimal.ZERO : dto.getPlannedWeight();
        if (sets < 0 || reps < 0 || weight.compareTo(BigDecimal.ZERO) < 0) return "动作参数不能为负数";
        item.setActionId(action.getId());
        item.setActionNameSnapshot(action.getName());
        item.setTrainingDay(day);
        item.setPlannedSets(sets);
        item.setPlannedReps(reps);
        item.setPlannedWeight(weight.setScale(2, RoundingMode.HALF_UP));
        item.setComboType(0);
        item.setRestSeconds(dto.getRestSeconds() == null ? 0 : dto.getRestSeconds());
        return null;
    }

    private void clearPrimary(Long userId, Long exceptId) {
        UpdateWrapper<TrainingSchedule> uw = new UpdateWrapper<>();
        uw.eq("user_id", userId).eq("is_primary", 1);
        if (exceptId != null) uw.ne("id", exceptId);
        uw.set("is_primary", 0);
        trainingScheduleMapper.update(null, uw);
    }

    private List<TrainingScheduleItem> loadItemsOne(Long scheduleId) {
        return trainingScheduleItemMapper.selectList(new QueryWrapper<TrainingScheduleItem>()
                .eq("schedule_id", scheduleId)
                .orderByAsc("training_day").orderByAsc("sort_order").orderByAsc("id"));
    }

    private int nextSortOrder(Long scheduleId) {
        List<TrainingScheduleItem> items = trainingScheduleItemMapper.selectList(
                new QueryWrapper<TrainingScheduleItem>().eq("schedule_id", scheduleId));
        return items.stream().map(TrainingScheduleItem::getSortOrder)
                .filter(Objects::nonNull).max(Integer::compareTo).orElse(0) + 1;
    }

    private Map<Long, List<TrainingScheduleItem>> loadItems(List<Long> scheduleIds) {
        Map<Long, List<TrainingScheduleItem>> map = new LinkedHashMap<>();
        if (scheduleIds == null || scheduleIds.isEmpty()) return map;
        List<TrainingScheduleItem> items = trainingScheduleItemMapper.selectList(
                new QueryWrapper<TrainingScheduleItem>().in("schedule_id", scheduleIds)
                        .orderByAsc("training_day").orderByAsc("sort_order").orderByAsc("id"));
        for (TrainingScheduleItem item : items) {
            map.computeIfAbsent(item.getScheduleId(), k -> new ArrayList<>()).add(item);
        }
        return map;
    }

    private Map<Long, TrainingAction> loadActions(List<TrainingScheduleItem> items) {
        Map<Long, TrainingAction> map = new HashMap<>();
        if (items == null || items.isEmpty()) return map;
        List<Long> ids = items.stream().map(TrainingScheduleItem::getActionId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (ids.isEmpty()) return map;
        for (TrainingAction a : trainingActionMapper.selectBatchIds(ids)) {
            map.put(a.getId(), a);
        }
        return map;
    }

    private Map<String, Object> buildSummary(TrainingSchedule s, List<TrainingScheduleItem> items) {
        return buildSummary(s, items, planSetService.summary(s.getId()));
    }

    private Map<String, Object> buildSummary(TrainingSchedule s, List<TrainingScheduleItem> items, Map<String,Object> ps) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", s.getId());
        map.put("userId", s.getUserId());
        map.put("scheduleName", s.getScheduleName());
        map.put("description", s.getDescription());
        map.put("trainingGoal", s.getTrainingGoal());
        map.put("startDate", s.getStartDate() == null ? null : fmt(s.getStartDate()));
        map.put("endDate", s.getEndDate() == null ? null : fmt(s.getEndDate()));
        map.put("periodWeeks", s.getPeriodWeeks());
        map.put("weeklyFrequency", s.getWeeklyFrequency());
        map.put("status", s.getStatus());
        map.put("statusLabel", statusLabel(s.getStatus()));
        map.put("scheduleType", s.getScheduleType());
        map.put("scheduleDate", s.getScheduleDate() == null ? null : fmt(s.getScheduleDate()));
        map.put("isArchived", s.getIsArchived());
        map.put("archivedTime", s.getArchivedTime());
        if (ps == null) ps = planSetService.summary(s.getId());
        map.putAll(ps);
        Object special = ps.get("displayStatus");
        map.put("displayStatus", s.getIsArchived()!=null && s.getIsArchived()==1 ? "已归档"
                : (special != null ? special : statusLabel(s.getStatus())));
        map.put("isPrimary", s.getIsPrimary());
        map.put("sourceTemplateId", s.getSourceTemplateId());
        map.put("sourceScheduleId", s.getSourceScheduleId());
        map.put("earlyEnd", s.getEarlyEnd());
        map.put("earlyEndTime", s.getEarlyEndTime());
        map.put("archivedTime", s.getArchivedTime());
        map.put("remark", s.getRemark());
        map.put("createTime", s.getCreateTime());
        map.put("updateTime", s.getUpdateTime());
        map.put("itemCount", items == null ? 0 : items.size());
        map.put("trainingDays", items == null ? Collections.emptyList() : items.stream()
                .map(TrainingScheduleItem::getTrainingDay).filter(Objects::nonNull)
                .distinct().sorted().collect(Collectors.toList()));
        return map;
    }

    private Map<String, Object> buildItemView(TrainingScheduleItem item, TrainingAction action) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", item.getId());
        map.put("scheduleId", item.getScheduleId());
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
        map.put("restSeconds", item.getRestSeconds());
        map.put("missing", action == null);
        return map;
    }

    private List<Map<String, Object>> buildWeeklyPlan(List<TrainingScheduleItem> items,
                                                      Map<Long, TrainingAction> actionMap) {
        List<Map<String, Object>> days = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            List<Map<String, Object>> list = new ArrayList<>();
            for (TrainingScheduleItem item : items) {
                if (item.getTrainingDay() != null && item.getTrainingDay() == day) {
                    list.add(buildItemView(item, actionMap.get(item.getActionId())));
                }
            }
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("day", day);
            d.put("label", "周" + "一二三四五六日".charAt(day - 1));
            d.put("items", list);
            days.add(d);
        }
        return days;
    }

    private String statusLabel(Integer status) {
        if (status == null || status < 0 || status >= STATUS_LABELS.length) return "未知";
        return STATUS_LABELS[status];
    }

    private String sessionStatusLabel(Integer status) {
        if (status == null) return "未知";
        switch (status) {
            case 0: return "进行中";
            case 1: return "已完成";
            case 2: return "已中断";
            default: return "未知";
        }
    }

    private Date parseDate(String value) {
        if (value == null || value.trim().isEmpty()) return null;
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setLenient(false);
            return sdf.parse(value.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private String fmt(Date date) {
        return new SimpleDateFormat("yyyy-MM-dd").format(date);
    }

    private Date truncate(Date date) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTime();
    }

    private Date addDays(Date date, int days) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        c.add(Calendar.DAY_OF_YEAR, days);
        return c.getTime();
    }

    private long daysBetween(Date start, Date end) {
        return (truncate(end).getTime() - truncate(start).getTime()) / (24 * 3600 * 1000L);
    }

    private int isoWeekday(Date date) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        return dow == Calendar.SUNDAY ? 7 : dow - 1;
    }
}
