package com.indiedev.backend.config;

import com.indiedev.backend.controller.AuthController;
import com.indiedev.backend.controller.CurrentUser;
import com.indiedev.backend.model.Role;
import com.indiedev.backend.repository.UserAccountRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Profile("!test")
public class AccountSessionFilter extends OncePerRequestFilter {
    private final UserAccountRepository accounts;

    public AccountSessionFilter(UserAccountRepository accounts) {
        this.accounts = accounts;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String path = request.getServletPath();
        String method = request.getMethod();
        if (!path.startsWith("/api/") || method.equals("OPTIONS")) {
            chain.doFilter(request, response);
            return;
        }
        boolean read = method.equals("GET") || method.equals("HEAD");
        String origin = request.getHeader("Origin");
        if (!read && origin != null && !origin.equals("http://localhost:3000")) {
            response.sendError(403, "Origin is not allowed");
            return;
        }
        var session = request.getSession(false);
        Long id = session == null ? null : (Long) session.getAttribute(AuthController.SESSION_ACCOUNT);
        var account = id == null ? null : accounts.findById(id).orElse(null);
        boolean authRoute = path.startsWith("/api/auth/");
        boolean publicRead = read && (path.equals("/api/artists") || path.matches("/api/artists/[0-9]+")
                || path.matches("/api/events/artist/[0-9]+") || path.matches("/api/events/[0-9]+")
                || path.equals("/api/posts") || path.matches("/api/posts/[0-9]+/comments")
                || path.matches("/api/posts/(artist|byuserid|bypostid|files/bypostid|files/byfileid)/[0-9]+"));
        if (!authRoute && !publicRead && (account == null || !account.isActive())) {
            response.sendError(account == null ? 401 : 403, "An active account is required");
            return;
        }
        if (path.startsWith("/api/moderation/")
                && (account == null || account.getRole() != Role.ADMIN)) {
            response.sendError(403, "Administrator access is required");
            return;
        }
        if (path.equals("/api/conversations") || path.equals("/api/conversations/messages")) {
            response.sendError(404);
            return;
        }
        String caller = account != null && account.isActive() ? account.getId().toString() : null;
        chain.doFilter(new HttpServletRequestWrapper(request) {
            @Override
            public String getHeader(String name) {
                return CurrentUser.HEADER.equalsIgnoreCase(name) ? caller : super.getHeader(name);
            }

            @Override
            public Enumeration<String> getHeaders(String name) {
                if (!CurrentUser.HEADER.equalsIgnoreCase(name)) return super.getHeaders(name);
                return Collections.enumeration(caller == null ? List.of() : List.of(caller));
            }

            @Override
            public Enumeration<String> getHeaderNames() {
                var names = Collections.list(super.getHeaderNames());
                names.removeIf(CurrentUser.HEADER::equalsIgnoreCase);
                if (caller != null) names.add(CurrentUser.HEADER);
                return Collections.enumeration(names);
            }
        }, response);
    }
}
