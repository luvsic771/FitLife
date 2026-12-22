package com.fitness.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingAction;
import com.fitness.mapper.TrainingActionMapper;
import com.fitness.service.ITrainingActionService;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import javax.annotation.Resource;

/**
 * 训练动作服务实现
 */
@Service
public class TrainingActionServiceImpl implements ITrainingActionService {

    @Resource
    private TrainingActionMapper trainingActionMapper;

    @Override
    public Result<Object> addAction(TrainingAction action) {
        Assert.hasText(action.getName(), "动作名称不能为空");
        Assert.notNull(action.getUserId(), "用户ID不能为空");
        action.setIsPublic(0);
        trainingActionMapper.insert(action);
        return Result.success(action);
    }

    @Override
    public Result<Object> updateAction(TrainingAction action) {
        if (action == null || action.getId() == null) {
            return Result.error(400, "动作ID不能为空");
        }
        TrainingAction existing = trainingActionMapper.selectById(action.getId());
        if (existing == null) {
            return Result.error(404, "训练动作不存在");
        }
        if (existing.getIsPublic() != null && existing.getIsPublic() == 1) {
            return Result.error(403, "不能修改公共动作");
        }
        if (action.getUserId() != null && existing.getUserId() != null && !action.getUserId().equals(existing.getUserId())) {
            return Result.error(403, "无权限修改此训练动作");
        }
        if (action.getName() != null) existing.setName(action.getName());
        if (action.getCategory() != null) existing.setCategory(action.getCategory());
        if (action.getMuscleGroup() != null) existing.setMuscleGroup(action.getMuscleGroup());
        if (action.getEquipment() != null) existing.setEquipment(action.getEquipment());
        if (action.getDescription() != null) existing.setDescription(action.getDescription());
        if (action.getVideoUrl() != null) existing.setVideoUrl(action.getVideoUrl());
        if (action.getImageUrl() != null) existing.setImageUrl(action.getImageUrl());
        trainingActionMapper.updateById(existing);
        return Result.success(existing);
    }

    @Override
    public Result<Object> deleteAction(Long userId, Long id) {
        TrainingAction existing = trainingActionMapper.selectById(id);
        if (existing == null) {
            return Result.success();
        }
        if (existing.getIsPublic() != null && existing.getIsPublic() == 1) {
            return Result.error(403, "不能删除公共动作");
        }
        if (userId != null && existing.getUserId() != null && !existing.getUserId().equals(userId)) {
            return Result.error(403, "无权限删除此训练动作");
        }
        trainingActionMapper.deleteById(id);
        return Result.success();
    }

    @Override
    public Result<Object> listActions(Long userId) {
        Assert.notNull(userId, "用户ID不能为空");
        QueryWrapper<TrainingAction> wrapper = new QueryWrapper<>();
        wrapper.and(w -> w.eq("is_public", 1).or().eq("user_id", userId));
        wrapper.eq("deleted", 0);
        return Result.success(trainingActionMapper.selectList(wrapper));
    }

    @Override
    public Result<Object> searchActions(Long userId, String keyword) {
        QueryWrapper<TrainingAction> wrapper = new QueryWrapper<>();
        if (userId != null) {
            wrapper.and(w -> w.eq("is_public", 1).or().eq("user_id", userId));
        } else {
            wrapper.eq("is_public", 1);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            wrapper.and(w -> w.like("name", k)
                    .or().like("category", k)
                    .or().like("muscle_group", k)
                    .or().like("equipment", k));
        }
        wrapper.eq("deleted", 0);
        wrapper.orderByDesc("id");
        return Result.success(trainingActionMapper.selectList(wrapper));
    }
}