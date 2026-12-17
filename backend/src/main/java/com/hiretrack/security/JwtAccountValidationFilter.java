package com.hiretrack.security;

import java.io.IOException;
import java.util.Locale;
import tools.jackson.databind.json.JsonMapper;
import com.hiretrack.entity.AccountStatus;
import com.hiretrack.entity.User;
import com.hiretrack.entity.UserRole;
import com.hiretrack.repository.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

/** Rechecks account status and role so revoked accounts cannot use an otherwise valid token. */
public class JwtAccountValidationFilter extends OncePerRequestFilter {
    private final UserRepository users;
    private final JsonMapper objectMapper;

    public JwtAccountValidationFilter(UserRepository users, JsonMapper objectMapper) {
        this.users = users;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            chain.doFilter(request, response);
            return;
        }

        try {
            Number rawUserId = token.getToken().getClaim("uid");
            Long userId = rawUserId == null ? null : rawUserId.longValue();
            UserRole tokenRole = UserRole.valueOf(token.getToken().getClaimAsString("role").toUpperCase(Locale.ROOT));
            User user = userId == null ? null : users.findById(userId).orElse(null);
            boolean currentAccountMatches = user != null
                    && user.getAccountStatus() == AccountStatus.ACTIVE
                    && user.getEmail().equalsIgnoreCase(token.getToken().getClaimAsString("email"))
                    && user.getRole() == tokenRole;
            if (!currentAccountMatches) {
                SecurityContextHolder.clearContext();
                SecurityApiResponses.write(objectMapper, request, response, HttpServletResponse.SC_UNAUTHORIZED,
                        "Unauthorized", "The access token is invalid or the account is unavailable.");
                return;
            }
        } catch (DataAccessException exception) {
            SecurityContextHolder.clearContext();
            SecurityApiResponses.write(objectMapper, request, response, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "Service unavailable", "Account verification is temporarily unavailable.");
            return;
        } catch (RuntimeException exception) {
            SecurityContextHolder.clearContext();
            SecurityApiResponses.write(objectMapper, request, response, HttpServletResponse.SC_UNAUTHORIZED,
                    "Unauthorized", "The access token is invalid or the account is unavailable.");
            return;
        }
        chain.doFilter(request, response);
    }
}
