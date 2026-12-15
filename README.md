# PixivRadar v2.0.0 (Android Studio 源码工程)

基于 PixivRadar v1.4.2 完整重构并升级算法的 **NovelAI 画师探索客户端**（Kotlin + Jetpack Compose + Material 3 + Room）。

## v2.0.0 核心升级亮点

### 1. 彻底解决「重复率高 / 已看已关注反复出现」
- **同步写库消除竞态**：在点击「换一批」或「跳过」时，先同步写入 Room `artist_states`（使用安全 `recordSeenSafe` 避免覆盖 `muted` 状态），再执行新一轮召回。
- **分页游标持久化 (`seed_cursors`)**：`getUserRelated`、`getUserFollowing`、`getRelatedIllusts` 不再硬编码只拉第 1 页；每个种子自动推进 `nextUrl` 并持久化到 Room，彻底告别刷来刷去都是同一批人。
- **实时关注过滤 + 可选零重复策略**：支持严格零重复（默认）或 30/90 天软解禁，并同时检查 Pixiv 接口实时返回的 `isFollowed` 标记与本地关注表。

### 2. 突破 1-Hop 茧房：2-Hop 跳板扩散 + Bandit 升级
- **2-Hop 多跳前沿 (`hop_frontier`)**：自动将本轮发现的优质未关注画师沉淀为 2-Hop 跳板种子，并在 1-Hop 关联圈枯竭时自动向外扩散；也可在任意画师卡片或详情页点击 **「2-Hop深挖」** 固定为当前种子。
- **Sliding-Window Thompson Sampling + MMR 多样性重排**：种子冷却期从 60 秒升级为 24 小时，探索噪声动态调节，并引入基于标签 Jaccard 相似度的 MMR 重排，避免整屏画风雷同。

### 3. NovelAI 深度工作流
- **Danbooru 逆向发现模式（免 Pixiv 登录可用）**：直接按 Danbooru 图量区间（`50~300 图小众稳出` / `300~1000 图` / `1000+ 图`）与可选画风词筛选 100% NAI 可用画师。
- **NAI 可用性前置预检**：在雷达卡片上直接标注 `NAI稳出 · xxx图`（≥50 图）或 `图量偏少`，支持一键开启 **「仅看NAI稳出」**。
- **批量导入已有 NAI 画师黑名单**：在「我的」页面直接粘贴你常用的画师串（自动清洗 `artist:`、`by`、权重括号），自动永久避开这些画师。
- **单手高频操作流**：每张卡片内置 **跳过** / **收池+复制**（支持 V4 `artist:tag`、V3 `by tag`、纯标签三种格式）/ **深挖** / **屏蔽**，画风池支持一键复制全部 `KEEP` 画师串。

## 编译与运行

1. 使用 **Android Studio Ladybug (2024.2+)** 打开本项目根目录（需 JDK 17、Android SDK 35）。
2. 等待 Gradle Sync 完成（Gradle 8.7 / AGP 8.5.2 / Kotlin 2.0.20）。
3. 直接点击 **Run** 安装到真机或模拟器，或运行 `./gradlew assembleRelease` 构建 Release APK。
4. 从 v1.4.2 覆盖安装时，Room 会自动执行 `MIGRATION_1_2` 与 `MIGRATION_2_3`，保留原有画风池与屏蔽记录。
