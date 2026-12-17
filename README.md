# NovelAI 客户端（Flutter v1 实机测试版）

Xie 自研 NovelAI 第三方客户端。浅色苹果风、全蓝无绿色、实用优先。

## v1 包含
- 创作页：顶部胶囊（模型 / V5 额度 / Anlas）、底部操作台、左下流体功能入口、种子锁定、历史圆点
- 设置内录入 NovelAI Persistent API Token（flutter_secure_storage 本机安全存储，不进源码）
- 真实生成：image.novelai.net，V5 Full / V4.5 Full，Steps 23 / CFG 5 / Euler Ancestral 默认
- 订阅查询：Anlas、V5 常规剩余额度 + 额外额度
- 提示词抽屉：正面 / 负面 / 角色 / 参数，原文编辑 + 权重高亮，悬浮预览窗
- 智能补全：内置精简词库（中文 / 拼音 / 首字母 / 英文），分类筛选，逗号空段不弹
- 生成图本地保存、历史切换、画廊（全部 / 收藏）、详情复用提示词

## v1 占位（后续阶段）
- 超分引擎（RealSR jniLibs）、灵感图库 Danbooru/Gelbooru、图生图、精确参考、局部重绘
- 完整词库 / 法典下载更新、历史统计完整版

## 构建
GitHub Actions：workflow 生成 Android 脚手架后注入本仓库 lib/ 与 pubspec.yaml，
`flutter build apk --release`（debug 签名，可直接安装实机测试）。
