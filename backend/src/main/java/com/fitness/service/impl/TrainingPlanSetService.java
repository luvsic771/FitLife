package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.fitness.entity.*;
import com.fitness.mapper.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.Resource;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Stage 3 plan-set / schedule status support.
 */
@Service
public class TrainingPlanSetService {

    @Resource private TrainingPlanSetMapper planSetMapper;
    @Resource private TrainingScheduleMapper scheduleMapper;
    @Resource private TrainingScheduleItemMapper itemMapper;
    @Resource private TrainingSessionMapper sessionMapper;

    /** Generate missing plan sets for all items of a schedule. */
    @Transactional
    public void ensurePlanSets(Long scheduleId) {
        TrainingSchedule schedule = scheduleMapper.selectById(scheduleId);
        if (schedule == null) return;
        List<TrainingScheduleItem> items = itemMapper.selectList(new QueryWrapper<TrainingScheduleItem>()
                .eq("schedule_id", scheduleId).orderByAsc("sort_order").orderByAsc("id"));
        for (TrainingScheduleItem item : items) {
            int n = item.getPlannedSets() == null ? 0 : item.getPlannedSets();
            for (int no = 1; no <= n; no++) {
                Long exists = planSetMapper.selectCount(new QueryWrapper<TrainingPlanSet>()
                        .eq("schedule_item_id", item.getId()).eq("set_no", no));
                if (exists != null && exists > 0) continue;
                TrainingPlanSet p = new TrainingPlanSet();
                p.setUserId(schedule.getUserId());
                p.setScheduleId(scheduleId);
                p.setScheduleItemId(item.getId());
                p.setSetNo(no);
                p.setPlannedWeight(item.getPlannedWeight());
                p.setPlannedReps(item.getPlannedReps());
                p.setStatus(0);
                p.setIsRemoved(0);
                p.setCreateTime(new Date());
                planSetMapper.insert(p);
            }
        }
    }

    public List<TrainingPlanSet> list(Long scheduleId) {
        return planSetMapper.selectList(new QueryWrapper<TrainingPlanSet>()
                .eq("schedule_id", scheduleId)
                .orderByAsc("schedule_item_id").orderByAsc("set_no"));
    }

    public List<TrainingPlanSet> pending(Long scheduleId) {
        return planSetMapper.selectList(new QueryWrapper<TrainingPlanSet>()
                .eq("schedule_id", scheduleId).eq("status", 0).eq("is_removed", 0)
                .orderByAsc("schedule_item_id").orderByAsc("set_no"));
    }

    /** Atomically make the first completed attempt effective. */
    @Transactional
    public boolean markEffective(Long planSetId, Long setRecordId) {
        TrainingPlanSet p = planSetMapper.selectById(planSetId);
        if (p == null || p.getStatus() == null || p.getStatus() != 0 || p.getEffectiveSetRecordId() != null) {
            return false;
        }
        int updated = planSetMapper.update(null, new UpdateWrapper<TrainingPlanSet>()
                .eq("id", planSetId).eq("status", 0).isNull("effective_set_record_id")
                .set("status", 1).set("effective_set_record_id", setRecordId)
                .set("update_time", new Date()));
        return updated == 1;
    }

    @Transactional
    public boolean abandon(Long planSetId, Long userId) {
        TrainingPlanSet p = planSetMapper.selectById(planSetId);
        if (p == null || !userId.equals(p.getUserId()) || p.getStatus() == null || p.getStatus() != 0
                || (p.getIsRemoved() != null && p.getIsRemoved() == 1)) {
            return false;
        }
        int updated = planSetMapper.update(null, new UpdateWrapper<TrainingPlanSet>()
                .eq("id", planSetId).eq("status", 0)
                .set("status", 2).set("abandoned_at", new Date()).set("update_time", new Date()));
        return updated == 1;
    }

    @Transactional
    public boolean remove(Long planSetId, Long userId) {
        TrainingPlanSet p = planSetMapper.selectById(planSetId);
        if (p == null || !userId.equals(p.getUserId())) return false;
        if (p.getIsRemoved() != null && p.getIsRemoved() == 1) return true;
        planSetMapper.update(null, new UpdateWrapper<TrainingPlanSet>()
                .eq("id", planSetId).set("is_removed", 1).set("removed_at", new Date())
                .set("update_time", new Date()));
        return true;
    }

