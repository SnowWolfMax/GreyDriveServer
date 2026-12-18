package com.greydrive.common;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;

/**
 * 接口 JSON、管理后台静态资源的 gzip 压缩。
 *
 * <p>下载接口（路径以 {@code /download} 结尾）不走本过滤器，由
 * {@link DownloadCompression} 流式处理，避免大文件进内存。</p>
 *
 * <p>应用接管压缩后，Tomcat 连接器压缩需要关闭（{@code server.compression.enabled=false}），
 * 否则 Tomcat 可能对 Range/206 响应二次压缩，破坏断点续传。</p>
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class HttpCompressionFilter extends OncePerRequestFilter {

    private final DownloadCompression compression;

    public HttpCompressionFilter(DownloadCompression compression) {
        this.compression = compression;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String encoding = null;
        if (!"HEAD".equalsIgnoreCase(request.getMethod()) && !isSkip(request)) {
            encoding = compression.negotiate(request.getHeader(HttpHeaders.ACCEPT_ENCODING));
        }
        if (encoding == null) {
            chain.doFilter(request, response);
            return;
        }

        ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
        chain.doFilter(request, wrapper);
        if (request.isAsyncStarted() || wrapper.getStatus() == HttpServletResponse.SC_PARTIAL_CONTENT) {
            wrapper.copyBodyToResponse();
            return;
        }

        byte[] body = wrapper.getContentAsByteArray();
        String mime = wrapper.getContentType();
        int status = wrapper.getStatus();
        boolean shouldCompress = body.length >= compression.minSize()
                && status != HttpServletResponse.SC_NO_CONTENT
                && status != HttpServletResponse.SC_NOT_MODIFIED
                && mime != null
                && wrapper.getHeader(HttpHeaders.CONTENT_ENCODING) == null
                && MimeTypeUtil.isCompressible(mime, null);

        if (shouldCompress) {
            byte[] compressed = compression.compressBytes(body);
            response.setHeader(HttpHeaders.CONTENT_ENCODING, encoding);
            response.addHeader(HttpHeaders.VARY, HttpHeaders.ACCEPT_ENCODING);
            response.setContentLengthLong(compressed.length);
            response.getOutputStream().write(compressed);
            response.flushBuffer();
        } else {
            wrapper.copyBodyToResponse();
        }
    }

    /** 下载与导出等可能较大的流式响应不缓冲整包，交给各自接口直接写出。 */
    private static boolean isSkip(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && (path.endsWith("/download") || path.endsWith("/logs/export"));
    }
}
