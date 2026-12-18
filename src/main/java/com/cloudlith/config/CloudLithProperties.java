package com.cloudlith.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@ConfigurationProperties(prefix = "cloudlith")
public class CloudLithProperties {

    private String dataDir = "./data";
    /** 管理后台独立端口（与 server.port 并行监听） */
    private Admin admin = new Admin();
    private long chunkSize = 8L * 1024 * 1024;
    private long maxFileSize = 2L * 1024 * 1024 * 1024;
    private String storageType = "local";

    private Security security = new Security();
    private Upload upload = new Upload();
    private Recycle recycle = new Recycle();
    private Share share = new Share();
    private Preview preview = new Preview();
    private Pagination pagination = new Pagination();
    private Cleanup cleanup = new Cleanup();
    private Download download = new Download();
    private Diagnostics diagnostics = new Diagnostics();
    private Observability observability = new Observability();

    @Getter
    @Setter
    public static class Admin {
        private boolean enabled = false;
        private int port = 80;
    }

    @Getter
    @Setter
    public static class Security {
        private Duration jwtTtl = Duration.ofHours(24);
        private Duration refreshTtl = Duration.ofDays(30);
        private String jwtSecretFile = "./data/secrets/jwt.key";
        private Duration shareAccessTtl = Duration.ofMinutes(30);
        private boolean mfaRequired = true;
        private Duration mfaChallengeTtl = Duration.ofMinutes(5);
        private String mfaIssuer = "CloudLith";
        /** 可信反向代理地址白名单（精确匹配），为空时不采信 X-Forwarded-For。 */
        private List<String> trustedProxies = new ArrayList<>();
        /** 是否开放注册 */
        private boolean registrationEnabled = true;
        /** 密码最小长度 */
        private int passwordMinLength = 8;
        /** 是否要求密码包含字母和数字 */
        private boolean passwordRequireComplexity = true;
        /** 登录失败次数上限（同一用户名 + IP） */
        private int loginMaxAttempts = 5;
        /** 登录失败计数窗口 */
        private Duration loginWindow = Duration.ofMinutes(5);
        /** 达到失败上限后的锁定时长 */
        private Duration loginLockDuration = Duration.ofMinutes(15);
        /** 是否启用全局 IP 限流 */
        private boolean rateLimitEnabled = false;
        /** 每 IP 每分钟请求上限 */
        private int rateLimitPerMinute = 300;
        /** 是否附加安全响应头 */
        private boolean securityHeadersEnabled = true;
        /** 是否开放 Swagger UI / OpenAPI */
        private boolean swaggerEnabled = true;
        /** HTTPS 请求时是否附加 HSTS */
        private boolean hstsEnabled = true;
        /** IP 白名单；非空时仅允许列表内 IP（健康检查除外） */
        private List<String> ipAllowlist = new ArrayList<>();
        /** IP 黑名单；列表内 IP 拒绝访问（健康检查除外） */
        private List<String> ipBlocklist = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Upload {
        private Duration sessionTtl = Duration.ofHours(24);
        /** 禁止上传的扩展名（不含点，小写，如 exe、bat）；空表示不限制 */
        private List<String> blockedExtensions = new ArrayList<>();
    }

    @Getter
    @Setter
    public static class Recycle {
        private Duration retention = Duration.ofDays(30);
    }

    @Getter
    @Setter
    public static class Share {
        /** 空表示永不过期 */
        private Duration defaultTtl;
        private int codeLength = 6;
        private boolean codeRequired = true;
    }

    @Getter
    @Setter
    public static class Preview {
        private long textMaxBytes = 1024L * 1024;
        private List<Integer> thumbnailSizes = new ArrayList<>(List.of(256, 1024));
    }

    @Getter
    @Setter
    public static class Pagination {
        private int defaultSize = 20;
        private int maxSize = 100;
    }

    @Getter
    @Setter
    public static class Cleanup {
        private boolean enabled = true;
        private Duration chunkInterval = Duration.ofMinutes(10);
        private Duration recycleInterval = Duration.ofHours(1);
    }

    @Getter
    @Setter
    public static class Download {
        private Compression compression = new Compression();
    }

    @Getter
    @Setter
    public static class Compression {
        /** 是否在下载时按 Accept-Encoding 动态压缩 */
        private boolean enabled = true;
        /** 小于该字节数的文件不压缩 */
        private long minSize = 1024;
        /** gzip 压缩等级，1–9，默认 6；1 最快、9 体积最小 */
        private int gzipLevel = 6;
    }

    @Getter
    @Setter
    public static class Diagnostics {
        /** 磁盘剩余空间低于该值时告警/就绪降级 */
        private long minFreeDiskBytes = 100L * 1024 * 1024;
        /** 操作日志导出的最大行数 */
        private int maxLogExportRows = 5000;
    }

    @Getter
    @Setter
    public static class Observability {
        /** 慢请求日志阈值 */
        private Duration slowRequestThreshold = Duration.ofSeconds(1);
        /** 是否记录全部访问日志（DEBUG/INFO） */
        private boolean accessLogEnabled = false;
    }
}
