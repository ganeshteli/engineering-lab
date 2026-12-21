package dev.engineeringlab.devicehealth.config;

import dev.engineeringlab.core.navigation.ModuleNavigationLink;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EnableConfigurationProperties(DeviceHealthAlertProperties.class)
public class DeviceHealthConfiguration {
    @Bean
    ModuleNavigationLink deviceHealthNavigationLink() {
        return new ModuleNavigationLink() {
            @Override public String label() { return "Device Health"; }
            @Override public String href() { return "/device-health"; }
            @Override public int order() { return 30; }
        };
    }
}
