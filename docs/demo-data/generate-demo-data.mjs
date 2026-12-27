// 校园综合服务平台 · 演示数据生成器（哈尔滨信息工程学院，tenant_id=1）
// 用法：node docs/demo-data/generate-demo-data.mjs <输出SQL路径>
// 说明：
//   1) 仅用于本地演示库，生成 SQL 后通过 mysql 客户端导入；不写入仓库、不包含明文口令（口令哈希从 deploy/init.sql 读取 admin 的 BCrypt 哈希）。
//   2) 生成最近 5 年（2022-01-01 至 2026-12-27）的师生档案与业务单据，在校师生合计 9802 人。
//   3) 重复执行前会先清理 tenant_id=1 的业务演示数据（保留管理员 admin、角色、菜单、CMS 栏目/单页/轮播/SEO）。
import fs from 'node:fs';
import path from 'node:path';

const OUT = process.argv[2] || path.join(process.env.TEMP || '.', 'demo-data.sql');
const TENANT = 1;
const NOW = Date.parse('2026-12-27T18:00:00+08:00');
const START = Date.parse('2022-01-01T00:00:00+08:00');
const DAY = 86400000;

const initSql = fs.readFileSync(new URL('../../deploy/init.sql', import.meta.url), 'utf8');
const hm = initSql.match(/'admin',\s*'(\$2[aby]\$[^']+)'/);
if (!hm) throw new Error('未在 deploy/init.sql 中找到 admin 的 BCrypt 哈希');
const HASH = hm[1];

let seed = 20261227;
function rnd() {
  seed |= 0; seed = (seed + 0x6D2B79F5) | 0;
  let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
}
const int = (a, b) => a + Math.floor(rnd() * (b - a + 1));
const pick = (arr) => arr[Math.floor(rnd() * arr.length)];
const chance = (p) => rnd() < p;
const pad = (n, w) => String(n).padStart(w, '0');
const weighted = (pairs) => { const total = pairs.reduce((s, [, w]) => s + w, 0); let r = rnd() * total; for (const [v, w] of pairs) { if ((r -= w) <= 0) return v; } return pairs[pairs.length - 1][0]; };
function fmt(ms) {
  const d = new Date(ms + 8 * 3600000);
  const p = (n) => pad(n, 2);
  return `${d.getUTCFullYear()}-${p(d.getUTCMonth() + 1)}-${p(d.getUTCDate())} ${p(d.getUTCHours())}:${p(d.getUTCMinutes())}:${p(d.getUTCSeconds())}`;
}
const dstr = (ms) => fmt(ms).slice(0, 10);
const ymd = (ms) => fmt(ms).slice(0, 10).replace(/-/g, '');
const q = (v) => {
  if (v === null || v === undefined) return 'NULL';
  if (typeof v === 'number') return String(v);
  if (typeof v === 'boolean') return v ? '1' : '0';
  return `'${String(v).replace(/\\/g, '\\\\').replace(/'/g, "''")}'`;
};
const fd = fs.openSync(OUT, 'w');
const w = (s) => fs.writeSync(fd, s);
function emit(table, cols, rows) {
  if (!rows.length) return;
  const colStr = cols.join(', ');
  for (let i = 0; i < rows.length; i += 400) {
    const chunk = rows.slice(i, i + 400);
    w(`INSERT INTO ${table} (${colStr}) VALUES\n` + chunk.map((r) => '(' + r.map(q).join(',') + ')').join(',\n') + ';\n');
  }
  console.log(`  ${table}: ${rows.length} rows`);
}

// ==================== 基础数据池 ====================
const SURNAMES = '王李张刘陈杨黄赵吴周徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾肖田董袁潘于蒋蔡余杜叶程苏魏吕丁任沈姚卢姜崔钟谭陆汪范金石廖贾夏韦付方白邹孟熊秦邱江尹薛闫段雷侯龙史陶黎贺顾毛郝龚邵万钱严覃武戴莫孔向汤'.split('');
const GIVEN = '伟芳娜秀英敏静丽强磊军洋勇艳杰娟涛明超秀兰霞平刚桂英华建国文博宇轩浩然子涵欣怡梓萱雨桐思远嘉怡俊杰晓东雪梅海燕春梅志强淑珍玉兰金凤秀珍桂兰玉珍'.split('');
const namePool = [];
function newName() {
  const s = pick(SURNAMES);
  const g1 = pick(GIVEN);
  const g2 = chance(0.65) ? pick(GIVEN) : '';
  return s + g1 + g2;
}
function newPhone() {
  const p = pick(['138', '139', '150', '151', '152', '157', '158', '159', '186', '187', '188', '189']);
  return p + pad(int(0, 99999999), 8);
}
const BUILDINGS = ['1号教学楼', '2号教学楼', '3号教学楼', '实验楼A座', '实验楼B座', '图书馆', '第一学生公寓', '第二学生公寓', '第三学生公寓', '第四学生公寓', '第五学生公寓', '体育馆', '第一食堂', '第二食堂', '信息中心'];
const FAULT_TYPES = ['水电维修', '门窗维修', '家具维修', '空调维修', '网络维修', '照明维修', '其他'];
const REPAIR_DESC = ['卫生间水龙头漏水，地面有积水', '教室灯管闪烁，影响晚自习', '宿舍门锁损坏，无法正常上锁', '窗户玻璃破裂，需要更换', '课桌椅松动，需要加固', '空调不制冷，出风有异味', '宿舍网络无法连接，交换机指示灯异常', '走廊声控灯不亮', '洗手池下水堵塞', '风扇转动有异响', '窗帘轨道脱落', '暖气片漏水'];
const DEPARTMENTS = ['后勤保障部', '学生工作部', '教务处', '财务处', '保卫处', '图书馆', '招生就业处', '校团委', '体育部', '资产管理处', '校医院', '网络信息中心', '党政办公室'];
const COLLEGES = ['计算机学院', '软件学院', '信息与通信工程学院', '电子工程学院', '经济管理学院', '外国语学院', '艺术设计学院', '机电工程学院', '建筑工程学院', '数学与统计学院', '马克思主义学院', '继续教育学院'];
const VENUE_NAMES = ['校体育馆', '羽毛球馆', '室外篮球场', '田径运动场', '学术报告厅', '第一会议室', '舞蹈排练厅', '乒乓球室'];
const ACTIVITY_BASES = ['“青春杯”篮球赛', '校园歌手大赛', '程序设计竞赛', '数学建模讲座', '英语角活动', '志愿服务进社区', '创新创业训练营', '读书分享会', '迎新晚会', '社团招新嘉年华', '心理健康讲座', '职业生涯规划讲座', '实验室安全培训', '冬季长跑活动', '摄影作品展', '辩论赛', '机器人大赛', '网络安全宣传周', '校园招聘双选会', '传统文化节', '人工智能前沿讲座', '宿舍文化节', '羽毛球友谊赛', '足球联赛'];
const LOST_ITEMS = ['黑色雨伞', '校园卡', '身份证', '蓝牙耳机', '保温杯', '钥匙串', '眼镜', '双肩背包', '充电宝', 'U盘', '学生证', '水杯', '手套', '围巾', '教材', '笔记本电脑充电器', '自行车钥匙', '耳机盒'];
const LOST_CATS = ['证件卡类', '数码产品', '生活用品', '学习用品', '衣物配饰', '其他'];
const FLEA_TITLES = ['高等数学教材（第七版）', '大学英语四级真题', '九成新蓝牙耳机', '宿舍小台灯', '折叠自行车', '考研政治全套资料', '机械键盘', '羽毛球拍一对', '冬季羽绒服', '宿舍收纳箱', '电子词典', '计算器', '吉他', '滑板', '电热水壶', '护眼台灯', '平板电脑保护壳', '运动鞋', '行李箱', '专业课本套装'];
const FLEA_CATS = ['教材书籍', '数码配件', '生活用品', '运动器材', '服饰鞋包', '其他'];
const FLEA_COND = ['全新', '九成新', '八成新', '七成新', '六成新及以下'];
const ERRAND_ITEMS = ['菜鸟驿站快递 1 件', '外卖一份', '打印材料一叠', '水果捞一份', '文件袋一个', '奶茶两杯', '快递包裹 2 件', '钥匙一串', '充电器一个', '超市日用品一袋'];
const FEEDBACK_TYPES = ['设施报修类意见', '服务态度类意见', '收费类意见', '安全类意见', '其他'];
const FEEDBACK_CONTENT = ['宿舍楼热水供应时间较短，希望能延长到晚上十一点。', '食堂二楼窗口排队时间较长，建议增加窗口。', '图书馆自习区插座不足，希望增加充电位置。', '校园快递点取件高峰拥堵，建议增加取件通道。', '体育馆预约审核较慢，希望能加快处理。', '教学楼部分教室投影仪模糊，影响上课。', '建议在宿舍区增加晾晒区域。', '校园路灯夜间亮度不足，存在安全隐患。', '线上报修后师傅上门很及时，服务态度好，点赞！', '建议增加周末校车班次。', '校园网高峰期网速较慢，希望扩容。', '操场跑步道部分路面破损，建议维修。'];
const REPLY_CONTENT = ['感谢您的反馈，我们已安排相关部门核实处理，预计 3 个工作日内完成整改。', '已收到您的建议，学校将结合实际情况研究优化方案，感谢您对校园服务的关心。', '相关问题已转交责任部门处理，处理完成后会及时回复您。', '感谢您的认可，我们会继续努力提升服务质量。'];
const EVAL_TAGS = ['响应及时', '服务专业', '态度很好', '处理高效', '环境整洁', '值得推荐', '沟通顺畅', '耐心细致'];
const EVAL_CONTENT = ['师傅上门很快，问题一次解决，非常满意。', '预约流程方便，场地干净整洁。', '活动组织有序，收获很大。', '跑腿小哥很准时，服务态度好。', '整体体验不错，希望继续保持。', '处理速度还可以，但沟通可以更及时。', '一般般，希望改进。'];
const IP_PREFIX = ['10.10.1.', '10.10.2.', '10.10.3.', '10.20.1.', '172.16.8.'];
const randIp = () => pick(IP_PREFIX) + int(2, 250);
const randomDate = (a, b) => a + Math.floor(rnd() * Math.max(1, b - a));

