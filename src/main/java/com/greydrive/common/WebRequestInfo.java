package com.greydrive.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

public final class WebRequestInfo {

    private static final int MAX_IP_LENGTH = 64;
    private static final String X_FORWARDED_FOR = "X-Forwarded-For";

    /** 可信反向代理地址白名单；为空时只使用 remoteAddr，不采信任何转发头。 */
    private static volatile Set<String> trustedProxies = Set.of();

    private WebRequestInfo() {
    }

    /**
     * 配置可信反向代理地址（精确匹配）。只有直接连接来自这些地址时才解析
     * X-Forwarded-For，避免客户端伪造审计 IP。
     */
    public static void configureTrustedProxies(Collection<String> proxies) {
        if (proxies == null) {
            trustedProxies = Set.of();
            return;
        }
        trustedProxies = proxies.stream()
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static String clientIp() {
        return clientIp(current());
    }

    /** 供过滤器等 RequestContextHolder 尚未初始化时直接使用。 */
    public static String clientIp(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String remote = truncate(request.getRemoteAddr());
        String forwarded = request.getHeader(X_FORWARDED_FOR);
        if (forwarded == null || forwarded.isBlank() || !isTrusted(remote)) {
            return remote;
        }
        String[] chain = forwarded.split(",");
        String candidate = remote;
        for (int i = chain.length - 1; i >= 0; i--) {
            String hop = truncate(chain[i].trim());
            if (hop == null || hop.isEmpty()) {
                continue;
            }
            candidate = hop;
            if (!isTrusted(hop)) {
                break;
            }
        }
        return candidate;
    }

    public static String userAgent() {
        HttpServletRequest request = current();
        if (request == null) {
            return null;
        }
        String ua = request.getHeader("User-Agent");
        return ua != null && ua.length() > 256 ? ua.substring(0, 256) : ua;
    }

    private static boolean isTrusted(String ip) {
        return ip != null && trustedProxies.contains(ip);
    }

    private static String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() > MAX_IP_LENGTH ? value.substring(0, MAX_IP_LENGTH) : value;
    }

    private static HttpServletRequest current() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}
