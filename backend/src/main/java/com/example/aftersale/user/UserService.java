package com.example.aftersale.user;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.BusinessException;
import com.example.aftersale.common.PageResult;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class UserService {
    private static final Set<String> ROLES = Set.of("ADMIN", "CUSTOMER_SERVICE");
    private static final Set<String> STATUSES = Set.of("ENABLED", "DISABLED");

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<UserView> list(int page, int size, String username) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(username)) {
            wrapper.like(SysUser::getUsername, username.trim());
        }
        wrapper.orderByAsc(SysUser::getId);
        Page<SysUser> result = userMapper.selectPage(new Page<>(page, size), wrapper);
        List<UserView> records = result.getRecords().stream().map(UserView::from).toList();
        return new PageResult<>(records, result.getTotal(), page, size);
    }

    public UserView create(String username, String password, String role) {
        validateUsername(username);
        validatePassword(password);
        validateRole(role);
        SysUser user = new SysUser();
        user.setUsername(username.trim());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setRole(role);
        user.setStatus("ENABLED");
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException ex) {
            throw BusinessException.conflict("USER_CONFLICT", "账号已存在");
        }
        return UserView.from(user);
    }

    public UserView update(Long id, String role, String status) {
        validateRole(role);
        if (!STATUSES.contains(status)) {
            throw BusinessException.badRequest("VALIDATION_ERROR", "用户状态不正确");
        }
        SysUser user = requireUser(id);
        if (AuthContext.get().id().equals(id) && "DISABLED".equals(status)) {
            throw BusinessException.badRequest("USER_DISABLE_SELF", "不能停用当前登录账号");
        }
        user.setRole(role);
        user.setStatus(status);
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return UserView.from(user);
    }

    public void resetPassword(Long id, String password) {
        validatePassword(password);
        SysUser user = requireUser(id);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
    }

    private SysUser requireUser(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("USER_NOT_FOUND", "用户不存在");
        }
        return user;
    }

    private void validateUsername(String username) {
        if (!StringUtils.hasText(username)) {
            throw BusinessException.badRequest("VALIDATION_ERROR", "请输入账号");
        }
    }

    private void validatePassword(String password) {
        if (password == null || password.length() < 6) {
            throw BusinessException.badRequest("USER_PASSWORD_SHORT", "密码至少 6 位");
        }
    }

    private void validateRole(String role) {
        if (!ROLES.contains(role)) {
            throw BusinessException.badRequest("USER_ROLE_INVALID", "角色不正确");
        }
    }
}
