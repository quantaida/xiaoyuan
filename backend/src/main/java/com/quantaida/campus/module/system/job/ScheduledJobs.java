package com.quantaida.campus.module.system.job;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.framework.redis.RedisLock;
import com.quantaida.campus.module.activity.service.ActivityService;
import com.quantaida.campus.module.errand.service.ErrandService;
import com.quantaida.campus.module.feedback.service.FeedbackService;
import com.quantaida.campus.module.portal.controller.PortalAdminController;
import com.quantaida.campus.module.repair.service.RepairService;
import com.quantaida.campus.module.settlement.service.SettlementService;
import com.quantaida.campus.module.system.entity.SysJobLog;
import com.quantaida.campus.module.system.entity.SysUser;
import com.quantaida.campus.module.system.mapper.SysJobLogMapper;
import com.quantaida.campus.module.system.mapper.SysUserMapper;
import com.quantaida.campus.module.system.service.ExportService;
import com.quantaida.campus.module.system.service.NotificationService;
import com.quantaida.campus.module.system.service.ParamService;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import com.quantaida.campus.module.tenant.service.PlatformTenantService;
import com.quantaida.campus.module.venue.service.VenueService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 定时任务：按租户分片遍历（单租户失败不影响其他租户），每次执行写 sys_job_log（成功/失败原因可查）。
 * 任务：报修超时、场馆预约未核销/未结束/审核超时、活动状态、跑腿超时、反馈超时升级、缴费单超时关闭、
 * 门户定时发布、异步导出执行、租户到期提醒、逾期账单联动欠费。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledJobs {
    private final PlatformTenantMapper tenantMapper;
    private final SysJobLogMapper jobLogMapper;
    private final SysUserMapper userMapper;
    private final RepairService repairService;
    private final VenueService venueService;
    private final ActivityService activityService;
    private final ErrandService errandService;
    private final FeedbackService feedbackService;
    private final SettlementService settlementService;
    private final PortalAdminController portalAdminController;
    private final ExportService exportService;
    private final PlatformTenantService platformTenantService;
    private final NotificationService notificationService;
    private final ParamService paramService;
    private final RedisLock redisLock;

    @Value("${campus.backup.dir:./data/backup}")
    private String backupDir;

    // ==================== 通用：按租户分片执行 ====================
    private void runForTenants(String jobName, String jobGroup, Function<Long, String> action) {
        List<PlatformTenant> tenants = tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>()
                .eq(PlatformTenant::getArchiveStatus, 0)
                .in(PlatformTenant::getStatus, List.of("试用", "正常", "欠费"))
                .orderByAsc(PlatformTenant::getId));
        int ok = 0, fail = 0;
        for (PlatformTenant t : tenants) {
            TenantContext.set(t.getId());
            LocalDateTime startedAt = LocalDateTime.now();
            long start = System.currentTimeMillis();
            try {
                String detail = action.apply(t.getId());
                saveLog(t.getId(), jobName, jobGroup, "成功", startedAt, start, detail, null);
                ok++;
            } catch (Exception e) {
                String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                saveLog(t.getId(), jobName, jobGroup, "失败", startedAt, start, null, msg);
                fail++;
                log.warn("campus. 定时任务[{}]学校[{}]执行失败：{}", jobName, t.getId(), msg);
            } finally {
                TenantContext.clear();
            }
        }
        log.info("campus. 定时任务[{}]执行完成：成功 {} 校，失败 {} 校", jobName, ok, fail);
    }

    private void saveLog(Long tenantId, String jobName, String jobGroup, String status, LocalDateTime startedAt,
                         long startMs, String detail, String failReason) {
        try {
            TenantContext.set(tenantId);
            SysJobLog jl = new SysJobLog();
            jl.setTenantId(tenantId);
            jl.setJobName(jobName);
            jl.setJobGroup(jobGroup);
            jl.setStatus(status);
            jl.setStartedAt(startedAt);
            jl.setFinishedAt(LocalDateTime.now());
            jl.setDurationMs(System.currentTimeMillis() - startMs);
            jl.setDetail(detail);
            jl.setFailReason(failReason);
            jl.setCreatedAt(LocalDateTime.now());
            jobLogMapper.insert(jl);
        } catch (Exception e) {
            log.warn("campus. 定时任务日志写入失败：{}", e.getMessage());
        }
    }

    private static final String LOCK_PREFIX = "campus:job:";

    /**
     * 业务超时扫描：报修 / 预约未核销 / 活动状态 / 跑腿超时 / 反馈超时升级 / 缴费单超时 / 门户定时发布 / 异步导出。
     */
    private void runLocked(String jobKey, long ttlSeconds, Runnable work) {
        String token = redisLock.tryLock(LOCK_PREFIX + jobKey, ttlSeconds);
        if (token == null) {
            return; // 其他实例正在执行
        }
        try {
            work.run();
        } finally {
            redisLock.unlock(LOCK_PREFIX + jobKey, token);
        }
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 300_000)
    public void repairTimeoutJob() {
        runLocked("repair-timeout", 240, () ->
                runForTenants("报修超时扫描", "业务超时", tid -> String.valueOf(repairService.processTimeouts())));
    }

    @Scheduled(initialDelay = 90_000, fixedDelay = 300_000)
    public void venueTimeoutJob() {
        runLocked("venue-timeout", 240, () ->
                runForTenants("预约未核销与超时扫描", "业务超时", tid -> String.valueOf(venueService.processTimeouts())));
    }

    @Scheduled(initialDelay = 120_000, fixedDelay = 600_000)
    public void activityStatusJob() {
        runLocked("activity-status", 240, () ->
                runForTenants("活动状态推进", "业务状态", tid -> String.valueOf(activityService.processStatus())));
    }

    @Scheduled(initialDelay = 100_000, fixedDelay = 600_000)
    public void errandTimeoutJob() {
        runLocked("errand-timeout", 240, () ->
                runForTenants("跑腿超时提醒与自动完成", "业务超时", tid -> String.valueOf(errandService.processTimeouts())));
    }

    @Scheduled(initialDelay = 110_000, fixedDelay = 600_000)
    public void feedbackTimeoutJob() {
        runLocked("feedback-timeout", 240, () ->
                runForTenants("反馈未受理与未回复升级", "业务超时", tid -> String.valueOf(feedbackService.processTimeouts())));
    }

    @Scheduled(initialDelay = 80_000, fixedDelay = 600_000)
    public void paymentTimeoutJob() {
        runLocked("payment-timeout", 240, () ->
                runForTenants("缴费单超时关闭", "资金结算", tid -> String.valueOf(settlementService.closeTimeoutPayments())));
    }

    @Scheduled(initialDelay = 45_000, fixedDelay = 60_000)
    public void portalScheduledPublishJob() {
        runLocked("portal-scheduled", 50, () ->
                runForTenants("门户定时发布", "门户内容", tid -> "发布 " + portalAdminController.publishScheduledDue() + " 篇"));
    }

    @Scheduled(initialDelay = 50_000, fixedDelay = 60_000)
    public void exportTaskJob() {
        runLocked("export-task", 50, () -> {
            Path dir = Paths.get(backupDir, "exports").toAbsolutePath().normalize();
            runForTenants("异步导出执行", "导入导出", tid -> {
                int[] r = exportService.runPendingTasks(dir);
                return "成功 " + r[0] + " 个，失败 " + r[1] + " 个";
            });
        });
    }

    // ==================== 平台级：到期提醒、逾期账单 ====================
    @Scheduled(cron = "0 0 9 * * *")
    public void tenantExpireRemindJob() {
        runLocked("tenant-expire-remind", 600, () -> {
        LocalDateTime startedAt = LocalDateTime.now();
        long start = System.currentTimeMillis();
        try {
            TenantContext.set(0L);
            int remindDays = paramService.getInt("billing.expire_remind_days", 30);
            LocalDate today = LocalDate.now();
            List<PlatformTenant> tenants = tenantMapper.selectList(new LambdaQueryWrapper<PlatformTenant>()
                    .eq(PlatformTenant::getArchiveStatus, 0).in(PlatformTenant::getStatus, List.of("试用", "正常", "欠费")));
            List<SysUser> platformAdmins = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getTenantId, 0L).eq(SysUser::getStatus, 1)
                    .in(SysUser::getUserType, List.of("平台超管", "平台运营")));
            int reminded = 0;
            for (PlatformTenant t : tenants) {
                LocalDate due = "试用".equals(t.getStatus()) && t.getTrialEndDate() != null ? t.getTrialEndDate() : t.getExpireDate();
                if (due == null) continue;
                long days = java.time.temporal.ChronoUnit.DAYS.between(today, due);
                if (days < 0 || days > remindDays) continue;
                Map<String, String> params = Map.of("学校", t.getSchoolName(), "到期日", due.toString(), "剩余天数", String.valueOf(days));
                String bizNo = "TENANT" + t.getId() + "-" + due;
                notificationService.notify("tenant-expire", "学校授权即将到期", platformAdmins.stream().map(SysUser::getId).toList(), params, bizNo);
                reminded++;
            }
            saveLog(0L, "租户到期提醒", "平台运维", "成功", startedAt, start, "提醒 " + reminded + " 所学校", null);
        } catch (Exception e) {
            saveLog(0L, "租户到期提醒", "平台运维", "失败", startedAt, start, null, e.getMessage());
            log.warn("campus. 租户到期提醒失败：{}", e.getMessage());
        } finally {
            TenantContext.clear();
        }
        });
    }

    @Scheduled(cron = "0 30 1 * * *")
    public void overdueBillJob() {
        runLocked("overdue-bill", 600, () -> {
        LocalDateTime startedAt = LocalDateTime.now();
        long start = System.currentTimeMillis();
        try {
            TenantContext.set(0L);
            platformTenantService.processOverdueBills();
            saveLog(0L, "逾期账单联动欠费", "平台计费", "成功", startedAt, start, "已执行逾期账单扫描", null);
        } catch (Exception e) {
            saveLog(0L, "逾期账单联动欠费", "平台计费", "失败", startedAt, start, null, e.getMessage());
            log.warn("campus. 逾期账单扫描失败：{}", e.getMessage());
        } finally {
            TenantContext.clear();
        }
        });
    }
}
