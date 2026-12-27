-- 校园综合服务平台 数据库初始化脚本（MySQL 8.0，utf8mb4_0900_ai_ci）
-- 说明：所有业务/系统表均含非空 tenant_id，MyBatis-Plus 租户拦截器强制注入与过滤；platform_* 为平台级表白名单。
-- 初始账号：平台超管 system / Quantaida@2026；示范学校管理员 admin / Admin@2026（仅本注释出现明文，首次登录强制改密）。
CREATE DATABASE IF NOT EXISTS quantaida_campus DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE quantaida_campus;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ==================== 平台级表（platform_*，不注入 tenant_id） ====================
DROP TABLE IF EXISTS platform_param;
CREATE TABLE platform_param (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  param_group INT NOT NULL DEFAULT 0,
  param_group_name VARCHAR(64) NOT NULL DEFAULT '',
  param_key VARCHAR(128) NOT NULL,
  param_value TEXT,
  value_type VARCHAR(20) NOT NULL DEFAULT '文本',
  description VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_platform_param_key (param_key),
  KEY idx_platform_param_group (param_group)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台全局参数（固定 8 组）';

DROP TABLE IF EXISTS platform_plan;
CREATE TABLE platform_plan (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  plan_name VARCHAR(64) NOT NULL,
  price DECIMAL(12,2) NOT NULL DEFAULT 0,
  billing_cycle VARCHAR(20) NOT NULL DEFAULT '年',
  modules VARCHAR(500) DEFAULT '',
  seat_limit INT NOT NULL DEFAULT 500,
  miniapp_limit INT NOT NULL DEFAULT 1,
  storage_limit_gb INT NOT NULL DEFAULT 20,
  sms_limit INT NOT NULL DEFAULT 1000,
  api_limit BIGINT NOT NULL DEFAULT 100000,
  trial_enabled TINYINT NOT NULL DEFAULT 1,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_platform_plan_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台套餐';

DROP TABLE IF EXISTS platform_tenant;
CREATE TABLE platform_tenant (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_code VARCHAR(64) NOT NULL,
  school_name VARCHAR(128) NOT NULL,
  school_type VARCHAR(32) NOT NULL DEFAULT '本科院校',
  city VARCHAR(64) DEFAULT '',
  contact_name VARCHAR(64) DEFAULT '',
  contact_phone VARCHAR(32) DEFAULT '',
  plan_id BIGINT DEFAULT NULL,
  status VARCHAR(20) NOT NULL DEFAULT '试用' COMMENT '试用/正常/欠费/停用/到期',
  trial_end_date DATE DEFAULT NULL,
  expire_date DATE DEFAULT NULL,
  seat_limit INT NOT NULL DEFAULT 500,
  miniapp_limit INT NOT NULL DEFAULT 1,
  storage_limit_gb INT NOT NULL DEFAULT 20,
  sms_limit INT NOT NULL DEFAULT 1000,
  api_limit BIGINT NOT NULL DEFAULT 100000,
  archive_status TINYINT NOT NULL DEFAULT 0 COMMENT '0 正常 1 已归档',
  remark VARCHAR(500) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_platform_tenant_code (tenant_code),
  KEY idx_platform_tenant_status (status),
  KEY idx_platform_tenant_name (school_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台租户（学校）';

DROP TABLE IF EXISTS platform_tenant_domain;
CREATE TABLE platform_tenant_domain (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL COMMENT '归属学校',
  domain VARCHAR(128) NOT NULL,
  domain_type VARCHAR(20) NOT NULL DEFAULT '自定义域名',
  verify_status VARCHAR(20) NOT NULL DEFAULT '待校验',
  verify_value VARCHAR(128) DEFAULT '',
  cert_status VARCHAR(20) NOT NULL DEFAULT '未签发',
  cert_expire_date DATE DEFAULT NULL,
  enabled TINYINT NOT NULL DEFAULT 0,
  last_verified_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_platform_domain (domain),
  KEY idx_platform_domain_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学校域名（全局唯一，不暴露冲突学校名称）';

DROP TABLE IF EXISTS platform_tenant_quota_usage;
CREATE TABLE platform_tenant_quota_usage (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  used_seats INT NOT NULL DEFAULT 0,
  used_miniapp INT NOT NULL DEFAULT 0,
  used_storage_mb BIGINT NOT NULL DEFAULT 0,
  used_sms INT NOT NULL DEFAULT 0,
  used_api BIGINT NOT NULL DEFAULT 0,
  stat_date DATE DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_platform_usage_tenant (tenant_id, stat_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户配额用量快照';

DROP TABLE IF EXISTS platform_bill;
CREATE TABLE platform_bill (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL,
  bill_no VARCHAR(64) NOT NULL,
  bill_period VARCHAR(20) NOT NULL COMMENT '账期 YYYY-MM',
  billing_item VARCHAR(32) NOT NULL DEFAULT '平台年费',
  quantity INT NOT NULL DEFAULT 1,
  amount DECIMAL(12,2) NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT '待支付' COMMENT '待支付/已支付/已逾期/已作废',
  paid_at DATETIME DEFAULT NULL,
  due_date DATE DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_platform_bill_no (bill_no),
  KEY idx_platform_bill_tenant (tenant_id, bill_period),
  KEY idx_platform_bill_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台账单';

DROP TABLE IF EXISTS platform_audit;
CREATE TABLE platform_audit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_name VARCHAR(64) DEFAULT '',
  tenant_id BIGINT NOT NULL DEFAULT 0 COMMENT '目标学校，0 为平台级操作',
  module VARCHAR(64) DEFAULT '',
  action VARCHAR(64) DEFAULT '',
  detail TEXT,
  result VARCHAR(20) DEFAULT '成功',
  ip VARCHAR(64) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_platform_audit_tenant (tenant_id),
  KEY idx_platform_audit_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台操作与安全审计';

DROP TABLE IF EXISTS platform_portal_config;
CREATE TABLE platform_portal_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  owner_type VARCHAR(20) NOT NULL DEFAULT 'PLATFORM' COMMENT 'PLATFORM 平台门户 / SCHOOL 学校门户',
  tenant_id BIGINT NOT NULL DEFAULT 0,
  logo VARCHAR(255) DEFAULT '',
  brand_color VARCHAR(20) DEFAULT '#1F6FEB',
  school_name VARCHAR(128) DEFAULT '',
  contact_phone VARCHAR(32) DEFAULT '',
  contact_email VARCHAR(128) DEFAULT '',
  address VARCHAR(255) DEFAULT '',
  seo_title VARCHAR(200) DEFAULT '',
  seo_keywords VARCHAR(500) DEFAULT '',
  seo_description VARCHAR(500) DEFAULT '',
  icp_no VARCHAR(64) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_platform_portal_owner (owner_type, tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户品牌配置（按 Host 解析）';

-- ==================== 系统表（含 tenant_id） ====================
DROP TABLE IF EXISTS sys_user;
CREATE TABLE sys_user (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  username VARCHAR(64) NOT NULL,
  password_hash VARCHAR(128) NOT NULL,
  real_name VARCHAR(64) DEFAULT '',
  phone VARCHAR(32) DEFAULT '',
  email VARCHAR(128) DEFAULT '',
  avatar VARCHAR(255) DEFAULT '',
  user_type VARCHAR(32) NOT NULL DEFAULT '学生' COMMENT '平台超管/平台运营/平台财务/学校管理员/学生/教职工/维修师傅/跑腿接单员/场馆管理员/活动主办方/校外访客',
  org_id BIGINT DEFAULT NULL,
  campus_id BIGINT DEFAULT NULL,
  student_no VARCHAR(64) DEFAULT '',
  cert_last4 VARCHAR(8) DEFAULT '',
  certified TINYINT NOT NULL DEFAULT 0,
  banned TINYINT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  must_change_pwd TINYINT NOT NULL DEFAULT 0,
  work_status VARCHAR(20) DEFAULT '在岗',
  skills VARCHAR(255) DEFAULT '',
  max_orders INT DEFAULT 8,
  language VARCHAR(20) DEFAULT '简体中文',
  theme VARCHAR(20) DEFAULT '浅色',
  last_login_at DATETIME DEFAULT NULL,
  last_login_ip VARCHAR(64) DEFAULT '',
  pwd_updated_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_user_username (tenant_id, username),
  KEY idx_sys_user_type (tenant_id, user_type),
  KEY idx_sys_user_org (tenant_id, org_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户账号（零回显：不返回 password_hash）';

DROP TABLE IF EXISTS sys_role;
CREATE TABLE sys_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  role_code VARCHAR(64) NOT NULL,
  role_name VARCHAR(64) NOT NULL,
  role_side VARCHAR(20) NOT NULL DEFAULT 'SCHOOL' COMMENT 'SCHOOL/PLATFORM',
  data_scope VARCHAR(32) NOT NULL DEFAULT '本人' COMMENT '全校/本校区/本组织单元/本人',
  remark VARCHAR(255) DEFAULT '',
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_role_code (tenant_id, role_code),
  KEY idx_sys_role_side (tenant_id, role_side)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色';

DROP TABLE IF EXISTS sys_menu;
CREATE TABLE sys_menu (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  parent_id BIGINT NOT NULL DEFAULT 0,
  menu_name VARCHAR(64) NOT NULL,
  menu_type VARCHAR(20) NOT NULL DEFAULT 'MENU' COMMENT 'DIR/MENU/BUTTON',
  terminal VARCHAR(20) NOT NULL DEFAULT 'PC' COMMENT 'PC/PORTAL/MINIAPP/PLATFORM',
  path VARCHAR(255) DEFAULT '',
  component VARCHAR(128) DEFAULT '',
  icon VARCHAR(64) DEFAULT '',
  perm_code VARCHAR(128) DEFAULT '',
  sort_no INT NOT NULL DEFAULT 0,
  visible TINYINT NOT NULL DEFAULT 1,
  link_type VARCHAR(20) DEFAULT '站内页面',
  link_url VARCHAR(255) DEFAULT '',
  required_role VARCHAR(64) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_sys_menu_terminal (tenant_id, terminal, parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='菜单与按钮权限';

DROP TABLE IF EXISTS sys_role_menu;
CREATE TABLE sys_role_menu (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sys_role_menu (tenant_id, role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色菜单关联';

DROP TABLE IF EXISTS sys_user_role;
CREATE TABLE sys_user_role (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sys_user_role (tenant_id, user_id, role_id),
  KEY idx_sys_user_role_role (tenant_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户角色关联';

DROP TABLE IF EXISTS sys_dict_type;
CREATE TABLE sys_dict_type (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  dict_code VARCHAR(64) NOT NULL,
  dict_name VARCHAR(64) NOT NULL,
  remark VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_dict_type (tenant_id, dict_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='字典类型';

DROP TABLE IF EXISTS sys_dict_item;
CREATE TABLE sys_dict_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  dict_code VARCHAR(64) NOT NULL,
  item_label VARCHAR(64) NOT NULL,
  item_value VARCHAR(64) NOT NULL,
  sort_no INT NOT NULL DEFAULT 0,
  enabled TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_sys_dict_item_code (tenant_id, dict_code, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='字典项（仅中文业务术语）';

DROP TABLE IF EXISTS sys_param;
CREATE TABLE sys_param (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  param_group VARCHAR(64) NOT NULL DEFAULT 'business',
  param_key VARCHAR(128) NOT NULL,
  param_value TEXT,
  value_type VARCHAR(20) NOT NULL DEFAULT '文本',
  description VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sys_param_key (tenant_id, param_key),
  KEY idx_sys_param_group (tenant_id, param_group)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学校参数（覆盖平台默认）';

DROP TABLE IF EXISTS sys_org_unit;
CREATE TABLE sys_org_unit (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  parent_id BIGINT NOT NULL DEFAULT 0,
  org_name VARCHAR(128) NOT NULL,
  org_type VARCHAR(20) NOT NULL DEFAULT '部门' COMMENT '校区/部门/院系/班级',
  path VARCHAR(255) DEFAULT '',
  sort_no INT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_sys_org_parent (tenant_id, parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='组织单元（校区/部门/院系/班级）';

DROP TABLE IF EXISTS sys_audit_log;
CREATE TABLE sys_audit_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  operator_id BIGINT NOT NULL DEFAULT 0,
  operator_name VARCHAR(64) DEFAULT '',
  module VARCHAR(64) DEFAULT '',
  action VARCHAR(64) DEFAULT '',
  target VARCHAR(500) DEFAULT '',
  target_id BIGINT DEFAULT NULL,
  before_value TEXT,
  after_value TEXT,
  ip VARCHAR(64) DEFAULT '',
  result VARCHAR(20) DEFAULT '成功',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_sys_audit_time (tenant_id, created_at),
  KEY idx_sys_audit_module (tenant_id, module)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='学校操作审计（脱敏，不记口令/密钥）';

DROP TABLE IF EXISTS sys_login_log;
CREATE TABLE sys_login_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  user_id BIGINT DEFAULT NULL,
  username VARCHAR(64) DEFAULT '',
  login_type VARCHAR(20) DEFAULT '学校端' COMMENT '平台端/学校端/小程序',
  ip VARCHAR(64) DEFAULT '',
  user_agent VARCHAR(500) DEFAULT '',
  success TINYINT NOT NULL DEFAULT 1,
  fail_reason VARCHAR(255) DEFAULT '',
  token_key VARCHAR(128) DEFAULT '',
  online TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_sys_login_time (tenant_id, created_at),
  KEY idx_sys_login_user (tenant_id, user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='登录日志';

DROP TABLE IF EXISTS sys_file;
CREATE TABLE sys_file (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  file_name VARCHAR(255) NOT NULL,
  original_name VARCHAR(255) DEFAULT '',
  path VARCHAR(500) NOT NULL COMMENT '对象路径 tenants/{id}/{module}/yyyyMMdd/...',
  url VARCHAR(500) DEFAULT '',
  module VARCHAR(64) DEFAULT '',
  size_bytes BIGINT NOT NULL DEFAULT 0,
  content_type VARCHAR(128) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_sys_file_module (tenant_id, module, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='文件记录（含软删除）';

DROP TABLE IF EXISTS sys_message_template;
CREATE TABLE sys_message_template (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  node_code VARCHAR(64) NOT NULL,
  node_name VARCHAR(100) NOT NULL,
  channel VARCHAR(20) NOT NULL DEFAULT '站内信' COMMENT '站内信/短信/小程序订阅消息',
  template_code VARCHAR(64) DEFAULT '',
  template_content TEXT,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_sys_msg_tpl (tenant_id, node_code, channel)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='消息模板（同节点同通道唯一）';

DROP TABLE IF EXISTS sys_message;
CREATE TABLE sys_message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  receiver_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL DEFAULT '',
  content TEXT,
  channel VARCHAR(20) NOT NULL DEFAULT '站内信',
  node_code VARCHAR(64) DEFAULT '',
  biz_no VARCHAR(64) DEFAULT '',
  read_flag TINYINT NOT NULL DEFAULT 0,
  retry_count INT NOT NULL DEFAULT 0,
  send_status VARCHAR(20) NOT NULL DEFAULT '已发送' COMMENT '已发送/仅记录/发送失败',
  fail_reason VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_sys_message_receiver (tenant_id, receiver_id, read_flag, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='消息中心（站内信为兜底）';

DROP TABLE IF EXISTS sys_message_channel;
CREATE TABLE sys_message_channel (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  channel_type VARCHAR(20) NOT NULL DEFAULT '短信' COMMENT '短信/小程序订阅消息',
  provider VARCHAR(32) NOT NULL DEFAULT 'LOCAL_LOG' COMMENT 'LOCAL_LOG/ALIYUN/TENCENT/HUAWEI/QINIU/SUBSCRIBE',
  enabled TINYINT NOT NULL DEFAULT 0,
  access_key VARCHAR(255) DEFAULT '',
  secret_key VARCHAR(255) DEFAULT '',
  sign_name VARCHAR(128) DEFAULT '',
  template_code VARCHAR(128) DEFAULT '',
  config_json TEXT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_sys_msg_channel (tenant_id, channel_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='消息通道配置（6 渠道互斥）';

DROP TABLE IF EXISTS sys_storage_config;
CREATE TABLE sys_storage_config (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  provider VARCHAR(20) NOT NULL DEFAULT 'LOCAL' COMMENT 'LOCAL/MINIO/S3/OSS/COS',
  endpoint VARCHAR(255) DEFAULT '',
  bucket VARCHAR(128) DEFAULT '',
  access_key VARCHAR(255) DEFAULT '',
  secret_key VARCHAR(255) DEFAULT '',
  region VARCHAR(64) DEFAULT '',
  domain VARCHAR(255) DEFAULT '',
  config_json TEXT,
  enabled TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_sys_storage_tenant (tenant_id, provider)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='对象存储配置（5 驱动，连接测试通过才可启用）';

DROP TABLE IF EXISTS sys_job_log;
CREATE TABLE sys_job_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  job_name VARCHAR(100) NOT NULL,
  job_group VARCHAR(64) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '成功' COMMENT '成功/失败/跳过',
  started_at DATETIME DEFAULT NULL,
  finished_at DATETIME DEFAULT NULL,
  duration_ms BIGINT DEFAULT 0,
  detail VARCHAR(1000) DEFAULT '',
  fail_reason VARCHAR(1000) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_sys_job_log (tenant_id, job_name, started_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='定时任务执行日志';

DROP TABLE IF EXISTS sys_export_task;
CREATE TABLE sys_export_task (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  module VARCHAR(64) NOT NULL,
  file_name VARCHAR(255) DEFAULT '',
  file_path VARCHAR(500) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '排队中' COMMENT '排队中/处理中/已完成/失败',
  total_count BIGINT DEFAULT 0,
  params_json TEXT,
  fail_reason VARCHAR(500) DEFAULT '',
  notify_flag TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_sys_export_task (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='导入导出任务（超 5000 条异步）';

DROP TABLE IF EXISTS sys_pwd_history;
CREATE TABLE sys_pwd_history (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  user_id BIGINT NOT NULL,
  password_hash VARCHAR(128) NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_sys_pwd_history_user (tenant_id, user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='历史口令哈希（最近 3 次不可复用）';

DROP TABLE IF EXISTS sys_notice;
CREATE TABLE sys_notice (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(200) NOT NULL,
  content TEXT,
  notice_scope VARCHAR(32) NOT NULL DEFAULT '全校' COMMENT '全校/教职工/学生/指定角色',
  status VARCHAR(20) NOT NULL DEFAULT '草稿' COMMENT '草稿/已发布/已下线',
  publish_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_sys_notice_status (tenant_id, status, publish_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通知公告';

-- ==================== 报修服务 ====================
DROP TABLE IF EXISTS biz_repair_order;
CREATE TABLE biz_repair_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  order_no VARCHAR(40) NOT NULL,
  reporter_id BIGINT NOT NULL,
  reporter_name VARCHAR(64) DEFAULT '',
  reporter_phone VARCHAR(32) DEFAULT '',
  campus_id BIGINT DEFAULT NULL,
  campus_name VARCHAR(64) DEFAULT '',
  building VARCHAR(64) DEFAULT '',
  room VARCHAR(64) DEFAULT '',
  fault_type VARCHAR(32) NOT NULL,
  description VARCHAR(1000) DEFAULT '',
  photos TEXT,
  expect_time VARCHAR(64) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待派单' COMMENT '待派单/已派单/已接单/维修中/待料/待验收/已完成/已取消',
  worker_id BIGINT DEFAULT NULL,
  worker_name VARCHAR(64) DEFAULT '',
  dispatch_remark VARCHAR(255) DEFAULT '',
  reassign_reason VARCHAR(255) DEFAULT '',
  dispatch_time DATETIME DEFAULT NULL,
  accept_time DATETIME DEFAULT NULL,
  arrive_time DATETIME DEFAULT NULL,
  arrive_photos TEXT,
  wait_material_name VARCHAR(128) DEFAULT '',
  wait_material_eta DATETIME DEFAULT NULL,
  wait_material_photos TEXT,
  finish_time DATETIME DEFAULT NULL,
  finish_photos TEXT,
  work_hours DECIMAL(6,1) DEFAULT 0,
  materials_json TEXT,
  material_fee DECIMAL(10,2) DEFAULT 0,
  accept_conclusion VARCHAR(32) DEFAULT '',
  return_count INT NOT NULL DEFAULT 0,
  return_reason VARCHAR(255) DEFAULT '',
  return_photos TEXT,
  auto_accepted TINYINT NOT NULL DEFAULT 0,
  cancel_reason VARCHAR(255) DEFAULT '',
  cancelled_by BIGINT DEFAULT NULL,
  response_deadline DATETIME DEFAULT NULL,
  timeout_flag TINYINT NOT NULL DEFAULT 0,
  escalated TINYINT NOT NULL DEFAULT 0,
  completed_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_repair_order_no (tenant_id, order_no),
  KEY idx_repair_status (tenant_id, status, created_at),
  KEY idx_repair_worker (tenant_id, worker_id, status),
  KEY idx_repair_room (tenant_id, building, room, fault_type, created_at),
  KEY idx_repair_created (tenant_id, created_at),
  KEY idx_repair_reporter (tenant_id, reporter_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报修单';

DROP TABLE IF EXISTS biz_repair_log;
CREATE TABLE biz_repair_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  order_id BIGINT NOT NULL,
  action VARCHAR(32) NOT NULL,
  from_status VARCHAR(20) DEFAULT '',
  to_status VARCHAR(20) DEFAULT '',
  operator_id BIGINT DEFAULT NULL,
  operator_name VARCHAR(64) DEFAULT '',
  remark VARCHAR(500) DEFAULT '',
  photos TEXT,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_repair_log_order (tenant_id, order_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报修流转日志';

DROP TABLE IF EXISTS biz_repair_dispatch_rule;
CREATE TABLE biz_repair_dispatch_rule (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  building VARCHAR(64) NOT NULL DEFAULT '',
  fault_type VARCHAR(32) NOT NULL DEFAULT '',
  worker_id BIGINT NOT NULL,
  priority INT NOT NULL DEFAULT 1,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_repair_rule (tenant_id, building, fault_type, priority)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报修自动派单规则';

-- ==================== 场馆预约 ====================
DROP TABLE IF EXISTS biz_venue;
CREATE TABLE biz_venue (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  venue_name VARCHAR(100) NOT NULL,
  campus_id BIGINT DEFAULT NULL,
  campus_name VARCHAR(64) DEFAULT '',
  venue_type VARCHAR(32) NOT NULL DEFAULT '',
  capacity INT NOT NULL DEFAULT 0,
  base_price DECIMAL(10,2) NOT NULL DEFAULT 0,
  deposit DECIMAL(10,2) NOT NULL DEFAULT 0,
  internal_advance_days INT NOT NULL DEFAULT 7,
  external_advance_days INT NOT NULL DEFAULT 3,
  cover_image VARCHAR(255) DEFAULT '',
  open_time VARCHAR(10) DEFAULT '08:00',
  close_time VARCHAR(10) DEFAULT '22:00',
  description TEXT,
  status VARCHAR(20) NOT NULL DEFAULT '开放预约' COMMENT '开放预约/暂停开放',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_venue_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场馆资源';

DROP TABLE IF EXISTS biz_venue_slot;
CREATE TABLE biz_venue_slot (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  venue_id BIGINT NOT NULL,
  slot_date DATE NOT NULL,
  slot_no VARCHAR(32) NOT NULL DEFAULT '',
  start_time VARCHAR(10) NOT NULL,
  end_time VARCHAR(10) NOT NULL,
  price DECIMAL(10,2) NOT NULL DEFAULT 0,
  deposit DECIMAL(10,2) NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT '可约' COMMENT '可约/已占用/已关闭',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_venue_slot (tenant_id, venue_id, slot_date),
  KEY idx_venue_slot_date (tenant_id, slot_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场馆时段（按周生成放号）';

DROP TABLE IF EXISTS biz_venue_booking;
CREATE TABLE biz_venue_booking (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  booking_no VARCHAR(40) NOT NULL,
  venue_id BIGINT NOT NULL,
  venue_name VARCHAR(100) DEFAULT '',
  slot_id BIGINT NOT NULL,
  slot_date DATE NOT NULL,
  slot_no VARCHAR(32) DEFAULT '',
  start_time VARCHAR(10) DEFAULT '',
  end_time VARCHAR(10) DEFAULT '',
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) DEFAULT '',
  user_phone VARCHAR(32) DEFAULT '',
  user_type VARCHAR(20) NOT NULL DEFAULT '校内' COMMENT '校内/校外',
  purpose VARCHAR(32) DEFAULT '',
  persons INT NOT NULL DEFAULT 1,
  status VARCHAR(20) NOT NULL DEFAULT '待审核' COMMENT '待审核/已预约/使用中/已完成/已爽约/已取消/已驳回',
  verify_code VARCHAR(20) DEFAULT '',
  fee DECIMAL(10,2) NOT NULL DEFAULT 0,
  deposit DECIMAL(10,2) NOT NULL DEFAULT 0,
  paid TINYINT NOT NULL DEFAULT 0,
  review_reason VARCHAR(255) DEFAULT '',
  appeal_reason VARCHAR(255) DEFAULT '',
  cancel_reason VARCHAR(255) DEFAULT '',
  checkin_time DATETIME DEFAULT NULL,
  leave_time DATETIME DEFAULT NULL,
  overtime_fee DECIMAL(10,2) NOT NULL DEFAULT 0,
  overtime_minutes INT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_venue_booking_no (tenant_id, booking_no),
  KEY idx_venue_booking_slot (tenant_id, slot_id, status),
  KEY idx_venue_booking_user (tenant_id, user_id, status),
  KEY idx_venue_booking_created (tenant_id, created_at),
  KEY idx_venue_booking_date (tenant_id, slot_date, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场馆预约单';

DROP TABLE IF EXISTS biz_venue_closure;
CREATE TABLE biz_venue_closure (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  venue_id BIGINT NOT NULL,
  venue_name VARCHAR(100) DEFAULT '',
  start_date DATE NOT NULL,
  end_date DATE NOT NULL,
  reason VARCHAR(255) NOT NULL,
  affected_count INT NOT NULL DEFAULT 0,
  created_by BIGINT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_venue_closure (tenant_id, venue_id, start_date)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='场馆闭馆日';

-- ==================== 活动报名 ====================
DROP TABLE IF EXISTS biz_activity;
CREATE TABLE biz_activity (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  activity_name VARCHAR(150) NOT NULL,
  organizer_id BIGINT DEFAULT NULL,
  organizer_name VARCHAR(64) DEFAULT '',
  cover_image VARCHAR(255) DEFAULT '',
  location VARCHAR(255) DEFAULT '',
  start_time DATETIME NOT NULL,
  end_time DATETIME NOT NULL,
  signup_deadline DATETIME NOT NULL,
  quota INT NOT NULL DEFAULT 0,
  need_review TINYINT NOT NULL DEFAULT 0,
  fee DECIMAL(10,2) NOT NULL DEFAULT 0,
  allow_companion TINYINT NOT NULL DEFAULT 0,
  max_companion INT NOT NULL DEFAULT 0,
  signup_count INT NOT NULL DEFAULT 0,
  waitlist_count INT NOT NULL DEFAULT 0,
  checkin_mode VARCHAR(20) NOT NULL DEFAULT '扫码' COMMENT '扫码/名单点名',
  description TEXT,
  safety_plan_url VARCHAR(500) DEFAULT '',
  expected_people INT DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT '草稿' COMMENT '草稿/待审核/报名中/报名截止/进行中/已结束/已取消/已驳回',
  reject_reason VARCHAR(255) DEFAULT '',
  cancel_reason VARCHAR(255) DEFAULT '',
  cancel_apply_reason VARCHAR(255) DEFAULT '',
  cancel_applicant_id BIGINT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_activity_status (tenant_id, status, start_time),
  KEY idx_activity_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动';

DROP TABLE IF EXISTS biz_activity_signup;
CREATE TABLE biz_activity_signup (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  activity_id BIGINT NOT NULL,
  activity_name VARCHAR(150) DEFAULT '',
  signup_no VARCHAR(40) NOT NULL,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) DEFAULT '',
  user_phone VARCHAR(32) DEFAULT '',
  student_no VARCHAR(64) DEFAULT '',
  companion_count INT NOT NULL DEFAULT 0,
  remark VARCHAR(255) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待审核' COMMENT '待审核/候补中/报名成功/未通过/已签到/未签到/已取消',
  waitlist_no INT DEFAULT NULL,
  fee_paid DECIMAL(10,2) NOT NULL DEFAULT 0,
  pay_status VARCHAR(20) NOT NULL DEFAULT '无需缴费' COMMENT '无需缴费/待支付/已支付/已退款',
  checkin_time DATETIME DEFAULT NULL,
  review_reason VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_activity_signup_no (tenant_id, signup_no),
  UNIQUE KEY uk_activity_signup_user (tenant_id, activity_id, user_id),
  KEY idx_activity_signup_status (tenant_id, activity_id, status),
  KEY idx_activity_signup_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动报名单';

-- ==================== 失物招领 ====================
DROP TABLE IF EXISTS biz_lost_item;
CREATE TABLE biz_lost_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  item_type VARCHAR(20) NOT NULL DEFAULT '寻物' COMMENT '拾物/寻物',
  item_name VARCHAR(100) NOT NULL,
  category VARCHAR(32) DEFAULT '',
  lost_time VARCHAR(64) DEFAULT '',
  location VARCHAR(128) DEFAULT '',
  description VARCHAR(1000) DEFAULT '',
  photos TEXT,
  contact_public TINYINT NOT NULL DEFAULT 0,
  contact_phone VARCHAR(32) DEFAULT '',
  publisher_id BIGINT NOT NULL,
  publisher_name VARCHAR(64) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待审核' COMMENT '待审核/已发布/已认领/已关闭/已驳回',
  reject_reason VARCHAR(255) DEFAULT '',
  claim_by BIGINT DEFAULT NULL,
  claim_name VARCHAR(64) DEFAULT '',
  claim_time DATETIME DEFAULT NULL,
  close_reason VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_lost_status (tenant_id, status, created_at),
  KEY idx_lost_publisher (tenant_id, publisher_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='失物招领启事';

-- ==================== 校园闲置 ====================
DROP TABLE IF EXISTS biz_flea_item;
CREATE TABLE biz_flea_item (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  title VARCHAR(100) NOT NULL,
  category VARCHAR(32) NOT NULL DEFAULT '',
  condition_level VARCHAR(32) NOT NULL DEFAULT '',
  price DECIMAL(10,2) NOT NULL DEFAULT 0,
  original_price DECIMAL(10,2) DEFAULT NULL,
  images TEXT,
  campus_name VARCHAR(64) DEFAULT '',
  trade_location VARCHAR(128) DEFAULT '',
  description TEXT,
  contact_public TINYINT NOT NULL DEFAULT 0,
  contact_phone VARCHAR(32) DEFAULT '',
  publisher_id BIGINT NOT NULL,
  publisher_name VARCHAR(64) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待审核' COMMENT '待审核/在售/已售出/已下架/已驳回',
  reject_reason VARCHAR(255) DEFAULT '',
  off_reason VARCHAR(255) DEFAULT '',
  violation_count INT NOT NULL DEFAULT 0,
  view_count INT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_flea_status (tenant_id, status, created_at),
  KEY idx_flea_publisher (tenant_id, publisher_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='校园闲置物品';

DROP TABLE IF EXISTS biz_flea_message;
CREATE TABLE biz_flea_message (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  item_id BIGINT NOT NULL,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) DEFAULT '',
  content VARCHAR(500) NOT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_flea_msg_item (tenant_id, item_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='闲置留言';

DROP TABLE IF EXISTS biz_flea_report;
CREATE TABLE biz_flea_report (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  item_id BIGINT NOT NULL,
  reporter_id BIGINT NOT NULL,
  reporter_name VARCHAR(64) DEFAULT '',
  reason VARCHAR(64) NOT NULL DEFAULT '',
  detail VARCHAR(500) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待处理' COMMENT '待处理/已处置',
  handle_result VARCHAR(32) DEFAULT '' COMMENT '判定违规/不违规',
  handler_id BIGINT DEFAULT NULL,
  handler_name VARCHAR(64) DEFAULT '',
  handled_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_flea_report_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='闲置举报';

DROP TABLE IF EXISTS biz_forbidden_word;
CREATE TABLE biz_forbidden_word (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  word VARCHAR(64) NOT NULL,
  category VARCHAR(32) DEFAULT '违禁品',
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_forbidden_word (tenant_id, enabled)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='闲置违禁词库';

-- ==================== 跑腿代办 ====================
DROP TABLE IF EXISTS biz_errand_order;
CREATE TABLE biz_errand_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  order_no VARCHAR(40) NOT NULL,
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) DEFAULT '',
  user_phone VARCHAR(32) DEFAULT '',
  pickup_campus VARCHAR(64) DEFAULT '',
  pickup_building VARCHAR(64) DEFAULT '',
  pickup_detail VARCHAR(255) DEFAULT '',
  delivery_campus VARCHAR(64) DEFAULT '',
  delivery_building VARCHAR(64) DEFAULT '',
  delivery_detail VARCHAR(255) DEFAULT '',
  item_desc VARCHAR(500) NOT NULL,
  expect_time DATETIME DEFAULT NULL,
  errand_fee DECIMAL(10,2) NOT NULL DEFAULT 0,
  remark VARCHAR(255) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待接单' COMMENT '待接单/已接单/已取件/已送达/已完成/已取消',
  courier_id BIGINT DEFAULT NULL,
  courier_name VARCHAR(64) DEFAULT '',
  courier_phone VARCHAR(32) DEFAULT '',
  accept_time DATETIME DEFAULT NULL,
  pickup_time DATETIME DEFAULT NULL,
  pickup_photo VARCHAR(500) DEFAULT '',
  delivery_time DATETIME DEFAULT NULL,
  delivery_photo VARCHAR(500) DEFAULT '',
  confirm_time DATETIME DEFAULT NULL,
  auto_confirmed TINYINT NOT NULL DEFAULT 0,
  cancel_reason VARCHAR(255) DEFAULT '',
  cancel_responsible VARCHAR(32) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_errand_order_no (tenant_id, order_no),
  KEY idx_errand_status (tenant_id, status, created_at),
  KEY idx_errand_courier (tenant_id, courier_id, status),
  KEY idx_errand_user (tenant_id, user_id, created_at),
  KEY idx_errand_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跑腿订单';

DROP TABLE IF EXISTS biz_errand_appeal;
CREATE TABLE biz_errand_appeal (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  order_id BIGINT NOT NULL,
  order_no VARCHAR(40) DEFAULT '',
  appellant_id BIGINT NOT NULL,
  appellant_role VARCHAR(20) NOT NULL DEFAULT '下单人' COMMENT '下单人/接单员',
  reason VARCHAR(500) NOT NULL,
  evidence_photos TEXT,
  status VARCHAR(20) NOT NULL DEFAULT '待处理' COMMENT '待处理/已处理',
  conclusion VARCHAR(500) DEFAULT '',
  responsibility VARCHAR(32) DEFAULT '',
  handler_id BIGINT DEFAULT NULL,
  handler_name VARCHAR(64) DEFAULT '',
  handled_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_errand_appeal (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跑腿申诉';

DROP TABLE IF EXISTS biz_errand_settlement;
CREATE TABLE biz_errand_settlement (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  order_id BIGINT NOT NULL,
  order_no VARCHAR(40) NOT NULL,
  courier_id BIGINT NOT NULL,
  courier_name VARCHAR(64) DEFAULT '',
  order_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  commission_rate DECIMAL(6,4) NOT NULL DEFAULT 0,
  commission_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  courier_income DECIMAL(10,2) NOT NULL DEFAULT 0,
  settle_status VARCHAR(20) NOT NULL DEFAULT '待结算' COMMENT '待结算/已结算',
  settled_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_errand_settle_order (tenant_id, order_id),
  KEY idx_errand_settle_courier (tenant_id, courier_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='跑腿结算流水（线下结算，抽成可配）';

-- ==================== 意见反馈 ====================
DROP TABLE IF EXISTS biz_feedback_order;
CREATE TABLE biz_feedback_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  feedback_no VARCHAR(40) NOT NULL,
  query_code VARCHAR(20) NOT NULL,
  feedback_type VARCHAR(32) NOT NULL DEFAULT '',
  involved_dept VARCHAR(128) DEFAULT '',
  content VARCHAR(2000) NOT NULL,
  photos TEXT,
  anonymous TINYINT NOT NULL DEFAULT 0,
  contact_phone VARCHAR(32) DEFAULT '',
  contact_name VARCHAR(64) DEFAULT '',
  submitter_id BIGINT DEFAULT NULL,
  submitter_name VARCHAR(64) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待受理' COMMENT '待受理/处理中/已回复/已回访/已关闭',
  accepter_id BIGINT DEFAULT NULL,
  accepter_name VARCHAR(64) DEFAULT '',
  accept_time DATETIME DEFAULT NULL,
  assign_dept VARCHAR(128) DEFAULT '',
  assign_dept_id BIGINT DEFAULT NULL,
  assign_deadline DATETIME DEFAULT NULL,
  reply_content TEXT,
  reply_time DATETIME DEFAULT NULL,
  reply_by VARCHAR(64) DEFAULT '',
  revisit_satisfaction VARCHAR(20) DEFAULT '',
  revisit_content VARCHAR(500) DEFAULT '',
  revisit_time DATETIME DEFAULT NULL,
  revisit_by VARCHAR(64) DEFAULT '',
  close_reason VARCHAR(255) DEFAULT '',
  overdue_flag TINYINT NOT NULL DEFAULT 0,
  escalate_flag TINYINT NOT NULL DEFAULT 0,
  reminded TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_feedback_no (tenant_id, feedback_no),
  KEY idx_feedback_status (tenant_id, status, created_at),
  KEY idx_feedback_query (tenant_id, query_code),
  KEY idx_feedback_created (tenant_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='意见反馈单';

DROP TABLE IF EXISTS biz_feedback_log;
CREATE TABLE biz_feedback_log (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  feedback_id BIGINT NOT NULL,
  action VARCHAR(32) NOT NULL,
  from_status VARCHAR(20) DEFAULT '',
  to_status VARCHAR(20) DEFAULT '',
  operator_id BIGINT DEFAULT NULL,
  operator_name VARCHAR(64) DEFAULT '',
  content VARCHAR(1000) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_feedback_log (tenant_id, feedback_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='反馈流转日志';

DROP TABLE IF EXISTS biz_anonymous_access;
CREATE TABLE biz_anonymous_access (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  feedback_id BIGINT NOT NULL,
  applicant_id BIGINT NOT NULL,
  applicant_name VARCHAR(64) DEFAULT '',
  reason VARCHAR(500) DEFAULT '',
  platform_approver_id BIGINT DEFAULT NULL,
  platform_approve_time DATETIME DEFAULT NULL,
  school_approver_id BIGINT DEFAULT NULL,
  school_approve_time DATETIME DEFAULT NULL,
  status VARCHAR(20) NOT NULL DEFAULT '待平台审批' COMMENT '待平台审批/待学校审批/已通过/已驳回',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_anon_access (tenant_id, feedback_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='匿名身份调取双审批单';

-- ==================== 评价与缴费 ====================
DROP TABLE IF EXISTS biz_evaluation;
CREATE TABLE biz_evaluation (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  biz_type VARCHAR(20) NOT NULL COMMENT '报修/场馆/活动/跑腿',
  biz_id BIGINT NOT NULL,
  biz_no VARCHAR(40) DEFAULT '',
  evaluator_id BIGINT NOT NULL,
  evaluator_name VARCHAR(64) DEFAULT '',
  score INT NOT NULL DEFAULT 5,
  satisfaction VARCHAR(20) DEFAULT '非常满意',
  tags VARCHAR(255) DEFAULT '',
  content VARCHAR(1000) DEFAULT '',
  anonymous TINYINT NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT '已展示' COMMENT '已展示/已隐藏',
  hide_reason VARCHAR(255) DEFAULT '',
  hidden_by VARCHAR(64) DEFAULT '',
  hidden_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_evaluation_biz (tenant_id, biz_type, biz_id, evaluator_id),
  KEY idx_evaluation_status (tenant_id, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='服务评价（一单一评）';

DROP TABLE IF EXISTS biz_payment_order;
CREATE TABLE biz_payment_order (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  payment_no VARCHAR(40) NOT NULL,
  biz_type VARCHAR(20) NOT NULL DEFAULT '',
  biz_id BIGINT DEFAULT NULL,
  biz_no VARCHAR(40) DEFAULT '',
  fee_type VARCHAR(20) NOT NULL COMMENT '场地费/押金/材料费/活动费/跑腿费/赔偿费',
  user_id BIGINT NOT NULL,
  user_name VARCHAR(64) DEFAULT '',
  amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  paid_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  refund_amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  payment_method VARCHAR(20) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待支付' COMMENT '待支付/已支付/已退款/已关闭',
  transaction_no VARCHAR(64) DEFAULT '',
  paid_at DATETIME DEFAULT NULL,
  refunded_at DATETIME DEFAULT NULL,
  expire_at DATETIME DEFAULT NULL,
  close_reason VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_payment_no (tenant_id, payment_no),
  UNIQUE KEY uk_payment_txn (tenant_id, transaction_no),
  KEY idx_payment_biz (tenant_id, biz_type, biz_id),
  KEY idx_payment_status (tenant_id, status, expire_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='缴费单';

DROP TABLE IF EXISTS biz_payment_refund;
CREATE TABLE biz_payment_refund (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  refund_no VARCHAR(40) NOT NULL,
  payment_id BIGINT NOT NULL,
  payment_no VARCHAR(40) DEFAULT '',
  user_id BIGINT NOT NULL,
  amount DECIMAL(10,2) NOT NULL DEFAULT 0,
  reason VARCHAR(255) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待审批' COMMENT '待审批/退款中/已退款/已驳回/退款失败',
  apply_by BIGINT DEFAULT NULL,
  approve_by BIGINT DEFAULT NULL,
  approve_time DATETIME DEFAULT NULL,
  executed_at DATETIME DEFAULT NULL,
  fail_reason VARCHAR(255) DEFAULT '',
  transaction_no VARCHAR(64) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY uk_refund_no (tenant_id, refund_no),
  KEY idx_refund_payment (tenant_id, payment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='退款单';

-- ==================== 门户 CMS ====================
DROP TABLE IF EXISTS cms_category;
CREATE TABLE cms_category (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  parent_id BIGINT NOT NULL DEFAULT 0,
  category_name VARCHAR(64) NOT NULL,
  path VARCHAR(128) NOT NULL DEFAULT '',
  template_type VARCHAR(32) DEFAULT '列表',
  bound_template VARCHAR(64) DEFAULT '列表',
  sort_no INT NOT NULL DEFAULT 0,
  visible TINYINT NOT NULL DEFAULT 1,
  is_external TINYINT NOT NULL DEFAULT 0,
  external_url VARCHAR(255) DEFAULT '',
  seo_title VARCHAR(200) DEFAULT '',
  seo_keywords VARCHAR(500) DEFAULT '',
  seo_description VARCHAR(500) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_cms_category (tenant_id, parent_id, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户栏目';

DROP TABLE IF EXISTS cms_content;
CREATE TABLE cms_content (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  category_id BIGINT NOT NULL,
  title VARCHAR(200) NOT NULL,
  summary VARCHAR(500) DEFAULT '',
  cover_image VARCHAR(255) DEFAULT '',
  content MEDIUMTEXT,
  author VARCHAR(64) DEFAULT '',
  source VARCHAR(64) DEFAULT '',
  top_flag TINYINT NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT '草稿' COMMENT '草稿/待审核/已发布/已下线/定时发布/已驳回',
  published_at DATETIME DEFAULT NULL,
  offline_at DATETIME DEFAULT NULL,
  scheduled_at DATETIME DEFAULT NULL COMMENT '定时发布时间',
  sort_no INT NOT NULL DEFAULT 0,
  view_count INT NOT NULL DEFAULT 0,
  seo_title VARCHAR(200) DEFAULT '',
  seo_keywords VARCHAR(500) DEFAULT '',
  seo_description VARCHAR(500) DEFAULT '',
  reject_reason VARCHAR(255) DEFAULT '',
  created_by BIGINT DEFAULT NULL,
  updated_by BIGINT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_cms_content (tenant_id, category_id, status, published_at),
  KEY idx_cms_content_status (tenant_id, status, published_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户内容';

DROP TABLE IF EXISTS cms_content_version;
CREATE TABLE cms_content_version (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  content_id BIGINT NOT NULL,
  version_no INT NOT NULL DEFAULT 1,
  title VARCHAR(200) DEFAULT '',
  content MEDIUMTEXT,
  summary VARCHAR(500) DEFAULT '',
  cover_image VARCHAR(255) DEFAULT '',
  seo_title VARCHAR(200) DEFAULT '',
  seo_keywords VARCHAR(500) DEFAULT '',
  seo_description VARCHAR(500) DEFAULT '',
  created_by BIGINT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  KEY idx_cms_version (tenant_id, content_id, version_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='内容版本（保留最近 10 个）';

DROP TABLE IF EXISTS cms_single_page;
CREATE TABLE cms_single_page (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  page_code VARCHAR(64) NOT NULL,
  page_name VARCHAR(64) NOT NULL,
  title VARCHAR(200) DEFAULT '',
  content MEDIUMTEXT,
  seo_title VARCHAR(200) DEFAULT '',
  seo_keywords VARCHAR(500) DEFAULT '',
  seo_description VARCHAR(500) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '已发布' COMMENT '草稿/已发布',
  published_at DATETIME DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_cms_single_page (tenant_id, page_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户单页';

DROP TABLE IF EXISTS cms_banner;
CREATE TABLE cms_banner (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  position VARCHAR(32) NOT NULL DEFAULT '首页首屏',
  title VARCHAR(128) DEFAULT '',
  image_url VARCHAR(255) DEFAULT '',
  link_type VARCHAR(20) DEFAULT '栏目' COMMENT '栏目/内容/外链/无跳转',
  link_value VARCHAR(255) DEFAULT '',
  sort_no INT NOT NULL DEFAULT 0,
  start_time DATETIME DEFAULT NULL,
  end_time DATETIME DEFAULT NULL,
  enabled TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_cms_banner (tenant_id, position, enabled, sort_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户轮播图';

DROP TABLE IF EXISTS cms_seo;
CREATE TABLE cms_seo (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  site_name VARCHAR(128) DEFAULT '',
  default_title VARCHAR(200) DEFAULT '',
  default_keywords VARCHAR(500) DEFAULT '',
  default_description VARCHAR(500) DEFAULT '',
  default_share_image VARCHAR(255) DEFAULT '',
  robots_rule TEXT,
  analytics_code TEXT,
  verification_code VARCHAR(255) DEFAULT '',
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_cms_seo_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户 SEO 配置';

DROP TABLE IF EXISTS cms_lead;
CREATE TABLE cms_lead (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  tenant_id BIGINT NOT NULL DEFAULT 0,
  lead_name VARCHAR(64) NOT NULL,
  phone VARCHAR(32) NOT NULL,
  lead_type VARCHAR(32) NOT NULL DEFAULT '咨询',
  content VARCHAR(1000) DEFAULT '',
  source_page VARCHAR(128) DEFAULT '',
  status VARCHAR(20) NOT NULL DEFAULT '待跟进' COMMENT '待跟进/已联系/已转化/无效',
  handler_id BIGINT DEFAULT NULL,
  handler_name VARCHAR(64) DEFAULT '',
  handle_remark VARCHAR(500) DEFAULT '',
  feedback_id BIGINT DEFAULT NULL,
  created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted TINYINT NOT NULL DEFAULT 0,
  KEY idx_cms_lead (tenant_id, status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门户留言线索';

SET FOREIGN_KEY_CHECKS = 1;

-- ==================== 最小种子数据 ====================
-- 平台套餐
INSERT INTO platform_plan (id, plan_name, price, billing_cycle, modules, seat_limit, miniapp_limit, storage_limit_gb, sms_limit, api_limit, trial_enabled, status) VALUES
(1, '试用版', 0.00, '年', '全部业务模块（试用 14 天）', 200, 1, 10, 500, 50000, 1, 1),
(2, '标准版', 19800.00, '年', '报修、场馆、活动、失物、闲置、跑腿、反馈、缴费、门户', 2000, 1, 100, 5000, 1000000, 1, 1),
(3, '旗舰版', 49800.00, '年', '全部业务模块 + 独立域名 + 专属存储配额', 10000, 3, 500, 20000, 5000000, 1, 1);

-- 示范学校（租户 1）；默认角色/菜单/字典/参数/管理员由应用启动时initializeTenant幂等补齐（DataInitializer）
INSERT INTO platform_tenant (id, tenant_code, school_name, school_type, city, contact_name, contact_phone, plan_id, status, trial_end_date, expire_date, seat_limit, miniapp_limit, storage_limit_gb, sms_limit, api_limit, archive_status, remark) VALUES
(1, 't_demo_quantaida', '哈尔滨信息工程学院', '本科院校', '哈尔滨', '李老师', '0451-88126888', 3, '正常', '2026-12-31', '2027-12-31', 12000, 1, 500, 20000, 5000000, 0, '初始化示范学校');

-- 平台门户与示范学校门户品牌配置
INSERT INTO platform_portal_config (owner_type, tenant_id, logo, brand_color, school_name, contact_phone, contact_email, address, seo_title, seo_keywords, seo_description, icp_no) VALUES
('PLATFORM', 0, '/img/logo.svg', '#1F6FEB', '校园综合服务平台', '400-800-2026', 'service@quantaida.cloud', '杭州市滨江区', '校园综合服务平台 · 让校园服务更简单', '校园综合服务平台,智慧校园,校园服务', '面向高校的一站式校园综合服务平台，提供报修、场馆预约、活动报名、失物招领、校园闲置、跑腿代办与意见反馈服务。', '浙ICP备2026000001号'),
('SCHOOL', 1, '/img/logo.svg', '#1F6FEB', '哈尔滨信息工程学院', '0451-88126888', 'service@hrbxx.edu.cn', '哈尔滨市利民开发区学院路', '哈尔滨信息工程学院 · 校园综合服务平台', '哈尔滨信息工程学院,校园服务,报修,场馆预约', '哈尔滨信息工程学院校园综合服务平台，为全体师生提供便捷、透明、高效的校园生活服务。', '');

-- 平台全局参数（8 组）
INSERT INTO platform_param (param_group, param_group_name, param_key, param_value, value_type, description) VALUES
(1, '平台基础信息', 'platform.name', '校园综合服务平台', '文本', '平台名称'),
(1, '平台基础信息', 'platform.code', 'QUANTAIDA', '文本', '平台标识'),
(1, '平台基础信息', 'platform.favicon', '/favicon.svg', '文本', '浏览器图标'),
(1, '平台基础信息', 'platform.service_phone', '400-800-2026', '文本', '客服电话'),
(1, '平台基础信息', 'platform.service_email', 'service@quantaida.cloud', '文本', '客服邮箱'),
(1, '平台基础信息', 'platform.copyright', '© 2026 校园综合服务平台 版权所有', '文本', '版权文案'),
(1, '平台基础信息', 'platform.icp_no', '浙ICP备2026000001号', '文本', 'ICP 备案号'),
(2, '门户与域名', 'portal.main_domain', 'www.quantaida.cloud', '文本', '平台主域名'),
(2, '门户与域名', 'portal.tenant_suffix', 'quantaida.cloud', '文本', '学校二级域名后缀'),
(2, '门户与域名', 'portal.cert_strategy', '通配符覆盖二级域名 + 自定义域名逐域名签发', '文本', '证书策略'),
(2, '门户与域名', 'portal.unregistered_domain_policy', '提示不阻断', '选项', '未备案域名策略：提示不阻断/阻断'),
(2, '门户与域名', 'portal.domain_blacklist', '', '文本', '域名黑名单（逗号分隔）'),
(3, '学校开通', 'school.self_trial_enabled', 'true', '开关', '是否允许自助试用'),
(3, '学校开通', 'school.trial_days', '14', '数值', '默认试用天数（1–90）'),
(3, '学校开通', 'school.default_plan', '2', '数值', '默认套餐标识'),
(3, '学校开通', 'school.reuse_initial_password', 'true', '开关', '开通后是否沿用初始口令'),
(3, '学校开通', 'school.default_language', '简体中文', '文本', '默认语言'),
(3, '学校开通', 'school.default_timezone', 'Asia/Shanghai', '文本', '默认时区'),
(4, '协议与合规', 'compliance.user_agreement', '使用本平台服务即表示您同意遵守学校相关管理规定与平台使用规范。', '富文本', '用户协议'),
(4, '协议与合规', 'compliance.privacy_policy', '我们仅在提供服务所必需的范围内收集个人信息，并采取脱敏展示、访问控制与安全审计等措施保护您的个人信息。', '富文本', '隐私政策'),
(4, '协议与合规', 'compliance.login_agreement_popup', 'true', '开关', '登录页协议弹窗开关'),
(5, '学校初始化模板', 'school.init.roles', '学校管理员、平台运营、学校领导、场馆管理员、活动主办方、维修师傅、跑腿接单员、学生、教职工、校外访客', '文本', '新学校默认角色'),
(5, '学校初始化模板', 'school.init.menus', '工作台、报修管理、场馆管理、活动管理、失物招领、校园闲置、跑腿管理、意见反馈、缴费与退款、评价管理、通知公告、门户管理、服务质量看板、系统配置', '文本', '新学校默认菜单'),
(5, '学校初始化模板', 'school.init.dicts', '23 类业务字典（仅中文业务术语）', '文本', '新学校默认字典'),
(5, '学校初始化模板', 'school.init.params', '业务时限与比例参数模板（business.*）', '文本', '新学校默认系统参数初始值'),
(5, '学校初始化模板', 'school.init.admin_password_hash', '$2a$10$5mpXXNYfZon8.zPnm2vA3uPua/Dd0u.3Tdc2H8mDVFDo7Gu1tOKAC', '密文', '新学校管理员 admin 初始口令哈希（BCrypt，零回显）'),
(6, '通道默认值', 'channel.default_storage', 'LOCAL', '选项', '默认对象存储驱动：LOCAL/MINIO/S3/OSS/COS'),
(6, '通道默认值', 'channel.default_sms', 'LOCAL_LOG', '选项', '默认短信渠道（未配置时仅写日志）'),
(6, '通道默认值', 'portal.analytics_code', '', '文本', '平台门户统计代码'),
(7, '登录与安全', 'security.password_min_length', '8', '数值', '密码最小长度（8–32）'),
(7, '登录与安全', 'security.password_complexity', '大写字母、小写字母、数字、符号至少三类', '文本', '密码复杂度'),
(7, '登录与安全', 'security.password_history_count', '3', '数值', '最近 N 次不可重复'),
(7, '登录与安全', 'security.login_fail_max', '5', '数值', '登录失败锁定次数'),
(7, '登录与安全', 'security.login_lock_minutes', '15', '数值', '登录失败锁定时长（分钟）'),
(7, '登录与安全', 'security.session_timeout_minutes', '30', '数值', '会话超时（分钟）'),
(7, '登录与安全', 'security.captcha_enabled', 'true', '开关', '图形验证码开关'),
(7, '登录与安全', 'platform.login_subtitle', '平台运营控制台', '文本', '平台登录页副标题'),
(7, '登录与安全', 'platform.login_background', '/img/login-bg.svg', '文本', '平台登录页背景图'),
(8, '计费与提醒', 'billing.currency', '人民币', '文本', '币种'),
(8, '计费与提醒', 'billing.bill_day', '10', '数值', '账单日'),
(8, '计费与提醒', 'billing.grace_days', '7', '数值', '逾期宽限天数（0–30）'),
(8, '计费与提醒', 'billing.default_price', '19800', '数值', '默认单价'),
(8, '计费与提醒', 'billing.expire_remind_days', '30', '数值', '到期提醒提前天数');

-- 平台超管账号 system（口令见文件头注释，BCrypt 哈希，首登强制改密）
INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, user_type, certified, banned, status, must_change_pwd, work_status, created_at, updated_at) VALUES
(1, 0, 'system', '$2a$10$QniPHuyc0O3zSRtkA2jCoeh0jbT1ECVONuO4nYuaX9fg5M8AviTUm', '平台超管', '平台超管', 1, 0, 1, 1, '在岗', NOW(), NOW());

-- 示范学校管理员 admin（口令见文件头注释，BCrypt 哈希，首登强制改密）；角色关联由 DataInitializer 补齐
INSERT INTO sys_user (id, tenant_id, username, password_hash, real_name, user_type, certified, banned, status, must_change_pwd, work_status, max_orders, created_at, updated_at) VALUES
(2, 1, 'admin', '$2a$10$5mpXXNYfZon8.zPnm2vA3uPua/Dd0u.3Tdc2H8mDVFDo7Gu1tOKAC', '学校管理员', '学校管理员', 1, 0, 1, 1, '在岗', 8, NOW(), NOW());
