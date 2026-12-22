package com.fitness.controller;

import com.fitness.dto.Result;
import com.fitness.entity.User;
import com.fitness.service.impl.UserServiceImpl;
import com.fitness.utils.JwtUtil;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import java.util.HashMap;
import java.util.Map;

/**
 * 用户控制器
 */
@RestController
@RequestMapping("/api/user")
public class UserController {

    @Resource
    private UserServiceImpl userService;

    @Resource
    private JwtUtil jwtUtil;

    @PostMapping("/register")
    public Result<User> register(@RequestBody User user) {
        Assert.hasText(user.getUsername(), "用户名不能为空");
        Assert.hasText(user.getPassword(), "密码不能为空");
        return userService.register(user.getUsername(), user.getPassword(), user.getNickname());
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody User user) {
        Assert.hasText(user.getUsername(), "用户名不能为空");
        Assert.hasText(user.getPassword(), "密码不能为空");
        Result<User> result = userService.login(user.getUsername(), user.getPassword());
        if (result.getData() != null) {
            Map<String, Object> data = new HashMap<>();
            data.put("token", jwtUtil.generateToken(result.getData().getId()));
            data.put("user", result.getData());
            return Result.success(data);
        }
        return Result.error(result.getCode(), result.getMessage());
    }

    @GetMapping("/info")
    public Result<User> info(@RequestAttribute("currentUserId") Long userId) {
        return userService.getUserById(userId);
    }

    @GetMapping("/training-profile")
    public Result<Map<String,Object>> trainingProfile(@RequestAttribute("currentUserId") Long userId) {
        Result<User> r = userService.getUserById(userId);
        User u = r.getData();
        Map<String,Object> m = new HashMap<>();
        if (u != null) {
            m.put("trainingGoal", u.getTrainingGoal());
            m.put("experienceLevel", u.getExperienceLevel());
            m.put("availableEquipment", u.getAvailableEquipment());
            m.put("weeklyFrequency", u.getWeeklyFrequency());
        }
        return Result.success(m);
    }

    @PutMapping("/training-profile")
    public Result<User> updateTrainingProfile(@RequestAttribute("currentUserId") Long userId, @RequestBody User body) {
        Result<User> rr = userService.getUserById(userId);
        User u = rr.getData();
        if (u == null) return Result.error(404, "用户不存在");
        u.setTrainingGoal(body.getTrainingGoal());
        u.setExperienceLevel(body.getExperienceLevel());
        u.setAvailableEquipment(body.getAvailableEquipment());
        u.setWeeklyFrequency(body.getWeeklyFrequency());
        userService.updateProfile(u);
        return Result.success(u);
    }

    @PutMapping("/profile")
    public Result<User> updateProfile(@RequestAttribute("currentUserId") Long userId, @RequestBody User user) {
        user.setId(userId);
        return userService.updateProfile(user);
    }
}