# CI 自动化架构与验证分层说明

本文档记录 MFQM（Minecraft 1.21.11 / NeoForge 21.11.45 / Java 21）自动化验证的探索结论、GitHub Actions 流水线设计与本地实机/GPU 边界。

## 1. 验证分层设计

由于 Minecraft 模组同时包含纯算法/资源检查、无头服务端逻辑以及需要 OpenGL 上下文的客户端渲染，仓库将验证划分为三层：

| 层级 | 运行环境 | 触发方式 | 覆盖内容 | 对应文件 |
| --- | --- | --- | --- | --- |
| **Tier 1：离线构建与全量静态/单元验证** | GitHub Actions (`ubuntu-latest`) 与本地 | 每次推送到 `main`、PR 及手动触发 | 编译、打包、13 项 Java 断言（74,834 项）、JAR 与资源校验、粘鼠板拼接、高度蒙版、贴图校验、Python 单元测试、仓库卫生检查 | [ci.yml](../.github/workflows/ci.yml) |
| **Tier 1.5：无头专用服务端实机冒烟** | GitHub Actions (`ubuntu-latest`) 与本地 | 手动触发 (`workflow_dispatch`) | 真实 NeoForge Dedicated Server 启动、核心玩法与持久化/配方重载回归（隔离 `smoke-world`、仅监听回环地址随机端口） | [server-smoke.yml](../.github/workflows/server-smoke.yml) |
| **Tier 1.8：手动触发自动发 Release** | GitHub Actions (`ubuntu-latest`) | 手动触发 (`workflow_dispatch`) | 三段式版本号自动递增、可选字母后缀、可选 Pre-release/Draft、全量校验门禁、中文优先更新日志与附件打包发布 | [release.yml](../.github/workflows/release.yml) |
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

### 2.3 手动触发自动发 Release（`.github/workflows/release.yml`）

通过 GitHub Actions 页面手动触发 `Release` 工作流，由 [release_helper.py](../tools/release_helper.py) 统一处理版本号规划、中文更新日志与校验清单：

- **三段式版本号与自动递增**：综合 `gradle.properties` 中的 `mod_version` 与仓库已有 Git Tag 的最高三段式核心版本（如 `0.7.6`），按 `bump`（`patch` / `minor` / `major` / `none`）自动递增；也可填写 `version` 手动指定三段式数字（如 `0.8.0`）。
- **可选字母后缀与 Pre-release 控制**：支持 `suffix`（默认 `inside`，可改为 `alpha`/`beta`/`rc` 等字母开头后缀，或清空生成无后缀正式号，最终 Tag 为 `v<版本>`）；`prerelease` 默认 `auto`（带后缀自动标记 Pre-release，无后缀为正式版），也可强制指定 `true` 或 `false`，并支持 `draft` 草稿发布。
- **中文优先更新内容**：若根目录存在对应 `release-notes-<版本>.zh-CN.md` 则优先作为主体；否则自动从上一 Tag 起的 Git 提交中按中文分组归类，并将含中文说明的提交优先排在组内前方，同时支持表单填写置顶中文更新亮点与标题摘要。
- **全量发布门禁与产物**：发布前使用 `-Pmod_version=<目标版本>` 完整运行 `build`（13 项 Java 检查）与全部 Python 产物/资源/贴图/单元测试；校验通过后同步提交 `gradle.properties`（可选）、打签名/附注 Tag 并附带模组 JAR（`MFQM-neoforge-<mc>-<版本>.jar`）与 `SHA256SUMS-<版本>.txt` 发布（不附加 `#label` 覆盖显示，直接呈现真实文件名；MIT 源码使用 GitHub Release 自动附带的 Source code 归档）；勾选 `dry_run` 可演练并下载预览产物而不推 Tag 或发版。

---

## 3. 为什么客户端与光影检查保留在本地

以下任务不适合在无头云端 Runner 上常规运行：

- **需要真实 GPU / OpenGL 窗口**：`smoke_client_port.py`、`smoke_installed_client.py`、`smoke_viscosity_client.py` 与 `smoke_shader_client.py` 需要渲染游戏帧、读取帧缓冲截图并校验实体/第一人称矩阵。
- **第三方二进制与光影版权边界**：`run/compat/` 与本地实例中的 3D Skin Layers、FirstPersonModel、Not Enough Animations、Iris、Sodium 以及外部光影包 ZIP 仅用于本地只读测试，不得提交至仓库或内置进 CI 下载脚本。
- **串行与隔离约束**：本地运行客户端冒烟时必须保持单实例串行，所有临时运行态均隔离在被 Git 忽略的 `run/1.21.11/` 目录内，绝不修改正式游戏存档或全局配置。

---

## 4. 后续演进建议

- **Datagen 漂移检查**：若后续频繁修改数据生成器，可在独立工作流中定期运行 `runData` 并检查 `git diff --exit-code src/generated/resources`。
