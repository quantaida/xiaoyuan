# 校园综合服务平台 · 哈尔滨信息工程学院

面向高校的多租户校园综合服务平台：把报修、场馆预约、活动报名、失物招领、校园闲置、跑腿代办、意见反馈与评价缴费收敛为 **一个师生入口 + 一个后勤/学工工作台 + 一个学校门户**，并配套平台运营端、门户 CMS 与 uni-app 小程序。

- 后端：Java 17 + Spring Boot 3 + MyBatis-Plus + MySQL 8 + Redis + Thymeleaf（单 jar，门户模板随 jar 发布）
- 管理端：Vue 3 + TypeScript + Vite + Naive UI + Pinia + vue-router + ECharts + WangEditor 5
- 门户：Bootstrap 5.3.3 + 服务端渲染（独立主题，不引入 Node 运行时）
- 小程序：uni-app（Vue 3）
- 部署：宝塔 + nginx（仅 IPv4）+ systemd + MySQL + Redis + 可选 MinIO；不提供容器镜像构建文件

## 目录结构

```
backend/    Spring Boot 单 jar（common / framework / infra / module 包分层）
frontend/   平台运营端 + 学校后台（同一份 SPA，/platform/* 与 /tenant/* 路由隔离）
portal/     门户静态资源（Bootstrap、主题 CSS、交互脚本、本地 SVG）
miniapp/    uni-app 小程序（14 个页面、10 角色工作台配置）
deploy/     nginx、systemd、init.sql、备份、凭证闸门、部署手册
docs/       设计规范、接口说明、ADR、串测记录、演示数据生成器
```

## 快速开始

### 1. 数据库与缓存

```bash
# MySQL 8（utf8mb4）；执行建库、建表与平台/示范学校种子
mysql --default-character-set=utf8mb4 -h127.0.0.1 -u root -p < deploy/init.sql

# Redis（默认 127.0.0.1:6379）
redis-server
```

初始账号见 `PRO.md` 第 8 章与 `deploy/init.sql` 注释；首次登录强制改密，页面、接口、日志、报表、导出均不回显口令。

### 2. 启动后端

```bash
cd backend
mvn -q clean package
java -jar target/quantaida-campus-service.jar
# 可用环境变量覆盖：DB_HOST / DB_PORT / DB_NAME / DB_USERNAME / DB_PASSWORD / REDIS_HOST / REDIS_PORT / SERVER_PORT
```

启动后：

- 门户：<http://127.0.0.1:8080/>
- 学校后台：<http://127.0.0.1:8080/tenant/login>（生产由 nginx 提供 SPA，见 `deploy/nginx.conf`）
- 平台运营端：<http://127.0.0.1:8080/platform/login>

### 3. 构建管理端

```bash
cd frontend
npm install
npm run build        # 产物 frontend/dist
npm run dev          # 本地开发，/api 代理到 127.0.0.1:8080
```

生产环境将 `frontend/dist` 上传到 `/opt/campus/frontend`，由 nginx 将 `/tenant/`、`/platform/` 回退到同一 `index.html`，并反代 `/api/`。

### 4. 小程序

使用 HBuilderX 导入 `miniapp/`，填写 `manifest.json` 中的微信小程序 AppID，并在 `utils/config.js` 确认 `BASE_URL`。详见 `miniapp/README.md`。

### 5. 部署

见 `deploy/部署手册.md`：建站 → 导入数据库 → 上传 jar 与前端产物 → systemd 启动 → nginx/HTTPS → 定时备份 → 凭证闸门。

```bash
# 上线前必须通过
powershell -ExecutionPolicy Bypass -File deploy\check-credentials.ps1
# Linux
bash deploy/check-credentials.sh
```

## 演示数据

`docs/demo-data/generate-demo-data.mjs` 可为 tenant_id=1 生成最近 5 年、9802 名师生规模的演示数据（45,000 报修单、24,000 场馆预约、400 场活动、25,000 跑腿订单、约 5 万笔缴费、约 3.3 万条评价等）。

```bash
node docs/demo-data/generate-demo-data.mjs D:/campus-demo/demo-data.sql
mysql --default-character-set=utf8mb4 --max_allowed_packet=256M \
  -h127.0.0.1 -u root -p quantaida_campus < D:/campus-demo/demo-data.sql
```

详见 `docs/demo-data/README.md`。生成 SQL 文件较大，已在 `.gitignore` 中排除，不入库。

## 文档

- `PRO.md`：需求与业务规则唯一出处
- `tasks.md` / `checklist.md`：任务映射与上线验收清单（仅验证通过的条目打钩）
- `CLAUDE.md`：项目编码硬规矩
- `docs/design/DESIGN.md`：视觉设计规范（九段）
- `docs/design/preview.html`：设计规范可视化预览
- `docs/接口说明.md`：接口约定与各模块 API
- `docs/adr/`：3 条架构决策记录
- `docs/串测记录.md`：构建、启动、接口、门户与浏览器冒烟记录
- `deploy/部署手册.md`：宝塔部署、证书、备份与恢复
