package com.cloudlith;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class RegressionIT extends BaseIT {

    @Test
    void fileTagsCanBeReplacedRepeatedlyAndNullTagIdIsRejected() throws Exception {
        String token = registerAndLogin(uniqueName("tagsreg"));
        UploadResult file = upload(token, null, "tag-file.txt", "tags".getBytes());

        ObjectNode createTag = objectMapper.createObjectNode();
        createTag.put("name", "dup-tag");
        long tagId = postJson("/api/v1/tags", token, createTag).path("data").path("id").asLong();

        ObjectNode setTags = objectMapper.createObjectNode();
        setTags.putArray("tagIds").add(tagId);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(put("/api/v1/files/" + file.fileId() + "/tags")
                            .header(AUTH, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(setTags)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.length()").value(1));
        }

        ObjectNode nullTags = objectMapper.createObjectNode();
        nullTags.putArray("tagIds").addNull();
        mockMvc.perform(put("/api/v1/files/" + file.fileId() + "/tags")
                        .header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(nullTags)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001));
    }

    @Test
    void emptyFileDownloadAndRange() throws Exception {
        String token = registerAndLogin(uniqueName("emptyfile"));
        UploadResult empty = upload(token, null, "empty.bin", new byte[0]);

        mockMvc.perform(get("/api/v1/files/" + empty.fileId() + "/download").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[0]));

        mockMvc.perform(get("/api/v1/files/" + empty.fileId() + "/download").header(AUTH, "Bearer " + token)
                        .header("Range", "bytes=0-"))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(header().string("Content-Range", "bytes */0"));
    }

    @Test
    void renameRecalculatesMimeTypeAndLongExtensionIsIgnored() throws Exception {
        String token = registerAndLogin(uniqueName("mimereg"));
        UploadResult file = upload(token, null, "note.txt", "hello".getBytes());

        ObjectNode rename = objectMapper.createObjectNode();
        rename.put("name", "note.json");
        mockMvc.perform(patch("/api/v1/files/" + file.fileId()).header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(rename)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ext").value("json"))
                .andExpect(jsonPath("$.data.mimeType").value("application/json"));

        String longName = "weird." + "a".repeat(40);
        UploadResult weird = upload(token, null, longName, "x".getBytes());
        mockMvc.perform(get("/api/v1/files/" + weird.fileId()).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value(longName))
                .andExpect(jsonPath("$.data.ext").value(""))
                .andExpect(jsonPath("$.data.mimeType").value("application/octet-stream"));
    }

    @Test
    void oversizedPageNumberIsClamped() throws Exception {
        String token = registerAndLogin(uniqueName("pagingreg"));
        upload(token, null, "p.txt", "p".getBytes());

        mockMvc.perform(get("/api/v1/files?page=2147483647&size=100").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void recycleFolderSortFallsBackInsteadOfFailing() throws Exception {
        String token = registerAndLogin(uniqueName("recyclesort"));
        long folder = createFolder(token, "trash-sort");
        mockMvc.perform(delete("/api/v1/folders/" + folder).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/recycle?type=FOLDER&sort=size,desc").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
    }

    @Test
    void recentListExcludesDeletedFilesFromTotal() throws Exception {
        String token = registerAndLogin(uniqueName("recentreg"));
        UploadResult keep = upload(token, null, "keep.txt", "keep".getBytes());
        UploadResult removed = upload(token, null, "removed.txt", "removed".getBytes());
        getJson("/api/v1/files/" + keep.fileId(), token);
        getJson("/api/v1/files/" + removed.fileId(), token);
        mockMvc.perform(delete("/api/v1/files/" + removed.fileId()).header(AUTH, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/recent?size=1").header(AUTH, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].fileId").value(keep.fileId()));
    }

    @Test
    void shareExpiryIsCappedAtTenYears() throws Exception {
        String token = registerAndLogin(uniqueName("sharemaxexp"));
        UploadResult file = upload(token, null, "exp.txt", "exp".getBytes());
        ObjectNode create = objectMapper.createObjectNode();
        create.put("fileId", file.fileId());
        create.put("code", "ABCD12");
        create.put("expiresInSeconds", 315_360_001L);
        mockMvc.perform(post("/api/v1/shares").header(AUTH, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(create)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(10001));
    }

    @Test
    void folderShareListHandlesHugePageNumber() throws Exception {
        String token = registerAndLogin(uniqueName("sharepage"));
        long folder = createFolder(token, "shared-pages");
        upload(token, folder, "inside.txt", "inside".getBytes());
        ObjectNode create = objectMapper.createObjectNode();
        create.put("folderId", folder);
        create.put("code", "PAGE12");
        String shareToken = postJson("/api/v1/shares", token, create).path("data").path("token").asText();
        JsonNode verified = postJson("/api/v1/public/shares/" + shareToken + "/verify", null,
                objectMapper.createObjectNode().put("code", "PAGE12")).path("data");

        mockMvc.perform(get("/api/v1/public/shares/" + shareToken + "/files?page=2147483647&size=100")
                        .header("X-Share-Token", verified.path("shareToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void shareCodePerIpLimitStillApplies() throws Exception {
        String token = registerAndLogin(uniqueName("sharelimitip"));
        UploadResult file = upload(token, null, "limit.txt", "limit".getBytes());
        String shareToken = createShare(token, file.fileId(), "LIMIT1").path("token").asText();

        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/public/shares/" + shareToken + "/verify")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"code\":\"WRONG1\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(14003));
        }
        mockMvc.perform(post("/api/v1/public/shares/" + shareToken + "/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"WRONG1\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(10009));
    }

    @Test
    void shareCodeGlobalLimitThrottlesThenRecoversQuickly() throws Exception {
        String token = registerAndLogin(uniqueName("sharelimitglobal"));
        UploadResult file = upload(token, null, "global.txt", "global".getBytes());
        String shareToken = createShare(token, file.fileId(), "GLOB12").path("token").asText();

        for (int i = 0; i < 30; i++) {
            String ip = "10.20." + (i / 250) + "." + (i % 250 + 1);
            mockMvc.perform(post("/api/v1/public/shares/" + shareToken + "/verify")
                            .with(request -> {
                                request.setRemoteAddr(ip);
                                return request;
                            })
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"code\":\"\"}"))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value(14003));
        }
        mockMvc.perform(post("/api/v1/public/shares/" + shareToken + "/verify")
                        .with(request -> {
                            request.setRemoteAddr("10.99.0.1");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"GLOB12\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value(10009));

        Thread.sleep(5_200);
        mockMvc.perform(post("/api/v1/public/shares/" + shareToken + "/verify")
                        .with(request -> {
                            request.setRemoteAddr("10.99.0.2");
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"GLOB12\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.shareToken").isNotEmpty());
    }

    private JsonNode createShare(String token, long fileId, String code) throws Exception {
        ObjectNode body = objectMapper.createObjectNode();
        body.put("fileId", fileId);
        body.put("code", code);
        body.put("permission", "DOWNLOAD");
        return postJson("/api/v1/shares", token, body).path("data");
    }
}
