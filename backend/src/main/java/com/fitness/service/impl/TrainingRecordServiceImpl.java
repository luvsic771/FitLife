package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingAction;
import com.fitness.entity.TrainingRecord;
import com.fitness.entity.TrainingSchedule;
import com.fitness.entity.TrainingScheduleItem;
import com.fitness.mapper.TrainingActionMapper;
import com.fitness.mapper.TrainingRecordMapper;
import com.fitness.mapper.TrainingScheduleItemMapper;
import com.fitness.mapper.TrainingScheduleMapper;
import com.fitness.service.ITrainingRecordService;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * 训练记录服务实现（阶段2：关联校验 + 快照 + 日期边界修复）
 */
@Service
public class TrainingRecordServiceImpl implements ITrainingRecordService {

    @Resource
    private TrainingRecordMapper trainingRecordMapper;
    @Resource
    private TrainingActionMapper trainingActionMapper;
    @Resource
    private TrainingScheduleMapper trainingScheduleMapper;
    @Resource
    private TrainingScheduleItemMapper trainingScheduleItemMapper;

    @Override
    public Result<Object> addRecord(TrainingRecord record) {
        Assert.notNull(record.getUserId(), "用户ID不能为空");
        String error = validateAndFill(record);
        if (error != null) return Result.error(400, error);
        if (record.getRecordDate() == null) record.setRecordDate(new Date());
        if (record.getSourceType() == null) record.setSourceType(2);
        if (record.getCompleted() == null) record.setCompleted(1);
        trainingRecordMapper.insert(record);
        return Result.success(record);
    }

    @Override
    public Result<Object> updateRecord(TrainingRecord record) {
        Assert.notNull(record.getId(), "记录ID不能为空");
        TrainingRecord existing = trainingRecordMapper.selectById(record.getId());
        if (existing == null) {
            return Result.error(404, "训练记录不存在");
        }
        if (record.getUserId() != null && !record.getUserId().equals(existing.getUserId())) {
            return Result.error(403, "无权限修改此训练记录");
        }
        // 已完成的会话汇总记录不允许通过普通编辑篡改（保护事实数据）
        if (existing.getSourceType() != null && existing.getSourceType() == 1) {
            return Result.error(409, "会话汇总记录不可直接修改，请在训练会话中处理");
        }
        TrainingRecord patch = new TrainingRecord();
        patch.setUserId(existing.getUserId());
        patch.setActionId(record.getActionId() != null ? record.getActionId() : existing.getActionId());
        patch.setScheduleId(record.getScheduleId() != null ? record.getScheduleId() : existing.getScheduleId());
        patch.setScheduleItemId(record.getScheduleItemId() != null ? record.getScheduleItemId() : existing.getScheduleItemId());
        String error = validateAndFill(patch);
        if (error != null) return Result.error(400, error);

        if (record.getPlanId() != null) existing.setPlanId(record.getPlanId());
        if (record.getActionId() != null) existing.setActionId(record.getActionId());
        if (record.getScheduleId() != null) existing.setScheduleId(record.getScheduleId());
        if (record.getScheduleItemId() != null) existing.setScheduleItemId(record.getScheduleItemId());
        if (record.getRecordDate() != null) existing.setRecordDate(record.getRecordDate());
        if (record.getSets() != null) existing.setSets(record.getSets());
        if (record.getReps() != null) existing.setReps(record.getReps());
        if (record.getWeight() != null) existing.setWeight(record.getWeight());
        if (record.getNote() != null) existing.setNote(record.getNote());
        existing.setActionNameSnapshot(patch.getActionNameSnapshot());
        existing.setScheduleNameSnapshot(patch.getScheduleNameSnapshot());
        existing.setWeightType(patch.getWeightType());
        trainingRecordMapper.updateById(existing);
        return Result.success(existing);
    }

    @Override
    public Result<Object> deleteRecord(Long userId, Long id) {
        TrainingRecord existing = trainingRecordMapper.selectById(id);
        if (existing == null) {
            return Result.success();
        }
        if (userId != null && existing.getUserId() != null && !existing.getUserId().equals(userId)) {
            return Result.error(403, "无权限删除此训练记录");
        }
        trainingRecordMapper.deleteById(id);
        return Result.success();
    }

    @Override
    public Result<Object> listRecords(Long userId, Long planId) {
        if (planId == null) {
            return Result.success(java.util.Collections.emptyList());
        }
        return Result.success(trainingRecordMapper.selectByPlanId(planId, userId));
    }

    @Override
    public Result<Object> listRecordsByDateRange(Long userId, String startDate, String endDate) {
        Assert.notNull(userId, "用户ID不能为空");
        Date start = parseDate(startDate);
        Date end = parseDate(endDate);
        QueryWrapper<TrainingRecord> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", userId);
        if (start != null) {
            wrapper.ge("record_date", start);
        }
        if (end != null) {
            // 左闭右开，避免漏掉结束日当天记录（B-04）
            wrapper.lt("record_date", addDays(end, 1));
        }
        wrapper.orderByDesc("record_date").orderByDesc("id");
        List<TrainingRecord> list = trainingRecordMapper.selectList(wrapper);
        return Result.success(list);
    }

    // ------------------------------------------------------------ 内部辅助

    private String validateAndFill(TrainingRecord record) {
        if (record.getActionId() == null) return "动作ID不能为空";
        TrainingAction action = trainingActionMapper.selectById(record.getActionId());
        if (action == null) return "动作不存在或已删除";
        if (action.getIsActive() != null && action.getIsActive() == 0) return "动作已停用";
        boolean visible = (action.getIsPublic() != null && action.getIsPublic() == 1)
                || (record.getUserId() != null && record.getUserId().equals(action.getUserId()));
        if (!visible) return "无权限使用该动作";
        record.setActionNameSnapshot(action.getName());
        record.setWeightType(action.getWeightType() == null ? 0 : action.getWeightType());

        if (record.getScheduleId() != null) {
            TrainingSchedule schedule = trainingScheduleMapper.selectById(record.getScheduleId());
            if (schedule == null) return "训练安排不存在";
            if (!record.getUserId().equals(schedule.getUserId())) return "无权限关联该训练安排";
            record.setScheduleNameSnapshot(schedule.getScheduleName());
            if (record.getScheduleItemId() != null) {
                TrainingScheduleItem item = trainingScheduleItemMapper.selectById(record.getScheduleItemId());
                if (item == null || !record.getScheduleId().equals(item.getScheduleId())) {
                    return "安排动作不属于该训练安排";
                }
                if (!record.getActionId().equals(item.getActionId())) {
                    return "动作与安排动作不一致";
                }
            }
        } else if (record.getScheduleItemId() != null) {
            return "关联安排动作时必须同时提供安排ID";
        }

        if (record.getSets() != null && record.getSets() < 0) return "组数不能为负";
        if (record.getReps() != null && record.getReps() < 0) return "次数不能为负";
        if (record.getWeight() != null && record.getWeight() < 0) return "重量不能为负";
        if (record.getWeight() != null) {
            record.setWeight(BigDecimal.valueOf(record.getWeight())
                    .setScale(2, RoundingMode.HALF_UP).doubleValue());
        }
        return null;
    }

    private Date parseDate(String dateStr) {
        try {
            if (dateStr == null || dateStr.isEmpty()) return null;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setLenient(false);
            return sdf.parse(dateStr);
        } catch (Exception e) {
            return null;
        }
    }

    private Date addDays(Date date, int days) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.setTime(date);
        c.add(java.util.Calendar.DAY_OF_YEAR, days);
        return c.getTime();
    }
}
