package com.cloudlith;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.cloudlith.storage.StoragePaths;
import com.cloudlith.upload.UploadSession;
import com.cloudlith.upload.UploadSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import java.nio.file.Files;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class UploadSessionExpiryIT extends BaseIT {

    @Autowired
    private UploadSessionRepository sessionRepository;

    @Autowired
    private StoragePaths storagePaths;

    @Test
    void expiredSessionDuringPutChunkPersistsExpiredState() throws Exception {
        String token = registerAndLogin(uniqueName("upexpput"));
        byte[] content = bytes(1024, 3);
        ObjectNode init = objectMapper.createObjectNode();
        init.put("fileName", "exp.bin");
        init.put("size", content.length);
        init.put("chunkSize", 1024 * 1024);
        JsonNode data = postJson("/api/v1/uploads", token, init).path("data");
        String uploadId = data.path("uploadId").asText();

        expireSession(uploadId);

        mockMvc.perform(put("/api/v1/uploads/" + uploadId + "/chunks/0")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(content))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(13001));

        JsonNode status = getJson("/api/v1/uploads/" + uploadId, token).path("data");
        assertEquals("EXPIRED", status.path("status").asText());
        assertEquals(0, status.path("uploadedChunks").size());
        assertFalse(Files.exists(storagePaths.chunkDir(uploadId)));

        mockMvc.perform(post("/api/v1/uploads/" + uploadId + "/complete").header(AUTH, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(13001));
    }

    @Test
    void expiredSessionDuringCompletePersistsExpiredState() throws Exception {
        String token = registerAndLogin(uniqueName("upexpcomplete"));
        byte[] content = bytes(2048, 5);
        ObjectNode init = objectMapper.createObjectNode();
        init.put("fileName", "exp2.bin");
        init.put("size", content.length);
        init.put("chunkSize", 1024 * 1024);
        JsonNode data = postJson("/api/v1/uploads", token, init).path("data");
        String uploadId = data.path("uploadId").asText();

        mockMvc.perform(put("/api/v1/uploads/" + uploadId + "/chunks/0")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(content))
                .andExpect(status().isOk());

        expireSession(uploadId);

        mockMvc.perform(post("/api/v1/uploads/" + uploadId + "/complete").header(AUTH, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(13001));

        JsonNode status = getJson("/api/v1/uploads/" + uploadId, token).path("data");
        assertEquals("EXPIRED", status.path("status").asText());
        assertEquals(0, status.path("uploadedChunks").size());
        assertFalse(Files.exists(storagePaths.chunkDir(uploadId)));

        mockMvc.perform(post("/api/v1/uploads/" + uploadId + "/complete").header(AUTH, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(13001));
    }

    private void expireSession(String uploadId) {
        UploadSession session = sessionRepository.findById(uploadId).orElseThrow();
        session.setExpiresAt(Instant.now().minusSeconds(5));
        sessionRepository.save(session);
    }
}
