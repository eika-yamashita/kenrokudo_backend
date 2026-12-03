package com.backend.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.backend.entity.AdminUserEntity;
import com.backend.mapper.AdminUserMapper;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@ConditionalOnProperty(name = "app.auth.initialization-enabled", havingValue = "true", matchIfMissing = true)
public class AdminUserBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminUserBootstrap.class);

    private final AdminUserMapper adminUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;
    private final String displayName;

    public AdminUserBootstrap(
        AdminUserMapper adminUserMapper,
        PasswordEncoder passwordEncoder,
        @Value("${app.bootstrap-admin.username:}") String username,
        @Value("${app.bootstrap-admin.password:}") String password,
        @Value("${app.bootstrap-admin.display-name:管理者}") String displayName
    ) {
        this.adminUserMapper = adminUserMapper;
        this.passwordEncoder = passwordEncoder;
        this.username = username == null ? "" : username.trim();
        this.password = password == null ? "" : password;
        this.displayName = displayName == null ? "管理者" : displayName.trim();
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminUserMapper.countAll() > 0) {
            return;
        }
        if (username.isBlank() && password.isBlank()) {
            log.warn("No admin user exists. Set APP_BOOTSTRAP_ADMIN_USERNAME and APP_BOOTSTRAP_ADMIN_PASSWORD once.");
            return;
        }
        if (username.isBlank() || password.isBlank()) {
            throw new IllegalStateException("Both bootstrap admin username and password must be configured");
        }
        if (username.length() > 20) {
            throw new IllegalStateException("Bootstrap admin username must be 20 characters or fewer");
        }
        if (password.length() < 12) {
            throw new IllegalStateException("Bootstrap admin password must be at least 12 characters");
        }

        AdminUserEntity user = new AdminUserEntity();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setDisplayName(displayName.isBlank() ? username : displayName);
        user.setRole("ADMIN");
        user.setEnabled(true);
        adminUserMapper.insert(user);
        log.info("Created initial admin user '{}'. Remove the bootstrap password from the environment.", username);
    }
}
