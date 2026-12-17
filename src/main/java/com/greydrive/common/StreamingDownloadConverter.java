package com.greydrive.common;

import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpOutputMessage;
import org.springframework.http.MediaType;
import org.springframework.http.converter.AbstractHttpMessageConverter;
import org.springframework.http.converter.HttpMessageNotReadableException;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 将 {@link StreamingDownload} 同步写出到响应流。 */
public class StreamingDownloadConverter extends AbstractHttpMessageConverter<StreamingDownload> {

    private static final int BUFFER_SIZE = 64 * 1024;

    public StreamingDownloadConverter() {
        super(MediaType.ALL);
    }

    @Override
    protected boolean supports(Class<?> clazz) {
        return StreamingDownload.class.isAssignableFrom(clazz);
    }

    @Override
    protected StreamingDownload readInternal(Class<? extends StreamingDownload> clazz, HttpInputMessage input)
            throws HttpMessageNotReadableException {
        throw new HttpMessageNotReadableException("StreamingDownload 仅用于响应输出", input);
    }

    @Override
    protected void writeInternal(StreamingDownload download, HttpOutputMessage output) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = download.open()) {
            OutputStream out = output.getBody();
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }
}
