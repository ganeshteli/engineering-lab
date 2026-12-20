package dev.engineeringlab.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "lab.security")
public class LabSecurityProperties {
    private String username = "admin";
    private String passwordHash = "";
    private String rememberMeKey = "";

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getRememberMeKey() { return rememberMeKey; }
    public void setRememberMeKey(String rememberMeKey) { this.rememberMeKey = rememberMeKey; }
}
