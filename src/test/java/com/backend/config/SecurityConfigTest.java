package com.backend.config;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;

import com.backend.controller.AuthController;
import com.backend.entity.AdminUserEntity;
import com.backend.mapper.AdminUserMapper;
import com.backend.security.DatabaseUserDetailsService;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, DatabaseUserDetailsService.class})
@ContextConfiguration(classes = {AuthController.class, SecurityConfig.class, DatabaseUserDetailsService.class})
class SecurityConfigTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private AdminUserMapper adminUserMapper;

    @Test
    void csrfEndpointIsPublic() throws Exception {
        mockMvc.perform(get("/auth/csrf"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.headerName").value("X-CSRF-TOKEN"))
            .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void adminApiRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/events"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void stateChangingAdminApiRequiresCsrf() throws Exception {
        mockMvc.perform(post("/events").with(user("admin").roles("ADMIN")))
            .andExpect(status().isForbidden());
    }

    @Test
    void currentUserReturnsAuthenticatedAdmin() throws Exception {
        when(adminUserMapper.findByUsername("admin")).thenReturn(adminUser("{noop}unused"));

        mockMvc.perform(get("/auth/me").with(user("admin").roles("ADMIN")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.username").value("admin"))
            .andExpect(jsonPath("$.displayName").value("管理者"))
            .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void loginCreatesAuthenticatedSession() throws Exception {
        when(adminUserMapper.findByUsername("admin"))
            .thenReturn(adminUser(passwordEncoder.encode("correct-password")));

        mockMvc.perform(post("/auth/login")
                .with(csrf())
                .param("username", "admin")
                .param("password", "correct-password"))
            .andExpect(status().isNoContent());
    }

    private AdminUserEntity adminUser(String passwordHash) {
        AdminUserEntity user = new AdminUserEntity();
        user.setUsername("admin");
        user.setPasswordHash(passwordHash);
        user.setDisplayName("管理者");
        user.setRole("ADMIN");
        user.setEnabled(true);
        return user;
    }
}
