package com.greydrive.oplog;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.greydrive.common.ApiResponse;
import com.greydrive.common.ErrorCode;
import com.greydrive.common.BizException;
import com.greydrive.common.PageResult;
import com.greydrive.common.Paging;
import com.greydrive.config.GreyDriveProperties;
import com.greydrive.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Set;

@Tag(name = "操作日志", description = "当前用户的操作日志")
@RestController
@RequestMapping("/api/v1/logs")
public class OperationLogController {

    private static final Set<String> SORT_FIELDS = Set.of("createdAt");

    private final OperationLogService operationLogService;
    private final GreyDriveProperties properties;
    private final ObjectMapper objectMapper;

    public OperationLogController(OperationLogService operationLogService, GreyDriveProperties properties,
                                  ObjectMapper objectMapper) {
        this.operationLogService = operationLogService;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    @Operation(summary = "查询操作日志")
    @GetMapping
    public ApiResponse<PageResult<OperationLog>> list(
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(required = false) Integer size,
            @RequestParam(required = false) String sort) {
        Pageable pageable = Paging.of(page, size, sort, SORT_FIELDS, "createdAt,desc",
                properties.getPagination().getDefaultSize(), properties.getPagination().getMaxSize());
        return ApiResponse.ok(PageResult.of(
                operationLogService.search(CurrentUser.id(), action, resourceType, from, to, pageable)));
    }

    @Operation(summary = "导出操作日志（CSV/JSON）")
    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String resourceType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to)
            throws Exception {
        int maxRows = properties.getDiagnostics().getMaxLogExportRows();
        List<OperationLog> logs = operationLogService.list(CurrentUser.id(), action, resourceType, from, to, maxRows);
        String normalized = format == null ? "csv" : format.trim().toLowerCase();
        if ("json".equals(normalized)) {
            byte[] body = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(logs);
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"logs.json\"")
                    .body(body);
        }
        if (!"csv".equals(normalized)) {
            throw new BizException(ErrorCode.INVALID_PARAM, "format 仅支持 csv 或 json");
        }
        StringBuilder csv = new StringBuilder("id,userId,action,resourceType,resourceId,detail,ip,userAgent,success,createdAt\n");
        for (OperationLog log : logs) {
            csv.append(log.getId()).append(',')
                    .append(log.getUserId() == null ? "" : log.getUserId()).append(',')
                    .append(csvCell(log.getAction())).append(',')
                    .append(csvCell(log.getResourceType())).append(',')
                    .append(log.getResourceId() == null ? "" : log.getResourceId()).append(',')
                    .append(csvCell(log.getDetail())).append(',')
                    .append(csvCell(log.getIp())).append(',')
                    .append(csvCell(log.getUserAgent())).append(',')
                    .append(log.isSuccess()).append(',')
                    .append(log.getCreatedAt()).append('\n');
        }
        byte[] body = csv.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"logs.csv\"")
                .body(body);
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        String clean = value.replace("\r", " ").replace("\n", " ");
        if (clean.contains(",") || clean.contains("\"")) {
            return "\"" + clean.replace("\"", "\"\"") + "\"";
        }
        return clean;
    }
}
