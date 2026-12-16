package com.greydrive;

import com.fasterxml.jackson.databind.JsonNode;
import com.greydrive.common.Hashing;
import com.greydrive.file.FileService;
import com.greydrive.version.FileVersion;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConcurrentVersionIT extends BaseIT {

    @Autowired
    private FileService fileService;

    @Test
    void concurrentAddVersionProducesUniqueSequentialVersions() throws Exception {
        String token = registerAndLogin(uniqueName("convver"));
        byte[] content = bytes(512, 11);
        UploadResult base = upload(token, null, "race.bin", content);
        long userId = getJson("/api/v1/users/me", token).path("data").path("id").asLong();
        String sha = Hashing.sha256Hex(content);

        int workers = 8;
        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < workers; i++) {
                final int index = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    FileVersion version = fileService.addVersion(userId, base.fileId(), sha, content.length,
                            "application/octet-stream", "concurrent-" + index);
                    return version.getVersionNo();
                }));
            }
            start.countDown();
            Set<Integer> versions = new TreeSet<>();
            for (Future<Integer> future : futures) {
                versions.add(future.get(30, TimeUnit.SECONDS));
            }
            assertEquals(Set.of(2, 3, 4, 5, 6, 7, 8, 9), versions);
        } finally {
            pool.shutdownNow();
        }

        JsonNode listed = getJson("/api/v1/files/" + base.fileId() + "/versions", token).path("data");
        assertEquals(workers + 1, listed.size());
        JsonNode file = getJson("/api/v1/files/" + base.fileId(), token).path("data");
        assertEquals(workers + 1, file.path("currentVersion").asInt());
        assertTrue(file.path("size").asLong() == content.length);
    }
}