// ==================== 清理旧演示数据 ====================
w('SET NAMES utf8mb4;\nSET FOREIGN_KEY_CHECKS=0;\nSET UNIQUE_CHECKS=0;\n');
[
  'biz_repair_log', 'biz_repair_order', 'biz_venue_booking', 'biz_venue_slot', 'biz_venue', 'biz_activity_signup', 'biz_activity',
  'biz_lost_item', 'biz_flea_item', 'biz_errand_settlement', 'biz_errand_order', 'biz_feedback_log', 'biz_feedback_order',
  'biz_payment_refund', 'biz_payment_order', 'biz_evaluation', 'cms_content', 'sys_notice', 'sys_message', 'sys_audit_log',
  'sys_login_log', 'sys_job_log', 'platform_bill', 'platform_tenant_quota_usage'
].forEach((t) => w(`DELETE FROM ${t} WHERE tenant_id=${TENANT};\n`));
w(`DELETE FROM sys_user_role WHERE tenant_id=${TENANT} AND user_id>=1000000;\n`);
w(`DELETE FROM sys_user WHERE tenant_id=${TENANT} AND id>=1000000;\n`);
w(`DELETE FROM sys_org_unit WHERE tenant_id=${TENANT} AND id>=1000000;\n`);

// ==================== 组织单元 ====================
const orgCols = ['id', 'tenant_id', 'parent_id', 'org_name', 'org_type', 'path', 'sort_no', 'created_at', 'updated_at', 'deleted'];
const orgRows = [];
const colleges = [{ id: 5, name: '计算机学院' }];
const newCollegeNames = COLLEGES.filter((c) => c !== '计算机学院');
let orgId = 1000001;
newCollegeNames.forEach((name, i) => { const o = { id: orgId++, name }; colleges.push(o); orgRows.push([o.id, TENANT, 1, name, '院系', '0,1', 10 + i, fmt(START), fmt(START), 0]); });
const depts = [{ id: 2, name: '后勤保障部' }, { id: 3, name: '学生工作部' }, { id: 4, name: '教务处' }, { id: 7, name: '维修班组' }];
orgId = 1000101;
DEPARTMENTS.filter((d) => !depts.some((x) => x.name === d)).forEach((name, i) => { const o = { id: orgId++, name }; depts.push(o); orgRows.push([o.id, TENANT, 1, name, '部门', '0,1', 30 + i, fmt(START), fmt(START), 0]); });
emit('sys_org_unit', orgCols, orgRows);
const collegeIdList = colleges.map((c) => c.id);
const deptByName = Object.fromEntries(depts.map((d) => [d.name, d.id]));

