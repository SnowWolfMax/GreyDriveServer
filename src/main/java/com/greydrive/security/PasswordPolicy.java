package com.greydrive.security;

import com.greydrive.common.BizException;
import com.greydrive.common.ErrorCode;
import com.greydrive.config.GreyDriveProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** 密码策略校验。 */
@Component
public class PasswordPolicy {

    private static final Set<String> WEAK_PASSWORDS = Set.of(
            "12345678", "123456789", "1234567890", "password", "password1", "password123",
            "qwerty123", "88888888", "11111111", "abc12345", "admin123", "iloveyou"
    );

    private final GreyDriveProperties properties;

    public PasswordPolicy(GreyDriveProperties properties) {
        this.properties = properties;
    }

    public void validate(String password) {
        GreyDriveProperties.Security cfg = properties.getSecurity();
        int min = Math.max(6, cfg.getPasswordMinLength());
        if (password == null || password.length() < min || password.length() > 72) {
            throw new BizException(ErrorCode.INVALID_PARAM, "密码长度需在 " + min + " 到 72 个字符之间");
        }
        String lower = password.toLowerCase(Locale.ROOT);
        if (WEAK_PASSWORDS.contains(lower)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "密码过于简单，请更换更复杂的密码");
        }
        if (cfg.isPasswordRequireComplexity()) {
            boolean letter = password.chars().anyMatch(Character::isLetter);
            boolean digit = password.chars().anyMatch(Character::isDigit);
            if (!letter || !digit) {
                throw new BizException(ErrorCode.INVALID_PARAM, "密码需同时包含字母和数字");
            }
        }
    }
}
