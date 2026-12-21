package dev.engineeringlab.security.auth;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.RequestCache;
import org.springframework.stereotype.Component;

@Component
public class LoginHandlers implements AuthenticationSuccessHandler, AuthenticationFailureHandler {
    private final LoginRateLimiter rateLimiter;
    private final SavedRequestAwareAuthenticationSuccessHandler successHandler;

    public LoginHandlers(LoginRateLimiter rateLimiter, RequestCache requestCache) {
        this.rateLimiter = rateLimiter;
        this.successHandler = new SavedRequestAwareAuthenticationSuccessHandler();
        this.successHandler.setRequestCache(requestCache);
        this.successHandler.setDefaultTargetUrl("/gallery");
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        rateLimiter.recordSuccess(request);
        successHandler.onAuthenticationSuccess(request, response, authentication);
    }

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException, ServletException {
        rateLimiter.recordFailure(request);
        if (rateLimiter.isLocked(request)) {
            response.sendRedirect("/login?locked");
        } else {
            response.sendRedirect("/login?error");
        }
    }
}
