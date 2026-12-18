package com.greydrive.cli;

import com.greydrive.config.GreyDriveProperties;
import com.greydrive.mfa.MfaRecoveryCodeRepository;
import com.greydrive.mfa.UserMfaRepository;
import com.greydrive.security.PasswordPolicy;
import com.greydrive.storage.BackupService;
import com.greydrive.storage.StorageMaintenanceService;
import com.greydrive.storage.StorageMaintenanceService.ScrubReport;
import com.greydrive.user.RefreshTokenService;
import com.greydrive.user.User;
import com.greydrive.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.file.Path;
import java.util.Arrays;

/** 离线管理命令（服务端未启动 Web 时执行；需要 H2 未被其他实例占用）。 */
@Service
public class AdminCommandService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final RefreshTokenService refreshTokenService;
    private final UserMfaRepository userMfaRepository;
    private final MfaRecoveryCodeRepository recoveryCodeRepository;
    private final StorageMaintenanceService maintenanceService;
    private final BackupService backupService;
    private final TransactionTemplate transactionTemplate;

    public AdminCommandService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                               PasswordPolicy passwordPolicy, RefreshTokenService refreshTokenService,
                               UserMfaRepository userMfaRepository, MfaRecoveryCodeRepository recoveryCodeRepository,
                               StorageMaintenanceService maintenanceService, BackupService backupService,
                               TransactionTemplate transactionTemplate) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.refreshTokenService = refreshTokenService;
        this.userMfaRepository = userMfaRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.maintenanceService = maintenanceService;
        this.backupService = backupService;
        this.transactionTemplate = transactionTemplate;
    }

    public int execute(String[] args) {
        if (args.length == 0) {
            printUsage();
            return 1;
        }
        try {
            return switch (args[0]) {
                case "admin" -> {
                    Integer result = transactionTemplate.execute(status -> adminCommand(args));
                    yield result == null ? 1 : result;
                }
                case "scrub" -> scrubCommand(args);
                case "backup" -> backupCommand(args);
                default -> {
                    printUsage();
                    yield 1;
                }
            };
        } catch (Exception e) {
            System.err.println("[ERROR] " + e.getMessage());
            return 1;
        }
    }

    private int adminCommand(String[] args) {
        if (args.length < 3) {
            printUsage();
            return 1;
        }
        String command = args[1];
        String username = args[2];
        User user = userRepository.findByUsername(username).orElse(null);
        if (user == null) {
            System.err.println("[ERROR] 用户不存在: " + username);
            return 1;
        }
        switch (command) {
            case "reset-mfa" -> {
                recoveryCodeRepository.deleteByUserId(user.getId());
                userMfaRepository.findById(user.getId()).ifPresent(userMfaRepository::delete);
                bumpAndRevoke(user);
                System.out.println("已重置 MFA 并强制下线: " + username);
            }
            case "reset-password" -> {
                if (args.length < 4) {
                    System.err.println("[ERROR] 用法: admin reset-password <username> <newPassword>");
                    return 1;
                }
                passwordPolicy.validate(args[3]);
                user.setPasswordHash(passwordEncoder.encode(args[3]));
                bumpAndRevoke(user);
                System.out.println("已重置密码并强制下线: " + username);
            }
            case "force-logout" -> {
                bumpAndRevoke(user);
                System.out.println("已强制下线: " + username);
            }
            default -> {
                printUsage();
                return 1;
            }
        }
        return 0;
    }

    private void bumpAndRevoke(User user) {
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        refreshTokenService.revokeAll(user.getId());
    }

    private int scrubCommand(String[] args) {
        boolean repair = Arrays.asList(args).contains("--repair");
        ScrubReport report = maintenanceService.scrub(repair);
        System.out.println("存储巡检完成" + (repair ? "（已执行安全修复）" : ""));
        System.out.println("blobs=" + report.blobRows()
                + " missingPhysical=" + report.missingPhysical()
                + " refMismatch=" + report.refMismatch()
                + " orphanBlobFiles=" + report.orphanBlobFiles()
                + " orphanChunkDirs=" + report.orphanChunkDirs()
                + " tempFiles=" + report.tempFiles());
        if (repair) {
            System.out.println("repairedRefs=" + report.repairedRefs()
                    + " removedChunkDirs=" + report.removedChunkDirs()
                    + " removedTempFiles=" + report.removedTempFiles());
        }
        for (String sample : report.samples()) {
            System.out.println("  - " + sample);
        }
        return 0;
    }

    private int backupCommand(String[] args) throws Exception {
        int idx = Arrays.asList(args).indexOf("--to");
        if (idx < 0 || idx + 1 >= args.length) {
            System.err.println("[ERROR] 用法: backup --to <backupDir>");
            return 1;
        }
        BackupService.BackupResult result = backupService.backup(Path.of(args[idx + 1]));
        System.out.println("备份完成: " + result.target());
        System.out.println("dbSha256=" + result.dbSha256()
                + " blobFiles=" + result.blobFiles() + " blobBytes=" + result.blobBytes());
        return 0;
    }

    private static void printUsage() {
        System.out.println("""
                用法:
                  admin reset-mfa <username>                 重置用户 MFA 并强制下线
                  admin reset-password <username> <password> 重置密码并强制下线
                  admin force-logout <username>              强制下线
                  scrub [--repair]                           存储巡检 / 安全修复
                  backup --to <dir>                          备份数据库与文件（请先停止服务）
                """);
    }
}
