package com.example.aftersale.user;

import java.time.LocalDateTime;

public record UserView(Long id, String username, String role, String status,
                       LocalDateTime createdAt, LocalDateTime updatedAt) {
    public static UserView from(SysUser user) {
        return new UserView(user.getId(), user.getUsername(), user.getRole(), user.getStatus(),
                user.getCreatedAt(), user.getUpdatedAt());
    }
}
