package com.example.aftersale.auth;

import com.example.aftersale.common.ApiError;
import com.example.aftersale.user.SysUser;
import com.example.aftersale.user.SysUserMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

@Component
public class AuthInterceptor implements HandlerInterceptor {
    private final TokenService tokenService;
    private final SysUserMapper userMapper;
    private final ObjectMapper objectMapper;

    public AuthInterceptor(TokenService tokenService, SysUserMapper userMapper, ObjectMapper objectMapper) {
        this.tokenService = tokenService;
        this.userMapper = userMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            write(response, 401, "AUTH_REQUIRED", "请先登录");
            return false;
        }
        var userId = tokenService.parseUserId(header.substring(7));
        if (userId.isEmpty()) {
            write(response, 401, "AUTH_EXPIRED", "登录状态已失效，请重新登录");
            return false;
        }
        SysUser user = userMapper.selectById(userId.get());
        if (user == null || !"ENABLED".equals(user.getStatus())) {
            write(response, 401, "AUTH_EXPIRED", "登录状态已失效，请重新登录");
            return false;
        }
        AuthContext.set(new CurrentUser(user.getId(), user.getUsername(), user.getRole()));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }

    private void write(HttpServletResponse response, int status, String code, String message) throws Exception {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(new ApiError(code, message)));
    }
}
