# ADR-003：门户服务端渲染 + 独立 Bootstrap 5 主题；后台 SPA 双入口共用一份构建

- 状态：已采纳
- 日期：2026-12-27
- 相关：PRO §9 / §12.3 门户与 CMS、§14 技术约束、CLAUDE.md 硬规矩 10

## 背景

门户（`www.quantaida.cloud` 与各校 `{学校}.quantaida.cloud`）主要面向访客、校友与师生浏览，需要 SEO 友好（每页独立 title / description / canonical / OG、`sitemap.xml`、`robots.txt`）、首屏快（LCP < 2.5s）、移动端 375px 无横向滚动，且内容全部可在学校后台 CMS 中配置。管理后台（平台端 + 学校端）是登录后的高交互应用，需要组件库、图表、富文本与表单校验。

## 决策

1. **门户独立栈**：门户由后端 `PortalController` 使用 Thymeleaf 3.1 服务端渲染（模板在 `backend/src/main/resources/templates/portal/`，`layout.html` / `index.html` / 列表 / 详情 / 单页 / 留言 / 搜索 / 暂停 / 404 共 16 个模板），静态资源在 `portal/`（本地 Bootstrap 5.3.3、`theme.css` 覆盖 `--bs-primary` 等变量、`portal.js` 原生交互），**不复用后台 layout 与组件库、不引入 Node 运行时**。
2. **门户缓存**：`portal:{host}:{path}` Redis 缓存（默认 30 秒，`campus.portal-cache-seconds` 可配）；CMS 发布、下线、保存栏目 / 轮播 / SEO / 菜单时 `evictTenant(tenantId)` 清缓存；平台与学校站点按 Host 区分，缓存不串站；停用 / 到期学校直接渲染暂停页不缓存。
3. **CMS 与只读**：门户只读业务数据（场馆 / 活动 / 失物 / 公告由后台维护），唯一写入口是在线留言（`/message` 原生表单或 `/api/public/leads` AJAX，验证码 + 60 秒限频），生成线索并同步为意见反馈单；所有可改文案走 CMS 单页 / 栏目 / 内容 / 轮播 / SEO，不写死。
4. **富文本双重清洗**：CMS 内容入库前与门户输出前均经 `PortalXssCleaner.clean` 白名单清洗（仅保留排版类标签与安全属性，`a` 强制 `rel="noopener nofollow"`，仅允许 http/https/mailto/tel 协议），统计代码只接受 https 白名单来源。
5. **后台 SPA 双入口一份构建**：`frontend/` 使用 Vue 3 + TypeScript + Vite + Naive UI + Pinia + vue-router + ECharts + WangEditor 5（`vite.config.ts` 中 `@` 别名指向 `src`）；平台端路由 `/platform/*` 与学校端 `/tenant/*` 在**同一份构建产物**内由前端路由与后端权限码双重隔离（路由守卫 + 401/403 拦截 + 只读模式禁用写操作）。nginx 将 `/tenant/` 与 `/platform/` 的 history 回退都指向 `/opt/campus/frontend/index.html`，接口 `/api/` 反代到 `127.0.0.1:8080`。
6. **视觉 token 同源不同落法**：后台用 Naive UI `themeOverrides` + CSS 变量，门户用 Bootstrap CSS 变量覆盖，取值全部来自 `docs/design/DESIGN.md`。

## 后果

- 正面：门户 SEO 与首屏性能由服务端渲染天然保证，不依赖前端 JS 执行；模板与静态资源随单 jar 与 `portal/` 部署，无需 Node 运行时；后台登录页、布局、表格、图表、富文本均可深度定制；平台端深色侧边栏与学校端浅色侧边栏视觉可区分，学校登录页选中学校后品牌色随 `--brand` 切换。
- 负面：门户模板修改需重新打包 jar；SPA 两份入口共用产物需要前端路由守卫与后端权限共同保证隔离（已实现：非平台账号访问 `/platform/*` 重定向，平台账号未进入只读时访问 `/tenant/*` 重定向，只读令牌写接口 403）。
- 构建验证：`npm.cmd run build` 已在本地产出 `frontend/dist`（index.html + assets/）。
