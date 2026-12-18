package com.cloudlith.security;

import com.cloudlith.user.User;
import com.cloudlith.user.UserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    public JwtAuthFilter(JwtService jwtService, UserRepository userRepository) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            try {
                JwtService.JwtPrincipal principal = jwtService.parseUserToken(header.substring(7).trim());
                if (principal.expiresAt().isAfter(java.time.Instant.now()) && isTokenVersionValid(principal)) {
                    AuthUser authUser = new AuthUser(principal.userId(), principal.username());
                    UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                            authUser, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            } catch (Exception ignored) {
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }

    /** 校验令牌版本与用户当前版本一致；登出/改密/强制下线后旧 access token 立即失效。 */
    private boolean isTokenVersionValid(JwtService.JwtPrincipal principal) {
        User user = userRepository.findById(principal.userId()).orElse(null);
        return user != null
                && "ACTIVE".equals(user.getStatus())
                && user.getTokenVersion() == principal.tokenVersion();
    }
}
