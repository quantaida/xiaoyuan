# ADR-001：模块化单体、单 jar 交付

- 状态：已采纳
- 日期：2026-12-27
- 相关：PRO §7 技术约束、CLAUDE.md 硬规矩 1–2

## 背景

平台面向多所高校（多租户 SaaS），业务覆盖报修、场馆、活动、失物、闲置、跑腿、反馈、缴费与门户 CMS，同时要交付平台端、学校端、门户与小程序四类终端。学校机房与宝塔云主机的运维能力有限，要求部署步骤尽可能少、可回滚、可备份。

## 决策

采用 **模块化单体**：`backend/` 为唯一后端工程，`backend/pom.xml` 单模块（无 `<modules>`）、`packaging=jar`、`finalName=quantaida-campus-service`，只产出一个可执行 jar。代码按 `common / framework / infra / module` 分包分层，业务按模块（repair、venue、activity、lost、flea、errand、feedback、settlement、portal、system、tenant）组织，模块间通过 Service 接口调用；门户 Thymeleaf 模板随 jar 一起发布。前端 SPA、uni-app 小程序、门户静态资源是独立静态产物，由 nginx 与 jar 提供。

## 后果

- 正面：部署 = 一个 jar + nginx + MySQL + Redis +（可选）MinIO；事务可跨模块保持一致（如报修完工同时生成缴费单、反馈回复同时写站内信）；排查链路简单；无跨进程分布式事务。
- 负面：无法按模块独立扩容，单进程故障影响全部模块；模块边界依赖代码评审约束而非物理隔离。
- 缓解：定时任务按租户分片、单租户失败隔离；导出大结果集走异步任务；未来如需拆分，可按模块包边界演进为服务而无需重写业务逻辑（已按领域分模块）。
