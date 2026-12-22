package com.fitness.service;

import com.fitness.entity.User;
import com.fitness.dto.Result;

/**
 * 用户服务接口
 */
public interface IUserService {

    Result<User> register(String username, String password, String nickname);

    Result<User> login(String username, String password);

    Result<User> getUserById(Long id);

    Result<User> updateProfile(User user);
}