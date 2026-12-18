package com.cloudlith.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.cloudlith.common.ApiResponse;
import com.cloudlith.common.ErrorCode;
import com.cloudlith.common.WebRequestInfo;
import com.cloudlith.config.CloudLithProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 统一安全入口：安全响应头、Swagger 开关、IP 黑白名单、全局限流。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityGuardFilter extends OncePerRequestFilter {

    private static final int MAX_RATE_ENTRIES = 20_000;
    private static final String CSP = "default-src 'self'; script-src 'self' 'unsafe-inline' 'unsafe-eval'; "
            + "style-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; connect-src 'self'; "
            + "media-src 'self' blob:; font-src 'self' data:; frame-ancestors 'none'; base-uri 'self'; "
            + "form-action 'self'";

    private static final class RateWindow {
        private long windowStart = System.currentTimeMillis();
        private int count;
    }

    private final CloudLithProperties properties;
    private final ObjectMapper objectMapper;
    private final Map<String, RateWindow> rateWindows = new ConcurrentHashMap<>();

    public SecurityGuardFilter(CloudLithProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CloudLithProperties.Security cfg = properties.getSecurity();
        applySecurityHeaders(request, response, cfg);
        String path = request.getRequestURI();
        if (!cfg.isSwaggerEnabled() && isSwagger(path)) {
            writeError(response, ErrorCode.NOT_FOUND, 404);
            return;
        }
        boolean health = path != null && (path.equals("/api/v1/health") || path.startsWith("/api/v1/health/"));
        String ip = WebRequestInfo.clientIp(request);
        if (!health) {
            if (!cfg.getIpAllowlist().isEmpty() && !cfg.getIpAllowlist().contains(ip)) {
                writeError(response, ErrorCode.FORBIDDEN, 403);
                return;
            }
            if (cfg.getIpBlocklist().contains(ip)) {
                writeError(response, ErrorCode.FORBIDDEN, 403);
                return;
            }
            if (cfg.isRateLimitEnabled() && !"OPTIONS".equalsIgnoreCase(request.getMethod())
                    && !allowByRateLimit(ip, cfg.getRateLimitPerMinute())) {
                response.setHeader("Retry-After", "60");
                writeError(response, ErrorCode.RATE_LIMITED, 429);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    private void applySecurityHeaders(HttpServletRequest request, HttpServletResponse response,
                                      CloudLithProperties.Security cfg) {
        if (!cfg.isSecurityHeadersEnabled()) {
            return;
        }
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        response.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
        if (!response.containsHeader("Content-Security-Policy")) {
            response.setHeader("Content-Security-Policy", CSP);
        }
        boolean https = request.isSecure() || "https".equalsIgnoreCase(request.getHeader("X-Forwarded-Proto"));
        if (cfg.isHstsEnabled() && https) {
            response.setHeader("Strict-Transport-Security", "max-age=31536000; includeSubDomains");
        }
    }

    private boolean allowByRateLimit(String ip, int perMinute) {
        if (perMinute <= 0) {
            return true;
        }
        long now = System.currentTimeMillis();
        String key = ip == null || ip.isBlank() ? "unknown" : ip;
        RateWindow window = rateWindows.computeIfAbsent(key, k -> new RateWindow());
        synchronized (window) {
            if (now - window.windowStart >= 60_000L) {
                window.windowStart = now;
                window.count = 0;
            }
            window.count++;
            if (rateWindows.size() > MAX_RATE_ENTRIES) {
                rateWindows.entrySet().removeIf(e -> now - e.getValue().windowStart >= 120_000L);
            }
            return window.count <= perMinute;
        }
    }

    private static boolean isSwagger(String path) {
        return path != null && (path.equals("/swagger-ui.html")
                || path.startsWith("/swagger-ui/")
                || path.equals("/v3/api-docs")
                || path.startsWith("/v3/api-docs/"));
    }

    private void writeError(HttpServletResponse response, ErrorCode code, int status) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.error(code)));
    }
}
