# 校园综合服务平台 · uni-app 小程序（`miniapp/`）

Vue 3 版 uni-app 源码工程，面向微信小程序（`mp-weixin`），提供学生 / 教职工 / 访客七类服务入口与 10 个角色的工作台骨架。

## 目录

- `pages.json` / `manifest.json`：页面路由、tabBar（首页 / 单据 / 消息 / 我的）与小程序配置（AppID 留空，发布前填写）。
- `utils/config.js`：接口基址与 **10 个角色工作台配置**（`ROLE_WORKBENCH`：学生、教职工、校外访客、维修师傅、后勤管理员、场馆管理员、活动主办方、跑腿接单员、平台运营、学校领导、学校管理员）。
- `utils/request.js`：统一请求封装（Bearer 令牌、401 跳转登录、业务错误提示）。
- `utils/upload.js`：图片压缩后逐张上传（≤ 1MB/张，单张失败可重试）。
- `utils/draft.js`：表单草稿本地暂存（断网保留，提交成功后清除）。
- `pages/login`：选学校 + 账号 + 密码 + 图形验证码（学校下拉只列试用 / 正常 / 欠费学校）；首登强制改密时提示到电脑端修改；微信一键登录为占位。
- `pages/index`：按角色展示七类服务入口或工作台入口 + 校园公告。
- `pages/workbench`：待办概览与维修 / 场馆 / 活动 / 跑腿 / 反馈 / 失物 / 闲置工作列表（接单、到场、完工、待料、审核、核销、取件、送达拍照上传）。
- `pages/orders`：我的报修 / 场馆 / 活动 / 跑腿单据。
- `pages/messages`：站内消息（未读数、单条已读、全部已读）与校园公告。
- `pages/mine`：个人信息、工作台入口、扫码入口、海报占位、退出登录。
- `pages/repair/create`、`pages/feedback/create`：表单校验 + 草稿暂存 + 图片上传。
- `pages/venue`：场馆列表、未来 7 天时段网格、提交预约。
- `pages/activity`：活动列表与报名。
- `pages/lost`：失物招领启事列表与发布。
- `pages/flea`：校园闲置列表。
- `pages/errand`：跑腿大厅抢单、发布跑腿、确认完成 / 取消。
- `pages/scan`：扫码核销与活动签到（解析 `campus://venue-booking/{id}?code=`、`campus://activity-signup/{id}?code=`、`campus://activity-checkin/{id}`）。

## 运行与发布

1. 使用 HBuilderX 导入本目录（或按 uni-app CLI 安装依赖后执行 `npm run dev:mp-weixin`）。
2. 在 `manifest.json` 的 `mp-weixin.appid` 填写学校小程序 AppID；在 `utils/config.js` 确认 `BASE_URL`（生产为 `https://admin.quantaida.cloud/api`）。
3. 微信公众平台配置 request 合法域名 `https://admin.quantaida.cloud`；订阅消息模板与微信支付商户号在电脑端「系统配置 → 消息配置」中启用。
4. 订阅消息节点：派单、接单、完工、审核结果、报名结果、跑腿进度、反馈回复（后端未配置真实通道时自动降级为日志 + 站内信）。

> 说明：本工程为小程序端源码与接口对接骨架；微信登录 UnionID 关联、微信支付下单 / 回调 / 主动查单、订阅消息发送需在填写 AppID / AppSecret / 商户号后联调，本次未在微信开发者工具中实测。
