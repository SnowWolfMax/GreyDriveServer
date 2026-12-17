package com.greydrive.common;

import com.greydrive.config.GreyDriveProperties;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

/**
 * 传输压缩（gzip）。
 *
 * <p>负责两件事：</p>
 * <ul>
 *   <li>下载文件的流式压缩，不把整文件读进内存；</li>
 *   <li>接口 JSON、管理后台静态资源的缓冲压缩（{@link HttpCompressionFilter} 使用）。</li>
 * </ul>
 *
 * <p>只使用 gzip 而不是 zstd/br：gzip 所有 HTTP 客户端都支持，文本类压缩率与 zstd 接近。</p>
 */
@Component
public class DownloadCompression {

    public static final String GZIP = "gzip";

    private final GreyDriveProperties properties;

    public DownloadCompression(GreyDriveProperties properties) {
        this.properties = properties;
    }

    /** 协商可用编码；返回 {@code gzip} 或 {@code null}（不压缩）。 */
    public String negotiate(String acceptEncoding) {
        GreyDriveProperties.Compression cfg = properties.getDownload().getCompression();
        if (!cfg.isEnabled() || acceptEncoding == null || acceptEncoding.isBlank()) {
            return null;
        }
        Map<String, Double> qualities = parse(acceptEncoding);
        if (qualities.isEmpty()) {
            return null;
        }
        double gzipQ = Math.max(quality(qualities, GZIP), quality(qualities, "x-gzip"));
        return gzipQ > 0 ? GZIP : null;
    }

    /** 判断该下载是否值得压缩。 */
    public boolean shouldCompress(String mimeType, String fileName, long size, String encoding) {
        if (encoding == null) {
            return false;
        }
        GreyDriveProperties.Compression cfg = properties.getDownload().getCompression();
        if (size < cfg.getMinSize()) {
            return false;
        }
        return MimeTypeUtil.isCompressible(mimeType, fileName);
    }

    /** 压缩阈值（字节） */
    public long minSize() {
        return properties.getDownload().getCompression().getMinSize();
    }

    /** 打开文件时按 gzip 格式流式压缩的输入流，调用方负责设置 {@code Content-Encoding}。 */
    public InputStream openStream(Path file) throws IOException {
        GreyDriveProperties.Compression cfg = properties.getDownload().getCompression();
        long size = Files.size(file);
        return new AdaptiveGzipInputStream(Files.newInputStream(file), size, clamp(cfg.getGzipLevel(), 1, 9));
    }

    /** 将内存中的响应字节压缩（用于接口 JSON、静态资源等小响应）。 */
    public byte[] compressBytes(byte[] data) throws IOException {
        GreyDriveProperties.Compression cfg = properties.getDownload().getCompression();
        int level = clamp(cfg.getGzipLevel(), 1, 9);
        ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(64, data.length / 4));
        try (GZIPOutputStream gout = new LevelGzipOutputStream(out, 32 * 1024, level)) {
            gout.write(data);
        }
        return out.toByteArray();
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** {@link GZIPOutputStream} 不公开压缩级别设置，通过子类访问受保护的 deflater。 */
    private static final class LevelGzipOutputStream extends GZIPOutputStream {
        private LevelGzipOutputStream(java.io.OutputStream out, int bufferSize, int level) throws IOException {
            super(out, bufferSize);
            this.def.setLevel(level);
        }
    }

    private static double quality(Map<String, Double> qualities, String token) {
        Double value = qualities.get(token);
        if (value != null) {
            return value;
        }
        Double wildcard = qualities.get("*");
        return wildcard == null ? 0.0 : wildcard;
    }

    private static Map<String, Double> parse(String header) {
        Map<String, Double> map = new HashMap<>();
        for (String part : header.split(",")) {
            String item = part.trim();
            if (item.isEmpty()) {
                continue;
            }
            String[] pieces = item.split(";");
            String token = pieces[0].trim().toLowerCase(Locale.ROOT);
            if (token.isEmpty()) {
                continue;
            }
            double q = 1.0;
            for (int i = 1; i < pieces.length; i++) {
                String param = pieces[i].trim();
                if (param.toLowerCase(Locale.ROOT).startsWith("q=")) {
                    try {
                        q = Double.parseDouble(param.substring(2).trim());
                    } catch (NumberFormatException ignored) {
                        q = 0.0;
                    }
                }
            }
            map.put(token, Math.max(0.0, Math.min(1.0, q)));
        }
        return map;
    }
}
