package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingRecord;
import com.fitness.mapper.GoalMapper;
import com.fitness.mapper.TrainingActionMapper;
import com.fitness.mapper.TrainingRecordMapper;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.text.SimpleDateFormat;
import java.util.*;

/**
 * 数据统计控制器
 */
@RestController
@RequestMapping("/api/statistics")
public class StatisticsController {

    @Resource
    private TrainingRecordMapper trainingRecordMapper;

    @Resource
    private TrainingActionMapper trainingActionMapper;

    @Resource
    private GoalMapper goalMapper;

    @GetMapping("/overview")
    public Result<Map<String, Object>> getOverview(@RequestAttribute("currentUserId") Long currentUserId) {
        Map<String, Object> data = new HashMap<>();
        QueryWrapper<TrainingRecord> recordWrapper = new QueryWrapper<>();
        recordWrapper.eq("user_id", currentUserId);
        data.put("totalRecords", trainingRecordMapper.selectCount(recordWrapper));

        QueryWrapper<com.fitness.entity.TrainingAction> actionWrapper = new QueryWrapper<>();
        actionWrapper.eq("user_id", currentUserId);
        data.put("totalActions", trainingActionMapper.selectCount(actionWrapper));

        QueryWrapper<com.fitness.entity.Goal> goalWrapper = new QueryWrapper<>();
        goalWrapper.eq("user_id", currentUserId);
        data.put("totalGoals", goalMapper.selectCount(goalWrapper));
        return Result.success(data);
    }

