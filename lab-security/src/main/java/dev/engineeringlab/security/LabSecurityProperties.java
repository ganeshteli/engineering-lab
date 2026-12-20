package dev.engineeringlab.security;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.env.Environment;

@ConfigurationProperties(prefix = "lab.security")
public class LabSecurityProperties {
    private final Environment environment;
    private String username = "admin";
    private String passwordHash = "";
    private String rememberMeKey = "";

    public LabSecurityProperties(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    void validate() {
        if (java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod")) {
            if (passwordHash == null || passwordHash.isBlank()) {
                throw new IllegalStateException("LAB_PASSWORD_HASH must be set in the prod profile");
            }
            if (rememberMeKey == null || rememberMeKey.isBlank()) {
                throw new IllegalStateException("LAB_REMEMBER_ME_KEY must be set in the prod profile");
            }
        }
    }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getRememberMeKey() { return rememberMeKey; }
    public void setRememberMeKey(String rememberMeKey) { this.rememberMeKey = rememberMeKey; }
}
