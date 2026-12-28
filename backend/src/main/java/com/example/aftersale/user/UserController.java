package com.example.aftersale.user;

import com.example.aftersale.auth.AuthContext;
import com.example.aftersale.common.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    public PageResult<UserView> list(@RequestParam(defaultValue = "1") int page,
                                     @RequestParam(defaultValue = "10") int size,
                                     @RequestParam(required = false) String username) {
        AuthContext.requireAdmin();
        return userService.list(page, Math.min(size, 100), username);
    }

    @PostMapping
    public UserView create(@RequestBody CreateUserRequest request) {
        AuthContext.requireAdmin();
        return userService.create(request.username(), request.password(), request.role());
    }

    @PutMapping("/{id}")
    public UserView update(@PathVariable Long id, @RequestBody UpdateUserRequest request) {
        AuthContext.requireAdmin();
        return userService.update(id, request.role(), request.status());
    }

    @PostMapping("/{id}/password")
    public Map<String, Boolean> resetPassword(@PathVariable Long id, @RequestBody ResetPasswordRequest request) {
        AuthContext.requireAdmin();
        userService.resetPassword(id, request.password());
        return Map.of("success", true);
    }

    public record CreateUserRequest(String username, String password, String role) {
    }

    public record UpdateUserRequest(String role, String status) {
    }

    public record ResetPasswordRequest(String password) {
    }
}
