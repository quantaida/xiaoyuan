package com.quantaida.campus.module.system.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quantaida.campus.common.AuthContext;
import com.quantaida.campus.common.ExcelUtils;
import com.quantaida.campus.common.LoginUser;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.system.entity.SysExportTask;
import com.quantaida.campus.module.system.mapper.SysExportTaskMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** 导出统一入口：单次上限 5000 条，超出转异步任务（行数据暂存 Redis，由定时任务生成文件并站内信通知）。 */
@Service
@RequiredArgsConstructor
public class ExportService {
    public static final int SYNC_LIMIT = 5000;
    /** 异步任务行数据缓存 key 前缀：campus:{tenant}:export:rows:{taskId} */
    public static final String ASYNC_ROWS_PREFIX = "export:rows:";
    private final SysExportTaskMapper exportTaskMapper;
    private final NotificationService notificationService;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public Map<String, Object> export(String module, List<String> headers, List<List<Object>> rows, HttpServletResponse response) {
        LoginUser user = AuthContext.require();
        if (rows.size() > SYNC_LIMIT) {
            SysExportTask task = new SysExportTask();
            task.setTenantId(TenantContext.get());
            task.setModule(module);
            task.setFileName(ExcelUtils.fileName(module, LocalDateTime.now()));
            task.setStatus("排队中");
            task.setTotalCount((long) rows.size());
            task.setParamsJson("{\"operatorId\":" + user.getUserId() + "}");
            task.setNotifyFlag(0);
            task.setCreatedAt(LocalDateTime.now());
            task.setUpdatedAt(LocalDateTime.now());
            exportTaskMapper.insert(task);
            try {
                String payload = objectMapper.writeValueAsString(Map.of("headers", headers, "rows", rows));
                redis.opsForValue().set("campus:" + TenantContext.get() + ":" + ASYNC_ROWS_PREFIX + task.getId(), payload, Duration.ofHours(24));
            } catch (Exception e) {
                task.setStatus("失败");
                task.setFailReason("异步导出数据暂存失败，请缩小导出范围后重试");
                task.setUpdatedAt(LocalDateTime.now());
                exportTaskMapper.updateById(task);
                throw new com.quantaida.campus.common.BizException(409, "导出数据暂存失败，请缩小导出范围后分批导出");
            }
            if (user.getUserId() != null) {
                notificationService.notify("export-queued", "导出任务已提交", List.of(user.getUserId()),
                        Map.of("module", module, "count", String.valueOf(rows.size())), "EXPORT" + task.getId());
            }
            return Map.of("async", true, "taskId", task.getId(), "message", "导出数据超过 5000 条，已转为异步导出，完成后将通过站内信通知");
        }
        ExcelUtils.writeResponse(response, module, headers, rows);
        return null;
    }

    /** 定时任务调用：执行排队中的异步导出任务。返回 [成功数, 失败数]。 */
    public int[] runPendingTasks(java.nio.file.Path exportDir) {
        List<SysExportTask> tasks = exportTaskMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<SysExportTask>()
                .eq(SysExportTask::getStatus, "排队中").orderByAsc(SysExportTask::getId).last("LIMIT 50"));
        int ok = 0, fail = 0;
        for (SysExportTask task : tasks) {
            String key = "campus:" + TenantContext.get() + ":" + ASYNC_ROWS_PREFIX + task.getId();
            try {
                String payload = redis.opsForValue().get(key);
                if (payload == null) {
                    throw new IllegalStateException("导出数据已过期，请重新导出");
                }
                Map<String, Object> data = objectMapper.readValue(payload, new TypeReference<Map<String, Object>>() {
                });
                @SuppressWarnings("unchecked")
                List<String> headers = (List<String>) data.get("headers");
                List<List<Object>> rows = objectMapper.convertValue(data.get("rows"), new TypeReference<List<List<Object>>>() {
                });
                java.nio.file.Files.createDirectories(exportDir);
                java.nio.file.Path file = exportDir.resolve(task.getFileName() == null ? ("导出_" + task.getId() + ".xlsx") : task.getFileName());
                ExcelUtils.writeFile(file, task.getModule(), headers, rows);
                task.setFilePath(file.toAbsolutePath().toString());
                task.setStatus("已完成");
                task.setFailReason("");
                ok++;
                long operatorId = parseOperator(task.getParamsJson());
                if (operatorId > 0) {
                    notificationService.notify("export-done", "导出任务已完成", List.of(operatorId),
                            Map.of("module", task.getModule(), "file", task.getFileName()), "EXPORTDONE" + task.getId());
                }
            } catch (Exception e) {
                task.setStatus("失败");
                task.setFailReason(e.getMessage() == null ? "生成导出文件失败" : e.getMessage());
                fail++;
            }
            task.setUpdatedAt(LocalDateTime.now());
            exportTaskMapper.updateById(task);
            redis.delete(key);
        }
        return new int[]{ok, fail};
    }

    private long parseOperator(String paramsJson) {
        if (paramsJson == null) return 0;
        try {
            Map<String, Object> m = objectMapper.readValue(paramsJson, new TypeReference<Map<String, Object>>() {
            });
            Object v = m.get("operatorId");
            return v == null ? 0 : Long.parseLong(String.valueOf(v));
        } catch (Exception e) {
            return 0;
        }
    }
}
