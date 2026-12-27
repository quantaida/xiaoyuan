package com.quantaida.campus.module.tenant.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.quantaida.campus.common.BizException;
import com.quantaida.campus.common.TenantContext;
import com.quantaida.campus.module.portal.entity.*;
import com.quantaida.campus.module.portal.mapper.*;
import com.quantaida.campus.module.system.entity.*;
import com.quantaida.campus.module.system.mapper.*;
import com.quantaida.campus.module.tenant.entity.PlatformParam;
import com.quantaida.campus.module.tenant.entity.PlatformTenant;
import com.quantaida.campus.module.tenant.mapper.PlatformParamMapper;
import com.quantaida.campus.module.tenant.mapper.PlatformTenantMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 学校开通初始化：默认角色 / 菜单（含按钮权限）/ 参数 / 字典 / 组织单元 / 存储目录配置 / 门户 CMS /
 * 学校管理员账号（初始口令以 BCrypt 哈希形式存在于平台初始化模板，代码不出现明文）。
 */
@Service
@RequiredArgsConstructor
public class TenantInitService {
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysParamMapper paramMapper;
    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictItemMapper dictItemMapper;
    private final SysOrgUnitMapper orgMapper;
    private final SysStorageConfigMapper storageConfigMapper;
    private final SysMessageChannelMapper messageChannelMapper;
    private final PlatformTenantMapper tenantMapper;
    private final PlatformParamMapper platformParamMapper;
    private final CmsCategoryMapper categoryMapper;
    private final CmsContentMapper contentMapper;
    private final CmsSinglePageMapper singlePageMapper;
    private final CmsBannerMapper bannerMapper;
    private final CmsSeoMapper seoMapper;

    private static final String[][] SCHOOL_ROLES = {
            {"SCHOOL_ADMIN", "学校管理员", "全校"},
            {"SCHOOL_OPERATOR", "平台运营", "全校"},
            {"SCHOOL_LEADER", "学校领导", "全校"},
            {"VENUE_ADMIN", "场馆管理员", "本校区"},
            {"ACTIVITY_ORGANIZER", "活动主办方", "本人"},
            {"REPAIR_WORKER", "维修师傅", "本人"},
            {"ERRAND_COURIER", "跑腿接单员", "本人"},
            {"STUDENT", "学生", "本人"},
            {"TEACHER", "教职工", "本组织单元"},
            {"VISITOR", "校外访客", "本人"}
    };

    private static final String[][] PLATFORM_ROLES = {
            {"PLATFORM_SUPER", "平台超管", "全校"},
            {"PLATFORM_OPERATOR", "平台运营", "全校"},
            {"PLATFORM_FINANCE", "平台财务", "全校"}
    };

    private static final String[][] DEFAULT_PARAMS = {
            {"business", "business.repair.responseMinutes", "30", "报修响应时限（分钟）"},
            {"business", "business.repair.acceptMinutes", "30", "派单后接单时限（分钟）"},
            {"business", "business.repair.arriveHours", "4", "到场时限（小时）"},
            {"business", "business.repair.finishHours", "8", "完工时限（小时）"},
            {"business", "business.repair.autoAcceptDays", "3", "待验收自动验收天数"},
            {"business", "business.repair.maxOpenOrders", "8", "每位师傅同时持有未完工单上限"},
            {"business", "business.repair.materialPhotoRequired", "false", "待料到货是否必须上传材料照片"},
            {"business", "business.venue.chargeEnabled", "true", "场馆收费开关"},
            {"business", "business.venue.internalAdvanceDays", "7", "校内可提前预约天数"},
            {"business", "business.venue.externalAdvanceDays", "3", "校外可提前预约天数"},
            {"business", "business.venue.internalAutoApprove", "true", "校内预约自动通过"},
            {"business", "business.venue.checkinGraceMinutes", "15", "开场核销宽限分钟"},
            {"business", "business.venue.cancelBeforeMinutes", "60", "开场前可取消提前分钟"},
            {"business", "business.venue.paymentTimeoutHours", "24", "待支付超时关闭小时"},
            {"business", "business.venue.noShowLimit", "3", "爽约限制次数"},
            {"business", "business.venue.noShowBanDays", "7", "爽约限制天数"},
            {"business", "business.venue.overtimeFeePerHour", "30", "超时占用每小时费用"},
            {"business", "business.activity.largeThreshold", "300", "大活动人数阈值"},
            {"business", "business.activity.signupHoldHours", "24", "待审核报名保留小时"},
            {"business", "business.errand.dailyLimit", "5", "下单人单日下单上限"},
            {"business", "business.errand.courierDailyLimit", "10", "接单员单日接单上限"},
            {"business", "business.errand.maxHoldingOrders", "3", "接单员同时持单上限"},
            {"business", "business.errand.commissionRate", "0", "跑腿抽成比例（0-1）"},
            {"business", "business.errand.autoConfirmHours", "24", "已送达自动确认小时"},
            {"business", "business.errand.grabTimeoutMinutes", "30", "待接单超时提醒分钟"},
            {"business", "business.flea.dailyLimit", "5", "同一用户 24 小时发布上限"},
            {"business", "business.feedback.dailyLimit", "5", "同一账号 24 小时反馈上限"},
            {"business", "business.feedback.acceptHours", "24", "反馈受理时限（小时）"},
            {"business", "business.feedback.replyHours", "48", "反馈回复时限（小时）"},
            {"business", "business.feedback.revisitDays", "7", "回访时限（天）"},
            {"business", "business.payment.timeoutHours", "24", "缴费单支付超时小时"},
            {"business", "business.upload.maxPhotoCount", "6", "单次最多上传照片数"}
    };

