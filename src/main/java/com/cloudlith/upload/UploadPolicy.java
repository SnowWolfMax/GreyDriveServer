package com.cloudlith.upload;

import com.cloudlith.common.BizException;
import com.cloudlith.common.ErrorCode;
import com.cloudlith.common.MimeTypeUtil;
import com.cloudlith.config.CloudLithProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** 上传文件名/扩展名策略。 */
@Component
public class UploadPolicy {

    private final CloudLithProperties properties;

    public UploadPolicy(CloudLithProperties properties) {
        this.properties = properties;
    }

    public void validateFileName(String fileName) {
        if (properties.getUpload().getBlockedExtensions().isEmpty()) {
            return;
        }
        String ext = MimeTypeUtil.extension(fileName);
        if (ext.isEmpty()) {
            return;
        }
        boolean blocked = properties.getUpload().getBlockedExtensions().stream()
                .filter(e -> e != null && !e.isBlank())
                .map(e -> e.trim().toLowerCase(Locale.ROOT))
                .anyMatch(e -> e.equals(ext));
        if (blocked) {
            throw new BizException(ErrorCode.UNSUPPORTED_MEDIA, "禁止上传该类型文件");
        }
    }
}
