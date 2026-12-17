package com.greydrive;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DownloadCompressionIT extends BaseIT {

    private static byte[] compressible(int size) {
        StringBuilder sb = new StringBuilder(size + 64);
        while (sb.length() < size) {
            sb.append("GreyDrive bandwidth compression test line 1234567890.\n");
        }
        return sb.substring(0, size).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] gunzip(byte[] data) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(data))) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
        }
        return out.toByteArray();
    }

    @Test
    void compressedDownloadRespectsNegotiationAndRange() throws Exception {
        String token = registerAndLogin(uniqueName("comp"));
        byte[] content = compressible(60_000);
        UploadResult file = upload(token, null, "compress.txt", content);
        String url = "/api/v1/files/" + file.fileId() + "/download";

        MvcResult gzipResult = mockMvc.perform(get(url).header(AUTH, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT_ENCODING, "gzip"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_ENCODING, "gzip"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCEPT_RANGES))
                .andReturn();
        String vary = String.join(",", gzipResult.getResponse().getHeaders(HttpHeaders.VARY));
        assertFalse(vary.isBlank());
        assertTrue(vary.toLowerCase(Locale.ROOT).contains("accept-encoding"));

        byte[] wire = gzipResult.getResponse().getContentAsByteArray();
        assertTrue((long) wire.length * 5 >= (long) content.length * 4,
                "压缩后体积不应低于原文件的 80%");
        assertTrue(wire.length < content.length, "可压缩文本应产生实际节省");
        assertEquals(new String(content, StandardCharsets.UTF_8),
                new String(gunzip(wire), StandardCharsets.UTF_8));

        mockMvc.perform(get(url).header(AUTH, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT_ENCODING, "gzip")
                        .header(HttpHeaders.RANGE, "bytes=0-99"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 0-99/" + content.length))
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_ENCODING))
                .andExpect(content().bytes(Arrays.copyOf(content, 100)));

        mockMvc.perform(get(url).header(AUTH, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT_ENCODING, "gzip;q=0"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_ENCODING))
                .andExpect(content().bytes(content));

        mockMvc.perform(get(url).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_ENCODING))
                .andExpect(content().bytes(content));
    }

    @Test
    void nonCompressibleTypeStaysIdentity() throws Exception {
        String token = registerAndLogin(uniqueName("compraw"));
        byte[] content = bytes(32_768, 7);
        UploadResult file = upload(token, null, "raw.bin", content);

        mockMvc.perform(get("/api/v1/files/" + file.fileId() + "/download")
                        .header(AUTH, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT_ENCODING, "gzip"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_ENCODING))
                .andExpect(content().bytes(content));
    }
}
