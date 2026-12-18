package com.cloudlith.schedule;

import com.cloudlith.storage.StoragePaths;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

/** 优雅停机时清理合并临时文件。 */
@Component
public class ShutdownCleanup {

    private static final Logger log = LoggerFactory.getLogger(ShutdownCleanup.class);

    private final StoragePaths storagePaths;

    public ShutdownCleanup(StoragePaths storagePaths) {
        this.storagePaths = storagePaths;
    }

    @PreDestroy
    public void cleanup() {
        Path tmp = storagePaths.tmpDir();
        if (!Files.isDirectory(tmp)) {
            return;
        }
        try (Stream<Path> files = Files.list(tmp)) {
            long removed = files.filter(Files::isRegularFile).filter(p -> {
                try {
                    Files.deleteIfExists(p);
                    return true;
                } catch (IOException e) {
                    return false;
                }
            }).count();
            if (removed > 0) {
                log.info("停机清理临时文件完成: {}", removed);
            }
        } catch (IOException e) {
            log.warn("停机清理临时文件失败: {}", e.getMessage());
        }
    }
}
