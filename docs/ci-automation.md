# CI 自动化架构与验证分层说明

本文档记录 MFQM（Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21）自动化验证的探索结论、GitHub Actions 流水线设计与本地实机/GPU 边界。

## 1. 验证分层设计

由于 Minecraft 模组同时包含纯算法/资源检查、无头服务端逻辑以及需要 OpenGL 上下文的客户端渲染，仓库将验证划分为三层：

| 层级 | 运行环境 | 触发方式 | 覆盖内容 | 对应文件 |
| --- | --- | --- | --- | --- |
| **Tier 1：离线构建与全量静态/单元验证** | GitHub Actions (`ubuntu-latest`) 与本地 | 每次推送到 `main`、PR 及手动触发 | 编译、打包、13 项 Java 断言（74,834 项）、JAR 与资源校验、粘鼠板拼接、高度蒙版、贴图校验、Python 单元测试、仓库卫生检查 | [ci.yml](../.github/workflows/ci.yml) |
| **Tier 1.5：无头专用服务端实机冒烟** | GitHub Actions (`ubuntu-latest`) 与本地 | 手动触发 (`workflow_dispatch`) | 真实 NeoForge Dedicated Server 启动、核心玩法与持久化/配方重载回归（隔离 `smoke-world`、仅监听回环地址随机端口） | [server-smoke.yml](../.github/workflows/server-smoke.yml) |
| **Tier 1.8：手动触发双平台 Release** | GitHub Actions (`ubuntu-latest`) | `main` 手动触发 (`workflow_dispatch`) | 统一版本号、双平台并行全量校验、中文说明与同一个 Release | [release.yml](../.github/workflows/release.yml) |
| **Tier 2：客户端窗口与光影兼容实机冒烟** | 仅本地隔离实例 (`run/1.21.11/`) | 开发者按需串行执行 | 客户端世界渲染、第一人称/3D 皮肤/动画合载、Iris & Sodium 光影池面验证与截图解码校验 | [smoke_viscosity_client.py](../tools/smoke_viscosity_client.py)、[smoke_shader_client.py](../tools/smoke_shader_client.py) |

---

## 2. GitHub Actions 工作流说明

### 2.1 主 CI 流水线（`.github/workflows/ci.yml`）

每次 `push`（`main`）、`pull_request`（`main`）或 `workflow_dispatch` 自动执行单个 `verify` 任务：

1. **工具链与缓存**：配置 Eclipse Temurin JDK 21、Gradle 缓存（`gradle/actions/setup-gradle`）以及 Python 3.12（安装 `pillow` 与 `numpy`）。
2. **Gradle 构建与 Java 断言检查**：执行 `sh ./gradlew build --no-daemon --stacktrace --console=plain`（通过 `sh` 调用仓库保留 `100644` 权限的 `gradlew`，无需改动 Wrapper 文件），运行全部 13 个独立 Java 检查程序（共 74,834 项）并产出模组 JAR。
3. **JAR 与移植资源完整性校验**：
   - `python tools/verify_jar.py <jar>`：校验重复条目、`.cache/` 隔离、模组 metadata（Minecraft/NeoForge 版本范围、256×256 图标、`logoBlur=false`）、AccessTransformer、Java 21 字节码（class major 65）、datagen 资源、50 张高度蒙版、伤害类型与音效字幕映射。
   - `python tools/verify_port.py <jar>`：校验 180 个注册物品、51 个方块状态、246+ 贴图、48+ 动画帧与音效资源、205 条移植配方 + 2 条胶水/粘鼠板配方、9 个可选兼容配方模板及沙漠墓结构。
4. **几何、蒙版与贴图哈希校验**：
   - `python tools/connected_boards.py --verify`：验证 128 种粘鼠板充能/邻接组合与无缝 UV。
   - `python tools/coating_height.py --verify`：验证 50 张十级贴肤蒙版的高度截断与哈希清单。
   - `python tools/refresh_textures.py --verify` 与 `python tools/refresh_adhesive_textures.py --verify`：验证新版材质与胶水/粘鼠板贴图的无缝平铺、循环动画、Alpha 通道与哈希。
5. **Python 工具单元测试**：`python -m unittest discover -s tools -p "test_*.py" -v`，覆盖孤立环境锁定、路径安全边界、客户端启动参数与服务端隔离配置守卫。
6. **仓库卫生与多语言检查**：扫描新增硬编码本机绝对路径，并检查 `en_us.json` / `zh_cn.json` / `ru_ru.json` 合法性及中英文键覆盖。
7. **构建产物归档**：上传 `MFQM-neoforge-*.jar` 为工作流 Artifact（保留 7 天）。

### 2.2 独立手动服务端冒烟（`.github/workflows/server-smoke.yml`）

`tools/smoke_port.py` 启动真实 NeoForge 专用服务器并检查 `MFQM_PORT_CHECKS_COMPLETE`、`MFQM_RELOAD_CHECKS_COMPLETE` 及可选的跨模组兼容夹具（`--compat-fixture`）。

之所以拆分为独立的 `workflow_dispatch` 文件而不是放在 `ci.yml` 内做条件跳过，是因为：
- 专用服务端完整启动加测试耗时较长，不适合作为每个文档或小修 PR 的必选阻塞门禁；
- 独立文件可确保默认 PR 上不会出现 `SKIPPED` CheckRun，保持状态检查语义清晰（仅真实通过或失败）。

### 2.3 手动触发双平台 Release（`.github/workflows/release.yml`）