    @GetMapping("/trend")
    public Result<List<TrainingRecord>> getTrend(@RequestAttribute("currentUserId") Long currentUserId,
                                                  @RequestParam(defaultValue = "30") int days) {
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -days);
        List<TrainingRecord> list = trainingRecordMapper.selectByDateRange(currentUserId, cal.getTime(), new Date());
        return Result.success(list);
    }

    @GetMapping("/volume")
    public Result<Map<String, Object>> getVolume(@RequestAttribute("currentUserId") Long currentUserId,
                                                @RequestParam(required = false) Long planId,
                                                @RequestParam(required = false) String startDate,
                                                @RequestParam(required = false) String endDate) {
        Map<String, Object> result = new HashMap<>();
        QueryWrapper<TrainingRecord> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", currentUserId);
        if (planId != null) {
            wrapper.eq("plan_id", planId);
        }
        if (startDate != null && !startDate.isEmpty()) {
            wrapper.ge("record_date", startDate);
        }
        if (endDate != null && !endDate.isEmpty()) {
            wrapper.le("record_date", endDate);
        }
        List<TrainingRecord> records = trainingRecordMapper.selectList(wrapper);
        double totalVolume = 0.0;
        int validSets = 0;
        for (TrainingRecord r : records) {
            if (r.getSets() == null || r.getReps() == null || r.getWeight() == null) {
                continue;
            }
            if (r.getSets() <= 0 || r.getReps() <= 0 || r.getWeight() <= 0) {
                continue;
            }
            totalVolume += r.getSets() * r.getReps() * r.getWeight();
            validSets += r.getSets();
        }
        result.put("totalVolume", Math.round(totalVolume * 100.0) / 100.0);
        result.put("validSets", validSets);
        result.put("recordCount", records.size());
        return Result.success(result);
    }

    @GetMapping("/weekly-activity")
    public Result<Map<String, Object>> getWeeklyActivity(@RequestAttribute("currentUserId") Long currentUserId,
                                                          @RequestParam(required = false) String weekStart) {
        Map<String, Object> result = new HashMap<>();
        Calendar cal = Calendar.getInstance();
        cal.setFirstDayOfWeek(Calendar.MONDAY);
        if (StringUtils.hasText(weekStart)) {
            try {
                String[] parts = weekStart.split("-");
                cal.set(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2]));
            } catch (Exception e) {
                cal.setTime(new Date());
            }
        } else {
            cal.setTime(new Date());
        }
        cal.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
        Date start = cal.getTime();
        Calendar endCal = (Calendar) cal.clone();
        endCal.add(Calendar.DAY_OF_MONTH, 6);
        Date end = endCal.getTime();
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        String[] weekDays = {"周一", "周二", "周三", "周四", "周五", "周六", "周日"};
        List<Map<String, Object>> dailyActivity = new ArrayList<>();
        Calendar dayCal = (Calendar) cal.clone();
        for (int i = 0; i < 7; i++) {
            Date day = dayCal.getTime();
            Calendar dayStart = (Calendar) dayCal.clone();
            dayStart.set(Calendar.HOUR_OF_DAY, 0);
            dayStart.set(Calendar.MINUTE, 0);
            dayStart.set(Calendar.SECOND, 0);
            dayStart.set(Calendar.MILLISECOND, 0);
            Calendar dayEnd = (Calendar) dayStart.clone();
            dayEnd.set(Calendar.HOUR_OF_DAY, 23);
            dayEnd.set(Calendar.MINUTE, 59);
            dayEnd.set(Calendar.SECOND, 59);
            dayEnd.set(Calendar.MILLISECOND, 999);
            QueryWrapper<TrainingRecord> qw = new QueryWrapper<>();
            qw.eq("user_id", currentUserId).eq("deleted", 0).ge("record_date", dayStart.getTime()).le("record_date", dayEnd.getTime());
            long countLong = trainingRecordMapper.selectCount(qw);
            int count = (int) countLong;
            Map<String, Object> dayMap = new HashMap<>();
            dayMap.put("date", sdf.format(day));
            dayMap.put("dayOfWeek", weekDays[i]);
            dayMap.put("active", count > 0);
            dayMap.put("recordCount", count);
            dailyActivity.add(dayMap);
            dayCal.add(Calendar.DAY_OF_MONTH, 1);
        }
        int activeDays = 0;
        int recordCount = 0;
        for (Map<String, Object> d : dailyActivity) {
            if (Boolean.TRUE.equals(d.get("active"))) {
                activeDays++;
            }
            recordCount += (Integer) d.get("recordCount");
        }
        int streakDays = 0;
        List<TrainingRecord> allRecords = trainingRecordMapper.selectAllByUser(currentUserId);
        if (!allRecords.isEmpty()) {
            Set<String> activeDateSet = new HashSet<>();
            for (TrainingRecord tr : allRecords) {
                if (tr.getRecordDate() != null) {
                    activeDateSet.add(sdf.format(tr.getRecordDate()));
                }
            }
            Calendar checkCal = Calendar.getInstance();
            checkCal.setFirstDayOfWeek(Calendar.MONDAY);
            String todayStr = sdf.format(checkCal.getTime());
            if (!activeDateSet.contains(todayStr)) {
                checkCal.add(Calendar.DAY_OF_MONTH, -1);
            }
            while (true) {
                String ds = sdf.format(checkCal.getTime());
                if (activeDateSet.contains(ds)) {
                    streakDays++;
                    checkCal.add(Calendar.DAY_OF_MONTH, -1);
                } else {
                    break;
                }
            }
        }
        result.put("weekStart", sdf.format(start));
        result.put("weekEnd", sdf.format(end));
        result.put("activeDays", activeDays);
        result.put("recordCount", recordCount);
        result.put("streakDays", streakDays);
        result.put("dailyActivity", dailyActivity);
        return Result.success(result);
    }

    @GetMapping("/plan/completion")
    public Result<Map<String, Object>> getPlanCompletion(@RequestAttribute("currentUserId") Long currentUserId,
                                                         @RequestParam Long planId) {
        Map<String, Object> result = new HashMap<>();
        result.put("planId", planId);
        result.put("completedActionItems", 0);
        result.put("totalActionItems", 0);
        result.put("completionRate", 0.0);
        result.put("note", "训练安排模块待重构");
        return Result.success(result);
    }

    @GetMapping("/plan/compare")
    public Result<Map<String, Object>> comparePlan(@RequestAttribute("currentUserId") Long currentUserId,
                                                    @RequestParam Long planId) {
        Map<String, Object> result = new HashMap<>();
        result.put("planId", planId);
        result.put("actualValidSets", 0);
        result.put("actualTotalVolume", 0.0);
        result.put("actualActionItems", 0);
        result.put("recordCount", 0);
        result.put("note", "训练安排模块待重构");
        return Result.success(result);
    }
}