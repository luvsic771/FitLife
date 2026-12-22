package com.fitness.config;

import com.fitness.dto.Result;
import com.fitness.utils.JwtUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 登录拦截器
 */
@Component
@Slf4j
public class LoginInterceptor implements HandlerInterceptor {

    @Resource
    private JwtUtil jwtUtil;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String token = request.getHeader("Authorization");
        if (token == null || token.isEmpty()) {
            writeError(response, 401, "未登录，请先登录");
            return false;
        }

        if (jwtUtil.isExpired(token)) {
            writeError(response, 401, "登录已过期，请重新登录");
            return false;
        }

        Long userId = jwtUtil.parseToken(token);
        request.setAttribute("currentUserId", userId);
        return true;
    }

    private void writeError(HttpServletResponse response, int code, String message) {
        try {
            response.reset();
            response.setStatus(code);
            response.setContentType("application/json");
            response.setHeader("Access-Control-Allow-Origin", "*");
            response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
            response.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type");
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Access-Control-Max-Age", "3600");
            response.getOutputStream().write(Result.error(code, message).toString().getBytes("UTF-8"));
        } catch (Exception e) {
            log.error("写入响应失败", e);
        }
    }
}