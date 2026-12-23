package com.payroll.common;

import com.payroll.entity.Role;
import com.payroll.entity.User;
import com.payroll.repository.RoleRepository;
import com.payroll.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    /** Password of the demo accounts created by migration V2. It is public knowledge. */
    private static final String DEMO_PASSWORD = "Admin@123";

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.admin.initial-password:}")
    private String initialPassword;

    @Override
    @Transactional
    public void run(String... args) {
        log.info("Checking default system roles and administrator accounts...");

        Role superAdminRole = findOrCreateRole("SUPER_ADMIN", "Super Administrator with full system control");
        Role roleSuperAdmin = findOrCreateRole("ROLE_SUPER_ADMIN", "Super Administrator with full system control (Spring Security alias)");

        findOrCreateRole("ROLE_HR_MANAGER", "Human Resources Manager");
        findOrCreateRole("ROLE_PAYROLL_OFFICER", "Payroll Officer");
        findOrCreateRole("ROLE_ACCOUNTANT", "Accountant");
        findOrCreateRole("ROLE_DEPARTMENT_MANAGER", "Department Manager");
        findOrCreateRole("ROLE_EMPLOYEE", "Employee self-service");

        Set<Role> adminRoles = Set.of(superAdminRole, roleSuperAdmin);
        ensureAdministrator("superadmin", "admin@payroll.lk", adminRoles);
        ensureAdministrator("admin", "admin@lankaprecision.lk", adminRoles);
    }

    /**
     * Creates the administrator if missing. An existing password is only replaced while it is still
     * the public demo password, so a password chosen by the administrator survives restarts.
     */
    private void ensureAdministrator(String username, String email, Set<Role> roles) {
        Optional<User> existing = userRepository.findByUsername(username);

        if (existing.isEmpty()) {
            if (initialPassword.isBlank()) {
                log.warn("Administrator '{}' does not exist. Set ADMIN_INITIAL_PASSWORD to create it.", username);
                return;
            }
            userRepository.save(User.builder()
                    .username(username)
                    .email(email)
                    .passwordHash(passwordEncoder.encode(initialPassword))
                    .isActive(true)
                    .roles(new HashSet<>(roles))
                    .build());
            log.info("Administrator '{}' created.", username);
            return;
        }

        User user = existing.get();
        if (passwordEncoder.matches(DEMO_PASSWORD, user.getPasswordHash())) {
            if (initialPassword.isBlank()) {
                log.warn("Administrator '{}' still uses the demo password. Set ADMIN_INITIAL_PASSWORD before going live.", username);
            } else {
                user.setPasswordHash(passwordEncoder.encode(initialPassword));
                log.info("Demo password of administrator '{}' replaced.", username);
            }
        }
        userRepository.save(user);
    }

    private Role findOrCreateRole(String roleName, String description) {
        return roleRepository.findByName(roleName).orElseGet(() -> {
            Role role = Role.builder()
                    .name(roleName)
                    .description(description)
                    .build();
            Role saved = roleRepository.save(role);
            log.info("Created system role: {}", roleName);
            return saved;
        });
    }
}
