package com.greydrive.system;

import com.greydrive.config.GreyDriveProperties;
import com.greydrive.storage.StoragePaths;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.nio.file.FileStore;
import java.nio.file.Files;

/** 启动自检：数据目录可写与磁盘剩余空间检查。 */
@Component
public class StartupSelfCheck {

    private static final Logger log = LoggerFactory.getLogger(StartupSelfCheck.class);

    private final StoragePaths storagePaths;
    private final GreyDriveProperties properties;

    public StartupSelfCheck(StoragePaths storagePaths, GreyDriveProperties properties) {
        this.storagePaths = storagePaths;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!Files.isDirectory(storagePaths.dataDir()) || !Files.isWritable(storagePaths.dataDir())) {
            log.error("数据目录不可写: {}", storagePaths.dataDir());
            return;
        }
        try {
            FileStore store = Files.getFileStore(storagePaths.dataDir());
            long usable = store.getUsableSpace();
            long min = properties.getDiagnostics().getMinFreeDiskBytes();
            if (min > 0 && usable < min) {
                log.warn("磁盘剩余空间不足: usable={} bytes, threshold={} bytes, dir={}",
                        usable, min, storagePaths.dataDir());
            } else {
                log.info("启动自检通过: dataDir={}, diskFree={} bytes", storagePaths.dataDir(), usable);
            }
        } catch (Exception e) {
            log.warn("启动自检读取磁盘信息失败: {}", e.getMessage());
        }
    }
}
