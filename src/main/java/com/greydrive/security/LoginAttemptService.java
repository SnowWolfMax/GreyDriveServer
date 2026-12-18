package com.greydrive.security;

import com.greydrive.common.BizException;
import com.greydrive.common.ErrorCode;
import com.greydrive.common.WebRequestInfo;
import com.greydrive.config.GreyDriveProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败限速：按「用户名 + IP」在滑动窗口内计数，达到上限后锁定一段时间。
 */
@Component
public class LoginAttemptService {

    private record Attempt(Instant windowStart, int count, Instant lockedUntil) {
    }

    private final GreyDriveProperties properties;
    private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

    public LoginAttemptService(GreyDriveProperties properties) {
        this.properties = properties;
    }

    public void checkAllowed(String username, String ip) {
        Attempt attempt = attempts.get(key(username, ip));
        if (attempt == null || attempt.lockedUntil() == null) {
            return;
        }
        if (Instant.now().isBefore(attempt.lockedUntil())) {
            throw new BizException(ErrorCode.RATE_LIMITED, "登录失败次数过多，请稍后再试");
        }
        attempts.remove(key(username, ip));
    }

    public void recordFailure(String username, String ip) {
        String key = key(username, ip);
        Instant now = Instant.now();
        GreyDriveProperties.Security cfg = properties.getSecurity();
        Duration window = cfg.getLoginWindow();
        Duration lock = cfg.getLoginLockDuration();
        attempts.compute(key, (k, old) -> {
            Instant windowStart = old == null || old.windowStart() == null ? now : old.windowStart();
            int count = old == null ? 0 : old.count();
            if (Duration.between(windowStart, now).compareTo(window) >= 0) {
                windowStart = now;
                count = 0;
            }
            count++;
            Instant lockedUntil = count >= cfg.getLoginMaxAttempts() ? now.plus(lock) : null;
            return new Attempt(windowStart, count, lockedUntil);
        });
        cleanupIfNeeded();
    }

    public void recordSuccess(String username, String ip) {
        attempts.remove(key(username, ip));
    }

    private void cleanupIfNeeded() {
        if (attempts.size() < 5000) {
            return;
        }
        Instant now = Instant.now();
        attempts.entrySet().removeIf(e -> {
            Attempt a = e.getValue();
            if (a.lockedUntil() != null && now.isBefore(a.lockedUntil())) {
                return false;
            }
            Duration window = properties.getSecurity().getLoginWindow();
            return Duration.between(a.windowStart(), now).compareTo(window) >= 0;
        });
    }

    private static String key(String username, String ip) {
        String user = username == null ? "" : username.trim().toLowerCase();
        String address = ip == null ? (WebRequestInfo.clientIp() == null ? "" : WebRequestInfo.clientIp()) : ip;
        return user + "|" + address;
    }
}
