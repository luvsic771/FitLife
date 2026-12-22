package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.TrainingReminder;
import com.fitness.mapper.TrainingReminderMapper;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.Date;
import java.util.List;

@RestController
@RequestMapping("/api/reminders")
public class TrainingReminderController {
    @Resource private TrainingReminderMapper mapper;

    @GetMapping
    public Result<Object> list(@RequestAttribute("currentUserId") Long userId) {
        return Result.success(mapper.selectList(new QueryWrapper<TrainingReminder>()
                .eq("user_id", userId).orderByAsc("status").orderByAsc("remind_time")));
    }

    @PostMapping
    public Result<Object> create(@RequestAttribute("currentUserId") Long userId, @RequestBody TrainingReminder r) {
        if (r.getRemindTime() == null) return Result.error(400, "提醒时间不能为空");
        r.setId(null); r.setUserId(userId); r.setStatus(0); r.setEnabled(1); r.setDeleted(0);
        r.setCreateTime(new Date()); r.setUpdateTime(new Date());
        mapper.insert(r);
        return Result.success(r);
    }

    @PutMapping("/{id}")
    public Result<Object> update(@RequestAttribute("currentUserId") Long userId,
                                 @PathVariable Long id, @RequestBody TrainingReminder r) {
        TrainingReminder old = mapper.selectById(id);
        if (old == null || !userId.equals(old.getUserId())) return Result.error(404, "提醒不存在");
        if (r.getTitle() != null) old.setTitle(r.getTitle());
        if (r.getContent() != null) old.setContent(r.getContent());
        if (r.getRemindTime() != null) old.setRemindTime(r.getRemindTime());
        if (r.getPriority() != null) old.setPriority(r.getPriority());
        old.setUpdateTime(new Date());
        mapper.updateById(old);
        return Result.success(old);
    }

    @DeleteMapping("/{id}")
    public Result<Object> delete(@RequestAttribute("currentUserId") Long userId, @PathVariable Long id) {
        TrainingReminder old = mapper.selectById(id);
        if (old == null || !userId.equals(old.getUserId())) return Result.error(404, "提醒不存在");
        mapper.deleteById(id);
        return Result.success();
    }

    @GetMapping("/due")
    public Result<Object> due(@RequestAttribute("currentUserId") Long userId) {
        return Result.success(mapper.selectList(new QueryWrapper<TrainingReminder>()
                .eq("user_id", userId).eq("enabled", 1).eq("status", 0)
                .le("remind_time", new Date()).orderByAsc("remind_time")));
    }

    @PostMapping("/{id}/notified")
    public Result<Object> notified(@RequestAttribute("currentUserId") Long userId, @PathVariable Long id) {
        TrainingReminder r = mapper.selectById(id);
        if (r == null || !userId.equals(r.getUserId())) return Result.error(404, "提醒不存在");
        r.setLastNotifiedAt(new Date()); mapper.updateById(r);
        return Result.success(r);
    }

    @PostMapping("/{id}/complete")
    public Result<Object> complete(@RequestAttribute("currentUserId") Long userId, @PathVariable Long id) {
        return handle(userId, id, 1);
    }

    @PostMapping("/{id}/close")
    public Result<Object> close(@RequestAttribute("currentUserId") Long userId, @PathVariable Long id) {
        return handle(userId, id, 2);
    }

    private Result<Object> handle(Long userId, Long id, int status) {
        TrainingReminder r = mapper.selectById(id);
        if (r == null || !userId.equals(r.getUserId())) return Result.error(404, "提醒不存在");
        r.setStatus(status); r.setHandledAt(new Date()); mapper.updateById(r);
        return Result.success(r);
    }
}
