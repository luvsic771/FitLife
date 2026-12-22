package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.FinishSessionDTO;
import com.fitness.dto.Result;
import com.fitness.dto.SetSaveDTO;
import com.fitness.dto.StartSessionDTO;
import com.fitness.entity.*;
import com.fitness.mapper.*;
import com.fitness.service.ITrainingSessionService;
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
 * 训练会话服务实现（阶段2）
 */
@Service
public class TrainingSessionServiceImpl implements ITrainingSessionService {

    @Resource
    private TrainingSessionMapper trainingSessionMapper;
    @Resource
    private TrainingSessionActionMapper trainingSessionActionMapper;
    @Resource
    private TrainingSetRecordMapper trainingSetRecordMapper;
    @Resource
    private TrainingScheduleMapper trainingScheduleMapper;
    @Resource
    private TrainingScheduleItemMapper trainingScheduleItemMapper;
    @Resource
    private TrainingActionMapper trainingActionMapper;
    @Resource
    private TrainingRecordMapper trainingRecordMapper;
    @Resource
    private TrainingPlanSetMapper trainingPlanSetMapper;
    @Resource
    private TrainingPlanSetService planSetService;

    @Override
    @Transactional
    public Result<Object> startSession(Long userId, StartSessionDTO dto) {
        Assert.notNull(userId, "用户ID不能为空");
        Assert.notNull(dto, "开始训练参数不能为空");
        Date sessionDate = parseDate(dto.getSessionDate());
        if (sessionDate == null) sessionDate = truncate(new Date());
        Long activeCount = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).in("status", 0, 3));
        if (activeCount != null && activeCount > 0) {
            return Result.error(409, "已有进行中/暂停的训练会话，请先继续或结束");
        }

        TrainingSchedule schedule = null;
        List<TrainingPlanSet> pending = new ArrayList<>();
        if (dto.getScheduleId() != null) {
            schedule = trainingScheduleMapper.selectById(dto.getScheduleId());
            if (schedule == null || !userId.equals(schedule.getUserId())) return Result.error(404, "训练安排不存在");
            if (schedule.getIsArchived() != null && schedule.getIsArchived() == 1) return Result.error(409, "已归档安排不可开始");
            if (schedule.getScheduleType() != null && schedule.getScheduleType() == 0) return Result.error(409, "旧周期安排只读，请创建具体日期安排");
            int st = schedule.getStatus() == null ? 0 : schedule.getStatus();
            if (st == 2 || st == 4) return Result.error(409, "已完成/已跳过的安排不可开始");
            planSetService.ensurePlanSets(schedule.getId());
            pending = planSetService.pending(schedule.getId());
            if (pending.isEmpty()) return Result.error(409, "该安排没有剩余计划组");
        } else {
            if (dto.getActionIds() == null || dto.getActionIds().isEmpty()) return Result.error(400, "自由训练至少选择一个动作");
        }

        TrainingSession session = new TrainingSession();
        session.setUserId(userId);
        session.setSessionDate(schedule != null && schedule.getScheduleDate() != null ? schedule.getScheduleDate() : sessionDate);
        session.setScheduleId(schedule == null ? null : schedule.getId());
        session.setStartTime(new Date());
        session.setStatus(0);
        session.setPaused(0);
        session.setPausedSeconds(0);
        session.setTotalSeconds(0);
        session.setRestSeconds(0);
        session.setNote(dto.getNote());
        trainingSessionMapper.insert(session);

        if (schedule != null) {
            Map<Long, List<TrainingPlanSet>> byItem = pending.stream()
                    .collect(Collectors.groupingBy(TrainingPlanSet::getScheduleItemId, LinkedHashMap::new, Collectors.toList()));
            int order = 0;
            for (Map.Entry<Long, List<TrainingPlanSet>> e : byItem.entrySet()) {
                TrainingScheduleItem item = trainingScheduleItemMapper.selectById(e.getKey());
                if (item == null) continue;
                order++;
                TrainingSessionAction action = new TrainingSessionAction();
                action.setUserId(userId);
                action.setSessionId(session.getId());
                action.setActionId(item.getActionId());
                action.setScheduleItemId(item.getId());
                action.setSortOrder(order);
                action.setPlannedSets(e.getValue().size());
                action.setPlannedReps(item.getPlannedReps());
                action.setPlannedWeight(item.getPlannedWeight());
                action.setRestSeconds(item.getRestSeconds());
                action.setStatus(0);
                action.setIsExtra(0);
                trainingSessionActionMapper.insert(action);
                for (TrainingPlanSet p : e.getValue()) {
                    TrainingSetRecord r = new TrainingSetRecord();
                    r.setUserId(userId);
                    r.setSessionId(session.getId());
                    r.setSessionActionId(action.getId());
                    r.setActionId(item.getActionId());
                    r.setScheduleId(schedule.getId());
                    r.setScheduleItemId(item.getId());
                    r.setPlanSetId(p.getId());
                    r.setAttemptNo(1);
                    r.setSetIndex(p.getSetNo());
                    r.setPlannedWeight(p.getPlannedWeight());
                    r.setPlannedReps(p.getPlannedReps());
                    r.setWeightType(resolveWeightType(null, item.getActionId()));
                    r.setCompleted(0);
                    r.setSkipped(0);
                    trainingSetRecordMapper.insert(r);
                }
            }
            schedule.setStatus(1);
            schedule.setStatusChangedAt(new Date());
            trainingScheduleMapper.updateById(schedule);
        } else {
            int order = 0;
            for (Long actionId : dto.getActionIds()) {
                order++;
                TrainingAction action = trainingActionMapper.selectById(actionId);
                if (action == null) return Result.error(400, "动作不存在：" + actionId);
                if (action.getIsActive() != null && action.getIsActive() == 0) return Result.error(409, "动作已停用：" + action.getName());
                if (!isVisible(action, userId)) return Result.error(403, "无权限使用动作：" + action.getName());
                addSessionAction(userId, session.getId(), actionId, null, isoWeekday(sessionDate),
                        3, 10, BigDecimal.ZERO, 0, order);
            }
            List<TrainingSessionAction> extraActions = trainingSessionActionMapper.selectList(
                    new QueryWrapper<TrainingSessionAction>().eq("session_id", session.getId()));
            for (TrainingSessionAction a : extraActions) {
                a.setIsExtra(1);
                trainingSessionActionMapper.updateById(a);
                List<TrainingSetRecord> ss = trainingSetRecordMapper.selectList(
                        new QueryWrapper<TrainingSetRecord>().eq("session_action_id", a.getId()));
                for (TrainingSetRecord r : ss) { r.setPlanSetId(null); trainingSetRecordMapper.updateById(r); }
            }
        }
        return Result.success(buildDetail(session));
    }

    @Override
    public Result<Object> getSessionDetail(Long userId, Long id) {
        TrainingSession session = trainingSessionMapper.selectById(id);
        if (session == null || !userId.equals(session.getUserId())) {
            return Result.error(404, "训练会话不存在");
        }
        return Result.success(buildDetail(session));
    }

    @Override
    public Result<Object> listSessions(Long userId, String startDate, String endDate, Integer status) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<TrainingSession> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        Date start = parseDate(startDate);
        Date end = parseDate(endDate);
        if (start != null) wrapper.ge("session_date", start);
        if (end != null) wrapper.lt("session_date", addDays(truncate(end), 1));
        if (status != null) wrapper.eq("status", status);
        wrapper.orderByDesc("session_date").orderByDesc("id");
        List<TrainingSession> sessions = trainingSessionMapper.selectList(wrapper);
        List<Map<String, Object>> result = new ArrayList<>();
        for (TrainingSession s : sessions) {
            result.add(buildSummary(s));
        }
        return Result.success(result);
    }

    @Override
    public Result<Object> getActiveSession(Long userId) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<TrainingSession> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId).in("status", 0, 3)
                .orderByDesc("id").last("LIMIT 1");
        TrainingSession session = trainingSessionMapper.selectOne(wrapper);
        if (session == null) return Result.success(null);
        return Result.success(buildDetail(session));
    }

    @Override
    @Transactional
    public Result<Object> saveSet(Long userId, Long sessionId, SetSaveDTO dto) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            return Result.error(404, "训练会话不存在");
        }
        if (session.getStatus() != null && session.getStatus() != 0) {
            return Result.error(409, "已完成/已中断的会话不可修改逐组数据");
        }
        if (dto == null) return Result.error(400, "逐组数据不能为空");
        TrainingSetRecord existingRecord = null;
        if (dto.getId() != null) {
            existingRecord = trainingSetRecordMapper.selectById(dto.getId());
            if (existingRecord == null || !sessionId.equals(existingRecord.getSessionId())) return Result.error(404, "逐组记录不存在");
            dto.setSessionActionId(existingRecord.getSessionActionId());
            dto.setActionId(existingRecord.getActionId());
        }
        TrainingSessionAction sessionAction = null;
        if (dto.getSessionActionId() != null) {
            sessionAction = trainingSessionActionMapper.selectById(dto.getSessionActionId());
        } else if (dto.getActionId() != null) {
            sessionAction = trainingSessionActionMapper.selectOne(new QueryWrapper<TrainingSessionAction>()
                    .eq("session_id", sessionId).eq("action_id", dto.getActionId()).last("LIMIT 1"));
        }
        if (sessionAction == null || !sessionId.equals(sessionAction.getSessionId())) {
            return Result.error(404, "会话动作不存在");
        }
        if (dto.getActualReps() != null && dto.getActualReps() < 0) return Result.error(400, "实际次数不能为负");
        if (dto.getActualWeight() != null && dto.getActualWeight().compareTo(BigDecimal.ZERO) < 0) {
            return Result.error(400, "实际重量不能为负");
        }
        int completed = dto.getCompleted() == null ? 0 : dto.getCompleted();
        if (completed != 0 && completed != 1) return Result.error(400, "完成标记不合法");
        if (completed == 1 && (dto.getActualReps() == null || dto.getActualReps() <= 0)) {
            return Result.error(400, "标记完成时实际次数必须大于 0");
        }

        TrainingSetRecord record;
        if (dto.getId() != null) {
            record = existingRecord;
        } else {
            record = new TrainingSetRecord();
            record.setUserId(userId);
            record.setSessionId(sessionId);
            record.setSessionActionId(sessionAction.getId());
            record.setActionId(sessionAction.getActionId());
            record.setScheduleId(session.getScheduleId());
            record.setScheduleItemId(sessionAction.getScheduleItemId());
            int nextIndex = dto.getSetIndex() != null ? dto.getSetIndex()
                    : nextSetIndex(sessionId, sessionAction.getId());
            record.setSetIndex(nextIndex);
            record.setPlannedWeight(resolvePlannedWeight(dto, sessionAction));
            record.setPlannedReps(dto.getPlannedReps() != null ? dto.getPlannedReps() : sessionAction.getPlannedReps());
            record.setWeightType(resolveWeightType(dto.getWeightType(), sessionAction.getActionId()));
            record.setCompleted(0);
        }
        if (record.getPlanSetId() != null) {
            TrainingPlanSet ps = trainingPlanSetMapper.selectById(record.getPlanSetId());
            if (ps == null || (ps.getIsRemoved() != null && ps.getIsRemoved() == 1)) return Result.error(409, "计划组已移除/不存在");
            if (ps.getEffectiveSetRecordId() != null && ps.getEffectiveSetRecordId().equals(record.getId())) return Result.error(409, "有效完成数据请使用纠错接口修改");
            if (ps.getStatus() != null && ps.getStatus() != 0) return Result.error(409, "计划组已放弃/已完成");
        }
        if (dto.getActualWeight() != null) record.setActualWeight(dto.getActualWeight());
        if (dto.getActualReps() != null) record.setActualReps(dto.getActualReps());
        if (dto.getRestSeconds() != null) record.setRestSeconds(dto.getRestSeconds());
        if (dto.getNote() != null) record.setNote(dto.getNote());
        if (dto.getCompleted() != null) {
            record.setCompleted(completed);
            record.setCompletedTime(completed == 1 ? new Date() : null);
        }
        if (record.getId() == null) {
            trainingSetRecordMapper.insert(record);
        } else {
            trainingSetRecordMapper.updateById(record);
        }
        if (completed == 1 && record.getPlanSetId() != null) {
            if (!planSetService.markEffective(record.getPlanSetId(), record.getId())) return Result.error(409, "该计划组已完成，不能重复完成");
            if (session.getScheduleId() != null) planSetService.recomputeSchedule(session.getScheduleId());
        }
        refreshSessionActionStatus(sessionId, sessionAction.getId());
        return Result.success(setView(record));
    }

    @Override
    @Transactional
    public Result<Object> deleteSet(Long userId, Long sessionId, Long setId) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) {
            return Result.error(404, "训练会话不存在");
        }
        if (session.getStatus() != null && session.getStatus() != 0) {
            return Result.error(409, "已完成/已中断的会话不可修改逐组数据");
        }
        TrainingSetRecord record = trainingSetRecordMapper.selectById(setId);
        if (record != null && sessionId.equals(record.getSessionId())) {
            Long sessionActionId = record.getSessionActionId();
            trainingSetRecordMapper.deleteById(setId);
            refreshSessionActionStatus(sessionId, sessionActionId);
        }
        return Result.success();
    }

    @Override
    @Transactional
    public Result<Object> pauseSession(Long userId, Long id) {
        TrainingSession session = trainingSessionMapper.selectById(id);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || session.getStatus() != 0) return Result.error(409, "仅进行中的会话可暂停");
        if (session.getPaused() != null && session.getPaused() == 1) {
            return Result.success(buildSummary(session));
        }
        session.setStatus(3);
        session.setPaused(1);
        session.setPauseStartTime(new Date());
        trainingSessionMapper.updateById(session);
        return Result.success(buildSummary(session));
    }

    @Override
    @Transactional
    public Result<Object> resumeSession(Long userId, Long id) {
        TrainingSession session = trainingSessionMapper.selectById(id);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || session.getStatus() != 3) return Result.error(409, "仅已暂停的会话可恢复");
        if (session.getPaused() != null && session.getPaused() == 1) {
            accumulatePausedSeconds(session, new Date());
        }
        session.setStatus(0);
        session.setPaused(0);
        trainingSessionMapper.updateById(session);
        return Result.success(buildSummary(session));
    }

    @Override
    @Transactional
    public Result<Object> finishSession(Long userId, Long id, FinishSessionDTO dto) {
        TrainingSession session = trainingSessionMapper.selectById(id);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || (session.getStatus() != 0 && session.getStatus() != 3)) return Result.error(409, "会话已结束");
        Date now = new Date();
        accumulatePausedSeconds(session, now);
        int duration = dto != null && dto.getDurationSeconds() != null ? dto.getDurationSeconds()
                : (int) Math.max(0, (now.getTime() - session.getStartTime().getTime()) / 1000
                - (session.getPausedSeconds() == null ? 0 : session.getPausedSeconds()));
        session.setStatus(1);
        session.setEndTime(now);
        session.setEndReason(dto == null ? null : dto.getEndReason());
        session.setDurationSeconds(duration);
        session.setPaused(0);
        if (dto != null && dto.getNote() != null) session.setNote(dto.getNote());
        trainingSessionMapper.updateById(session);

        List<TrainingSessionAction> actions = trainingSessionActionMapper.selectList(
                new QueryWrapper<TrainingSessionAction>().eq("session_id", id).orderByAsc("sort_order"));
        List<TrainingRecord> created = new ArrayList<>();
        for (TrainingSessionAction action : actions) {
            List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(
                    new QueryWrapper<TrainingSetRecord>().eq("session_action_id", action.getId())
                            .orderByAsc("set_index"));
            List<TrainingSetRecord> done = new ArrayList<>();
            for (TrainingSetRecord r : sets) {
                if (r.getCompleted() == null || r.getCompleted() != 1) continue;
                if (r.getPlanSetId() != null) {
                    TrainingPlanSet p = trainingPlanSetMapper.selectById(r.getPlanSetId());
                    if (p == null || !r.getId().equals(p.getEffectiveSetRecordId())) continue;
                }
                done.add(r);
            }
            if (done.isEmpty()) continue;
            BigDecimal volume = BigDecimal.ZERO;
            int totalReps = 0;
            BigDecimal maxWeight = BigDecimal.ZERO;
            for (TrainingSetRecord s : done) {
                int reps = s.getActualReps() == null ? 0 : s.getActualReps();
                BigDecimal w = s.getActualWeight() == null ? BigDecimal.ZERO : s.getActualWeight();
                volume = volume.add(w.multiply(BigDecimal.valueOf(reps)));
                totalReps += reps;
                if (w.compareTo(maxWeight) > 0) maxWeight = w;
            }
            BigDecimal avgWeight = totalReps > 0
                    ? volume.divide(BigDecimal.valueOf(totalReps), 2, RoundingMode.HALF_UP)
                    : maxWeight;
            TrainingRecord record = new TrainingRecord();
            record.setUserId(userId);
            record.setActionId(action.getActionId());
            record.setScheduleId(session.getScheduleId());
            record.setScheduleItemId(action.getScheduleItemId());
            record.setSessionId(session.getId());
            record.setSourceType(1);
            record.setRecordDate(session.getSessionDate());
            record.setSets(done.size());
            // 聚合记录用于历史查询：sets=完成组数，reps=平均次数，weight=平均重量，
            // 使 sets*reps*weight 与逐组实际训练量近似一致；精确训练量以逐组记录为准。
            int avgReps = (int) Math.round(totalReps / (double) done.size());
            record.setReps(avgReps);
            record.setWeight(avgWeight.doubleValue());
            record.setNote(session.getNote());
            record.setCompleted(1);
            record.setDurationSeconds(duration);
            record.setWeightType(resolveWeightType(null, action.getActionId()));
            TrainingAction a = trainingActionMapper.selectById(action.getActionId());
            record.setActionNameSnapshot(a != null ? a.getName() : null);
            if (session.getScheduleId() != null) {
                TrainingSchedule schedule = trainingScheduleMapper.selectById(session.getScheduleId());
                record.setScheduleNameSnapshot(schedule != null ? schedule.getScheduleName() : null);
            }
            trainingRecordMapper.insert(record);
            created.add(record);
        }
        if (session.getScheduleId() != null) planSetService.recomputeSchedule(session.getScheduleId());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("session", buildSummary(session));
        if (session.getScheduleId() != null) {
            data.put("planSummary", planSetService.summary(session.getScheduleId()));
            data.put("planSets", planSetService.list(session.getScheduleId()));
        }
        data.put("recordCount", created.size());
        data.put("durationSeconds", duration);
        data.put("summary", buildFinishSummary(session.getId()));
        return Result.success(data);
    }

    @Override
    @Transactional
    public Result<Object> interruptSession(Long userId, Long id, FinishSessionDTO dto) {
        TrainingSession session = trainingSessionMapper.selectById(id);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || (session.getStatus() != 0 && session.getStatus() != 3)) return Result.error(409, "会话已结束");
        Date now = new Date();
        accumulatePausedSeconds(session, now);
        int duration = dto != null && dto.getDurationSeconds() != null ? dto.getDurationSeconds()
                : (int) Math.max(0, (now.getTime() - session.getStartTime().getTime()) / 1000
                - (session.getPausedSeconds() == null ? 0 : session.getPausedSeconds()));
        session.setStatus(2);
        session.setEndTime(now);
        session.setDurationSeconds(duration);
        session.setPaused(0);
        session.setEndReason(dto != null && dto.getEndReason() != null ? dto.getEndReason() : "用户中断");
        if (dto != null && dto.getNote() != null) session.setNote(dto.getNote());
        trainingSessionMapper.updateById(session);
        if (session.getScheduleId() != null) planSetService.recomputeSchedule(session.getScheduleId());
        return Result.success(buildSummary(session));
    }

    // ------------------------------------------------------------ 内部辅助

    /**
     * 暂停中结束时累计暂停秒数（以会话最近一次 update_time 作为暂停开始时间）。
     */
    private void accumulatePausedSeconds(TrainingSession session, Date now) {
        if (session.getPaused() == null || session.getPaused() != 1) {
            return;
        }
        Date pausedAt = session.getPauseStartTime();
        if (pausedAt == null) {
            return;
        }
        long seconds = Math.max(0, (now.getTime() - pausedAt.getTime()) / 1000);
        int current = session.getPausedSeconds() == null ? 0 : session.getPausedSeconds();
        session.setPausedSeconds(current + (int) seconds);
    }

    private void addSessionAction(Long userId, Long sessionId, Long actionId, Long scheduleItemId,
                                  Integer trainingDay, Integer sets, Integer reps, BigDecimal weight,
                                  Integer restSeconds, Integer sortOrder) {
        TrainingSessionAction action = new TrainingSessionAction();
        action.setUserId(userId);
        action.setSessionId(sessionId);
        action.setActionId(actionId);
        action.setScheduleItemId(scheduleItemId);
        action.setSortOrder(sortOrder == null ? 0 : sortOrder);
        action.setPlannedSets(sets == null ? 3 : sets);
        action.setPlannedReps(reps == null ? 10 : reps);
        action.setPlannedWeight(weight == null ? BigDecimal.ZERO : weight);
        action.setRestSeconds(restSeconds == null ? 0 : restSeconds);
        action.setStatus(0);
        trainingSessionActionMapper.insert(action);

        int n = Math.max(1, Math.min(10, action.getPlannedSets()));
        for (int i = 1; i <= n; i++) {
            TrainingSetRecord set = new TrainingSetRecord();
            set.setUserId(userId);
            set.setSessionId(sessionId);
            set.setSessionActionId(action.getId());
            set.setActionId(actionId);
            set.setScheduleItemId(scheduleItemId);
            set.setSetIndex(i);
            set.setPlannedWeight(action.getPlannedWeight());
            set.setPlannedReps(action.getPlannedReps());
            set.setWeightType(resolveWeightType(null, actionId));
            set.setCompleted(0);
            trainingSetRecordMapper.insert(set);
        }
    }

    private Map<String, Object> buildDetail(TrainingSession session) {
        List<TrainingSessionAction> actions = trainingSessionActionMapper.selectList(
                new QueryWrapper<TrainingSessionAction>().eq("session_id", session.getId())
                        .orderByAsc("sort_order").orderByAsc("id"));
        List<TrainingSetRecord> allSets = trainingSetRecordMapper.selectList(
                new QueryWrapper<TrainingSetRecord>().eq("session_id", session.getId())
                        .orderByAsc("session_action_id").orderByAsc("set_index"));
        Map<Long, List<TrainingSetRecord>> setMap = new LinkedHashMap<>();
        for (TrainingSetRecord s : allSets) {
            setMap.computeIfAbsent(s.getSessionActionId(), k -> new ArrayList<>()).add(s);
        }
        List<Long> actionIds = actions.stream().map(TrainingSessionAction::getActionId)
                .filter(Objects::nonNull).distinct().collect(Collectors.toList());
        Map<Long, TrainingAction> actionMap = new HashMap<>();
        if (!actionIds.isEmpty()) {
            for (TrainingAction a : trainingActionMapper.selectBatchIds(actionIds)) actionMap.put(a.getId(), a);
        }
        int totalSets = allSets.size();
        int completedSets = (int) allSets.stream().filter(s -> s.getCompleted() != null && s.getCompleted() == 1).count();
        int completedActions = 0;
        List<Map<String, Object>> actionViews = new ArrayList<>();
        for (TrainingSessionAction a : actions) {
            List<TrainingSetRecord> sets = setMap.getOrDefault(a.getId(), Collections.emptyList());
            long done = sets.stream().filter(s -> s.getCompleted() != null && s.getCompleted() == 1).count();
            if (!sets.isEmpty() && done == sets.size()) completedActions++;
            TrainingAction action = actionMap.get(a.getActionId());
            Map<String, Object> av = new LinkedHashMap<>();
            av.put("id", a.getId());
            av.put("actionId", a.getActionId());
            av.put("actionName", action != null ? action.getName() : null);
            av.put("muscleGroup", action != null ? action.getMuscleGroup() : null);
            av.put("equipment", action != null ? action.getEquipment() : null);
            av.put("weightType", action != null ? action.getWeightType() : 0);
            av.put("scheduleItemId", a.getScheduleItemId());
            av.put("plannedSets", a.getPlannedSets());
            av.put("plannedReps", a.getPlannedReps());
            av.put("plannedWeight", a.getPlannedWeight());
            av.put("restSeconds", a.getRestSeconds());
            av.put("status", a.getStatus());
            av.put("completedSets", done);
            av.put("totalSets", sets.size());
            av.put("sets", sets.stream().map(this::setView).collect(Collectors.toList()));
            actionViews.add(av);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("session", buildSummary(session));
        if (session.getScheduleId() != null) {
            data.put("planSummary", planSetService.summary(session.getScheduleId()));
            data.put("planSets", planSetService.list(session.getScheduleId()));
        }
        data.put("actions", actionViews);
        data.put("totalSets", totalSets);
        data.put("completedSets", completedSets);
        data.put("completedActions", completedActions);
        data.put("progress", totalSets == 0 ? 0 : Math.round(completedSets * 100.0 / totalSets));
        return data;
    }

    private Map<String, Object> buildSummary(TrainingSession s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", s.getId());
        map.put("userId", s.getUserId());
        map.put("sessionDate", s.getSessionDate() == null ? null : fmt(s.getSessionDate()));
        map.put("scheduleId", s.getScheduleId());
        map.put("startTime", s.getStartTime());
        map.put("endTime", s.getEndTime());
        map.put("durationSeconds", s.getDurationSeconds());
        map.put("paused", s.getPaused());
        map.put("pausedSeconds", s.getPausedSeconds());
        map.put("pauseStartTime", s.getPauseStartTime());
        map.put("status", s.getStatus());
        map.put("statusLabel", s.getStatus() == null ? "未知"
                : (s.getStatus() == 0 ? "进行中" : s.getStatus() == 1 ? "已完成"
                : s.getStatus() == 2 ? "已中断" : "已暂停"));
        map.put("note", s.getNote());
        map.put("endReason", s.getEndReason());
        map.put("createTime", s.getCreateTime());
        if (s.getScheduleId() != null) {
            TrainingSchedule schedule = trainingScheduleMapper.selectById(s.getScheduleId());
            map.put("scheduleName", schedule == null ? null : schedule.getScheduleName());
        }
        return map;
    }

    private Map<String, Object> setView(TrainingSetRecord s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", s.getId());
        map.put("sessionId", s.getSessionId());
        map.put("sessionActionId", s.getSessionActionId());
        map.put("actionId", s.getActionId());
        map.put("setIndex", s.getSetIndex());
        map.put("plannedWeight", s.getPlannedWeight());
        map.put("plannedReps", s.getPlannedReps());
        map.put("actualWeight", s.getActualWeight());
        map.put("actualReps", s.getActualReps());
        map.put("weightType", s.getWeightType());
        map.put("completed", s.getCompleted());
        map.put("completedTime", s.getCompletedTime());
        map.put("restSeconds", s.getRestSeconds());
        map.put("planSetId", s.getPlanSetId());
        map.put("attemptNo", s.getAttemptNo());
        map.put("skipped", s.getSkipped());
        map.put("correctedAt", s.getCorrectedAt());
        map.put("correctionCount", s.getCorrectionCount());
        map.put("version", s.getVersion());
        map.put("note", s.getNote());
        return map;
    }

    private int nextSetIndex(Long sessionId, Long sessionActionId) {
        List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(
                new QueryWrapper<TrainingSetRecord>().eq("session_action_id", sessionActionId));
        return sets.stream().map(TrainingSetRecord::getSetIndex)
                .filter(Objects::nonNull).max(Integer::compareTo).orElse(0) + 1;
    }

    private void refreshSessionActionStatus(Long sessionId, Long sessionActionId) {
        TrainingSessionAction action = trainingSessionActionMapper.selectById(sessionActionId);
        if (action == null) return;
        List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(
                new QueryWrapper<TrainingSetRecord>().eq("session_action_id", sessionActionId));
        long done = sets.stream().filter(s -> s.getCompleted() != null && s.getCompleted() == 1).count();
        if (done == 0) action.setStatus(0);
        else if (done == sets.size()) action.setStatus(2);
        else action.setStatus(1);
        trainingSessionActionMapper.updateById(action);
    }

    private BigDecimal resolvePlannedWeight(SetSaveDTO dto, TrainingSessionAction action) {
        if (dto.getPlannedWeight() != null) return dto.getPlannedWeight();
        return action.getPlannedWeight() == null ? BigDecimal.ZERO : action.getPlannedWeight();
    }

    private Integer resolveWeightType(Integer requested, Long actionId) {
        if (requested != null) return requested;
        TrainingAction action = trainingActionMapper.selectById(actionId);
        return action != null && action.getWeightType() != null ? action.getWeightType() : 0;
    }

    private boolean isVisible(TrainingAction action, Long userId) {
        return (action.getIsPublic() != null && action.getIsPublic() == 1)
                || (userId != null && userId.equals(action.getUserId()));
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

    private int isoWeekday(Date date) {
        Calendar c = Calendar.getInstance();
        c.setTime(date);
        int dow = c.get(Calendar.DAY_OF_WEEK);
        return dow == Calendar.SUNDAY ? 7 : dow - 1;
    }

    @Override
    @Transactional
    public Result<Object> skipSet(Long userId, Long sessionId, Long setId) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || (session.getStatus() != 0 && session.getStatus() != 3)) return Result.error(409, "会话已结束");
        TrainingSetRecord record = trainingSetRecordMapper.selectById(setId);
        if (record == null || !sessionId.equals(record.getSessionId())) return Result.error(404, "逐组记录不存在");
        if (record.getPlanSetId() != null) {
            TrainingPlanSet ps = trainingPlanSetMapper.selectById(record.getPlanSetId());
            if (ps != null && record.getId().equals(ps.getEffectiveSetRecordId())) return Result.error(409, "有效完成组不可跳过");
        }
        record.setSkipped(1);
        trainingSetRecordMapper.updateById(record);
        return Result.success(setView(record));
    }

    @Override
    @Transactional
    public Result<Object> abandonSet(Long userId, Long sessionId, Long setId) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || (session.getStatus() != 0 && session.getStatus() != 3)) return Result.error(409, "会话已结束");
        TrainingSetRecord record = trainingSetRecordMapper.selectById(setId);
        if (record == null || !sessionId.equals(record.getSessionId())) return Result.error(404, "逐组记录不存在");
        if (record.getPlanSetId() == null) return Result.error(400, "自由/加练组不支持永久放弃");
        if (!planSetService.abandon(record.getPlanSetId(), userId)) return Result.error(409, "计划组已完成/已放弃/已移除");
        record.setSkipped(1);
        trainingSetRecordMapper.updateById(record);
        if (session.getScheduleId() != null) planSetService.recomputeSchedule(session.getScheduleId());
        return Result.success(setView(record));
    }

    @Override
    @Transactional
    public Result<Object> correctSet(Long userId, Long sessionId, Long setId, Map<String, Object> body) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        TrainingSetRecord record = trainingSetRecordMapper.selectById(setId);
        if (record == null || !sessionId.equals(record.getSessionId())) return Result.error(404, "逐组记录不存在");
        if (record.getPlanSetId() == null) return Result.error(400, "自由/加练组不支持此纠错");
        TrainingPlanSet ps = trainingPlanSetMapper.selectById(record.getPlanSetId());
        if (ps == null || !record.getId().equals(ps.getEffectiveSetRecordId())) return Result.error(409, "仅有效完成记录可纠错");
        Integer version = body.get("expectedVersion") == null ? record.getVersion() : Integer.valueOf(String.valueOf(body.get("expectedVersion")));
        if (record.getVersion() != null && !record.getVersion().equals(version)) return Result.error(409, "数据已被修改，请刷新后重试");
        if (body.get("actualWeight") != null) record.setActualWeight(new BigDecimal(String.valueOf(body.get("actualWeight"))));
        if (body.get("actualReps") != null) record.setActualReps(Integer.valueOf(String.valueOf(body.get("actualReps"))));
        if (body.get("note") != null) record.setNote(String.valueOf(body.get("note")));
        if (record.getActualReps() == null || record.getActualReps() <= 0) return Result.error(400, "实际次数必须大于0");
        record.setCorrectedAt(new Date());
        record.setCorrectionCount((record.getCorrectionCount() == null ? 0 : record.getCorrectionCount()) + 1);
        record.setVersion((record.getVersion() == null ? 0 : record.getVersion()) + 1);
        trainingSetRecordMapper.updateById(record);
        TrainingRecord rec = trainingRecordMapper.selectOne(new QueryWrapper<TrainingRecord>()
                .eq("session_id", sessionId).eq("action_id", record.getActionId()).last("LIMIT 1"));
        if (rec != null) {
            List<TrainingSetRecord> done = trainingSetRecordMapper.selectList(new QueryWrapper<TrainingSetRecord>()
                    .eq("session_action_id", record.getSessionActionId()).eq("completed", 1));
            BigDecimal volume = BigDecimal.ZERO; int reps = 0;
            for (TrainingSetRecord r : done) {
                int rr = r.getActualReps() == null ? 0 : r.getActualReps();
                BigDecimal w = r.getActualWeight() == null ? BigDecimal.ZERO : r.getActualWeight();
                volume = volume.add(w.multiply(BigDecimal.valueOf(rr))); reps += rr;
            }
            if (!done.isEmpty()) {
                rec.setSets(done.size());
                rec.setReps((int) Math.round(reps / (double) done.size()));
                rec.setWeight(volume.divide(BigDecimal.valueOf(Math.max(reps,1)), 2, RoundingMode.HALF_UP).doubleValue());
                trainingRecordMapper.updateById(rec);
            }
        }
        Map<String,Object> out = new LinkedHashMap<>();
        out.put("set", setView(record)); out.put("version", record.getVersion());
        return Result.success(out);
    }

    private Map<String,Object> buildFinishSummary(Long sessionId) {
        List<TrainingSessionAction> actions = trainingSessionActionMapper.selectList(new QueryWrapper<TrainingSessionAction>().eq("session_id", sessionId));
        int planned = 0, done = 0; BigDecimal volume = BigDecimal.ZERO;
        for (TrainingSessionAction a : actions) {
            List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(new QueryWrapper<TrainingSetRecord>().eq("session_action_id", a.getId()));
            planned += sets.size();
            for (TrainingSetRecord r : sets) {
                if (r.getCompleted() != null && r.getCompleted() == 1) {
                    if (r.getPlanSetId() != null) {
                        TrainingPlanSet ps = trainingPlanSetMapper.selectById(r.getPlanSetId());
                        if (ps == null || !r.getId().equals(ps.getEffectiveSetRecordId())) continue;
                    }
                    done++;
                    int reps = r.getActualReps() == null ? 0 : r.getActualReps();
                    BigDecimal w = r.getActualWeight() == null ? BigDecimal.ZERO : r.getActualWeight();
                    volume = volume.add(w.multiply(BigDecimal.valueOf(reps)));
                }
            }
        }
        Map<String,Object> m = new LinkedHashMap<>();
        m.put("plannedSets", planned); m.put("completedSets", done); m.put("totalVolume", volume.doubleValue());
        return m;
    }

    @Override
    public Result<Object> replaceCandidates(Long userId, Long sessionId, Long sessionActionId) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        TrainingSessionAction sa = trainingSessionActionMapper.selectById(sessionActionId);
        if (sa == null || !sessionId.equals(sa.getSessionId())) return Result.error(404, "会话动作不存在");
        TrainingAction current = trainingActionMapper.selectById(sa.getActionId());
        List<TrainingAction> all = trainingActionMapper.selectList(new QueryWrapper<TrainingAction>()
                .eq("is_active", 1).orderByAsc("name"));
        List<Map<String,Object>> out = new ArrayList<>();
        for (TrainingAction a : all) {
            if (a.getId().equals(sa.getActionId()) || !isVisible(a, userId)) continue;
            int score = 0; List<String> reasons = new ArrayList<>();
            if (current != null && a.getMuscleGroup() != null && a.getMuscleGroup().equals(current.getMuscleGroup())) { score += 3; reasons.add("同目标肌群"); }
            if (current != null && a.getActionType() != null && a.getActionType().equals(current.getActionType())) { score += 2; reasons.add("同动作类型"); }
            if (current != null && a.getEquipment() != null && a.getEquipment().equals(current.getEquipment())) score += 1;
            if (score <= 0) continue;
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("actionId", a.getId()); m.put("actionName", a.getName());
            m.put("muscleGroup", a.getMuscleGroup()); m.put("equipment", a.getEquipment());
            m.put("actionType", a.getActionType()); m.put("score", score);
            m.put("reasons", reasons); out.add(m);
        }
        out.sort((x,y)->Integer.compare((Integer)y.get("score"),(Integer)x.get("score")));
        return Result.success(out.stream().limit(8).collect(Collectors.toList()));
    }

    @Override
    @Transactional
    public Result<Object> replaceAction(Long userId, Long sessionId, Long sessionActionId, Long newActionId) {
        TrainingSession session = trainingSessionMapper.selectById(sessionId);
        if (session == null || !userId.equals(session.getUserId())) return Result.error(404, "训练会话不存在");
        if (session.getStatus() == null || session.getStatus() != 0) return Result.error(409, "仅进行中的会话可替换动作");
        TrainingSessionAction sa = trainingSessionActionMapper.selectById(sessionActionId);
        if (sa == null || !sessionId.equals(sa.getSessionId())) return Result.error(404, "会话动作不存在");
        if (newActionId == null) return Result.error(400, "替换动作不能为空");
        TrainingAction na = trainingActionMapper.selectById(newActionId);
        if (na == null || !isVisible(na, userId)) return Result.error(403, "无权限使用该动作");
        List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(new QueryWrapper<TrainingSetRecord>().eq("session_action_id", sessionActionId));
        for (TrainingSetRecord r : sets) {
            if (r.getCompleted() != null && r.getCompleted() == 1) return Result.error(409, "该动作已有完成组，不能替换");
        }
        sa.setActionId(newActionId); trainingSessionActionMapper.updateById(sa);
        for (TrainingSetRecord r : sets) {
            r.setActionId(newActionId); r.setWeightType(resolveWeightType(null, newActionId));
            trainingSetRecordMapper.updateById(r);
        }
        return Result.success(buildDetail(session));
    }
}
