package com.cloudlith.system;

import com.cloudlith.blob.BlobRepository;
import com.cloudlith.config.CloudLithProperties;
import com.cloudlith.file.CloudFileRepository;
import com.cloudlith.schedule.CleanupScheduler;
import com.cloudlith.storage.StoragePaths;
import com.cloudlith.system.SystemDtos.DiagnosticsView;
import com.cloudlith.system.SystemDtos.HealthView;
import com.cloudlith.system.SystemDtos.ReadinessView;
import com.cloudlith.system.SystemDtos.StorageStatsView;
import com.cloudlith.system.SystemDtos.SystemInfoView;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ApplicationContext;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.sql.Connection;
import java.time.Instant;

@Service
public class SystemService {

    private static final String VERSION = "1.0.5";

    private final BlobRepository blobRepository;
    private final CloudFileRepository fileRepository;
    private final StoragePaths storagePaths;
    private final ApplicationContext applicationContext;
    private final CloudLithProperties properties;
    private final DataSource dataSource;
    private final CleanupScheduler cleanupScheduler;

    public SystemService(BlobRepository blobRepository, CloudFileRepository fileRepository,
                         StoragePaths storagePaths, ApplicationContext applicationContext,
                         CloudLithProperties properties, DataSource dataSource,
                         CleanupScheduler cleanupScheduler) {
        this.blobRepository = blobRepository;
        this.fileRepository = fileRepository;
        this.storagePaths = storagePaths;
        this.applicationContext = applicationContext;
        this.properties = properties;
        this.dataSource = dataSource;
        this.cleanupScheduler = cleanupScheduler;
    }

    public HealthView health() {
        return new HealthView("UP", Instant.now(), VERSION);
    }

    public ReadinessView ready() {
        boolean database = databaseOk();
        boolean writable = storageWritable();
        boolean lowDisk = lowDiskSpace();
        String status = database && writable && !lowDisk ? "UP" : "DEGRADED";
        return new ReadinessView(status, Instant.now(), VERSION, database, writable, lowDisk);
    }

    public DiagnosticsView diagnostics() {
        long total = 0;
        long free = 0;
        long usable = 0;
        try {
            FileStore store = Files.getFileStore(storagePaths.dataDir());
            total = store.getTotalSpace();
            free = store.getUnallocatedSpace();
            usable = store.getUsableSpace();
        } catch (IOException ignored) {
            // 无法读取磁盘信息时返回 0
        }
        long minFree = properties.getDiagnostics().getMinFreeDiskBytes();
        return new DiagnosticsView(
                "CloudLith", VERSION, System.getProperty("java.version"), System.getProperty("os.name"),
                System.getProperty("os.arch"), storagePaths.dataDir().toString(),
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000,
                total, free, usable, minFree, minFree > 0 && usable < minFree,
                storageWritable(), databaseOk(), blobRepository.count(), blobRepository.sumSize(),
                fileRepository.countByDeletedFalse(),
                cleanupScheduler.lastChunkRun(), cleanupScheduler.lastRecycleRun());
    }

    public SystemInfoView info() {
        int port = 8080;
        if (applicationContext instanceof WebServerApplicationContext web) {
            port = web.getWebServer().getPort();
        }
        return new SystemInfoView(
                "CloudLith",
                VERSION,
                System.getProperty("java.version"),
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                port,
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000,
                storagePaths.dataDir().toString());
    }

    public StorageStatsView storage() {
        long blobCount = blobRepository.count();
        long physical = blobRepository.sumSize();
        long logical = fileRepository.sumAllActiveSize();
        long fileCount = fileRepository.countByDeletedFalse();
        long total = 0;
        long free = 0;
        long usable = 0;
        try {
            FileStore store = Files.getFileStore(storagePaths.dataDir());
            total = store.getTotalSpace();
            free = store.getUnallocatedSpace();
            usable = store.getUsableSpace();
        } catch (IOException ignored) {
            // 无法读取磁盘信息时返回 0
        }
        return new StorageStatsView(blobCount, physical, logical, fileCount, total, free, usable,
                storagePaths.dataDir().toString());
    }

    private boolean databaseOk() {
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(2);
        } catch (Exception e) {
            return false;
        }
    }

    private boolean storageWritable() {
        return Files.isDirectory(storagePaths.dataDir()) && Files.isWritable(storagePaths.dataDir());
    }

    private boolean lowDiskSpace() {
        long minFree = properties.getDiagnostics().getMinFreeDiskBytes();
        if (minFree <= 0) {
            return false;
        }
        try {
            FileStore store = Files.getFileStore(storagePaths.dataDir());
            return store.getUsableSpace() < minFree;
        } catch (IOException e) {
            return true;
        }
    }
}