在 GitHub Actions 页面选择 `main` 上的 `Release` 并手动触发一次。`main` 提供发布流程；`1.20.1-forge` 上的旧 Release 工作流不是双平台入口，不需要另行触发。需要演练时勾选 `dry_run`：可以从有这份工作流的功能分支启动，但仍构建 `main` 和 `1.20.1-forge`，不是功能分支的模组源码。

1. **锁定源码与版本。** 计划任务从远端快照锁定 `main`、`1.20.1-forge` 的提交 SHA，不交叉合并。真实发布时，`main` 还须等于触发时的 SHA。两份 `gradle.properties` 的 `mod_version` 与仓库所有合法版本 Tag 共同取最高三段式核心版本，再按 `bump`（`patch` / `minor` / `major` / `none`）计算；也可用 `version` 明确指定三段式版本。`suffix` 默认 `inside`，清空即无后缀；仓库已存在的目标 `v<版本>` 不可重复使用。
2. **并行验证与汇总。** 两个只读任务按计划 SHA 分别检出 Minecraft 1.21.11 / NeoForge / JDK 21 和 Minecraft 1.20.1 / Forge / JDK 17，以同一个 `-Pmod_version=<版本>` 执行各自 `build`（各 17 项 Java 检查）、JAR 与移植资源校验、四项几何/蒙版/材质校验、Python 单元测试及仓库卫生和本地化检查。两个任务必须都成功，才按精确 artifact 名称下载并核对 JAR 的文件名和 SHA-256。演练只在该次运行的 Artifacts 提供 `release-dry-run-<版本>` 预览（说明、JAR 与校验清单），不会推送 refs 或创建 Release。
3. **提交与发布。** 只有真实发布的 `publish` 任务有 `contents: write`。`sync_gradle_properties` 默认开启：每条主线上只在 `mod_version` 不同的时候生成一个以对应构建 SHA 为唯一父提交的版本同步提交；两条主线与附注 Tag 使用同一次 `git push --atomic` 和明确的旧 SHA 核对，不改写历史。关闭时只推 Tag。若发布前发现主线已偏离计划、Tag 已被占用，或服务端拒绝原子推送（包括分支保护），发布失败，不会改用逐条推送。已对齐而无需更新的分支不会产生空提交。
4. **说明与附件。** `prerelease=auto` 根据有无后缀判断，也可指定 `true` / `false`；`draft` 控制是否保留草稿。中文优先使用 `main` 对应版本的 `release-notes-<版本>.zh-CN.md`，否则按 `main` 可达的历史 Tag 生成提交摘要。可填写 `title_summary` 和置顶 `notes`。同一个 `v<版本>` Release 保留两个原名 `MFQM-neoforge-1.21.11-<版本>.jar`、`MFQM-forge-1.20.1-<版本>.jar`，另附 `SHA256SUMS-<版本>.txt`。说明列出两个真实构建 SHA 及链接；GitHub 自动提供的 Source code 只归档 `main` Tag（若同步版本，Tag 指向仅改 `mod_version` 的 `main` 提交），Forge 源码请用说明里的固定链接。

**并发和故障恢复。** 真实发布运行与旧 Forge 发布入口共用并发组。版本仍可能被手动操作占用，发布任务要求 Tag 原先不存在或精确匹配本次运行已有的附注 Tag（含运行 ID、两源码 SHA 和清单摘要）。Git 推送与 GitHub Release API 并非同一个事务：推送成功后先创建草稿并上传，公开前按 Release ID 重新读取并校验三份附件的 SHA-256，公开后还要核验 GitHub 返回的状态和附件。GitHub 没有「仅当附件未变化时公开」的原子操作；如果有人同时手动修改同一 Release，公开后的校验可以报告异常，但不会自动覆盖或回滚外部改动。网络或 API 失败也可能留下 Tag、版本同步提交或草稿。计划成功后可重跑失败的下游任务；同一运行可接续已推 Tag，核对已上传附件后补齐该草稿的缺项，或识别已完成的发布。不覆盖附件，也不动同期的其他草稿；遇到同名但未传完或摘要不匹配的附件，需要维护者核对后处理。若计划失败、artifact 已过期，或重跑构建后附件字节变化而本次 Tag 已存在，先核对远端状态再决定如何恢复；不要用「重新运行所有任务」重新算一个版本。

---

## 3. 为什么客户端与光影检查保留在本地

以下任务不适合在无头云端 Runner 上常规运行：

- **需要真实 GPU / OpenGL 窗口**：`smoke_client_port.py`、`smoke_installed_client.py`、`smoke_viscosity_client.py` 与 `smoke_shader_client.py` 需要渲染游戏帧、读取帧缓冲截图并校验实体/第一人称矩阵。
- **第三方二进制与光影版权边界**：`run/compat/` 与本地实例中的 3D Skin Layers、FirstPersonModel、Not Enough Animations、Iris、Sodium 以及外部光影包 ZIP 仅用于本地只读测试，不得提交至仓库或内置进 CI 下载脚本。
- **串行与隔离约束**：本地运行客户端冒烟时必须保持单实例串行，所有临时运行态均隔离在被 Git 忽略的 `run/1.21.11/` 目录内，绝不修改正式游戏存档或全局配置。

---

## 4. 后续演进建议

- **Datagen 漂移检查**：若后续频繁修改数据生成器，可在独立工作流中定期运行 `runData` 并检查 `git diff --exit-code src/generated/resources`。
