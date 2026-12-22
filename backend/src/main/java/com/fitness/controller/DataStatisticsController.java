package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.*;
import com.fitness.mapper.*;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/data/statistics")
public class DataStatisticsController {
    @Resource private TrainingSessionMapper sessionMapper;
    @Resource private TrainingSetRecordMapper setMapper;
    @Resource private TrainingPlanSetMapper planSetMapper;
    @Resource private TrainingActionMapper actionMapper;
    @Resource private TrainingRecordMapper recordMapper;

    @GetMapping("/overview")
    public Result<Object> overview(@RequestAttribute("currentUserId") Long userId) {
        List<TrainingSession> sessions = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).eq("status", 1));
        int count = sessions.size(); long duration = 0; List<Long> ids = new ArrayList<>();
        for (TrainingSession s : sessions) { ids.add(s.getId()); duration += s.getDurationSeconds() == null ? 0 : s.getDurationSeconds(); }
        Map<String,Object> m = new LinkedHashMap<>();
        m.put("trainingCount", count); m.put("totalDurationSeconds", duration);
        m.put("weekCount", countSince(userId, 7)); m.put("monthCount", countSince(userId, 30));
        m.put("totalVolume", volume(userId, ids, true).doubleValue());
        m.put("legacy", legacyStats(userId));
        return Result.success(m);
    }

    @GetMapping("/trend")
    public Result<Object> trend(@RequestAttribute("currentUserId") Long userId,
                                @RequestParam(defaultValue = "30") Integer days) {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -Math.min(Math.max(days,1),366));
        List<TrainingSession> sessions = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).eq("status", 1).ge("session_date", c.getTime()).orderByAsc("session_date"));
        Map<String,Map<String,Object>> map = new LinkedHashMap<>();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        for (TrainingSession s : sessions) {
            String d = f.format(s.getSessionDate());
            Map<String,Object> row = map.computeIfAbsent(d, k -> {
                Map<String,Object> x = new LinkedHashMap<>(); x.put("date", k); x.put("count", 0); x.put("volume", 0.0); return x;
            });
            row.put("count", ((Integer)row.get("count")) + 1);
            row.put("volume", ((Double)row.get("volume")) + volume(userId, Collections.singletonList(s.getId()), true).doubleValue());
        }
        return Result.success(new ArrayList<>(map.values()));
    }

    @GetMapping("/volume")
    public Result<Object> volume(@RequestAttribute("currentUserId") Long userId) {
        List<TrainingSession> sessions = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).eq("status", 1));
        List<Long> ids = new ArrayList<>();
        for (TrainingSession s : sessions) ids.add(s.getId());
        List<TrainingSetRecord> sets = sets(userId, ids);
        Map<String,Double> distribution = new LinkedHashMap<>();
        for (TrainingSetRecord r : sets) {
            if (!effective(r)) continue;
            TrainingAction a = actionMapper.selectById(r.getActionId());
            String group = a == null || a.getMuscleGroup() == null ? "未分类" : a.getMuscleGroup();
            double v = r.getActualWeight() == null || r.getActualReps() == null ? 0
                    : r.getActualWeight().doubleValue() * r.getActualReps();
            distribution.put(group, distribution.getOrDefault(group, 0.0) + v);
        }
        return Result.success(distribution);
    }

    @GetMapping("/strength")
    public Result<Object> strength(@RequestAttribute("currentUserId") Long userId) {
        List<TrainingSession> sessions = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).eq("status", 1));
        List<Long> ids = new ArrayList<>();
        for (TrainingSession s : sessions) ids.add(s.getId());
        Map<Long,Double> pr = new LinkedHashMap<>();
        for (TrainingSetRecord r : sets(userId, ids)) {
            if (!effective(r) || r.getActualWeight() == null) continue;
            pr.put(r.getActionId(), Math.max(pr.getOrDefault(r.getActionId(), 0.0), r.getActualWeight().doubleValue()));
        }
        List<Map<String,Object>> out = new ArrayList<>();
        for (Map.Entry<Long,Double> e : pr.entrySet()) {
            TrainingAction a = actionMapper.selectById(e.getKey());
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("actionId", e.getKey()); m.put("actionName", a == null ? null : a.getName()); m.put("maxWeight", e.getValue());
            out.add(m);
        }
        return Result.success(out);
    }

    @GetMapping("/sources")
    public Result<Object> sources(@RequestAttribute("currentUserId") Long userId) {
        Map<String,Object> m = new LinkedHashMap<>();
        m.put("newSessionCount", sessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("user_id", userId).eq("status", 1)));
        m.put("legacy", legacyStats(userId));
        return Result.success(m);
    }

    private long countSince(Long userId, int days) {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -days);
        Long n = sessionMapper.selectCount(new QueryWrapper<TrainingSession>().eq("user_id", userId)
                .eq("status", 1).ge("session_date", c.getTime()));
        return n == null ? 0 : n;
    }
    private List<TrainingSetRecord> sets(Long userId, List<Long> sessionIds) {
        if (sessionIds.isEmpty()) return Collections.emptyList();
        return setMapper.selectList(new QueryWrapper<TrainingSetRecord>().eq("user_id", userId)
                .in("session_id", sessionIds).eq("completed", 1));
    }
    private BigDecimal volume(Long userId, List<Long> sessionIds, boolean effectiveOnly) {
        BigDecimal v = BigDecimal.ZERO;
        for (TrainingSetRecord r : sets(userId, sessionIds)) {
            if (effectiveOnly && !effective(r)) continue;
            if (r.getActualWeight() == null || r.getActualReps() == null) continue;
            v = v.add(r.getActualWeight().multiply(BigDecimal.valueOf(r.getActualReps())));
        }
        return v;
    }
    private boolean effective(TrainingSetRecord r) {
        if (r.getPlanSetId() == null) return true;
        TrainingPlanSet p = planSetMapper.selectById(r.getPlanSetId());
        return p != null && r.getId().equals(p.getEffectiveSetRecordId());
    }
    private Map<String,Object> legacyStats(Long userId) {
        List<TrainingRecord> list = recordMapper.selectList(new QueryWrapper<TrainingRecord>()
                .eq("user_id", userId).eq("source_type", 0));
        Set<String> dates = new HashSet<>();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd");
        for (TrainingRecord r : list) if (r.getRecordDate() != null) dates.add(f.format(r.getRecordDate()));
        Map<String,Object> m = new LinkedHashMap<>();
        m.put("recordCount", list.size()); m.put("distinctDates", dates.size());
        m.put("source", "legacy"); m.put("note", "旧记录仅展示原始字段，不推算逐组/训练量/PR");
        return m;
    }
}
