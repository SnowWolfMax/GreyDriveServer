package com.greydrive.system;

import java.time.Instant;

public final class SystemDtos {

    private SystemDtos() {
    }

    public record HealthView(String status, Instant time, String version) {
    }

    public record SystemInfoView(String name, String version, String javaVersion, String osName,
                                 String osArch, int port, long uptimeSeconds, String dataDir) {
    }

    public record StorageStatsView(long blobCount, long physicalBytes, long logicalBytes, long fileCount,
                                   long diskTotalBytes, long diskFreeBytes, long diskUsableBytes,
                                   String dataDir) {
    }

    public record ReadinessView(String status, Instant time, String version, boolean database,
                                boolean storageWritable, boolean lowDiskSpace) {
    }

    public record DiagnosticsView(String name, String version, String javaVersion, String osName,
                                  String osArch, String dataDir, long uptimeSeconds,
                                  long diskTotalBytes, long diskFreeBytes, long diskUsableBytes,
                                  long minFreeDiskBytes, boolean lowDiskSpace, boolean storageWritable,
                                  boolean database, long blobCount, long physicalBytes, long fileCount,
                                  java.time.Instant lastChunkCleanup, java.time.Instant lastRecycleCleanup) {
    }
}
