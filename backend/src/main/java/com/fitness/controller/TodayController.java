package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingSchedule;
import com.fitness.entity.TrainingSession;
import com.fitness.mapper.TrainingScheduleMapper;
import com.fitness.mapper.TrainingSessionMapper;
import com.fitness.service.impl.TrainingPlanSetService;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/today")
public class TodayController {
    @Resource private TrainingScheduleMapper scheduleMapper;
    @Resource private TrainingSessionMapper sessionMapper;
    @Resource private TrainingPlanSetService planSetService;

    @GetMapping("/overview")
    public Result<Object> overview(@RequestAttribute("currentUserId") Long userId) {
        Date today = truncate(new Date());
        List<TrainingSchedule> schedules = scheduleMapper.selectList(new QueryWrapper<TrainingSchedule>()
                .eq("user_id", userId).eq("schedule_date", today).eq("schedule_type", 1)
                .eq("is_archived", 0).orderByAsc("create_time"));
        List<Map<String,Object>> scheduleViews = new ArrayList<>();
        for (TrainingSchedule s : schedules) {
            planSetService.ensurePlanSets(s.getId());
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("id", s.getId()); m.put("scheduleName", s.getScheduleName());
            m.put("status", s.getStatus()); m.put("scheduleDate", fmt(today));
            m.putAll(planSetService.summary(s.getId()));
            scheduleViews.add(m);
        }
        TrainingSession active = sessionMapper.selectOne(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).in("status", 0, 3).orderByDesc("id").last("LIMIT 1"));
        List<TrainingSession> recent = sessionMapper.selectList(new QueryWrapper<TrainingSession>()
                .eq("user_id", userId).in("status", 1, 2).orderByDesc("session_date").orderByDesc("id").last("LIMIT 5"));
        List<Map<String,Object>> recentViews = new ArrayList<>();
        for (TrainingSession s : recent) {
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("id", s.getId()); m.put("date", fmt(s.getSessionDate()));
            m.put("status", s.getStatus()); m.put("durationSeconds", s.getDurationSeconds());
            recentViews.add(m);
        }
        Map<String,Object> data = new LinkedHashMap<>();
        data.put("date", fmt(today)); data.put("schedules", scheduleViews);
        data.put("activeSession", active); data.put("recentSessions", recentViews);
        return Result.success(data);
    }

    private Date truncate(Date d) { Calendar c=Calendar.getInstance(); c.setTime(d); c.set(Calendar.HOUR_OF_DAY,0); c.set(Calendar.MINUTE,0); c.set(Calendar.SECOND,0); c.set(Calendar.MILLISECOND,0); return c.getTime(); }
    private String fmt(Date d) { return new SimpleDateFormat("yyyy-MM-dd").format(d); }
}
