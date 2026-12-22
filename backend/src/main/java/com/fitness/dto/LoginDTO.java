package com.fitness.dto;

import lombok.Data;

/**
 * 登录数据传输对象
 */
@Data
public class LoginDTO {
    private String username;
    private String password;
}