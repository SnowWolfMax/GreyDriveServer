package com.cloudlith.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.cloudlith.common.Hashing;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.stream.Stream;

/** 备份：导出 H2 一致性数据库备份 + blob/缩略图/配置/密钥 + manifest。 */
@Service
public class BackupService {

    public record BackupResult(Path target, Path dbBackup, String dbSha256, long blobFiles, long blobBytes) {
    }

    private final JdbcTemplate jdbcTemplate;
    private final StoragePaths storagePaths;
    private final ObjectMapper objectMapper;

    public BackupService(JdbcTemplate jdbcTemplate, StoragePaths storagePaths, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.storagePaths = storagePaths;
        this.objectMapper = objectMapper;
    }

    public BackupResult backup(Path target) throws IOException {
        Path targetDir = target.toAbsolutePath().normalize();
        if (Files.exists(targetDir)) {
            try (Stream<Path> list = Files.list(targetDir)) {
                if (list.findAny().isPresent()) {
                    throw new IOException("备份目录已存在且非空: " + targetDir);
                }
            }
        }
        Files.createDirectories(targetDir);
        Path dbBackup = targetDir.resolve("db.zip");
        String escaped = dbBackup.toString().replace("'", "''");
        jdbcTemplate.execute("BACKUP TO '" + escaped + "'");
        String dbSha = Hashing.sha256Hex(dbBackup);

        copyDirectory(storagePaths.blobsDir(), targetDir.resolve("storage/blobs"));
        copyDirectory(storagePaths.thumbnailsDir(), targetDir.resolve("thumbnails"));

        Path configFile = Paths.get("").toAbsolutePath().resolve("config/application.yml");
        if (Files.isRegularFile(configFile)) {
            Path configTarget = targetDir.resolve("config/application.yml");
            Files.createDirectories(configTarget.getParent());
            Files.copy(configFile, configTarget);
        }
        Path secretsDir = storagePaths.secretsDir();
        if (Files.isDirectory(secretsDir)) {
            copyDirectory(secretsDir, targetDir.resolve("secrets"));
        }

        long blobFiles = 0;
        long blobBytes = 0;
        if (Files.isDirectory(storagePaths.blobsDir())) {
            try (Stream<Path> files = Files.walk(storagePaths.blobsDir())) {
                var iterator = files.filter(Files::isRegularFile).iterator();
                while (iterator.hasNext()) {
                    blobFiles++;
                    blobBytes += Files.size(iterator.next());
                }
            }
        }

        ObjectNode manifest = objectMapper.createObjectNode();
        manifest.put("product", "CloudLith");
        manifest.put("version", "1.0.4");
        manifest.put("createdAt", Instant.now().toString());
        manifest.put("dbBackup", "db.zip");
        manifest.put("dbSha256", dbSha);
        manifest.put("blobFiles", blobFiles);
        manifest.put("blobBytes", blobBytes);
        manifest.put("restoreHint",
                "停止服务后解压 db.zip 到 data/db/，将 storage/、thumbnails/、config/、secrets/ 复制回运行目录");
        Files.writeString(targetDir.resolve("manifest.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(manifest), StandardCharsets.UTF_8);
        return new BackupResult(targetDir, dbBackup, dbSha, blobFiles, blobBytes);
    }

    private static void copyDirectory(Path source, Path target) throws IOException {
        if (!Files.isDirectory(source)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(source)) {
            for (Path src : (Iterable<Path>) walk::iterator) {
                Path relative = source.relativize(src);
                Path dest = target.resolve(relative.toString());
                if (Files.isDirectory(src)) {
                    Files.createDirectories(dest);
                } else {
                    Files.createDirectories(dest.getParent());
                    Files.copy(src, dest);
                }
            }
        }
    }
}