// ==================== 9802 名师生 ====================
const userCols = ['id', 'tenant_id', 'username', 'password_hash', 'real_name', 'phone', 'email', 'avatar', 'user_type', 'org_id', 'campus_id', 'student_no', 'cert_last4', 'certified', 'banned', 'status', 'must_change_pwd', 'work_status', 'skills', 'max_orders', 'language', 'theme', 'last_login_at', 'last_login_ip', 'pwd_updated_at', 'created_at', 'updated_at', 'deleted'];
const userRows = [];
const userRoleRows = [];
let userRoleId = 2000001;
const allUsers = [];
const students = [], teachers = [], staffList = [], leaders = [], operators = [], workers = [], venueAdmins = [], organizers = [], couriers = [];
function addUser(o) {
  const id = o.id;
  const must = o.mustChange ? 1 : 0;
  userRows.push([id, TENANT, o.username, HASH, o.name, o.phone || '', o.email || '', '', o.type, o.orgId, 1, o.studentNo || '', o.certLast4 || pad(int(0, 9999), 4), 1, 0, 1, must, o.workStatus || '在岗', o.skills || '', o.maxOrders || null, '简体中文', '浅色', o.lastLoginAt ? fmt(o.lastLoginAt) : null, o.lastLoginAt ? randIp() : null, fmt(o.createdAt), fmt(o.createdAt), fmt(o.createdAt + int(0, 30) * DAY), 0]);
  if (o.roleId) userRoleRows.push([userRoleId++, TENANT, id, o.roleId, fmt(o.createdAt)]);
  const u = { id, username: o.username, name: o.name, phone: o.phone || '', type: o.type, orgId: o.orgId };
  allUsers.push(u);
  return u;
}
// 学生 9000（2022–2026 级）
const cohorts = [[2022, 1500], [2023, 2200], [2024, 2400], [2025, 2400], [2026, 499]];
let uid = 1000001;
let firstStudent = true;
for (const [year, count] of cohorts) {
  for (let k = 1; k <= count; k++) {
    const id = uid++;
    const org = pick(collegeIdList);
    const created = Date.parse(`${year}-09-01T08:00:00+08:00`) + int(0, 7) * DAY;
    const u = addUser({ id, username: `s${year}${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `s${year}${pad(k, 4)}@stu.hrbxx.edu.cn`, type: '学生', orgId: org, studentNo: `${year}${pad(k, 6)}`, workStatus: '在读', mustChange: !firstStudent, createdAt: created, lastLoginAt: chance(0.35) ? randomDate(NOW - 120 * DAY, NOW) : null });
    firstStudent = false;
    students.push(u);
  }
}
// 教职工 500
uid = 1010001;
for (let k = 1; k <= 500; k++) {
  const created = START + int(0, 3 * 365) * DAY;
  const u = addUser({ id: uid++, username: `t${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `t${pad(k, 4)}@hrbxx.edu.cn`, type: '教职工', orgId: pick(collegeIdList), roleId: 12, workStatus: '在岗', mustChange: k !== 1, createdAt: created, lastLoginAt: chance(0.7) ? randomDate(NOW - 60 * DAY, NOW) : null });
  teachers.push(u);
}
// 行政后勤 200
uid = 1011001;
for (let k = 1; k <= 200; k++) {
  const logistics = k <= 120;
  const created = START + int(0, 4 * 365) * DAY;
  const u = addUser({ id: uid++, username: `a${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `a${pad(k, 4)}@hrbxx.edu.cn`, type: logistics ? '后勤管理员' : '教职工', orgId: logistics ? deptByName['后勤保障部'] : pick([deptByName['教务处'], deptByName['学生工作部'], deptByName['党政办公室'], deptByName['财务处']]), roleId: logistics ? 5 : 12, workStatus: '在岗', mustChange: true, createdAt: created, lastLoginAt: chance(0.6) ? randomDate(NOW - 60 * DAY, NOW) : null });
  staffList.push(u);
}
// 学校领导 4
uid = 1012001;
for (let k = 1; k <= 4; k++) {
  const created = START + int(0, 365) * DAY;
  const u = addUser({ id: uid++, username: `leader${pad(k, 2)}`, name: newName(), phone: newPhone(), email: `leader${pad(k, 2)}@hrbxx.edu.cn`, type: '学校领导', orgId: deptByName['党政办公室'], roleId: 6, workStatus: '在岗', mustChange: true, createdAt: created, lastLoginAt: chance(0.8) ? randomDate(NOW - 30 * DAY, NOW) : null });
  leaders.push(u);
}
// 平台运营（学校侧）6
uid = 1013001;
for (let k = 1; k <= 6; k++) {
  const created = START + int(0, 2 * 365) * DAY;
  const u = addUser({ id: uid++, username: `op${pad(k, 2)}`, name: newName(), phone: newPhone(), email: `op${pad(k, 2)}@hrbxx.edu.cn`, type: '平台运营', orgId: deptByName['教务处'], roleId: 5, workStatus: '在岗', mustChange: true, createdAt: created, lastLoginAt: chance(0.8) ? randomDate(NOW - 30 * DAY, NOW) : null });
  operators.push(u);
}
// 维修师傅 40
uid = 1014001;
for (let k = 1; k <= 40; k++) {
  const created = START + int(0, 3 * 365) * DAY;
  const u = addUser({ id: uid++, username: `w${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `w${pad(k, 4)}@hrbxx.edu.cn`, type: '维修师傅', orgId: 7, roleId: 9, workStatus: '在岗', skills: pick(['水电,门窗', '水电,家具', '空调,照明', '网络,照明', '门窗,家具']), maxOrders: 5, mustChange: k !== 1, createdAt: created, lastLoginAt: chance(0.8) ? randomDate(NOW - 30 * DAY, NOW) : null });
  workers.push(u);
}
// 场馆管理员 12
uid = 1015001;
for (let k = 1; k <= 12; k++) {
  const created = START + int(0, 3 * 365) * DAY;
  const u = addUser({ id: uid++, username: `v${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `v${pad(k, 4)}@hrbxx.edu.cn`, type: '场馆管理员', orgId: deptByName['体育部'], roleId: 7, workStatus: '在岗', mustChange: true, createdAt: created, lastLoginAt: chance(0.7) ? randomDate(NOW - 30 * DAY, NOW) : null });
  venueAdmins.push(u);
}
// 活动主办方 20
uid = 1016001;
for (let k = 1; k <= 20; k++) {
  const created = START + int(0, 3 * 365) * DAY;
  const u = addUser({ id: uid++, username: `o${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `o${pad(k, 4)}@hrbxx.edu.cn`, type: '活动主办方', orgId: deptByName['校团委'], roleId: 8, workStatus: '在岗', mustChange: true, createdAt: created, lastLoginAt: chance(0.7) ? randomDate(NOW - 30 * DAY, NOW) : null });
  organizers.push(u);
}
// 跑腿接单员 20
uid = 1017001;
for (let k = 1; k <= 20; k++) {
  const created = START + int(0, 2 * 365) * DAY;
  const u = addUser({ id: uid++, username: `c${pad(k, 4)}`, name: newName(), phone: newPhone(), email: `c${pad(k, 4)}@hrbxx.edu.cn`, type: '跑腿接单员', orgId: deptByName['学生工作部'], roleId: 10, workStatus: '在岗', maxOrders: 4, mustChange: k !== 1, createdAt: created, lastLoginAt: chance(0.8) ? randomDate(NOW - 30 * DAY, NOW) : null });
  couriers.push(u);
}
console.log(`users=${allUsers.length} (students=${students.length}, teachers=${teachers.length}, staff=${staffList.length}, leaders=${leaders.length}, operators=${operators.length}, workers=${workers.length}, venueAdmins=${venueAdmins.length}, organizers=${organizers.length}, couriers=${couriers.length})`);
emit('sys_user', userCols, userRows);
emit('sys_user_role', ['id', 'tenant_id', 'user_id', 'role_id', 'created_at'], userRoleRows);

const studentsForBiz = [...students, ...teachers, ...staffList, ...leaders, ...operators];
const allBizer = [...studentsForBiz, ...workers, ...venueAdmins, ...organizers, ...couriers];
const userById = new Map(allUsers.map((u) => [u.id, u]));
const randomUser = () => pick(studentsForBiz);

// ==================== 公共收集：缴费单 / 评价 / 退款 ====================
const paymentRows = [];
let paymentId = 9000001;
let paymentSeq = 1;
function addPayment(bizType, bizId, bizNo, feeType, user, amount, status, createdAt, extra = {}) {
  if (!(amount > 0)) return null;
  const id = paymentId++;
  const paymentNo = `PAY${ymd(createdAt)}${pad(paymentSeq++, 6)}`;
  const paid = status === '已支付' || status === '已退款';
  const paidAt = paid ? createdAt + int(5, 120) * 60000 : null;
  const txn = paid ? `WX${ymd(paidAt)}${pad(paymentSeq, 6)}` : null;
  const refundedAt = status === '已退款' ? (extra.refundedAt || createdAt + int(1, 10) * DAY) : null;
  paymentRows.push([id, TENANT, paymentNo, bizType, bizId, bizNo, feeType, user.id, user.name, amount.toFixed(2), paid ? amount.toFixed(2) : '0.00', status === '已退款' ? amount.toFixed(2) : '0.00', paid ? '微信支付' : null, status, txn, paidAt ? fmt(paidAt) : null, refundedAt ? fmt(refundedAt) : null, fmt(createdAt + 2 * DAY), status === '已关闭' ? '超时未支付自动关闭' : null, fmt(createdAt), fmt(refundedAt || paidAt || createdAt), 0]);
  return { id, paymentNo, amount, paidAt, userId: user.id };
}
const refundRows = [];
let refundId = 9500001;
let refundSeq = 1;
function addRefund(payment, amount, reason, createdAt) {
  if (!payment) return;
  refundRows.push([refundId++, TENANT, `RF${ymd(createdAt)}${pad(refundSeq++, 6)}`, payment.id, payment.paymentNo, payment.userId, amount.toFixed(2), reason, '已退款', payment.userId, 2, fmt(createdAt + 30 * 60000), fmt(createdAt + 2 * 3600000), null, null, fmt(createdAt), fmt(createdAt + 2 * 3600000)]);
}
const evalRows = [];
let evalId = 10000001;
const evalSeen = new Set();
function addEvaluation(bizType, bizId, bizNo, evaluator, createdAt) {
  if (!evaluator) return;
  const key = `${bizType}|${bizId}|${evaluator.id}`;
  if (evalSeen.has(key)) return;
  evalSeen.add(key);
  const score = weighted([[5, 48], [4, 30], [3, 13], [2, 6], [1, 3]]);
  const sat = { 5: '非常满意', 4: '满意', 3: '一般', 2: '不满意', 1: '非常不满意' }[score];
  const hidden = chance(0.04);
  const tags = JSON.stringify([pick(EVAL_TAGS), ...(chance(0.5) ? [pick(EVAL_TAGS)] : [])]);
  evalRows.push([evalId++, TENANT, bizType, bizId, bizNo, evaluator.id, evaluator.name, score, sat, tags, pick(EVAL_CONTENT), chance(0.12) ? 1 : 0, hidden ? '已隐藏' : '已展示', hidden ? '含不当言论或与业务无关' : '', hidden ? 2 : null, hidden ? fmt(createdAt + int(1, 5) * DAY) : null, fmt(createdAt), fmt(createdAt)]);
}

// ==================== 报修服务 ====================
const repairCols = ['id', 'tenant_id', 'order_no', 'reporter_id', 'reporter_name', 'reporter_phone', 'campus_id', 'campus_name', 'building', 'room', 'fault_type', 'description', 'photos', 'expect_time', 'status', 'worker_id', 'worker_name', 'dispatch_remark', 'reassign_reason', 'dispatch_time', 'accept_time', 'arrive_time', 'arrive_photos', 'wait_material_name', 'wait_material_eta', 'wait_material_photos', 'finish_time', 'finish_photos', 'work_hours', 'materials_json', 'material_fee', 'accept_conclusion', 'return_count', 'return_reason', 'return_photos', 'auto_accepted', 'cancel_reason', 'cancelled_by', 'response_deadline', 'timeout_flag', 'escalated', 'completed_at', 'created_at', 'updated_at', 'deleted'];
const repairRows = [];
const repairLogRows = [];
const logCols = ['id', 'tenant_id', 'order_id', 'action', 'from_status', 'to_status', 'operator_id', 'operator_name', 'remark', 'photos', 'created_at'];
let repairId = 3000001;
let repairLogId = 3500001;
let repairSeq = 1;
const REPAIR_COUNT = 45000;
for (let i = 0; i < REPAIR_COUNT; i++) {
  const id = repairId++;
  const reporter = randomUser();
  const created = randomDate(START, NOW - 2 * DAY);
  const recent = created > NOW - 30 * DAY;
  const building = pick(BUILDINGS);
  const room = `${int(1, 6)}${pad(int(1, 20), 2)}`;
  const fault = pick(FAULT_TYPES);
  const desc = pick(REPAIR_DESC);
  const orderNo = `BX${ymd(created)}${pad(repairSeq++, 6)}`;
  let status;
  if (recent) status = weighted([['已完成', 45], ['待验收', 12], ['维修中', 12], ['已接单', 8], ['已派单', 8], ['待派单', 6], ['待料', 4], ['已取消', 5]]);
  else status = weighted([['已完成', 93], ['已取消', 7]]);
  const worker = pick(workers);
  const materialFee = status === '已完成' && chance(0.28) ? int(15, 480) : 0;
  let dispatchTime = null, acceptTime = null, arriveTime = null, finishTime = null, completedAt = null;
  let cancelReason = null, cancelledBy = null, waitName = null, waitEta = null, workHours = null, materialsJson = '[]', acceptConclusion = null;
  const done = status === '已完成';
  const started = ['已派单', '已接单', '维修中', '待料', '待验收', '已完成'].includes(status);
  if (started) dispatchTime = created + int(5, 120) * 60000;
  if (['已接单', '维修中', '待料', '待验收', '已完成'].includes(status)) acceptTime = dispatchTime + int(10, 240) * 60000;
  if (['维修中', '待料', '待验收', '已完成'].includes(status)) arriveTime = acceptTime + int(20, 480) * 60000;
  if (status === '待料') { waitName = pick(['水龙头阀芯', '灯管', '门锁芯', '窗玻璃', '空调电容', '网线模块']); waitEta = fmt(arriveTime + 2 * DAY); }
  if (done) {
    finishTime = arriveTime + int(1, 3) * DAY;
    completedAt = finishTime + int(1, 48) * 3600000;
    workHours = (int(5, 80) / 10).toFixed(1);
    if (materialFee > 0) materialsJson = JSON.stringify([{ name: pick(['水龙头', '灯管', '门锁', '玻璃', '空调电容', '网线模块', '桌椅配件']), qty: 1, price: materialFee }]);
    acceptConclusion = '验收通过';
  }
  if (status === '已取消') { cancelReason = pick(['报修人自行取消', '重复报修', '信息填写有误']); cancelledBy = reporter.id; }
  const timeoutFlag = !done && status !== '已取消' && chance(0.25) ? 1 : 0;
  const updated = completedAt || (status === '已取消' ? created + int(1, 24) * 3600000 : created + int(1, 72) * 3600000);
  repairRows.push([id, TENANT, orderNo, reporter.id, reporter.name, reporter.phone, 1, '主校区', building, room, fault, desc, '[]', null, status, started ? worker.id : null, started ? worker.name : null, started ? pick(['请尽快上门处理', '已联系报修人', '优先处理']) : null, null, dispatchTime ? fmt(dispatchTime) : null, acceptTime ? fmt(acceptTime) : null, arriveTime ? fmt(arriveTime) : null, '[]', waitName, waitEta, waitName ? '[]' : null, finishTime ? fmt(finishTime) : null, done ? '[]' : null, workHours, materialsJson, materialFee.toFixed(2), acceptConclusion, 0, null, null, 0, cancelReason, cancelledBy, fmt(created + 30 * 60000), timeoutFlag, 0, completedAt ? fmt(completedAt) : null, fmt(created), fmt(Math.min(updated, NOW)), 0]);
  // 流转日志
  const logs = [['提交报修', '', '待派单', reporter, desc, created]];
  let cur = '待派单';
  if (started) { logs.push(['派单', cur, '已派单', operators[0], `派单给${worker.name}`, dispatchTime]); cur = '已派单'; }
  if (acceptTime) { logs.push(['接单', cur, '已接单', worker, '师傅已接单', acceptTime]); cur = '已接单'; }
  if (arriveTime) { logs.push(['到场', cur, '维修中', worker, '师傅已到场', arriveTime]); cur = '维修中'; }
  if (status === '待料') { logs.push(['申请待料', cur, '待料', worker, `需更换${waitName}`, arriveTime + 30 * 60000]); cur = '待料'; }
  if (done) { logs.push(['提交完工', cur, '待验收', worker, '已完工，等待验收', finishTime]); logs.push(['验收通过', '待验收', '已完成', reporter, '验收通过', completedAt]); }
  if (status === '已取消') logs.push(['取消报修', cur, '已取消', reporter, cancelReason, updated]);
  for (const [action, from, to, op, remark, t] of logs) {
    repairLogRows.push([repairLogId++, TENANT, id, action, from, to, op.id, op.name, remark, '[]', fmt(Math.min(t, NOW))]);
  }
  if (done && materialFee > 0) {
    const pay = addPayment('报修', id, orderNo, '报修材料费', reporter, materialFee, weighted([['已支付', 92], ['待支付', 5], ['已关闭', 3]]), completedAt + 30 * 60000);
    if (pay && chance(0.015)) { addRefund(pay, materialFee, '多收材料费退还', completedAt + 3 * DAY); payRowsSetRefund(pay); }
  }
  if (done && chance(0.38)) addEvaluation('报修', id, orderNo, reporter, completedAt + int(1, 5) * DAY);
}
function payRowsSetRefund(pay) { const row = paymentRows.find((r) => r[0] === pay.id); if (row) { row[13] = '已退款'; row[11] = Number(pay.amount).toFixed(2); row[16] = fmt(pay.paidAt + 3 * DAY); row[20] = fmt(pay.paidAt + 3 * DAY); } }
emit('biz_repair_order', repairCols, repairRows);
emit('biz_repair_log', logCols, repairLogRows);
console.log(`repairs=${repairRows.length}, repairLogs=${repairLogRows.length}`);

// ==================== 场馆与预约 ====================
const venueCols = ['id', 'tenant_id', 'venue_name', 'campus_id', 'campus_name', 'venue_type', 'capacity', 'base_price', 'deposit', 'internal_advance_days', 'external_advance_days', 'cover_image', 'open_time', 'close_time', 'description', 'status', 'created_at', 'updated_at', 'deleted'];
const venues = [];
let venueId = 4000001;
VENUE_NAMES.forEach((name, i) => {
  const type = i === 0 ? '体育馆' : i === 1 ? '羽毛球馆' : i === 2 ? '篮球场' : i === 3 ? '足球场' : i === 4 ? '报告厅' : i === 5 ? '会议室' : i === 6 ? '舞蹈房' : '乒乓球室';
  const v = { id: venueId++, name, type, capacity: pick([40, 80, 120, 200, 300, 500]), basePrice: pick([60, 80, 100, 120, 150, 200, 300]), deposit: pick([0, 0, 50, 100]) };
  venues.push(v);
});
emit('biz_venue', venueCols, venues.map((v) => [v.id, TENANT, v.name, 1, '主校区', v.type, v.capacity, v.basePrice.toFixed(2), v.deposit.toFixed(2), 7, 3, '/img/venue.svg', '08:00', '22:00', `${v.name}面向全校师生开放预约，请按预约时段使用并遵守场馆管理规定。`, '开放预约', fmt(START), fmt(NOW), 0]));

const slotCols = ['id', 'tenant_id', 'venue_id', 'slot_date', 'slot_no', 'start_time', 'end_time', 'price', 'deposit', 'status', 'created_at', 'updated_at'];
const bookingCols = ['id', 'tenant_id', 'booking_no', 'venue_id', 'venue_name', 'slot_id', 'slot_date', 'slot_no', 'start_time', 'end_time', 'user_id', 'user_name', 'user_phone', 'user_type', 'purpose', 'persons', 'status', 'verify_code', 'fee', 'deposit', 'paid', 'review_reason', 'appeal_reason', 'cancel_reason', 'checkin_time', 'leave_time', 'overtime_fee', 'overtime_minutes', 'created_at', 'updated_at', 'deleted'];
const slotRows = [];
const bookingRows = [];
let slotId = 4100001;
let bookingId = 4500001;
let bookingSeq = 1;
// 未来 7 天可约时段（供门户/小程序展示与提交预约）
const futureSlots = [];
const todayMs = Date.parse('2026-12-27T00:00:00+08:00');
for (const v of venues) {
  for (let d = 0; d < 7; d++) {
    const dateMs = todayMs + d * DAY;
    for (let s = 1; s <= 6; s++) {
      const startHour = 8 + (s - 1) * 2;
      const slot = { id: slotId++, venue: v, date: dstr(dateMs), slotNo: `时段${pad(s, 2)}`, start: `${pad(startHour, 2)}:00`, end: `${pad(startHour + 2, 2)}:00`, status: '可约', created: NOW - 7 * DAY };
      futureSlots.push(slot);
    }
  }
}
// 历史预约 24000 条（每个预约对应一个历史时段）
const BOOKING_COUNT = 24000;
for (let i = 0; i < BOOKING_COUNT; i++) {
  const id = bookingId++;
  const v = pick(venues);
  const user = randomUser();
  const created = randomDate(START, NOW - 3 * DAY);
  const slotDateMs = created + int(1, 3) * DAY;
  const startHour = int(8, 20);
  const status = slotDateMs < todayMs - 2 * DAY
    ? weighted([['已完成', 84], ['已取消', 8], ['已爽约', 4], ['已驳回', 4]])
    : weighted([['已完成', 82], ['已取消', 8], ['已爽约', 4], ['已驳回', 3], ['已预约', 2], ['使用中', 1]]);
  const fee = v.basePrice;
  const deposit = v.deposit;
  const paid = fee + deposit > 0 ? (['已完成', '使用中', '已预约'].includes(status) ? (chance(0.97) ? 1 : 0) : (status === '已取消' && chance(0.5) ? 1 : 0)) : 1;
  const sId = slotId++;
  const slotNo = `H${pad(i, 6)}`;
  slotRows.push([sId, TENANT, v.id, dstr(slotDateMs), slotNo, `${pad(startHour, 2)}:00`, `${pad(startHour + 1, 2)}:00`, fee.toFixed(2), deposit.toFixed(2), '已占用', fmt(created - DAY), fmt(created)]);
  const checkin = ['已完成', '使用中'].includes(status) ? slotDateMs + startHour * 3600000 - int(5, 20) * 60000 : null;
  const leave = status === '已完成' ? slotDateMs + (startHour + 1) * 3600000 + int(0, 25) * 60000 : null;
  const overtime = status === '已完成' && chance(0.05) ? int(10, 40) : 0;
  const bookingNo = `BK${ymd(created)}${pad(bookingSeq++, 6)}`;
  bookingRows.push([id, TENANT, bookingNo, v.id, v.name, sId, dstr(slotDateMs), slotNo, `${pad(startHour, 2)}:00`, `${pad(startHour + 1, 2)}:00`, user.id, user.name, user.phone, user.type === '学生' ? '学生' : '教职工', pick(['羽毛球锻炼', '篮球比赛', '社团训练', '班级活动', '学术讲座', '小组讨论', '舞蹈排练']), int(1, 8), status, pad(int(0, 999999), 6), fee.toFixed(2), deposit.toFixed(2), paid, status === '已驳回' ? '时段冲突或信息不完整' : null, null, status === '已取消' ? '预约人临时有事取消' : null, checkin ? fmt(checkin) : null, leave ? fmt(leave) : null, overtime > 0 ? (overtime * 1.5).toFixed(2) : '0.00', overtime, fmt(created), fmt(Math.min(leave || checkin || created + 3600000, NOW)), 0]);
  const total = fee + deposit;
  if (total > 0 && paid) {
    const payStatus = status === '已取消' && chance(0.8) ? '已退款' : (chance(0.985) ? '已支付' : '待支付');
    const pay = addPayment('场馆预约', id, bookingNo, deposit > 0 ? '场地费及押金' : '场地费', user, total, payStatus, created);
    if (pay && payStatus === '已退款') addRefund(pay, total, '预约取消全额退款', created + int(1, 2) * DAY);
  }
  if (status === '已完成' && chance(0.32)) addEvaluation('场馆预约', id, bookingNo, user, (leave || slotDateMs) + int(1, 4) * DAY);
}
// 未来预约 24 条
const futureBookings = [];
const shuffled = futureSlots.slice().sort(() => rnd() - 0.5).slice(0, 24);
for (const slot of shuffled) {
  const id = bookingId++;
  const v = slot.venue;
  const user = randomUser();
  const created = NOW - int(1, 3) * DAY;
  const status = chance(0.5) ? '待审核' : '已预约';
  slot.status = status === '已预约' ? '已占用' : '可约';
  const fee = v.basePrice, deposit = v.deposit;
  const bookingNo = `BK${ymd(created)}${pad(bookingSeq++, 6)}`;
  bookingRows.push([id, TENANT, bookingNo, v.id, v.name, slot.id, slot.date, slot.slotNo, slot.start, slot.end, user.id, user.name, user.phone, user.type === '学生' ? '学生' : '教职工', pick(['羽毛球锻炼', '篮球比赛', '社团训练', '班级活动', '学术讲座']), int(1, 6), status, pad(int(0, 999999), 6), fee.toFixed(2), deposit.toFixed(2), 0, null, null, null, null, null, '0.00', 0, fmt(created), fmt(created), 0]);
  if (fee + deposit > 0) addPayment('场馆预约', id, bookingNo, deposit > 0 ? '场地费及押金' : '场地费', user, fee + deposit, '待支付', created);
}
for (const s of futureSlots) slotRows.push([s.id, TENANT, s.venue.id, s.date, s.slotNo, s.start, s.end, s.venue.basePrice.toFixed(2), s.venue.deposit.toFixed(2), s.status, fmt(s.created), fmt(NOW)]);
emit('biz_venue_slot', slotCols, slotRows);
emit('biz_venue_booking', bookingCols, bookingRows);
console.log(`venueBookings=${bookingRows.length}, slots=${slotRows.length}`);

// ==================== 活动与报名 ====================
const activityCols = ['id', 'tenant_id', 'activity_name', 'organizer_id', 'organizer_name', 'cover_image', 'location', 'start_time', 'end_time', 'signup_deadline', 'quota', 'need_review', 'fee', 'allow_companion', 'max_companion', 'signup_count', 'waitlist_count', 'checkin_mode', 'description', 'safety_plan_url', 'expected_people', 'status', 'reject_reason', 'cancel_reason', 'cancel_apply_reason', 'cancel_applicant_id', 'created_at', 'updated_at', 'deleted'];
const signupCols = ['id', 'tenant_id', 'activity_id', 'activity_name', 'signup_no', 'user_id', 'user_name', 'user_phone', 'student_no', 'companion_count', 'remark', 'status', 'waitlist_no', 'fee_paid', 'pay_status', 'checkin_time', 'review_reason', 'created_at', 'updated_at'];
const activityRows = [];
const signupRows = [];
let actId = 5000001;
let signupId = 5500001;
let signupSeq = 1;
const ACTIVITY_COUNT = 400;
const studentIdList = students.map((s) => s.id);
for (let i = 0; i < ACTIVITY_COUNT; i++) {
  const id = actId++;
  const organizer = pick(organizers);
  const startMs = chance(0.04) ? NOW + int(-10, 45) * DAY : randomDate(START + 10 * DAY, NOW - DAY);
  const endMs = startMs + int(2, 8) * 3600000;
  const deadline = startMs - int(1, 7) * DAY;
  let status;
  if (endMs < NOW) status = weighted([['已结束', 93], ['已取消', 5], ['已驳回', 2]]);
  else if (startMs > NOW) status = deadline < NOW ? '报名截止' : '报名中';
  else status = '进行中';
  const fee = chance(0.22) ? pick([10, 20, 30, 50]) : 0;
  const quota = int(30, 400);
  const needReview = chance(0.3) ? 1 : 0;
  const allowComp = chance(0.35) ? 1 : 0;
  const maxComp = allowComp ? int(1, 3) : 0;
  const name = `${startMs < NOW ? new Date(startMs).getUTCFullYear() : 2026}年${pick(ACTIVITY_BASES)}`;
  const location = pick([...BUILDINGS.slice(0, 6), ...venues.map((v) => v.name)]);
  const nSignups = status === '已结束' || status === '进行中' ? int(20, Math.min(110, quota)) : int(4, 18);
  const used = new Set();
  let paidCount = 0;
  for (let k = 0; k < nSignups; k++) {
    let sUser;
    do { sUser = studentsForBiz[int(0, studentsForBiz.length - 1)]; } while (used.has(sUser.id));
    used.add(sUser.id);
    const sId = signupId++;
    const created = Math.min(startMs - int(1, 14) * DAY + int(0, 10) * 3600000, deadline - 3600000);
    let sStatus;
    if (status === '已结束' || status === '进行中') sStatus = weighted([['已签到', 68], ['未签到', 18], ['已取消', 5], ['报名成功', 9]]);
    else sStatus = weighted([['报名成功', 82], ['待审核', needReview ? 10 : 0], ['已取消', 8]]);
    const paid = fee > 0 && chance(0.95) && (sStatus !== '已取消' || chance(0.4)) ? 1 : 0;
    const payStatus = fee > 0 ? (paid ? '已支付' : (sStatus === '已取消' ? '已退款' : '待支付')) : '未支付';
    const signupNo = `SU${ymd(created)}${pad(signupSeq++, 6)}`;
    const checkin = sStatus === '已签到' ? startMs + int(-20, 30) * 60000 : null;
    signupRows.push([sId, TENANT, id, name, signupNo, sUser.id, sUser.name, sUser.phone, sUser.studentNo || '', allowComp && chance(0.3) ? int(1, maxComp) : 0, chance(0.2) ? pick(['对活动很感兴趣', '想和同学一起参加', '希望增加名额']) : null, sStatus, null, paid, payStatus, checkin ? fmt(checkin) : null, sStatus === '待审核' ? null : null, fmt(created), fmt(Math.min(checkin || created + 3600000, NOW))]);
    if (fee > 0 && paid) {
      const pay = addPayment('活动报名', sId, signupNo, '活动费', sUser, fee, '已支付', created);
      if (pay && sStatus === '已取消' && chance(0.7)) { addRefund(pay, fee, '报名取消退费', created + DAY); payRowsSetRefund(pay); }
      paidCount++;
    }
    if (sStatus === '已签到' && chance(0.22)) addEvaluation('活动报名', sId, signupNo, sUser, endMs + int(1, 5) * DAY);
  }
  const signupCount = signupRows.filter((r) => r[2] === id && r[11] !== '已取消').length;
  const waitlist = chance(0.15) ? int(1, 18) : 0;
  activityRows.push([id, TENANT, name, organizer.id, organizer.name, '/img/activity.svg', location, fmt(startMs), fmt(endMs), fmt(deadline), quota, needReview, fee.toFixed(2), allowComp, maxComp, signupCount, waitlist, '扫码签到', pick(['活动内容丰富，欢迎全校师生积极参加。', '请提前 15 分钟到场签到，活动期间遵守现场秩序。', '名额有限，先到先得，报名后请按时参加。', '活动提供必要物资与指导，欢迎同学们踊跃报名。']), null, Math.max(signupCount + waitlist, quota), status, status === '已驳回' ? '活动方案不完整，请补充后重新提交' : null, status === '已取消' ? '因场地或天气原因取消' : null, null, null, fmt(deadline - int(5, 20) * DAY), fmt(Math.min(endMs + DAY, NOW)), 0]);
}
emit('biz_activity', activityCols, activityRows);
emit('biz_activity_signup', signupCols, signupRows);
console.log(`activities=${activityRows.length}, signups=${signupRows.length}`);

// ==================== 失物招领 ====================
const lostCols = ['id', 'tenant_id', 'item_type', 'item_name', 'category', 'lost_time', 'location', 'description', 'photos', 'contact_public', 'contact_phone', 'publisher_id', 'publisher_name', 'status', 'reject_reason', 'claim_by', 'claim_name', 'claim_time', 'close_reason', 'created_at', 'updated_at', 'deleted'];
const lostRows = [];
let lostId = 6000001;
for (let i = 0; i < 3000; i++) {
  const id = lostId++;
  const u = randomUser();
  const created = randomDate(START, NOW - DAY);
  const type = chance(0.55) ? '拾物' : '寻物';
  const name = pick(LOST_ITEMS);
  const cat = pick(LOST_CATS);
  const status = created > NOW - 30 * DAY ? weighted([['已发布', 62], ['已认领', 16], ['已关闭', 14], ['待审核', 4], ['已驳回', 4]]) : weighted([['已发布', 68], ['已认领', 18], ['已关闭', 14]]);
  const loc = pick([...BUILDINGS, '第一食堂', '第二食堂', '菜鸟驿站', '东门', '西门']);
  const claimer = pick(allBizer);
  const claimTime = status === '已认领' ? created + int(1, 10) * DAY : null;
  lostRows.push([id, TENANT, type, name, cat, pick(['今天上午 10 点左右', '昨天下午', '3 天前', '本周一中午', '上周五傍晚']), loc, type === '拾物' ? `在${loc}捡到${name}，已交至服务台，请失主携带有效证件认领。` : `在${loc}不慎丢失${name}，如有拾到请联系我，非常感谢！`, '[]', chance(0.6) ? 1 : 0, chance(0.6) ? u.phone : '', u.id, u.name, status, status === '已驳回' ? '描述信息不足，请补充物品特征' : null, status === '已认领' ? claimer.id : null, status === '已认领' ? claimer.name : null, claimTime ? fmt(claimTime) : null, status === '已关闭' ? pick(['物品已归还', '长时间无人认领已处理', '发布人申请关闭']) : null, fmt(created), fmt(claimTime || created + 3600000), 0]);
}
emit('biz_lost_item', lostCols, lostRows);

// ==================== 校园闲置 ====================
const fleaCols = ['id', 'tenant_id', 'title', 'category', 'condition_level', 'price', 'original_price', 'images', 'campus_name', 'trade_location', 'description', 'contact_public', 'contact_phone', 'publisher_id', 'publisher_name', 'status', 'reject_reason', 'off_reason', 'violation_count', 'view_count', 'created_at', 'updated_at', 'deleted'];
const fleaRows = [];
let fleaId = 6500001;
for (let i = 0; i < 6000; i++) {
  const id = fleaId++;
  const u = pick(students);
  const created = randomDate(START, NOW - DAY);
  const price = int(5, 1800);
  const status = created > NOW - 30 * DAY ? weighted([['已售出', 44], ['在售', 32], ['已下架', 14], ['待审核', 5], ['已驳回', 5]]) : weighted([['已售出', 52], ['在售', 24], ['已下架', 24]]);
  fleaRows.push([id, TENANT, pick(FLEA_TITLES), pick(FLEA_CATS), pick(FLEA_COND), price.toFixed(2), (price + int(10, 500)).toFixed(2), '[]', '主校区', pick(['第一食堂门口', '图书馆一楼', '第二学生公寓楼下', '体育馆东门', '菜鸟驿站旁']), pick(['自用闲置，成色不错，价格可小刀，校内当面交易。', '毕业整理宿舍，物品九成新，有需要的同学请联系。', '买来几乎没用过，包装齐全，支持当面验货。', '换新设备后闲置，功能一切正常。']), chance(0.7) ? 1 : 0, chance(0.7) ? u.phone : '', u.id, u.name, status, status === '已驳回' ? '图片或描述不符合闲置发布规范' : null, status === '已下架' ? '发布人自行下架或运营下架' : null, chance(0.05) ? 1 : 0, int(5, 2500), fmt(created), fmt(created + int(1, 20) * DAY), 0]);
}
emit('biz_flea_item', fleaCols, fleaRows);

// ==================== 跑腿代办 ====================
const errandCols = ['id', 'tenant_id', 'order_no', 'user_id', 'user_name', 'user_phone', 'pickup_campus', 'pickup_building', 'pickup_detail', 'delivery_campus', 'delivery_building', 'delivery_detail', 'item_desc', 'expect_time', 'errand_fee', 'remark', 'status', 'courier_id', 'courier_name', 'courier_phone', 'accept_time', 'pickup_time', 'pickup_photo', 'delivery_time', 'delivery_photo', 'confirm_time', 'auto_confirmed', 'cancel_reason', 'cancel_responsible', 'created_at', 'updated_at', 'deleted'];
const errandRows = [];
const settlementRows = [];
let errandId = 7000001;
let errandSeq = 1;
let settleId = 7500001;
for (let i = 0; i < 25000; i++) {
  const id = errandId++;
  const u = randomUser();
  const created = randomDate(START, NOW - DAY);
  const recent = created > NOW - 14 * DAY;
  const status = recent ? weighted([['已完成', 60], ['已送达', 8], ['已取件', 8], ['已接单', 8], ['待接单', 8], ['已取消', 8]]) : weighted([['已完成', 92], ['已取消', 8]]);
  const courier = pick(couriers);
  const fee = int(3, 20);
  const pickup = pick(BUILDINGS.slice(6, 14));
  let delivery = pick(BUILDINGS.slice(6, 14));
  if (delivery === pickup) delivery = BUILDINGS[0];
  const orderNo = `ER${ymd(created)}${pad(errandSeq++, 6)}`;
  const started = status !== '待接单' && status !== '已取消';
  const acceptTime = started ? created + int(3, 40) * 60000 : null;
  const pickupTime = ['已取件', '已送达', '已完成'].includes(status) ? acceptTime + int(10, 60) * 60000 : null;
  const deliveryTime = ['已送达', '已完成'].includes(status) ? pickupTime + int(10, 90) * 60000 : null;
  const confirmTime = status === '已完成' ? deliveryTime + int(1, 180) * 60000 : null;
  const cancelReason = status === '已取消' ? pick(['下单人不需要了', '超时无人接单', '信息填写有误']) : null;
  const cancelResp = status === '已取消' && pickupTime ? '接单员责任' : null;
  errandRows.push([id, TENANT, orderNo, u.id, u.name, u.phone, '主校区', pickup, `${int(1, 6)} 层 ${int(100, 620)} 室`, '主校区', delivery, `${int(1, 6)} 层 ${int(100, 620)} 室`, pick(ERRAND_ITEMS), fmt(created + int(30, 180) * 60000), fee.toFixed(2), chance(0.3) ? pick(['尽快送达，谢谢', '轻拿轻放', '到了打电话']) : null, status, started ? courier.id : null, started ? courier.name : null, started ? courier.phone : null, acceptTime ? fmt(acceptTime) : null, pickupTime ? fmt(pickupTime) : null, pickupTime ? '[]' : null, deliveryTime ? fmt(deliveryTime) : null, deliveryTime ? '[]' : null, confirmTime ? fmt(confirmTime) : null, 0, cancelReason, cancelResp, fmt(created), fmt(Math.min(confirmTime || deliveryTime || acceptTime || created + 3600000, NOW)), 0]);
  if (status === '已完成') {
    const rate = 0.1;
    const commission = Number((fee * rate).toFixed(2));
    settlementRows.push([settleId++, TENANT, id, orderNo, courier.id, courier.name, fee.toFixed(2), rate, commission.toFixed(2), (fee - commission).toFixed(2), '已结算', fmt(confirmTime + DAY), fmt(confirmTime + DAY), fmt(confirmTime + DAY)]);
    if (chance(0.6)) {
      const pay = addPayment('跑腿', id, orderNo, '跑腿费', u, fee, weighted([['已支付', 95], ['待支付', 5]]), created);
      if (pay && chance(0.01)) { addRefund(pay, fee, '订单取消退还跑腿费', created + 2 * DAY); payRowsSetRefund(pay); }
    }
    if (chance(0.3)) addEvaluation('跑腿', id, orderNo, u, confirmTime + int(1, 3) * DAY);
  }
}
emit('biz_errand_order', errandCols, errandRows);
emit('biz_errand_settlement', ['id', 'tenant_id', 'order_id', 'order_no', 'courier_id', 'courier_name', 'order_amount', 'commission_rate', 'commission_amount', 'courier_income', 'settle_status', 'settled_at', 'created_at', 'updated_at'], settlementRows);

// ==================== 意见反馈 ====================
const feedbackCols = ['id', 'tenant_id', 'feedback_no', 'query_code', 'feedback_type', 'involved_dept', 'content', 'photos', 'anonymous', 'contact_phone', 'contact_name', 'submitter_id', 'submitter_name', 'status', 'accepter_id', 'accepter_name', 'accept_time', 'assign_dept', 'assign_dept_id', 'assign_deadline', 'reply_content', 'reply_time', 'reply_by', 'revisit_satisfaction', 'revisit_content', 'revisit_time', 'revisit_by', 'close_reason', 'overdue_flag', 'escalate_flag', 'reminded', 'created_at', 'updated_at', 'deleted'];
const fbRows = [];
const fbLogCols = ['id', 'tenant_id', 'feedback_id', 'action', 'from_status', 'to_status', 'operator_id', 'operator_name', 'content', 'created_at'];
const fbLogRows = [];
let fbId = 8000001;
let fbLogId = 8500001;
let fbSeq = 1;
const QCODE = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
for (let i = 0; i < 2000; i++) {
  const id = fbId++;
  const u = randomUser();
  const created = randomDate(START, NOW - DAY);
  const type = pick(FEEDBACK_TYPES);
  const anonymous = chance(0.15) ? 1 : 0;
  const status = created > NOW - 30 * DAY ? weighted([['已关闭', 42], ['已回访', 26], ['已回复', 15], ['处理中', 9], ['待受理', 8]]) : weighted([['已关闭', 48], ['已回访', 30], ['已回复', 22]]);
  const fbNo = `FK${ymd(created)}${pad(fbSeq++, 6)}`;
  const qcode = Array.from({ length: 8 }, () => pick(QCODE.split(''))).join('');
  const dept = pick(DEPARTMENTS);
  const accepted = ['已回访', '已回复', '已关闭', '处理中'].includes(status);
  const replied = ['已回访', '已回复', '已关闭'].includes(status);
  const revisited = ['已回访', '已关闭'].includes(status);
  const accepter = pick([...operators, ...staffList]);
  const acceptTime = accepted ? created + int(30, 600) * 60000 : null;
  const replyTime = replied ? acceptTime + int(2, 40) * 3600000 : null;
  const revisitTime = revisited ? replyTime + int(1, 6) * DAY : null;
  const updated = revisitTime || replyTime || acceptTime || created + 3600000;
  fbRows.push([id, TENANT, fbNo, qcode, type, dept, pick(FEEDBACK_CONTENT), '[]', anonymous, anonymous ? '' : u.phone, anonymous ? '匿名用户' : u.name, anonymous ? null : u.id, anonymous ? '匿名用户' : u.name, status, accepted ? accepter.id : null, accepted ? accepter.name : null, acceptTime ? fmt(acceptTime) : null, accepted ? dept : null, null, accepted ? fmt(acceptTime + 2 * DAY) : null, replied ? pick(REPLY_CONTENT) : null, replyTime ? fmt(replyTime) : null, replied ? accepter.name : null, revisited ? pick(['满意', '基本满意', '满意', '不满意']) : '', revisited ? pick(['反馈人表示问题已解决，对处理结果满意。', '已电话回访，反馈人认可处理结果。', '回访时反馈人希望进一步优化。']) : null, revisitTime ? fmt(revisitTime) : null, revisited ? accepter.name : null, status === '已关闭' ? pick(['已回复并回访，问题已解决', '重复反馈合并处理', '反馈人无进一步诉求']) : null, status === '待受理' && created < NOW - DAY ? 1 : 0, status === '处理中' && created < NOW - 3 * DAY ? 1 : 0, 0, fmt(created), fmt(Math.min(updated, NOW)), 0]);
  const logs = [['提交反馈', '', '待受理', anonymous ? { id: null, name: '匿名用户' } : u, '提交反馈', created]];
  let cur = '待受理';
  if (accepted) { logs.push(['受理', cur, '处理中', accepter, `已受理并分派至${dept}`, acceptTime]); cur = '处理中'; }
  if (replied) { logs.push(['回复', cur, '已回复', accepter, '已回复反馈人', replyTime]); cur = '已回复'; }
  if (revisited) { logs.push(['回访', cur, '已回访', accepter, '已完成回访', revisitTime]); cur = '已回访'; }
  if (status === '已关闭') { logs.push(['关闭', cur, '已关闭', accepter, '问题已解决，关闭反馈单', updated]); }
  for (const [action, from, to, op, content, t] of logs) fbLogRows.push([fbLogId++, TENANT, id, action, from, to, op.id, op.name, content, fmt(Math.min(t, NOW))]);
}
emit('biz_feedback_order', feedbackCols, fbRows);
emit('biz_feedback_log', fbLogCols, fbLogRows);

// ==================== 缴费单 / 退款 / 评价 ====================
const paymentCols = ['id', 'tenant_id', 'payment_no', 'biz_type', 'biz_id', 'biz_no', 'fee_type', 'user_id', 'user_name', 'amount', 'paid_amount', 'refund_amount', 'payment_method', 'status', 'transaction_no', 'paid_at', 'refunded_at', 'expire_at', 'close_reason', 'created_at', 'updated_at', 'deleted'];
emit('biz_payment_order', paymentCols, paymentRows);
emit('biz_payment_refund', ['id', 'tenant_id', 'refund_no', 'payment_id', 'payment_no', 'user_id', 'amount', 'reason', 'status', 'apply_by', 'approve_by', 'approve_time', 'executed_at', 'fail_reason', 'transaction_no', 'created_at', 'updated_at'], refundRows);
emit('biz_evaluation', ['id', 'tenant_id', 'biz_type', 'biz_id', 'biz_no', 'evaluator_id', 'evaluator_name', 'score', 'satisfaction', 'tags', 'content', 'anonymous', 'status', 'hide_reason', 'hidden_by', 'hidden_at', 'created_at', 'updated_at'], evalRows);
console.log(`payments=${paymentRows.length}, refunds=${refundRows.length}, evaluations=${evalRows.length}`);

// ==================== CMS 内容 / 通知公告 ====================
const CMS_TITLES = ['关于做好期末校园服务保障工作的通知', '我校举办校园文化艺术节系列活动', '图书馆新增自习座位并延长开放时间', '校园综合服务平台上线新功能', '关于开展冬季校园安全大检查的通知', '学生社团招新活动圆满结束', '我校学子在省级程序设计竞赛中获奖', '后勤保障部开展服务技能培训', '校园场馆预约规则调整说明', '关于开展校园闲置物品流转活动的倡议', '寒假前后食堂营业时间安排', '校园网络升级维护通知', '志愿服务月活动启动', '心理健康教育月系列活动预告', '校园招聘双选会邀请函', '实验室安全知识竞赛报名通知', '学校召开新学期工作会议', '关于评选校园服务之星的通知', '校园读书月活动方案', '体育馆闭馆维护通知'];
const contentRows = [];
let contentId = 11000001;
const cats = [6, 7, 8, 9, 10];
for (let i = 0; i < 800; i++) {
  const id = contentId++;
  const created = randomDate(START, NOW - DAY);
  const status = weighted([['已发布', 91], ['草稿', 4], ['已下线', 3], ['待审核', 2]]);
  const title = `${pick(CMS_TITLES)}（${new Date(created + 8 * 3600000).getUTCFullYear()}年第${int(1, 20)}期）`;
  const published = status === '已发布' || status === '已下线' ? created + int(1, 48) * 3600000 : null;
  contentRows.push([id, TENANT, pick(cats), title, `哈尔滨信息工程学院校园服务相关通知：${title.replace(/（.*?）/g, '')}，请全校师生关注。`, pick(['/img/banner.svg', '/img/activity.svg', '/img/venue.svg']), `<p>${title}</p><p>为切实做好校园服务保障工作，现将有关事项通知如下：请各单位高度重视，认真落实；请广大师生及时关注平台通知，合理安排时间。</p><p>哈尔滨信息工程学院</p>`, '党委宣传部', '学校发布', chance(0.1) ? 1 : 0, status, published ? fmt(published) : null, status === '已下线' ? fmt(created + int(30, 120) * DAY) : null, null, 0, status === '已发布' ? int(10, 5000) : 0, '', '', '', null, 2, 2, fmt(created), fmt(Math.min(created + int(1, 10) * DAY, NOW)), 0]);
}
emit('cms_content', ['id', 'tenant_id', 'category_id', 'title', 'summary', 'cover_image', 'content', 'author', 'source', 'top_flag', 'status', 'published_at', 'offline_at', 'scheduled_at', 'sort_no', 'view_count', 'seo_title', 'seo_keywords', 'seo_description', 'reject_reason', 'created_by', 'updated_by', 'created_at', 'updated_at', 'deleted'], contentRows);

const NOTICE_TITLES = ['关于校园综合服务平台试运行的通知', '关于调整场馆开放时间的通知', '关于开展校园环境整治的通知', '关于做好假期值班工作的通知', '关于校园卡系统升级的通知', '关于举办校园文化节的通知', '关于冬季供暖工作的通知', '关于校园交通管制的通知', '关于评选优秀学生干部的通知', '关于开展安全教育的通知'];
const noticeRows = [];
let noticeId = 12000001;
for (let i = 0; i < 400; i++) {
  const created = randomDate(START, NOW - DAY);
  const status = chance(0.93) ? '已发布' : '草稿';
  noticeRows.push([noticeId++, TENANT, `${pick(NOTICE_TITLES)}（${new Date(created).getUTCFullYear()}年第${int(1, 30)}号）`, '请各单位按照通知要求做好相关工作，及时传达至全体师生。', '全校', status, status === '已发布' ? fmt(created) : null, fmt(created), fmt(created), 0]);
}
emit('sys_notice', ['id', 'tenant_id', 'title', 'content', 'notice_scope', 'status', 'publish_at', 'created_at', 'updated_at', 'deleted'], noticeRows);

// ==================== 站内消息 / 审计 / 登录 / 任务日志 ====================
const msgRows = [];
let msgId = 13000001;
const msgReceivers = [2, ...operators.slice(0, 3).map((o) => o.id), ...leaders.map((l) => l.id)];
for (let i = 0; i < 10000; i++) {
  const created = randomDate(NOW - 2 * 365 * DAY, NOW - 3600000);
  msgRows.push([msgId++, TENANT, pick(msgReceivers), pick(['报修超时提醒', '场馆预约待审核', '活动报名待审核', '意见反馈待受理', '跑腿订单已送达', '门户新留言']), '请及时登录校园综合服务平台处理相关待办事项。', '站内信', pick(['repair-timeout', 'venue-review', 'activity-review', 'feedback-accepted', 'errand-progress', 'portal-lead']), `BIZ${int(100000, 999999)}`, chance(0.75) ? 1 : 0, 0, '已发送', null, fmt(created), fmt(created)]);
}
emit('sys_message', ['id', 'tenant_id', 'receiver_id', 'title', 'content', 'channel', 'node_code', 'biz_no', 'read_flag', 'retry_count', 'send_status', 'fail_reason', 'created_at', 'updated_at'], msgRows);

const auditRows = [];
let auditId = 14000001;
const AUDIT_MODULES = [['报修服务', '派单'], ['报修服务', '验收通过'], ['场馆预约', '审核预约'], ['场馆预约', '场馆核销'], ['活动报名', '审核活动'], ['失物招领', '审核启事'], ['校园闲置', '审核闲置'], ['意见反馈', '回复反馈'], ['门户管理', '发布内容'], ['系统配置', '保存参数'], ['用户管理', '新增账号'], ['账号安全', '修改密码']];
const auditOps = [2, ...operators.map((o) => o.id), ...staffList.slice(0, 20).map((s) => s.id)];
for (let i = 0; i < 20000; i++) {
  const created = randomDate(START, NOW - 3600000);
  const [mod, act] = pick(AUDIT_MODULES);
  const opId = pick(auditOps);
  const op = opId === 2 ? { id: 2, name: '学校管理员' } : (userById.get(opId) || { id: 2, name: '学校管理员' });
  auditRows.push([auditId++, TENANT, op.id, op.name, mod, act, pick(['报修单', '预约单', '活动', '启事', '闲置物品', '反馈单', '内容', '参数', '账号']), String(int(1, 9999)), chance(0.4) ? pick(['待处理', '待审核', '草稿', '待跟进']) : null, pick(['已完成', '已发布', '已回复', '已更新', '已保存']), randIp(), '成功', fmt(created)]);
}
emit('sys_audit_log', ['id', 'tenant_id', 'operator_id', 'operator_name', 'module', 'action', 'target', 'target_id', 'before_value', 'after_value', 'ip', 'result', 'created_at'], auditRows);

const loginRows = [];
let loginId = 15000001;
const loginUsers = [2, ...operators.map((o) => o.id), ...teachers.slice(0, 80).map((t) => t.id), ...students.slice(0, 150).map((s) => s.id)];
const uaPool = ['Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/120.0 Safari/537.36', 'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148', 'Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36', 'Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 Safari/605.1.15'];
for (let i = 0; i < 20000; i++) {
  const created = randomDate(START, NOW - 3600000);
  const uId = pick(loginUsers);
  const u = uId === 2 ? { id: 2, username: 'admin' } : (allUsers.find((x) => x.id === uId) || { id: 2, username: 'admin' });
  const success = chance(0.94) ? 1 : 0;
  loginRows.push([loginId++, TENANT, u.id, u.username, pick(['账号密码', '账号密码', '账号密码', '小程序']), randIp(), pick(uaPool), success, success ? null : '账号或密码错误', null, 0, fmt(created)]);
}
emit('sys_login_log', ['id', 'tenant_id', 'user_id', 'username', 'login_type', 'ip', 'user_agent', 'success', 'fail_reason', 'token_key', 'online', 'created_at'], loginRows);

const jobRows = [];
let jobId = 16000001;
const JOBS = [['报修超时扫描', '报修服务'], ['场馆核销爽约扫描', '场馆预约'], ['活动结束扫描', '活动报名'], ['跑腿自动完成', '跑腿代办'], ['反馈超时升级', '意见反馈'], ['缴费单关闭', '评价缴费'], ['门户定时发布', '门户内容'], ['异步导出执行', '导出任务'], ['学校到期提醒', '平台任务'], ['逾期账单联动欠费', '平台任务']];
const jobStartDay = NOW - 365 * DAY;
for (let d = 0; d < 365; d++) {
  for (const [name, group] of JOBS) {
    const started = jobStartDay + d * DAY + int(1, 5) * 3600000 + int(0, 50) * 60000;
    const dur = int(20, 1800);
    const fail = chance(0.02);
    jobRows.push([jobId++, TENANT, name, group, fail ? '失败' : '成功', fmt(started), fmt(started + dur), dur, fail ? '执行中断' : `处理 ${int(0, 80)} 条`, fail ? pick(['数据库连接超时', '第三方接口异常', '单校处理失败已跳过']) : null, fmt(started)]);
  }
}
emit('sys_job_log', ['id', 'tenant_id', 'job_name', 'job_group', 'status', 'started_at', 'finished_at', 'duration_ms', 'detail', 'fail_reason', 'created_at'], jobRows);

// ==================== 平台账单（5 年）与配额用量 ====================
const billRows = [];
let billId = 9001;
for (let y = 2022; y <= 2026; y++) {
  for (let m = 1; m <= 12; m++) {
    if (y === 2026 && m > 12) continue;
    const period = `${y}-${pad(m, 2)}`;
    const created = Date.parse(`${period}-01T09:00:00+08:00`);
    if (created > NOW) continue;
    const isLast = y === 2026 && m === 12;
    const paid = isLast ? '待支付' : '已支付';
    let paidAt = null;
    if (paid === '已支付') paidAt = fmt((y === 2026 && m === 11) ? Date.parse('2026-12-05T10:00:00+08:00') : created + int(1, 5) * DAY);
    const due = isLast ? '2027-01-15' : `${y}-${pad(m, 2)}-15`;
    billRows.push([billId++, TENANT, `PB${period.replace('-', '')}0001`, period, '旗舰版年费（按月分摊）', 1, '4150.00', paid, paidAt, due, fmt(created), fmt(created)]);
  }
}
emit('platform_bill', ['id', 'tenant_id', 'bill_no', 'bill_period', 'billing_item', 'quantity', 'amount', 'status', 'paid_at', 'due_date', 'created_at', 'updated_at'], billRows);
emit('platform_tenant_quota_usage', ['id', 'tenant_id', 'used_seats', 'used_miniapp', 'used_storage_mb', 'used_sms', 'used_api', 'stat_date', 'created_at', 'updated_at'], [[1, TENANT, 9802, 1, 262144, 18560, 3860000, '2026-12-27', fmt(NOW), fmt(NOW)]]);

w('SET UNIQUE_CHECKS=1;\nSET FOREIGN_KEY_CHECKS=1;\n');
fs.closeSync(fd);
console.log(`DONE -> ${OUT} (${(fs.statSync(OUT).size / 1024 / 1024).toFixed(1)} MB)`);
