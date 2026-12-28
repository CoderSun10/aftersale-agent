package com.example.aftersale.auth;

import com.example.aftersale.user.UserView;

public record LoginResponse(String token, UserView user) {
}
