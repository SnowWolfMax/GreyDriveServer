package com.cloudlith;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.cloudlith.storage.StorageMaintenanceService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class HardeningIT extends BaseIT {

    @Autowired
    private StorageMaintenanceService maintenanceService;

    @Test
    void securityHeadersReadinessAndDiagnostics() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().exists("Permissions-Policy"))
                .andExpect(header().exists("Content-Security-Policy"));

        JsonNode ready = read(mockMvc.perform(get("/api/v1/health/ready")).andExpect(status().isOk()).andReturn());
        assertEquals("UP", ready.path("data").path("status").asText());
        assertTrue(ready.path("data").path("database").asBoolean());

        String token = registerAndLogin(uniqueName("diag"));
        JsonNode diag = getJson("/api/v1/system/diagnostics", token).path("data");
        assertEquals("1.0.5", diag.path("version").asText());
        assertTrue(diag.path("database").asBoolean());
        assertTrue(diag.path("storageWritable").asBoolean());
    }

    @Test
    void loginLockoutAfterRepeatedFailures() throws Exception {
        String username = uniqueName("lockout");
        registerAndLogin(username);

        ObjectNode bad = objectMapper.createObjectNode();
        bad.put("username", username);
        bad.put("password", "WrongPass123");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(bad)))
                    .andExpect(status().isUnauthorized());
        }
        ObjectNode good = objectMapper.createObjectNode();
        good.put("username", username);
        good.put("password", PASSWORD);
        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(good)))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(10009));
    }

    @Test
    void weakPasswordRejected() throws Exception {
        ObjectNode register = objectMapper.createObjectNode();
        register.put("username", uniqueName("weak"));
        register.put("password", "abcdefgh");
        register.put("nickname", "weak");
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(register)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001));
    }

    @Test
    void fileVerifyExportAndScrub() throws Exception {
        String token = registerAndLogin(uniqueName("verify"));
        byte[] content = "verify content 1234567890".getBytes();
        UploadResult file = upload(token, null, "verify.txt", content);

        JsonNode verify = getJson("/api/v1/files/" + file.fileId() + "/verify", token).path("data");
        assertTrue(verify.path("ok").asBoolean());
        assertEquals(file.fileId(), verify.path("fileId").asLong());
        assertEquals(content.length, verify.path("size").asInt());

        MvcResult export = mockMvc.perform(get("/api/v1/logs/export?format=csv")
                        .header(AUTH, "Bearer " + token)
                        .header(HttpHeaders.ACCEPT_ENCODING, "gzip"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"logs.csv\""))
                .andExpect(header().doesNotExist(HttpHeaders.CONTENT_ENCODING))
                .andReturn();
        assertTrue(export.getResponse().getContentAsString().contains("action"));

        StorageMaintenanceService.ScrubReport report = maintenanceService.scrub(false);
        assertTrue(report.blobRows() >= 1);
        assertEquals(0, report.missingPhysical());
        assertEquals(0, report.refMismatch());
    }
}
