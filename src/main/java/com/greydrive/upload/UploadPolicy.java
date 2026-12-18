package com.greydrive.upload;

import com.greydrive.common.BizException;
import com.greydrive.common.ErrorCode;
import com.greydrive.common.MimeTypeUtil;
import com.greydrive.config.GreyDriveProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;

/** 上传文件名/扩展名策略。 */
@Component
public class UploadPolicy {

    private final GreyDriveProperties properties;

    public UploadPolicy(GreyDriveProperties properties) {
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
