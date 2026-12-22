package com.fitness.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.fitness.dto.Result;
import com.fitness.entity.BodyWeight;
import com.fitness.entity.User;
import com.fitness.mapper.BodyWeightMapper;
import com.fitness.mapper.UserMapper;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;

@RestController
@RequestMapping("/api/body-weights")
public class BodyWeightController {
    @Resource private BodyWeightMapper mapper;
    @Resource private UserMapper userMapper;

    @GetMapping
    public Result<Object> list(@RequestAttribute("currentUserId") Long userId) {
        List<BodyWeight> list = mapper.selectList(new QueryWrapper<BodyWeight>()
                .eq("user_id", userId).orderByDesc("date_known").orderByDesc("record_date").orderByDesc("id"));
        return Result.success(list);
    }

    @GetMapping("/trend")
    public Result<Object> trend(@RequestAttribute("currentUserId") Long userId,
                                @RequestParam(defaultValue = "90") Integer days) {
        Calendar c = Calendar.getInstance(); c.add(Calendar.DAY_OF_YEAR, -Math.min(Math.max(days,1),366));
        Date start = c.getTime();
        List<BodyWeight> list = mapper.selectList(new QueryWrapper<BodyWeight>()
                .eq("user_id", userId).eq("date_known", 1).ge("record_date", start)
                .orderByAsc("record_date").orderByAsc("id"));
        List<Map<String,Object>> out = new ArrayList<>();
        for (BodyWeight b : list) {
            Map<String,Object> m = new LinkedHashMap<>();
            m.put("date", new SimpleDateFormat("yyyy-MM-dd").format(b.getRecordDate()));
            m.put("weight", b.getWeight()); out.add(m);
        }
        return Result.success(out);
    }

    @PostMapping
    @Transactional
    public Result<Object> create(@RequestAttribute("currentUserId") Long userId, @RequestBody BodyWeight body) {
        if (body.getWeight() == null || body.getWeight().compareTo(BigDecimal.valueOf(30)) < 0
                || body.getWeight().compareTo(BigDecimal.valueOf(300)) > 0) return Result.error(400, "体重必须在30-300kg");
        if (body.getRecordDate() == null) return Result.error(400, "记录日期不能为空");
        body.setId(null); body.setUserId(userId); body.setDateKnown(1);
        body.setSource(body.getSource() == null ? 0 : body.getSource());
        body.setDeleted(0); body.setCreateTime(new Date()); body.setUpdateTime(new Date());
        mapper.insert(body);
        syncUser(userId);
        return Result.success(body);
    }

    @PutMapping("/{id}")
    @Transactional
    public Result<Object> update(@RequestAttribute("currentUserId") Long userId,
                                 @PathVariable Long id, @RequestBody BodyWeight body) {
        BodyWeight old = mapper.selectById(id);
        if (old == null || !userId.equals(old.getUserId())) return Result.error(404, "体重记录不存在");
        if (body.getWeight() == null || body.getWeight().compareTo(BigDecimal.valueOf(30)) < 0
                || body.getWeight().compareTo(BigDecimal.valueOf(300)) > 0) return Result.error(400, "体重必须在30-300kg");
        if (body.getRecordDate() != null) old.setRecordDate(body.getRecordDate());
        old.setWeight(body.getWeight()); old.setDateKnown(1); old.setUpdateTime(new Date());
        if (body.getNote() != null) old.setNote(body.getNote());
        mapper.updateById(old); syncUser(userId);
        return Result.success(old);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public Result<Object> delete(@RequestAttribute("currentUserId") Long userId, @PathVariable Long id) {
        BodyWeight old = mapper.selectById(id);
        if (old == null || !userId.equals(old.getUserId())) return Result.error(404, "体重记录不存在");
        mapper.deleteById(id);
        BigDecimal current = syncUser(userId);
        Map<String,Object> out = new LinkedHashMap<>();
        out.put("deletedId", id); out.put("currentWeight", current);
        return Result.success(out);
    }

    private BigDecimal syncUser(Long userId) {
        List<BodyWeight> dated = mapper.selectList(new QueryWrapper<BodyWeight>()
                .eq("user_id", userId).eq("date_known", 1).orderByDesc("record_date").orderByDesc("id").last("LIMIT 1"));
        BodyWeight latest = null;
        if (!dated.isEmpty()) latest = dated.get(0);
        else {
            List<BodyWeight> legacy = mapper.selectList(new QueryWrapper<BodyWeight>()
                    .eq("user_id", userId).eq("date_known", 0).orderByDesc("id").last("LIMIT 1"));
            if (!legacy.isEmpty()) latest = legacy.get(0);
        }
        User user = userMapper.selectById(userId);
        if (user != null) {
            user.setWeight(latest == null ? null : latest.getWeight().doubleValue());
            userMapper.updateById(user);
        }
        return latest == null ? null : latest.getWeight();
    }
}
