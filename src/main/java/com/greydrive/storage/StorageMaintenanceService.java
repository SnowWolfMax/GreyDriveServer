package com.greydrive.storage;

import com.greydrive.blob.Blob;
import com.greydrive.blob.BlobRepository;
import com.greydrive.upload.UploadSessionRepository;
import com.greydrive.version.FileVersionRepository;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/** 存储巡检与安全修复：blob 引用计数、缺失文件、孤儿文件/分片/临时文件。 */
@Service
public class StorageMaintenanceService {

    public record ScrubReport(long blobRows, long missingPhysical, long refMismatch, long orphanBlobFiles,
                              long orphanChunkDirs, long tempFiles, int repairedRefs, int removedChunkDirs,
                              int removedTempFiles, List<String> samples) {
    }

    private final BlobRepository blobRepository;
    private final FileVersionRepository versionRepository;
    private final UploadSessionRepository uploadSessionRepository;
    private final StoragePaths storagePaths;

    public StorageMaintenanceService(BlobRepository blobRepository, FileVersionRepository versionRepository,
                                     UploadSessionRepository uploadSessionRepository, StoragePaths storagePaths) {
        this.blobRepository = blobRepository;
        this.versionRepository = versionRepository;
        this.uploadSessionRepository = uploadSessionRepository;
        this.storagePaths = storagePaths;
    }

    public ScrubReport scrub(boolean repair) {
        Map<String, Long> actualRefs = new HashMap<>();
        for (Object[] row : versionRepository.countRefsBySha()) {
            if (row[0] != null && row[1] instanceof Number n) {
                actualRefs.put(row[0].toString(), n.longValue());
            }
        }
        List<Blob> blobs = blobRepository.findAll();
        Set<String> blobShas = new HashSet<>();
        long missingPhysical = 0;
        long refMismatch = 0;
        int repairedRefs = 0;
        List<String> samples = new ArrayList<>();
        for (Blob blob : blobs) {
            String sha = blob.getSha256();
            blobShas.add(sha);
            if (!Files.isRegularFile(storagePaths.blobPath(sha))) {
                missingPhysical++;
                addSample(samples, "missing blob: " + sha);
            }
            long expected = actualRefs.getOrDefault(sha, 0L);
            if (blob.getRefCount() != expected) {
                refMismatch++;
                addSample(samples, "ref mismatch: " + sha + " db=" + blob.getRefCount() + " actual=" + expected);
                if (repair) {
                    blob.setRefCount((int) expected);
                    blobRepository.save(blob);
                    repairedRefs++;
                }
            }
        }
        for (String sha : actualRefs.keySet()) {
            if (!blobShas.contains(sha)) {
                missingPhysical++;
                addSample(samples, "missing blob row: " + sha);
            }
        }

        long orphanBlobFiles = 0;
        Path blobsDir = storagePaths.blobsDir();
        if (Files.isDirectory(blobsDir)) {
            try (Stream<Path> files = Files.walk(blobsDir)) {
                for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                    String name = file.getFileName().toString();
                    if (name.length() == 64 && name.matches("[0-9a-f]+") && !blobShas.contains(name)) {
                        orphanBlobFiles++;
                        addSample(samples, "orphan blob file: " + name);
                    }
                }
            } catch (IOException e) {
                addSample(samples, "scan blobs failed: " + e.getMessage());
            }
        }

        long orphanChunkDirs = 0;
        int removedChunkDirs = 0;
        Path chunksDir = storagePaths.chunksDir();
        if (Files.isDirectory(chunksDir)) {
            try (Stream<Path> dirs = Files.list(chunksDir)) {
                for (Path dir : (Iterable<Path>) dirs.filter(Files::isDirectory)::iterator) {
                    String name = dir.getFileName().toString();
                    if (!uploadSessionRepository.existsById(name)) {
                        orphanChunkDirs++;
                        addSample(samples, "orphan chunk dir: " + name);
                        if (repair) {
                            deleteRecursively(dir);
                            removedChunkDirs++;
                        }
                    }
                }
            } catch (IOException e) {
                addSample(samples, "scan chunks failed: " + e.getMessage());
            }
        }

        long tempFiles = 0;
        int removedTempFiles = 0;
        Path tmpDir = storagePaths.tmpDir();
        if (Files.isDirectory(tmpDir)) {
            try (Stream<Path> files = Files.list(tmpDir)) {
                for (Path file : (Iterable<Path>) files.filter(Files::isRegularFile)::iterator) {
                    tempFiles++;
                    if (repair) {
                        try {
                            Files.deleteIfExists(file);
                            removedTempFiles++;
                        } catch (IOException ignored) {
                            // 单个临时文件删除失败不影响整体巡检
                        }
                    }
                }
            } catch (IOException e) {
                addSample(samples, "scan tmp failed: " + e.getMessage());
            }
        }

        return new ScrubReport(blobs.size(), missingPhysical, refMismatch, orphanBlobFiles, orphanChunkDirs,
                tempFiles, repairedRefs, removedChunkDirs, removedTempFiles, samples);
    }

    private static void addSample(List<String> samples, String text) {
        if (samples.size() < 20) {
            samples.add(text);
        }
    }

    private static void deleteRecursively(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // 清理失败时保留，下次巡检继续报告
                }
            });
        } catch (IOException ignored) {
            // 同上
        }
    }
}
