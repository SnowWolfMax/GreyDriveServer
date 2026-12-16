package com.greydrive;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class SecurityRegressionIT extends BaseIT {

    @Test
    void logoutInvalidatesAccessToken() throws Exception {
        String username = uniqueName("logoutreg");
        String token = registerAndLogin(username);
        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());

        postJson("/api/v1/auth/logout", token, objectMapper.createObjectNode());

        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(10002));

        JsonNode login = postJson("/api/v1/auth/login", null, loginBody(username, PASSWORD)).path("data");
        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + login.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void changePasswordInvalidatesOldAccessToken() throws Exception {
        String username = uniqueName("chgpwdreg");
        String token = registerAndLogin(username);

        ObjectNode change = objectMapper.createObjectNode();
        change.put("oldPassword", PASSWORD);
        change.put("newPassword", "NewPassw0rd!23");
        mockMvc.perform(put("/api/v1/users/me/password").header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(change)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(10002));

        JsonNode login = postJson("/api/v1/auth/login", null, loginBody(username, "NewPassw0rd!23")).path("data");
        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + login.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void revokeSessionInvalidatesAccessToken() throws Exception {
        String username = uniqueName("revokereg");
        String token = registerAndLogin(username);

        JsonNode sessions = getJson("/api/v1/users/me/sessions", token).path("data");
        assertTrue(sessions.size() >= 1);
        long sessionId = sessions.get(0).path("id").asLong();

        mockMvc.perform(delete("/api/v1/users/me/sessions/" + sessionId).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(10002));

        JsonNode login = postJson("/api/v1/auth/login", null, loginBody(username, PASSWORD)).path("data");
        mockMvc.perform(get("/api/v1/users/me").header(AUTH, "Bearer " + login.path("accessToken").asText()))
                .andExpect(status().isOk());
    }

    private ObjectNode loginBody(String username, String password) {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("username", username);
        body.put("password", password);
        return body;
    }
}
