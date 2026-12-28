package com.example.aftersale.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.user.SysUser;
import com.example.aftersale.user.SysUserMapper;
import com.example.aftersale.user.UserView;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class AuthService {
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public AuthService(SysUserMapper userMapper, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null || !StringUtils.hasText(request.username()) || !StringUtils.hasText(request.password())) {
            throw BusinessException.badRequest("VALIDATION_ERROR", "请输入账号和密码");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, request.username().trim()));
        if (user == null) {
            throw BusinessException.unauthorized("AUTH_INVALID", "账号或密码错误");
        }
        if ("DISABLED".equals(user.getStatus())) {
            throw BusinessException.unauthorized("ACCOUNT_DISABLED", "账号已停用");
        }
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw BusinessException.unauthorized("AUTH_INVALID", "账号或密码错误");
        }
        return new LoginResponse(tokenService.createToken(user.getId()), UserView.from(user));
    }

    public UserView me() {
        CurrentUser current = AuthContext.get();
        SysUser user = userMapper.selectById(current.id());
        if (user == null || !"ENABLED".equals(user.getStatus())) {
            throw BusinessException.unauthorized("AUTH_EXPIRED", "登录状态已失效，请重新登录");
        }
        return UserView.from(user);
    }
}