    private static final Map<String, String[]> DICT_DEFS = new LinkedHashMap<>();

    static {
        DICT_DEFS.put("repair_fault_type", new String[]{"故障类型", "水电", "门窗锁具", "家具", "网络", "空调暖气", "多媒体设备", "其他"});
        DICT_DEFS.put("venue_type", new String[]{"场馆类型", "羽毛球馆", "篮球场", "网球场", "游泳馆", "健身房", "报告厅", "会议室", "多媒体教室"});
        DICT_DEFS.put("venue_purpose", new String[]{"预约用途", "上课", "训练", "比赛", "活动", "其他"});
        DICT_DEFS.put("payment_method", new String[]{"支付方式", "微信支付", "线下缴纳", "学校代扣"});
        DICT_DEFS.put("feedback_type", new String[]{"反馈类型", "设施报修类意见", "食堂餐饮", "宿舍管理", "教学服务", "校园环境", "其他"});
        DICT_DEFS.put("refund_reason", new String[]{"退款原因", "用户取消", "场馆闭馆", "活动取消", "服务不到位", "重复支付"});
        DICT_DEFS.put("satisfaction", new String[]{"满意度", "非常满意", "满意", "一般", "不满意", "很不满意"});
        DICT_DEFS.put("lost_category", new String[]{"失物分类", "证件卡片", "电子产品", "书籍资料", "衣物", "钥匙", "其他"});
        DICT_DEFS.put("flea_category", new String[]{"闲置分类", "教材书籍", "电子数码", "生活用品", "运动器材", "服饰鞋包", "自行车电动车", "其他"});
        DICT_DEFS.put("flea_condition", new String[]{"闲置成色", "全新", "九成新", "七成新", "五成新及以下"});
        DICT_DEFS.put("report_reason", new String[]{"举报原因", "违禁品", "虚假信息", "诈骗", "骚扰", "其他"});
        DICT_DEFS.put("repair_status", new String[]{"报修单状态", "待派单", "已派单", "已接单", "维修中", "待料", "待验收", "已完成", "已取消"});
        DICT_DEFS.put("venue_booking_status", new String[]{"场馆预约单状态", "待审核", "已预约", "使用中", "已完成", "已爽约", "已取消", "已驳回"});
        DICT_DEFS.put("activity_status", new String[]{"活动状态", "草稿", "待审核", "报名中", "报名截止", "进行中", "已结束", "已取消", "已驳回"});
        DICT_DEFS.put("activity_signup_status", new String[]{"活动报名单状态", "待审核", "候补中", "报名成功", "未通过", "已签到", "未签到", "已取消"});
        DICT_DEFS.put("lost_status", new String[]{"失物启事状态", "待审核", "已发布", "已认领", "已关闭", "已驳回"});
        DICT_DEFS.put("flea_status", new String[]{"闲置物品状态", "待审核", "在售", "已售出", "已下架", "已驳回"});
        DICT_DEFS.put("errand_status", new String[]{"跑腿订单状态", "待接单", "已接单", "已取件", "已送达", "已完成", "已取消"});
        DICT_DEFS.put("feedback_status", new String[]{"意见反馈单状态", "待受理", "处理中", "已回复", "已回访", "已关闭"});
        DICT_DEFS.put("payment_status", new String[]{"缴费单状态", "待支付", "已支付", "已退款", "已关闭"});
        DICT_DEFS.put("lead_status", new String[]{"留言线索状态", "待跟进", "已联系", "已转化", "无效"});
        DICT_DEFS.put("cms_content_status", new String[]{"内容状态", "草稿", "待审核", "已发布", "已下线", "定时发布", "已驳回"});
        DICT_DEFS.put("billing_item", new String[]{"计费项", "平台年费", "席位增购", "短信条数包", "存储扩容", "接口调用包"});
    }

    public String adminInitialHash() {
        PlatformParam p = platformParamMapper.selectOne(new LambdaQueryWrapper<PlatformParam>()
                .eq(PlatformParam::getParamKey, "school.init.admin_password_hash").last("LIMIT 1"));
        if (p == null || p.getParamValue() == null || p.getParamValue().isBlank()) {
            throw BizException.of("平台初始化模板缺失，无法生成学校管理员账号");
        }
        return p.getParamValue();
    }

