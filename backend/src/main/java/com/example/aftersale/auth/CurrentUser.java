package com.example.aftersale.auth;

public record CurrentUser(Long id, String username, String role) {
    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }
}
