package com.cloudlith.common;

import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.io.IOException;
import java.io.InputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public final class DownloadResponses {

    private DownloadResponses() {
    }

    public static ResponseEntity<?> build(Path file, String contentType, String fileName, String rangeHeader)
            throws IOException {
        return build(file, contentType, fileName, rangeHeader, null, null);
    }

    public static ResponseEntity<?> build(Path file, String contentType, String fileName, String rangeHeader,
                                          String acceptEncoding, DownloadCompression compression)
            throws IOException {
        long total = Files.size(file);
        String mime = contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
        MediaType mediaType = MediaType.parseMediaType(mime);

        HttpHeaders baseHeaders = new HttpHeaders();
        baseHeaders.set(HttpHeaders.ACCEPT_RANGES, "bytes");
        baseHeaders.set(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(fileName));
        if (total == 0) {
            if (rangeHeader != null && !rangeHeader.isBlank()) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .headers(baseHeaders)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */0")
                        .build();
            }
            return ResponseEntity.ok().headers(baseHeaders)
                    .contentLength(0).contentType(mediaType).build();
        }

        // 带 Range 的请求（视频拖动、断点续传）必须保持 identity，不能压缩
        boolean rangeRequested = rangeHeader != null && !rangeHeader.isBlank();
        if (!rangeRequested && compression != null) {
            String encoding = compression.negotiate(acceptEncoding);
            if (compression.shouldCompress(mime, fileName, total, encoding)) {
                HttpHeaders headers = new HttpHeaders();
                headers.set(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(fileName));
                // 压缩后实体字节与源文件偏移不再一致；客户端如发起 Range 请求会得到 identity 206
                headers.set(HttpHeaders.CONTENT_ENCODING, encoding);
                headers.add(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING);
                return ResponseEntity.ok()
                        .headers(headers)
                        .contentType(mediaType)
                        .body(new StreamingDownload(() -> compression.openStream(file)));
            }
        }

        long start;
        long end;
        boolean partial = false;
        if (!rangeRequested) {
            start = 0;
            end = total - 1;
        } else {
            long[] range = parseRange(rangeHeader, total);
            if (range == null) {
                return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                        .header(HttpHeaders.CONTENT_RANGE, "bytes */" + total)
                        .headers(baseHeaders)
                        .build();
            }
            start = range[0];
            end = range[1];
            partial = true;
        }

        long length = end - start + 1;
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(baseHeaders);
        headers.setContentLength(length);
        if (partial) {
            headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + total);
        }
        Resource resource = start == 0 && length == total
                ? new FileSystemResource(file)
                : new RangeResource(file, start, length);
        return ResponseEntity.status(partial ? HttpStatus.PARTIAL_CONTENT : HttpStatus.OK)
                .headers(headers)
                .contentType(mediaType)
                .body(resource);
    }

    private static long[] parseRange(String header, long total) {
        if (!header.startsWith("bytes=")) {
            return null;
        }
        String spec = header.substring("bytes=".length()).split(",")[0].trim();
        int dash = spec.indexOf('-');
        if (dash < 0) {
            return null;
        }
        try {
            String startPart = spec.substring(0, dash).trim();
            String endPart = spec.substring(dash + 1).trim();
            if (startPart.isEmpty()) {
                long suffix = Long.parseLong(endPart);
                if (suffix <= 0) {
                    return null;
                }
                long start = Math.max(0, total - suffix);
                return new long[]{start, total - 1};
            }
            long start = Long.parseLong(startPart);
            long end = endPart.isEmpty() ? total - 1 : Long.parseLong(endPart);
            if (start < 0 || start >= total || end < start) {
                return null;
            }
            return new long[]{start, Math.min(end, total - 1)};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String contentDisposition(String fileName) {
        String name = fileName == null || fileName.isBlank() ? "download" : fileName;
        String encoded = URLEncoder.encode(name, StandardCharsets.UTF_8).replace("+", "%20");
        return "attachment; filename=\"" + asciiFallback(name) + "\"; filename*=UTF-8''" + encoded;
    }

    private static String asciiFallback(String name) {
        return name.replaceAll("[^\\x20-\\x7E]", "_").replace("\"", "'");
    }

    /** 按 Range 切片顺序读取文件，不把文件读进内存。 */
    private static final class RangeResource extends AbstractResource {
        private final Path file;
        private final long start;
        private final long length;

        private RangeResource(Path file, long start, long length) {
            this.file = file;
            this.start = start;
            this.length = length;
        }

        @Override
        public String getDescription() {
            return "Range resource [" + file + "]";
        }

        @Override
        public InputStream getInputStream() throws IOException {
            InputStream in = Files.newInputStream(file);
            if (start > 0) {
                try {
                    in.skipNBytes(start);
                } catch (IOException | RuntimeException e) {
                    in.close();
                    throw e;
                }
            }
            return new BoundedInputStream(in, length);
        }

        @Override
        public boolean exists() {
            return Files.isRegularFile(file);
        }

        @Override
        public long contentLength() {
            return length;
        }
    }

    /** 最多读取指定字节数，读完自动关闭底层流。 */
    private static final class BoundedInputStream extends InputStream {
        private final InputStream in;
        private long remaining;

        private BoundedInputStream(InputStream in, long remaining) {
            this.in = in;
            this.remaining = remaining;
        }

        @Override
        public int read() throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int b = in.read();
            if (b >= 0) {
                remaining--;
            }
            return b;
        }

        @Override
        public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) {
                return -1;
            }
            int want = (int) Math.min(len, remaining);
            int read = in.read(b, off, want);
            if (read > 0) {
                remaining -= read;
            }
            return read;
        }

        @Override
        public void close() throws IOException {
            in.close();
        }
    }
}
