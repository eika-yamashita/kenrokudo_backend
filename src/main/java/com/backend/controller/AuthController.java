package com.backend.controller;

import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.backend.entity.AdminUserEntity;
import com.backend.mapper.AdminUserMapper;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.web.csrf.CsrfToken;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AdminUserMapper adminUserMapper;

    public AuthController(AdminUserMapper adminUserMapper) {
        this.adminUserMapper = adminUserMapper;
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken csrfToken) {
        return Map.of(
            "headerName", csrfToken.getHeaderName(),
            "token", csrfToken.getToken()
        );
    }

    @GetMapping("/me")
    public Map<String, String> me(HttpServletRequest request) {
        AdminUserEntity user = adminUserMapper.findByUsername(request.getUserPrincipal().getName());
        if (user == null || !user.isEnabled()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "ログインが必要です");
        }
        return Map.of(
            "username", user.getUsername(),
            "displayName", user.getDisplayName(),
            "role", user.getRole()
        );
    }
}