    /** 为学校初始化全部模板数据并创建 admin 账号（首登强制改密）。 */
    @Transactional
    public void initializeTenant(Long tenantId, String schoolName) {
        Long previous = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()) == 0) {
                seedRoles(tenantId, false);
            }
            if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "PC")) == 0) {
                seedMenus(tenantId, false);
            }
            if (paramMapper.selectCount(new LambdaQueryWrapper<SysParam>()) == 0) {
                seedParams(tenantId);
            }
            if (dictTypeMapper.selectCount(new LambdaQueryWrapper<SysDictType>()) == 0) {
                seedDicts(tenantId);
            }
            if (orgMapper.selectCount(new LambdaQueryWrapper<SysOrgUnit>()) == 0) {
                seedOrg(tenantId);
            }
            if (storageConfigMapper.selectCount(new LambdaQueryWrapper<SysStorageConfig>()) == 0) {
                seedStorageAndMessage(tenantId);
            }
            if (categoryMapper.selectCount(new LambdaQueryWrapper<CmsCategory>()) == 0) {
                seedPortalDefaults(tenantId, schoolName);
            }
            seedPortalMenus(tenantId);
            createAdmin(tenantId);
        } finally {
            TenantContext.set(previous);
        }
    }

    /** 平台租户（tenant_id=0）默认角色、菜单与门户内容。 */
    @Transactional
    public void initializePlatformDefaults() {
        Long previous = TenantContext.get();
        TenantContext.set(0L);
        try {
            if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleSide, "PLATFORM")) == 0) {
                seedRoles(0L, true);
            }
            if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "PLATFORM")) == 0) {
                seedMenus(0L, true);
            }
            if (categoryMapper.selectCount(new LambdaQueryWrapper<CmsCategory>()) == 0) {
                seedPortalDefaults(0L, "校园综合服务平台");
            }
            seedPortalMenus(0L);
        } finally {
            TenantContext.set(previous);
        }
    }

    /** 菜单可视化：恢复电脑端默认菜单与角色授权。 */
    @Transactional
    public void resetPcMenus() {
        Long tenantId = TenantContext.get();
        List<SysMenu> pcs = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "PC"));
        for (SysMenu m : pcs) {
            roleMenuMapper.delete(new LambdaQueryWrapper<SysRoleMenu>().eq(SysRoleMenu::getMenuId, m.getId()));
        }
        menuMapper.delete(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "PC"));
        seedMenus(tenantId, false);
    }

    /** 已有学校补齐缺失的门户模板（首次上线从旧库升级时使用）。 */
    @Transactional
    public void ensureTenantPortal(Long tenantId, String schoolName) {
        Long previous = TenantContext.get();
        TenantContext.set(tenantId);
        try {
            if (categoryMapper.selectCount(new LambdaQueryWrapper<CmsCategory>()) == 0) {
                seedPortalDefaults(tenantId, schoolName);
            }
            seedPortalMenus(tenantId);
        } finally {
            TenantContext.set(previous);
        }
    }

    private Map<String, Long> seedRoles(Long tenantId, boolean platform) {
        Map<String, Long> result = new LinkedHashMap<>();
        String[][] defs = platform ? PLATFORM_ROLES : SCHOOL_ROLES;
        for (String[] d : defs) {
            SysRole role = new SysRole();
            role.setTenantId(tenantId);
            role.setRoleCode(d[0]);
            role.setRoleName(d[1]);
            role.setRoleSide(platform ? "PLATFORM" : "SCHOOL");
            role.setDataScope(d[2]);
            role.setStatus(1);
            role.setCreatedAt(LocalDateTime.now());
            role.setUpdatedAt(LocalDateTime.now());
            roleMapper.insert(role);
            result.put(d[0], role.getId());
        }
        return result;
    }

    private void seedMenus(Long tenantId, boolean platform) {
        Map<String, Long> roles = new LinkedHashMap<>();
        for (SysRole r : roleMapper.selectList(new LambdaQueryWrapper<SysRole>())) {
            roles.put(r.getRoleCode(), r.getId());
        }
        Map<String, Long> menuIds = new HashMap<>();
        if (platform) {
            addMenu(tenantId, roles, menuIds, null, "平台工作台", "MENU", "PLATFORM", "/platform/dashboard", "platform/dashboard", "dashboard", "platform:dashboard", 1, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR", "PLATFORM_FINANCE"});
            Long tenantMenu = addMenu(tenantId, roles, menuIds, null, "学校管理", "MENU", "PLATFORM", "/platform/tenants", "platform/tenants", "office-building", "platform:tenant:view", 2, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});
            addMenu(tenantId, roles, menuIds, tenantMenu, "开通学校", "BUTTON", "PLATFORM", null, null, null, "platform:tenant:manage", 1, null, new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});
            addMenu(tenantId, roles, menuIds, tenantMenu, "删除学校", "BUTTON", "PLATFORM", null, null, null, "platform:tenant:delete", 2, null, new String[]{"PLATFORM_SUPER"});
            addMenu(tenantId, roles, menuIds, tenantMenu, "重置管理员密码", "BUTTON", "PLATFORM", null, null, null, "platform:tenant:reset", 3, null, new String[]{"PLATFORM_SUPER"});
            addMenu(tenantId, roles, menuIds, tenantMenu, "只读查看", "BUTTON", "PLATFORM", null, null, null, "platform:view:readonly", 4, null, new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});

            Long planMenu = addMenu(tenantId, roles, menuIds, null, "套餐与配额", "MENU", "PLATFORM", "/platform/plans", "platform/plans", "collection", "platform:plan:view", 3, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});
            addMenu(tenantId, roles, menuIds, planMenu, "维护套餐", "BUTTON", "PLATFORM", null, null, null, "platform:plan:manage", 1, null, new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});

            Long billMenu = addMenu(tenantId, roles, menuIds, null, "账单与计费", "MENU", "PLATFORM", "/platform/bills", "platform/bills", "wallet", "platform:bill:view", 4, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_FINANCE"});
            addMenu(tenantId, roles, menuIds, billMenu, "生成账单与标记已支付", "BUTTON", "PLATFORM", null, null, null, "platform:bill:manage", 1, null, new String[]{"PLATFORM_SUPER", "PLATFORM_FINANCE"});

            Long paramMenu = addMenu(tenantId, roles, menuIds, null, "平台全局参数", "MENU", "PLATFORM", "/platform/params", "platform/params", "setting", "platform:param:view", 5, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR"});
            addMenu(tenantId, roles, menuIds, paramMenu, "保存参数", "BUTTON", "PLATFORM", null, null, null, "platform:param:edit", 1, null, new String[]{"PLATFORM_SUPER"});

            addMenu(tenantId, roles, menuIds, null, "平台公告", "MENU", "PLATFORM", "/platform/notices", "platform/notices", "bell", "platform:notice:manage", 6, null, new String[]{"PLATFORM_SUPER"});
            addMenu(tenantId, roles, menuIds, null, "平台审计", "MENU", "PLATFORM", "/platform/audits", "platform/audits", "file-text", "platform:audit:view", 7, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR", "PLATFORM_FINANCE"});
            addMenu(tenantId, roles, menuIds, null, "平台账号与角色", "MENU", "PLATFORM", "/platform/accounts", "platform/accounts", "user", "platform:account:manage", 8, null, new String[]{"PLATFORM_SUPER"});
            addMenu(tenantId, roles, menuIds, null, "个人中心", "MENU", "PLATFORM", "/platform/profile", "platform/profile", "user", "profile:view", 9, null,
                    new String[]{"PLATFORM_SUPER", "PLATFORM_OPERATOR", "PLATFORM_FINANCE"});
            return;
        }
        String[] staff = {"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "SCHOOL_LEADER", "VENUE_ADMIN", "ACTIVITY_ORGANIZER", "REPAIR_WORKER", "ERRAND_COURIER"};
        String[] bizAdmins = {"SCHOOL_ADMIN", "SCHOOL_OPERATOR"};
        String[] admins = {"SCHOOL_ADMIN"};
        String[] adminsAndLeader = {"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "SCHOOL_LEADER"};
        addMenu(tenantId, roles, menuIds, null, "工作台", "MENU", "PC", "/tenant/dashboard", "tenant/dashboard", "dashboard", "dashboard:view", 1, null, staff);
        Long repair = addMenu(tenantId, roles, menuIds, null, "报修管理", "MENU", "PC", "/tenant/repair", "tenant/repair", "tool", "repair:view", 2, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, repair, "派单", "BUTTON", "PC", null, null, null, "repair:dispatch", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, repair, "改派", "BUTTON", "PC", null, null, null, "repair:reassign", 2, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, repair, "导出", "BUTTON", "PC", null, null, null, "repair:export", 3, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, repair, "打印", "BUTTON", "PC", null, null, null, "repair:print", 4, null, bizAdmins);

        Long venue = addMenu(tenantId, roles, menuIds, null, "场馆管理", "MENU", "PC", "/tenant/venue", "tenant/venue", "calendar", "venue:view", 3, null,
                new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "SCHOOL_LEADER", "VENUE_ADMIN"});
        addMenu(tenantId, roles, menuIds, venue, "审核预约", "BUTTON", "PC", null, null, null, "venue:audit", 1, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "VENUE_ADMIN"});
        addMenu(tenantId, roles, menuIds, venue, "核销", "BUTTON", "PC", null, null, null, "venue:checkin", 2, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "VENUE_ADMIN"});
        addMenu(tenantId, roles, menuIds, venue, "临时闭馆", "BUTTON", "PC", null, null, null, "venue:closure", 3, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "VENUE_ADMIN"});
        addMenu(tenantId, roles, menuIds, venue, "导出", "BUTTON", "PC", null, null, null, "venue:export", 4, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR"});

        Long activity = addMenu(tenantId, roles, menuIds, null, "活动管理", "MENU", "PC", "/tenant/activity", "tenant/activity", "notification", "activity:view", 4, null,
                new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "SCHOOL_LEADER", "ACTIVITY_ORGANIZER"});
        addMenu(tenantId, roles, menuIds, activity, "审核活动", "BUTTON", "PC", null, null, null, "activity:audit", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, activity, "审核报名", "BUTTON", "PC", null, null, null, "activity:signup:audit", 2, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "ACTIVITY_ORGANIZER"});
        addMenu(tenantId, roles, menuIds, activity, "签到", "BUTTON", "PC", null, null, null, "activity:checkin", 3, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "ACTIVITY_ORGANIZER"});
        addMenu(tenantId, roles, menuIds, activity, "取消活动", "BUTTON", "PC", null, null, null, "activity:cancel", 4, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "ACTIVITY_ORGANIZER"});
        addMenu(tenantId, roles, menuIds, activity, "导出名单", "BUTTON", "PC", null, null, null, "activity:export", 5, null, new String[]{"SCHOOL_ADMIN", "SCHOOL_OPERATOR", "ACTIVITY_ORGANIZER"});

        Long lost = addMenu(tenantId, roles, menuIds, null, "失物招领", "MENU", "PC", "/tenant/lost", "tenant/lost", "search", "lost:view", 5, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, lost, "审核", "BUTTON", "PC", null, null, null, "lost:audit", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, lost, "关闭启事", "BUTTON", "PC", null, null, null, "lost:close", 2, null, bizAdmins);

        Long flea = addMenu(tenantId, roles, menuIds, null, "校园闲置", "MENU", "PC", "/tenant/flea", "tenant/flea", "shopping", "flea:view", 6, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, flea, "审核", "BUTTON", "PC", null, null, null, "flea:audit", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, flea, "下架", "BUTTON", "PC", null, null, null, "flea:off", 2, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, flea, "处置举报", "BUTTON", "PC", null, null, null, "flea:report:handle", 3, null, bizAdmins);

        Long errand = addMenu(tenantId, roles, menuIds, null, "跑腿管理", "MENU", "PC", "/tenant/errand", "tenant/errand", "send", "errand:view", 7, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, errand, "处置申诉", "BUTTON", "PC", null, null, null, "errand:appeal:handle", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, errand, "导出流水", "BUTTON", "PC", null, null, null, "errand:export", 2, null, bizAdmins);

        Long feedback = addMenu(tenantId, roles, menuIds, null, "意见反馈", "MENU", "PC", "/tenant/feedback", "tenant/feedback", "message", "feedback:view", 8, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, feedback, "受理", "BUTTON", "PC", null, null, null, "feedback:accept", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, feedback, "转办", "BUTTON", "PC", null, null, null, "feedback:assign", 2, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, feedback, "回复", "BUTTON", "PC", null, null, null, "feedback:reply", 3, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, feedback, "回访", "BUTTON", "PC", null, null, null, "feedback:revisit", 4, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, feedback, "关闭", "BUTTON", "PC", null, null, null, "feedback:close", 5, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, feedback, "调取匿名", "BUTTON", "PC", null, null, null, "feedback:anonymous:access", 6, null, admins);
        addMenu(tenantId, roles, menuIds, feedback, "导出", "BUTTON", "PC", null, null, null, "feedback:export", 7, null, bizAdmins);

        Long payment = addMenu(tenantId, roles, menuIds, null, "缴费与退款", "MENU", "PC", "/tenant/payment", "tenant/payment", "money", "payment:view", 9, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, payment, "发起收款", "BUTTON", "PC", null, null, null, "payment:create", 1, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, payment, "退款审批", "BUTTON", "PC", null, null, null, "payment:refund:approve", 2, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, payment, "导出", "BUTTON", "PC", null, null, null, "payment:export", 3, null, bizAdmins);

        Long evaluation = addMenu(tenantId, roles, menuIds, null, "评价管理", "MENU", "PC", "/tenant/evaluation", "tenant/evaluation", "star", "evaluation:view", 10, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, evaluation, "隐藏评价", "BUTTON", "PC", null, null, null, "evaluation:hide", 1, null, bizAdmins);

        addMenu(tenantId, roles, menuIds, null, "通知公告", "MENU", "PC", "/tenant/notice", "tenant/notice", "bell", "notice:manage", 11, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, null, "门户管理", "MENU", "PC", "/tenant/cms", "tenant/cms", "global", "cms:manage", 12, null, bizAdmins);
        addMenu(tenantId, roles, menuIds, null, "服务质量看板", "MENU", "PC", "/tenant/quality", "tenant/quality", "chart", "dashboard:quality", 13, null, adminsAndLeader);

        Long sys = addMenu(tenantId, roles, menuIds, null, "系统配置", "DIR", "PC", "/tenant/system", "tenant/system", "setting", null, 14, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "系统参数", "MENU", "PC", "/tenant/system/params", "tenant/system/params", null, "system:param:manage", 1, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "字典管理", "MENU", "PC", "/tenant/system/dict", "tenant/system/dict", null, "system:dict:manage", 2, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "菜单可视化", "MENU", "PC", "/tenant/system/menu", "tenant/system/menu", null, "system:menu:manage", 3, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "角色权限", "MENU", "PC", "/tenant/system/role", "tenant/system/role", null, "system:role:manage", 4, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "账号管理", "MENU", "PC", "/tenant/system/user", "tenant/system/user", null, "system:user:manage", 5, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "审计日志", "MENU", "PC", "/tenant/system/audit", "tenant/system/audit", null, "system:audit:view", 6, null, adminsAndLeader);
        addMenu(tenantId, roles, menuIds, sys, "对象存储", "MENU", "PC", "/tenant/system/storage", "tenant/system/storage", null, "system:storage:manage", 7, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "消息配置", "MENU", "PC", "/tenant/system/message", "tenant/system/message", null, "system:message:manage", 8, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "定时任务", "MENU", "PC", "/tenant/system/job", "tenant/system/job", null, "system:job:view", 9, null, admins);
        addMenu(tenantId, roles, menuIds, sys, "导入导出", "MENU", "PC", "/tenant/system/export", "tenant/system/export", null, "system:export:manage", 10, null, admins);
        addMenu(tenantId, roles, menuIds, null, "个人中心", "MENU", "PC", "/tenant/profile", "tenant/profile", "user", "profile:view", 15, null, staff);
    }

    private void seedPortalMenus(Long tenantId) {
        String[] navs = {
                "首页|/|1", "服务大厅|/services|2", "场馆一览|/venues|3", "活动公告|/activities|4",
                "失物招领|/lost|5", "办事指南|/guides|6", "关于我们|/about|7", "联系我们|/contact|8", "在线留言|/message|9"
        };
        for (String n : navs) {
            String[] parts = n.split("\\|");
            Long exists = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                    .eq(SysMenu::getTerminal, "PORTAL").eq(SysMenu::getMenuName, parts[0]));
            if (exists > 0) {
                continue;
            }
            SysMenu m = new SysMenu();
            m.setTenantId(tenantId);
            m.setParentId(0L);
            m.setMenuName(parts[0]);
            m.setMenuType("MENU");
            m.setTerminal("PORTAL");
            m.setPath(parts[1]);
            m.setSortNo(Integer.parseInt(parts[2]));
            m.setVisible(1);
            m.setLinkType("站内页面");
            m.setLinkUrl(parts[1]);
            m.setCreatedAt(LocalDateTime.now());
            m.setUpdatedAt(LocalDateTime.now());
            menuMapper.insert(m);
        }
        seedMiniAppMenus(tenantId);
    }

    private void seedMiniAppMenus(Long tenantId) {
        if (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>().eq(SysMenu::getTerminal, "MINIAPP")) > 0) {
            return;
        }
        String[][] tabs = {
                {"学生", "首页|/pages/index/index|1"}, {"学生", "订单|/pages/orders/index|2"}, {"学生", "消息|/pages/messages/index|3"}, {"学生", "我的|/pages/mine/index|4"},
                {"教职工", "首页|/pages/index/index|1"}, {"教职工", "订单|/pages/orders/index|2"}, {"教职工", "消息|/pages/messages/index|3"}, {"教职工", "我的|/pages/mine/index|4"},
                {"维修师傅", "工作台|/pages/workbench/index|1"}, {"维修师傅", "工单|/pages/orders/index|2"}, {"维修师傅", "消息|/pages/messages/index|3"}, {"维修师傅", "我的|/pages/mine/index|4"},
                {"场馆管理员", "工作台|/pages/workbench/index|1"}, {"场馆管理员", "预约|/pages/orders/index|2"}, {"场馆管理员", "消息|/pages/messages/index|3"}, {"场馆管理员", "我的|/pages/mine/index|4"},
                {"活动主办方", "工作台|/pages/workbench/index|1"}, {"活动主办方", "活动|/pages/orders/index|2"}, {"活动主办方", "消息|/pages/messages/index|3"}, {"活动主办方", "我的|/pages/mine/index|4"},
                {"跑腿接单员", "大厅|/pages/hall/index|1"}, {"跑腿接单员", "我的单|/pages/orders/index|2"}, {"跑腿接单员", "消息|/pages/messages/index|3"}, {"跑腿接单员", "我的|/pages/mine/index|4"},
                {"平台运营", "工作台|/pages/workbench/index|1"}, {"平台运营", "待办|/pages/orders/index|2"}, {"平台运营", "消息|/pages/messages/index|3"}, {"平台运营", "我的|/pages/mine/index|4"},
                {"学校管理员", "工作台|/pages/workbench/index|1"}, {"学校管理员", "待办|/pages/orders/index|2"}, {"学校管理员", "消息|/pages/messages/index|3"}, {"学校管理员", "我的|/pages/mine/index|4"},
                {"学校领导", "看板|/pages/workbench/index|1"}, {"学校领导", "消息|/pages/messages/index|2"}, {"学校领导", "我的|/pages/mine/index|3"},
                {"校外访客", "首页|/pages/index/index|1"}, {"校外访客", "我的预约|/pages/orders/index|2"}, {"校外访客", "我的|/pages/mine/index|3"}
        };
        int sortBase = 100;
        for (String[] t : tabs) {
            SysMenu m = new SysMenu();
            m.setTenantId(tenantId);
            m.setParentId(0L);
            m.setMenuName(t[1].split("\\|")[0]);
            m.setMenuType("MENU");
            m.setTerminal("MINIAPP");
            m.setPath(t[1].split("\\|")[1]);
            m.setSortNo(Integer.parseInt(t[1].split("\\|")[2]));
            m.setVisible(1);
            m.setRequiredRole(t[0]);
            m.setSortNo(++sortBase);
            m.setCreatedAt(LocalDateTime.now());
            m.setUpdatedAt(LocalDateTime.now());
            menuMapper.insert(m);
        }
    }

    private Long addMenu(Long tenantId, Map<String, Long> roles, Map<String, Long> menuIds, Long parentId,
                         String name, String type, String terminal, String path, String component, String icon,
                         String permCode, int sortNo, String requiredRole, String[] roleCodes) {
        SysMenu m = new SysMenu();
        m.setTenantId(tenantId);
        m.setParentId(parentId == null ? 0L : parentId);
        m.setMenuName(name);
        m.setMenuType(type);
        m.setTerminal(terminal);
        m.setPath(path);
        m.setComponent(component);
        m.setIcon(icon);
        m.setPermCode(permCode);
        m.setSortNo(sortNo);
        m.setVisible(1);
        m.setRequiredRole(requiredRole);
        m.setCreatedAt(LocalDateTime.now());
        m.setUpdatedAt(LocalDateTime.now());
        menuMapper.insert(m);
        menuIds.put(name, m.getId());
        for (String code : roleCodes) {
            Long roleId = roles.get(code);
            if (roleId == null) {
                continue;
            }
            Long exists = roleMenuMapper.selectCount(new LambdaQueryWrapper<SysRoleMenu>()
                    .eq(SysRoleMenu::getRoleId, roleId).eq(SysRoleMenu::getMenuId, m.getId()));
            if (exists == 0) {
                SysRoleMenu rm = new SysRoleMenu();
                rm.setTenantId(tenantId);
                rm.setRoleId(roleId);
                rm.setMenuId(m.getId());
                rm.setCreatedAt(LocalDateTime.now());
                roleMenuMapper.insert(rm);
            }
        }
        return m.getId();
    }

    private void seedParams(Long tenantId) {
        for (String[] p : DEFAULT_PARAMS) {
            SysParam sp = new SysParam();
            sp.setTenantId(tenantId);
            sp.setParamGroup(p[0]);
            sp.setParamKey(p[1]);
            sp.setParamValue(p[2]);
            sp.setValueType("文本");
            sp.setDescription(p[3]);
            sp.setCreatedAt(LocalDateTime.now());
            sp.setUpdatedAt(LocalDateTime.now());
            paramMapper.insert(sp);
        }
    }

    private void seedDicts(Long tenantId) {
        for (Map.Entry<String, String[]> e : DICT_DEFS.entrySet()) {
            SysDictType type = new SysDictType();
            type.setTenantId(tenantId);
            type.setDictCode(e.getKey());
            type.setDictName(e.getValue()[0]);
            type.setCreatedAt(LocalDateTime.now());
            type.setUpdatedAt(LocalDateTime.now());
            dictTypeMapper.insert(type);
            int sort = 1;
            for (int i = 1; i < e.getValue().length; i++) {
                SysDictItem item = new SysDictItem();
                item.setTenantId(tenantId);
                item.setDictCode(e.getKey());
                item.setItemLabel(e.getValue()[i]);
                item.setItemValue(e.getValue()[i]);
                item.setSortNo(sort++);
                item.setEnabled(1);
                item.setCreatedAt(LocalDateTime.now());
                item.setUpdatedAt(LocalDateTime.now());
                dictItemMapper.insert(item);
            }
        }
    }

    private void seedOrg(Long tenantId) {
        Long campus = addOrg(tenantId, 0L, "主校区", "校区", "0", 1);
        Long dept = addOrg(tenantId, campus, "后勤保障部", "部门", "0," + campus, 1);
        addOrg(tenantId, campus, "学生工作部", "部门", "0," + campus, 2);
        addOrg(tenantId, campus, "教务处", "部门", "0," + campus, 3);
        Long college = addOrg(tenantId, campus, "计算机学院", "院系", "0," + campus, 4);
        addOrg(tenantId, college, "计算机学院2024级1班", "班级", "0," + campus + "," + college, 1);
        addOrg(tenantId, dept, "维修班组", "部门", "0," + campus + "," + dept, 1);
    }

    private Long addOrg(Long tenantId, Long parentId, String name, String type, String path, int sort) {
        SysOrgUnit o = new SysOrgUnit();
        o.setTenantId(tenantId);
        o.setParentId(parentId);
        o.setOrgName(name);
        o.setOrgType(type);
        o.setPath(path);
        o.setSortNo(sort);
        o.setCreatedAt(LocalDateTime.now());
        o.setUpdatedAt(LocalDateTime.now());
        orgMapper.insert(o);
        return o.getId();
    }

    private void seedStorageAndMessage(Long tenantId) {
        SysStorageConfig sc = new SysStorageConfig();
        sc.setTenantId(tenantId);
        sc.setProvider("LOCAL");
        sc.setBucket("campus");
        sc.setEnabled(1);
        sc.setCreatedAt(LocalDateTime.now());
        sc.setUpdatedAt(LocalDateTime.now());
        storageConfigMapper.insert(sc);
        // 默认消息通道：站内信必带；短信通道本地日志（未启用真实短信时只写日志）
        SysMessageChannel ch = new SysMessageChannel();
        ch.setTenantId(tenantId);
        ch.setChannelType("短信");
        ch.setProvider("LOCAL_LOG");
        ch.setEnabled(1);
        ch.setSignName("校园综合服务平台");
        ch.setCreatedAt(LocalDateTime.now());
        ch.setUpdatedAt(LocalDateTime.now());
        messageChannelMapper.insert(ch);
    }

    private void seedPortalDefaults(Long tenantId, String schoolName) {
        LocalDateTime now = LocalDateTime.now();
        Long newsId = addCategory(tenantId, 0L, "通知公告", "/news", "列表", 1);
        Long dynamicId = addCategory(tenantId, 0L, "校园动态", "/campus", "列表", 2);
        Long guideId = addCategory(tenantId, 0L, "服务指南", "/services", "列表", 3);
        addCategory(tenantId, newsId, "报修公告", "/news/repair", "列表", 1);
        addCategory(tenantId, newsId, "场馆通知", "/news/venue", "列表", 2);

        addContent(tenantId, newsId, "校园综合服务平台正式上线", "一个入口办理报修、场馆、活动、失物、闲置、跑腿与意见反馈",
                "<p>校园综合服务平台正式上线，师生可通过小程序和门户办理日常校园事务。</p><p>平台将报修、场馆预约、活动报名、失物招领、校园闲置、跑腿代办和意见反馈七类事务统一到一个入口，办理进度全程可查。</p>", 1, now.minusDays(3));
        addContent(tenantId, newsId, "场馆预约规则说明", "放号时间、核销与爽约规则",
                "<p>场馆按周放号，请按时到场扫码核销。开场后超过宽限时间未核销将记为爽约，累计达到限制次数将暂停预约资格。</p>", 0, now.minusDays(2));
        addContent(tenantId, dynamicId, "本周校园活动预告", "社团招新、讲座与体育赛事",
                "<p>本周校园活动丰富多彩，欢迎同学们在小程序活动页面报名参加。</p>", 1, now.minusDays(1));
        addContent(tenantId, guideId, "报修服务办事指南", "报修需要准备什么、多久响应",
                "<p>提交报修时请选择校区、楼宇与房间，填写故障描述并上传现场照片。后勤管理员将在响应时限内派单，维修师傅接单后与您联系。</p>", 0, now.minusHours(12));

        String[][] pages = {
                {"about", "关于我们", "关于我们", "<p>" + schoolName + "校园综合服务平台致力于为全体师生提供便捷、透明、高效的校园生活服务。</p>"},
                {"contact", "联系我们", "联系我们", "<p>联系地址：学校后勤服务大厅<br/>服务电话：请以学校公布为准<br/>工作时间：工作日 8:30-17:30</p>"},
                {"privacy", "隐私政策", "隐私政策", "<p>我们仅在提供服务所必需的范围内收集个人信息，并采取脱敏展示、访问控制与安全审计等措施保护您的个人信息。</p>"},
                {"agreement", "用户协议", "用户协议", "<p>使用本平台服务即表示您同意遵守学校相关管理规定与平台使用规范，不得发布违法违规信息。</p>"},
                {"guide", "办事指南", "办事指南", "<p>报修：提交故障信息与照片，等待派单与上门维修。场馆：选择时段并提交预约，到场核销。活动：浏览活动并报名，按时签到。跑腿：填写取送地址与物品信息，等待接单员接单。</p>"},
                {"service-hall", "服务大厅", "服务大厅", "<p>报修服务、场馆预约、活动报名、失物招领、校园闲置、跑腿代办、意见反馈，一站办理。</p>"}
        };
        for (String[] p : pages) {
            CmsSinglePage sp = new CmsSinglePage();
            sp.setTenantId(tenantId);
            sp.setPageCode(p[0]);
            sp.setPageName(p[1]);
            sp.setTitle(p[2]);
            sp.setContent(p[3]);
            sp.setStatus("已发布");
            sp.setPublishedAt(now);
            sp.setCreatedAt(now);
            sp.setUpdatedAt(now);
            singlePageMapper.insert(sp);
        }
        CmsBanner b = new CmsBanner();
        b.setTenantId(tenantId);
        b.setPosition("首页首屏");
        b.setTitle("校园服务 一站办理");
        b.setImageUrl("/img/banner.svg");
        b.setLinkType("栏目");
        b.setLinkValue("/services");
        b.setSortNo(1);
        b.setStartTime(now.minusDays(1));
        b.setEndTime(now.plusYears(1));
        b.setEnabled(1);
        b.setCreatedAt(now);
        b.setUpdatedAt(now);
        bannerMapper.insert(b);

        CmsSeo seo = new CmsSeo();
        seo.setTenantId(tenantId);
        seo.setSiteName(schoolName);
        seo.setDefaultTitle(schoolName + " · 校园综合服务平台");
        seo.setDefaultKeywords("校园服务,报修,场馆预约,活动报名,失物招领,校园闲置,跑腿代办,意见反馈");
        seo.setDefaultDescription(schoolName + "校园综合服务平台，提供报修、场馆预约、活动报名、失物招领、校园闲置、跑腿代办与意见反馈一站式服务。");
        seo.setDefaultShareImage("/img/banner.svg");
        seo.setRobotsRule("User-agent: *\nDisallow: /tenant/\nDisallow: /platform/\nDisallow: /api/\nAllow: /\nSitemap: /sitemap.xml");
        seo.setCreatedAt(now);
        seo.setUpdatedAt(now);
        seoMapper.insert(seo);
    }

    private Long addCategory(Long tenantId, Long parentId, String name, String path, String template, int sort) {
        CmsCategory c = new CmsCategory();
        c.setTenantId(tenantId);
        c.setParentId(parentId);
        c.setCategoryName(name);
        c.setPath(path);
        c.setTemplateType(template);
        c.setBoundTemplate(template);
        c.setSortNo(sort);
        c.setVisible(1);
        c.setIsExternal(0);
        c.setCreatedAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        categoryMapper.insert(c);
        return c.getId();
    }

    private void addContent(Long tenantId, Long categoryId, String title, String summary, String content, int top, LocalDateTime publishedAt) {
        CmsContent c = new CmsContent();
        c.setTenantId(tenantId);
        c.setCategoryId(categoryId);
        c.setTitle(title);
        c.setSummary(summary);
        c.setContent(content);
        c.setAuthor("平台运营");
        c.setSource("学校发布");
        c.setTopFlag(top);
        c.setStatus("已发布");
        c.setPublishedAt(publishedAt);
        c.setSortNo(0);
        c.setViewCount(0);
        c.setCreatedAt(LocalDateTime.now());
        c.setUpdatedAt(LocalDateTime.now());
        contentMapper.insert(c);
    }

    private void createAdmin(Long tenantId) {
        SysRole adminRole = roleMapper.selectOne(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, "SCHOOL_ADMIN").last("LIMIT 1"));
        Long adminRoleId = adminRole == null ? null : adminRole.getId();
        if (adminRole != null) {
            SysUser exists = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, "admin").last("LIMIT 1"));
            if (exists != null) {
                Long linked = userRoleMapper.selectCount(new LambdaQueryWrapper<SysUserRole>()
                        .eq(SysUserRole::getUserId, exists.getId()).eq(SysUserRole::getRoleId, adminRoleId));
                if (linked == null || linked == 0) {
                    SysUserRole ur = new SysUserRole();
                    ur.setTenantId(tenantId);
                    ur.setUserId(exists.getId());
                    ur.setRoleId(adminRoleId);
                    ur.setCreatedAt(LocalDateTime.now());
                    userRoleMapper.insert(ur);
                }
            }
            return;
        }
        SysUser admin = new SysUser();
        admin.setTenantId(tenantId);
        admin.setUsername("admin");
        admin.setPasswordHash(adminInitialHash());
        admin.setRealName("学校管理员");
        admin.setUserType("学校管理员");
        admin.setCertified(1);
        admin.setBanned(0);
        admin.setStatus(1);
        admin.setMustChangePwd(1);
        admin.setWorkStatus("在岗");
        admin.setMaxOrders(8);
        admin.setCreatedAt(LocalDateTime.now());
        admin.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(admin);
        if (adminRole != null) {
            SysUserRole ur = new SysUserRole();
            ur.setTenantId(tenantId);
            ur.setUserId(admin.getId());
            ur.setRoleId(adminRoleId);
            ur.setCreatedAt(LocalDateTime.now());
            userRoleMapper.insert(ur);
        }
    }
}
