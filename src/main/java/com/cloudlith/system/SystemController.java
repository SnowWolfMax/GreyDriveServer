package com.cloudlith.system;

import com.cloudlith.common.ApiResponse;
import com.cloudlith.system.SystemDtos.DiagnosticsView;
import com.cloudlith.system.SystemDtos.HealthView;
import com.cloudlith.system.SystemDtos.ReadinessView;
import com.cloudlith.system.SystemDtos.StorageStatsView;
import com.cloudlith.system.SystemDtos.SystemInfoView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "系统", description = "健康检查、系统信息、存储统计、诊断")
@RestController
@RequestMapping("/api/v1")
public class SystemController {

    private final SystemService systemService;

    public SystemController(SystemService systemService) {
        this.systemService = systemService;
    }

    @Operation(summary = "存活检查（公开）")
    @GetMapping("/health")
    public ApiResponse<HealthView> health() {
        return ApiResponse.ok(systemService.health());
    }

    @Operation(summary = "就绪检查（公开）")
    @GetMapping("/health/ready")
    public ResponseEntity<ApiResponse<ReadinessView>> ready() {
        ReadinessView view = systemService.ready();
        HttpStatus status = "UP".equals(view.status()) ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(status).body(ApiResponse.ok(view));
    }

    @Operation(summary = "系统信息")
    @GetMapping("/system/info")
    public ApiResponse<SystemInfoView> info() {
        return ApiResponse.ok(systemService.info());
    }

    @Operation(summary = "存储统计")
    @GetMapping("/system/storage")
    public ApiResponse<StorageStatsView> storage() {
        return ApiResponse.ok(systemService.storage());
    }

    @Operation(summary = "只读诊断信息")
    @GetMapping("/system/diagnostics")
    public ApiResponse<DiagnosticsView> diagnostics() {
        return ApiResponse.ok(systemService.diagnostics());
    }
}
