package com.cloudlith.common;

import java.net.URLConnection;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class MimeTypeUtil {

    private static final Map<String, String> EXTRA = Map.ofEntries(
            Map.entry("md", "text/markdown"),
            Map.entry("markdown", "text/markdown"),
            Map.entry("json", "application/json"),
            Map.entry("yaml", "text/yaml"),
            Map.entry("yml", "text/yaml"),
            Map.entry("log", "text/plain"),
            Map.entry("webp", "image/webp"),
            Map.entry("heic", "image/heic"),
            Map.entry("mp4", "video/mp4"),
            Map.entry("mkv", "video/x-matroska"),
            Map.entry("mp3", "audio/mpeg"),
            Map.entry("wav", "audio/wav"),
            Map.entry("pdf", "application/pdf"),
            Map.entry("docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
            Map.entry("xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
            Map.entry("pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
            Map.entry("zip", "application/zip"),
            Map.entry("7z", "application/x-7z-compressed"),
            Map.entry("rar", "application/vnd.rar"),
            Map.entry("apk", "application/vnd.android.package-archive")
    );

    private static final Set<String> TEXT_EXT = Set.of(
            "txt", "md", "markdown", "json", "yaml", "yml", "xml", "html", "htm", "css", "js", "ts",
            "java", "kt", "py", "go", "rs", "c", "h", "cpp", "sh", "sql", "log", "csv", "ini", "conf", "properties"
    );

    private MimeTypeUtil() {
    }

    public static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int idx = fileName.lastIndexOf('.');
        if (idx < 0 || idx == fileName.length() - 1) {
            return "";
        }
        String ext = fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
        // files.ext 列为 VARCHAR(32)，超长扩展名按无扩展名处理，避免写库溢出
        return ext.length() > 32 ? "" : ext;
    }

    public static String guess(String fileName) {
        String ext = extension(fileName);
        if (ext.isEmpty()) {
            return "application/octet-stream";
        }
        String extra = EXTRA.get(ext);
        if (extra != null) {
            return extra;
        }
        String guessed = URLConnection.guessContentTypeFromName(fileName);
        return guessed == null ? "application/octet-stream" : guessed;
    }

    public static boolean isImage(String mimeType, String fileName) {
        if (mimeType != null && mimeType.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        String ext = extension(fileName);
        return Set.of("jpg", "jpeg", "png", "gif", "bmp", "webp").contains(ext);
    }

    private static final Set<String> ALREADY_COMPRESSED_EXT = Set.of(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "ico",
            "mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "ts",
            "mp3", "flac", "aac", "ogg", "m4a", "wma", "opus",
            "zip", "rar", "7z", "gz", "bz2", "xz", "zst", "tar", "lz4", "tgz",
            "apk", "ipa", "jar", "war", "exe", "msi", "dmg", "iso", "img", "deb", "rpm",
            "docx", "xlsx", "pptx", "odt", "ods", "odp", "epub",
            "pdf", "woff", "woff2", "ttf", "otf", "eot", "swf"
    );

    /** 非文本但可压缩的扩展名（调色板位图、无损音频、多边形/矢量等） */
    private static final Set<String> COMPRESSIBLE_BINARY_EXT = Set.of(
            "bmp", "tif", "tiff", "svg", "wav", "aiff", "aif", "psd", "tga",
            "log", "csv", "tsv", "sql", "json", "xml", "yaml", "yml", "ini", "conf", "properties",
            "md", "markdown", "html", "htm", "css", "js", "mjs", "map", "txt"
    );

    public static boolean isCompressible(String mimeType, String fileName) {
        String ext = extension(fileName);
        if (ALREADY_COMPRESSED_EXT.contains(ext)) {
            return false;
        }
        if (COMPRESSIBLE_BINARY_EXT.contains(ext)) {
            return true;
        }
        if (isText(mimeType, fileName)) {
            return true;
        }
        String mime = mimeType == null ? "" : mimeType.toLowerCase(Locale.ROOT);
        if (mime.startsWith("text/") || mime.contains("json") || mime.contains("xml")
                || mime.contains("javascript") || mime.contains("yaml") || mime.contains("x-sh")) {
            return true;
        }
        if (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")
                || mime.startsWith("font/") || mime.contains("zip") || mime.contains("compressed")) {
            return false;
        }
        // 无法识别的二进制默认不压，避免对已压缩内容白费 CPU
        return false;
    }

    public static boolean isText(String mimeType, String fileName) {
        if (mimeType != null && mimeType.toLowerCase(Locale.ROOT).startsWith("text/")) {
            return true;
        }
        return TEXT_EXT.contains(extension(fileName));
    }
}
