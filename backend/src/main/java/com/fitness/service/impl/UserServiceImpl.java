package com.fitness.service.impl;

import com.fitness.dto.Result;
import com.fitness.entity.User;
import com.fitness.mapper.UserMapper;
import com.fitness.service.IUserService;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.Assert;

import javax.annotation.Resource;

/**
 * 用户服务实现
 */
@Service
@Slf4j
public class UserServiceImpl implements IUserService {

    @Resource
    private UserMapper userMapper;

    @Resource
    private PasswordEncoder passwordEncoder;

    @Override
    public Result<User> register(String username, String password, String nickname) {
        Assert.hasText(username, "用户名不能为空");
        Assert.hasText(password, "密码不能为空");

        User existing = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                .eq("username", username));
        if (existing != null) {
            return Result.error(400, "用户名已存在");
        }

        User user = new User();
        user.setUsername(username);
        user.setNickname(nickname != null && !nickname.isEmpty() ? nickname : username);
        user.setPassword(passwordEncoder.encode(password));
        user.setGender(0);
        userMapper.insert(user);

        user.setPassword(null);
        return Result.success(user);
    }

    @Override
    public Result<User> login(String username, String password) {
        Assert.hasText(username, "用户名不能为空");
        Assert.hasText(password, "密码不能为空");

        User user = userMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<User>()
                .eq("username", username));
        if (user == null) {
            return Result.error(401, "用户名或密码错误");
        }

        boolean matches = false;
        String stored = user.getPassword();
        if (stored != null) {
            if (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$")) {
                matches = passwordEncoder.matches(password, stored);
            } else {
                // 兼容旧的 MD5 密码，不修改现有数据
                matches = DigestUtils.md5Hex(password).equalsIgnoreCase(stored);
            }
        }

        if (!matches) {
            return Result.error(401, "用户名或密码错误");
        }

        user.setPassword(null);
        return Result.success(user);
    }

    @Override
    public Result<User> getUserById(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            return Result.error(404, "用户不存在");
        }
        user.setPassword(null);
        return Result.success(user);
    }

    @Override
    public Result<User> updateProfile(User user) {
        Assert.notNull(user.getId(), "用户ID不能为空");
        User existing = userMapper.selectById(user.getId());
        if (existing == null) {
            return Result.error(404, "用户不存在");
        }
        if (user.getNickname() != null) existing.setNickname(user.getNickname());
        if (user.getGender() != null) existing.setGender(user.getGender());
        if (user.getHeight() != null) existing.setHeight(user.getHeight());
        if (user.getWeight() != null) existing.setWeight(user.getWeight());
        if (user.getAge() != null) existing.setAge(user.getAge());
        if (user.getPhone() != null) existing.setPhone(user.getPhone());
        if (user.getEmail() != null) existing.setEmail(user.getEmail());
        userMapper.updateById(existing);
        existing.setPassword(null);
        return Result.success(existing);
    }
}