    /** Recompute arrangement status from plan sets and sessions. */
    @Transactional
    public void recomputeSchedule(Long scheduleId) {
        TrainingSchedule s = scheduleMapper.selectById(scheduleId);
        if (s == null) return;
        if (s.getIsArchived() != null && s.getIsArchived() == 1) return;
        if (s.getStatus() != null && s.getStatus() == 4) return;
        ensurePlanSets(scheduleId);
        List<TrainingPlanSet> sets = list(scheduleId);
        int total = sets.size();
        int completed = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 1).count();
        int abandoned = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 2).count();
        int remaining = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 0
                && (x.getIsRemoved() == null || x.getIsRemoved() == 0)).count();
        int removed = (int) sets.stream().filter(x -> x.getIsRemoved() != null && x.getIsRemoved() == 1).count();
        List<TrainingSession> sessions = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("schedule_id", scheduleId).orderByAsc("start_time"));
        boolean active = sessions.stream().anyMatch(x -> x.getStatus() != null && (x.getStatus() == 0 || x.getStatus() == 3));
        boolean completedSession = sessions.stream().anyMatch(x -> x.getStatus() != null && x.getStatus() == 1);
        int newStatus;
        String display = null;
        if (active) newStatus = 1;
        else if (total > 0 && completed == 0 && remaining == 0) {
            newStatus = 3;
            display = abandoned > 0 ? "全部计划组已放弃" : "全部计划组已移除";
        } else if (sessions.isEmpty()) newStatus = 0;
        else if (completed > 0 && remaining == 0 && completedSession) {
            newStatus = 2;
            if (abandoned > 0) display = "已完成（放弃" + abandoned + "组）";
            else if (removed > 0) display = "已完成（移除" + removed + "组）";
        } else newStatus = 3;
        s.setStatus(newStatus);
        s.setStatusChangedAt(new Date());
        if (newStatus == 2) s.setCompletedAt(new Date());
        scheduleMapper.updateById(s);
    }

    public Map<String, Object> summary(Long scheduleId) {
        ensurePlanSets(scheduleId);
        List<TrainingPlanSet> sets = list(scheduleId);
        int total = sets.size();
        int completed = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 1).count();
        int abandoned = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 2).count();
        int removed = (int) sets.stream().filter(x -> x.getIsRemoved() != null && x.getIsRemoved() == 1).count();
        int remaining = (int) sets.stream().filter(x -> x.getStatus() != null && x.getStatus() == 0
                && (x.getIsRemoved() == null || x.getIsRemoved() == 0)).count();
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("totalPlanSets", total);
        m.put("completedPlanSets", completed);
        m.put("abandonedPlanSets", abandoned);
        m.put("removedPlanSets", removed);
        m.put("remainingPlanSets", remaining);
        Double rate = null;
        int denom = completed + remaining;
        if (denom > 0) rate = Math.round(completed * 10000.0 / denom) / 100.0;
        m.put("completionRate", rate);
        m.put("originalCompletionRate", total > 0 ? Math.round(completed * 10000.0 / total) / 100.0 : null);
        if (total > 0 && completed == 0 && remaining == 0) {
            m.put("displayStatus", abandoned > 0 ? "全部计划组已放弃" : "全部计划组已移除");
        } else if (completed > 0 && remaining == 0) {
            if (abandoned > 0) m.put("displayStatus", "已完成（放弃" + abandoned + "组）");
            else if (removed > 0) m.put("displayStatus", "已完成（移除" + removed + "组）");
        }
        return m;
    }

    /** Batch summaries for schedule list: one query for all plan sets (avoids N+1). */
    public Map<Long, Map<String,Object>> summaries(java.util.Collection<Long> scheduleIds) {
        Map<Long, Map<String,Object>> out = new LinkedHashMap<>();
        if (scheduleIds == null || scheduleIds.isEmpty()) return out;
        List<TrainingPlanSet> sets = planSetMapper.selectList(new QueryWrapper<TrainingPlanSet>()
                .in("schedule_id", scheduleIds));
        Map<Long, List<TrainingPlanSet>> group = sets.stream()
                .collect(Collectors.groupingBy(TrainingPlanSet::getScheduleId, LinkedHashMap::new, Collectors.toList()));
        for (Long id : scheduleIds) {
            List<TrainingPlanSet> list = group.getOrDefault(id, Collections.emptyList());
            int total = list.size();
            int completed = (int) list.stream().filter(x -> x.getStatus()!=null && x.getStatus()==1).count();
            int abandoned = (int) list.stream().filter(x -> x.getStatus()!=null && x.getStatus()==2).count();
            int remaining = (int) list.stream().filter(x -> x.getStatus()!=null && x.getStatus()==0
                    && (x.getIsRemoved()==null || x.getIsRemoved()==0)).count();
            int removed = (int) list.stream().filter(x -> x.getIsRemoved()!=null && x.getIsRemoved()==1).count();
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("totalPlanSets", total); m.put("completedPlanSets", completed);
            m.put("abandonedPlanSets", abandoned); m.put("removedPlanSets", removed);
            m.put("remainingPlanSets", remaining);
            int denom = completed + remaining;
            m.put("completionRate", denom > 0 ? Math.round(completed * 10000.0 / denom) / 100.0 : null);
            m.put("originalCompletionRate", total > 0 ? Math.round(completed * 10000.0 / total) / 100.0 : null);
            if (total > 0 && completed == 0 && remaining == 0) {
                m.put("displayStatus", abandoned > 0 ? "全部计划组已放弃" : "全部计划组已移除");
            } else if (completed > 0 && remaining == 0) {
                if (abandoned > 0) m.put("displayStatus", "已完成（放弃" + abandoned + "组）");
                else if (removed > 0) m.put("displayStatus", "已完成（移除" + removed + "组）");
            }
            out.put(id, m);
        }
        return out;
    }
}
