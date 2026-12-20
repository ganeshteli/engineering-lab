package dev.engineeringlab.security;

import dev.engineeringlab.security.auth.LoginHandlers;
import dev.engineeringlab.security.auth.LoginLockFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;

@Configuration
@EnableConfigurationProperties(LabSecurityProperties.class)
public class SecurityConfiguration {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    UserDetailsService userDetailsService(LabSecurityProperties properties, PasswordEncoder passwordEncoder) {
        return new InMemoryUserDetailsManager(
                User.withUsername(properties.getUsername())
                        .password(properties.getPasswordHash())
                        .roles("OWNER")
                        .build());
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                             LabSecurityProperties properties,
                                             LoginHandlers handlers,
                                             LoginLockFilter lockFilter) throws Exception {
        HttpSessionRequestCache requestCache = new HttpSessionRequestCache();
        requestCache.setRequestMatcher(request -> !"true".equalsIgnoreCase(request.getHeader("HX-Request")));

        http
                .requestCache(cache -> cache.requestCache(requestCache))
                .csrf(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/login", "/css/**", "/js/**", "/favicon.ico", "/health").permitAll()
                        .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .successHandler(handlers)
                        .failureHandler(handlers))
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/login?logout"))
                .rememberMe(remember -> remember
                        .key(properties.getRememberMeKey())
                        .rememberMeParameter("remember-me")
                        .rememberMeCookieName("lab_remember_me")
                        .useSecureCookie(false)
                        .tokenValiditySeconds(14 * 24 * 60 * 60))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, exception) -> {
                            if ("true".equalsIgnoreCase(request.getHeader("HX-Request"))) {
                                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                                response.setHeader("HX-Redirect", "/login");
                            } else {
                                response.sendRedirect("/login");
                            }
                        }));
        http.addFilterBefore(lockFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
