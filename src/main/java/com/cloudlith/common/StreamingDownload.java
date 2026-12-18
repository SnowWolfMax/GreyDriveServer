package com.cloudlith.common;

import java.io.IOException;
import java.io.InputStream;

/**
 * 由 {@link StreamingDownloadConverter} 同步写出的流式下载体。
 *
 * <p>不使用 {@code Resource}，避免 Spring 对 Resource 响应自动补 {@code Accept-Ranges: bytes}；
 * 压缩后的实体不支持按原文件偏移做 Range 请求。</p>
 */
public final class StreamingDownload {

    @FunctionalInterface
    public interface Source {
        InputStream open() throws IOException;
    }

    private final Source source;

    public StreamingDownload(Source source) {
        this.source = source;
    }

    public InputStream open() throws IOException {
        return source.open();
    }
}
