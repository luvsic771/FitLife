package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.Goal;
import com.fitness.mapper.GoalMapper;
import com.fitness.mapper.BodyWeightMapper;
import com.fitness.mapper.TrainingSessionMapper;
import com.fitness.mapper.TrainingSetRecordMapper;
import com.fitness.entity.BodyWeight;
import com.fitness.entity.TrainingSession;
import com.fitness.entity.TrainingSetRecord;
import java.util.*;
import com.fitness.service.IGoalService;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import javax.annotation.Resource;

/**
 * 健身目标服务实现（阶段2：补齐归属校验 B-07）
 */
@Service
public class GoalServiceImpl implements IGoalService {

    @Resource
    private GoalMapper goalMapper;
    @Resource
    private BodyWeightMapper bodyWeightMapper;
    @Resource
    private TrainingSessionMapper trainingSessionMapper;
    @Resource
    private TrainingSetRecordMapper trainingSetRecordMapper;

    @Override
    public Result<Object> createGoal(Goal goal) {
        Assert.hasText(goal.getTitle(), "目标标题不能为空");
        Assert.notNull(goal.getUserId(), "用户ID不能为空");
        goalMapper.insert(goal);
        return Result.success(goal);
    }

    @Override
    public Result<Object> updateGoal(Goal goal) {
        Assert.notNull(goal.getId(), "目标ID不能为空");
        Goal existing = goalMapper.selectById(goal.getId());
        if (existing == null) {
            return Result.error(404, "健身目标不存在");
        }
        if (goal.getUserId() != null && !goal.getUserId().equals(existing.getUserId())) {
            return Result.error(403, "无权限修改此健身目标");
        }
        if (goal.getTitle() != null) existing.setTitle(goal.getTitle());
        if (goal.getDescription() != null) existing.setDescription(goal.getDescription());
        if (goal.getType() != null) existing.setType(goal.getType());
        if (goal.getTargetValue() != null) existing.setTargetValue(goal.getTargetValue());
        if (goal.getCurrentValue() != null) existing.setCurrentValue(goal.getCurrentValue());
        if (goal.getDeadline() != null) existing.setDeadline(goal.getDeadline());
        if (goal.getStatus() != null) existing.setStatus(goal.getStatus());
        if (goal.getGoalType() != null) existing.setGoalType(goal.getGoalType());
        if (goal.getActionId() != null) existing.setActionId(goal.getActionId());
        if (goal.getStartValue() != null) existing.setStartValue(goal.getStartValue());
        if (goal.getTargetSessions() != null) existing.setTargetSessions(goal.getTargetSessions());
        if (goal.getPeriodType() != null) existing.setPeriodType(goal.getPeriodType());
        goalMapper.updateById(existing);
        return Result.success(existing);
    }

    @Override
    public Result<Object> deleteGoal(Long userId, Long id) {
        Goal existing = goalMapper.selectById(id);
        if (existing == null) {
            return Result.success();
        }
        if (userId == null || !userId.equals(existing.getUserId())) {
            return Result.error(403, "无权限删除此健身目标");
        }
        goalMapper.deleteById(id);
        return Result.success();
    }

    @Override
    public Result<Object> listGoals(Long userId) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<Goal> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        List<Goal> list = goalMapper.selectList(wrapper);
        for (Goal g : list) recalc(g);
        return Result.success(list);
    }

    @Override
    public Result<Object> updateProgress(Long userId, Long id, Double currentValue) {
        Goal goal = goalMapper.selectById(id);
        if (goal == null) {
            return Result.error(404, "健身目标不存在");
        }
        if (userId == null || !userId.equals(goal.getUserId())) {
            return Result.error(403, "无权限修改此健身目标进度");
        }
        goal.setCurrentValue(currentValue);
        if (goal.getTargetValue() != null && goal.getTargetValue() != 0) {
            double progress = currentValue / goal.getTargetValue() * 100;
            if (progress >= 100) {
                goal.setStatus(1);
            }
        }
        goalMapper.updateById(goal);
        return Result.success(goal);
    }

    public Result<Object> classify(Long userId, Long id, Goal body) {
        Goal g = goalMapper.selectById(id);
        if (g == null || !userId.equals(g.getUserId())) return Result.error(404, "健身目标不存在");
        if (body.getGoalType() == null || body.getGoalType() < 0 || body.getGoalType() > 2) return Result.error(400, "目标类型不合法");
        g.setGoalType(body.getGoalType());
        g.setActionId(body.getActionId());
        g.setTargetSessions(body.getTargetSessions());
        if (body.getStartValue() != null) g.setStartValue(body.getStartValue());
        if (body.getTargetValue() != null) g.setTargetValue(body.getTargetValue());
        if (g.getGoalType() == 1 && g.getActionId() == null) return Result.error(400, "力量目标必须选择动作");
        if (g.getGoalType() == 2 && (g.getTargetSessions() == null || g.getTargetSessions() <= 0)) return Result.error(400, "频率目标必须填写每周次数");
        goalMapper.updateById(g); recalc(g); goalMapper.updateById(g);
        return Result.success(g);
    }

    private void recalc(Goal g) {
        if (g.getGoalType() == null) return;
        if (g.getGoalType() == 0) {
            List<BodyWeight> bw = bodyWeightMapper.selectList(new QueryWrapper<BodyWeight>()
                    .eq("user_id", g.getUserId()).eq("date_known", 1)
                    .orderByDesc("record_date").orderByDesc("id").last("LIMIT 1"));
            if (!bw.isEmpty()) g.setCurrentValue(bw.get(0).getWeight().doubleValue());
        } else if (g.getGoalType() == 1 && g.getActionId() != null) {
            List<TrainingSession> sessions = trainingSessionMapper.selectList(new QueryWrapper<TrainingSession>()
                    .eq("user_id", g.getUserId()).eq("status", 1));
            List<Long> ids = new ArrayList<>();
            for (TrainingSession s : sessions) ids.add(s.getId());
            if (!ids.isEmpty()) {
                List<TrainingSetRecord> sets = trainingSetRecordMapper.selectList(new QueryWrapper<TrainingSetRecord>()
                        .eq("action_id", g.getActionId()).eq("completed", 1).in("session_id", ids));
                double max = 0;
                for (TrainingSetRecord r : sets) if (r.getActualWeight() != null) max = Math.max(max, r.getActualWeight().doubleValue());
                g.setCurrentValue(max);
            }
        } else if (g.getGoalType() == 2) {
            Calendar c = Calendar.getInstance(); c.set(Calendar.DAY_OF_WEEK, Calendar.MONDAY);
            c.set(Calendar.HOUR_OF_DAY,0); c.set(Calendar.MINUTE,0); c.set(Calendar.SECOND,0);
            Date start = c.getTime();
            Long n = trainingSessionMapper.selectCount(new QueryWrapper<TrainingSession>()
                    .eq("user_id", g.getUserId()).eq("status", 1).ge("session_date", start));
            g.setCurrentValue(n == null ? 0 : n.doubleValue());
        }
        g.setLastCalculatedAt(new Date());
    }
}
