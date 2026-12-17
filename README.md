# NovelAI 客户端（Flutter 实机测试版）

Xie 自研 NovelAI 第三方客户端。浅色苹果风、全蓝无绿色、实用优先。

## v0.2.0 包含
- 创作页：顶部胶囊（模型 / V5 额度 / Anlas）、底部操作台、左下流体功能入口、种子锁定、历史圆点
- 设置内录入 NovelAI Persistent API Token（flutter_secure_storage 本机安全存储，不进源码）
- 真实生成：image.novelai.net，V5 Full / V4.5 Full，Steps 23 / CFG 5 / Euler Ancestral 默认
- 图生图：相册/画廊选参考图，强度/噪声，Anlas 费用预览，结果带图生图标记
- 精确参考：V5 四类型（角色/风格/角色与风格/服装）、强度 0-5、优先同款服装、每张 5 Anlas、上限 8；V4.5 强度 0-1 + 保真度
- 灵感图库：Danbooru/Gelbooru 全屏浏览、tag 搜索补全、分级筛选、详情标签分组+中文翻译、复制提示词（元数据默认不复制）、一键生图、发送图生图/精确参考；设置里双账号登录与收藏云同步（失败本地排队）
- 智能补全：内置精简词库开箱可用；设置下载 ffdkj 完整对照表 tag.sqlite（约 25MB，每日更新，ETag 检查更新）后查 SQLite
- 历史统计：本地记录每次生成，7/30/全部、趋势柱状、模型/功能分布
- 订阅查询：Anlas、V5 常规剩余额度 + 额外额度；生成图本地保存、画廊、详情复用

## 占位（后续阶段）
- 超分引擎（RealSR jniLibs）、局部重绘、法典（版权限制，用户自行下载）

## 构建
GitHub Actions：workflow 生成 Android 脚手架后注入本仓库 lib/ 与 pubspec.yaml，
`flutter build apk --release`（debug 签名，可直接安装实机测试）。
