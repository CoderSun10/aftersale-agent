package com.example.aftersale.common;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.example.aftersale.rule.RuleService;
import com.example.aftersale.user.SysUser;
import com.example.aftersale.user.SysUserMapper;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
public class DataInitializer implements ApplicationRunner {
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final RuleService ruleService;

    public DataInitializer(SysUserMapper userMapper, PasswordEncoder passwordEncoder, RuleService ruleService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.ruleService = ruleService;
    }

    @Override
    public void run(ApplicationArguments args) {
        SysUser admin = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, "admin"));
        if (admin == null) {
            admin = new SysUser();
            admin.setUsername("admin");
            admin.setPasswordHash(passwordEncoder.encode("Admin123!"));
            admin.setRole("ADMIN");
            admin.setStatus("ENABLED");
            admin.setCreatedAt(LocalDateTime.now());
            admin.setUpdatedAt(LocalDateTime.now());
            userMapper.insert(admin);
        }
        ruleService.ensureInitialRules(admin.getId());
    }
}
