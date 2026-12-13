# More Fun Quicksand Mod (MFQM)

[![CI](https://github.com/luochenYukitsune/MFQM_HL/actions/workflows/ci.yml/badge.svg)](https://github.com/luochenYukitsune/MFQM_HL/actions/workflows/ci.yml)

基于 **MoreFunQuicksandMod 1.1.1（Minecraft 1.7.10）** 移植并扩展至现代版本的 NeoForge 模组，新增白色半透明胶水、可拼接粘鼠板、贴肤残留薄膜与 3D 立体黏丝系统。

| 项目 | 当前值 |
| --- | --- |
| Minecraft / NeoForge | `1.21.11` / `21.11.45` |
| 运行与构建工具链 | Java `21` / Gradle `9.2.1` |
| 当前版本线 | `0.7.6-inside`（预发布版，[更新日志](release-notes-0.7.6.zh-CN.md)） |
| 模组 ID / 网络同步协议 | `mfqm` / 协议 `7`（服务端与客户端需保持同版） |
| 开源协议 | [MIT License](LICENSE)（第三方与原作者归属见 [NOTICE.md](NOTICE.md)） |

> 工作目录历史名称中的 `26.2` 仅作标识留存，不代表模组兼容的 Minecraft 版本。

---

## 核心特性

### 1. 经典流沙内容移植
- **方块、流体与世界生成**：完整移植 49 个经典方块及其状态、14 对源/流流体与容器规则；还原主世界/下界介质地貌、蜂巢、蜡树、蛛巢、黏液花、废物出口、神殿机关与固定 `48×20×27` 布局沙漠墓。
- **工具、装备与生物**：包含长棍、绳索、抓钩、空手救援、液体枪、饮品、投掷药水、食物与肥料；5 件可穿戴装备；18 种实体角色（4 种 Blob、蜜蜂、触手、气泡、救援/投射辅助实体、黏丝与留靴实体）和 4 种方块实体。
- **配方与兼容桥**：内置 207 条核心配方（205 条移植配方 + 胶水桶、粘鼠板 2 条新增配方），另有 9 个可选跨模组兼容配方模板（仅在对应标签存在时生效）。
- **刷新版材质**：接入 100 张重制运行时贴图（32×32 方块、64×64 流体动画、128×64 玩家覆盖蒙版），保留 48 个原版动画周期与未更新贴图。

### 2. 胶水、粘鼠板与物理约束
- **服务端权威状态**：使用 NeoForge 现代附件同步沉陷、负重、浮力、空气值、留靴与黏连状态（替代旧数字 DataWatcher）。`creativeGroundPhysics` 默认开启，使关闭飞行的创造模式玩家同样受困；飞行与旁观免疫，创造模式仍免受伤害。
- **物理限制与有限脱困**：黏度与黏连通过实际运动约束实现，**不修改移动速度属性**，避免拉扯玩家 FOV。受困时可在半径内走动、跑动与有限短跳，接近边缘才被绷紧的黏丝回拉，反复挣扎削弱黏力后可脱困。
- **相邻自动拼接粘鼠板**：同高度、四边相邻的粘鼠板自动拼合胶面并隐藏内部木边，保留外围木框；每格胶量、补胶、回收与受困相互独立，旧存档区块加载后自动刷新连接。
- **留靴与救援**：在胶水或涂胶粘鼠板奋力挣扎可能将靴子留在介质中（保留附魔、耐久与名称），可用空手、长棍或绳索取回。

### 3. 贴肤薄膜、立体黏丝与现代兼容
- **贴肤十级身体覆盖**：胶水、泥沙、焦油、蜂蜜与黏液统一按实际浸入高度生成 10 级身体覆盖薄膜（仅腿部接触不会污染上半身），保留透明衣物镂空；远景或关闭细节时自动退回缓存六面平面绘制。
- **无分叉 3D 立体黏丝**：胶水、焦油、蜂蜜、黏液及涂胶粘鼠板会生成带实体厚度的扁胶带黏丝，介质端锚定在液面最低角以下，身体端稳定随机分布并投射至真实腿部模型表面；每接触默认 8 根（上限 64 接触，默认满额约 512 根，客户端可调最高 8192 根）。
- **第三方 Mod 与光影兼容**：适配 FirstPersonModel（同步当前帧渲染足点）、3D Skin Layers（沿用当前注入网格表面）、Not Enough Animations 及 Iris / Sodium；针对 IterationT / IterationRP 的池面提供纯内存兼容桥，绝不修改光影包 ZIP 或用户配置。

---

## 安装与基本操作

### 安装方式
1. 准备 **Minecraft 1.21.11** 与 **NeoForge 21.11.45+**（Java 21）。
2. 将构建产物 `MFQM-neoforge-1.21.11-0.7.6-inside.jar` 放入实例 `mods/` 目录，移除旧版 MFQM（勿多版本并存）。
3. 联机时服务端与客户端均需安装同版 MFQM（当前同步协议为 `7`）。

> 模组 JAR 已内置 256×256 像素风方形图标（`logoBlur=false`），游戏内模组列表可直接展示。像 PCL2 等启动器的本地管理列表图标来自匹配的 Modrinth／CurseForge 在线项目，未关联项目前会显示启动器默认图标。

### 常用操作与配置
- **专用挣扎键**：默认关闭，不占用原版 **F** 换手键；需在客户端「操作设置」中启用，开启后默认键为 **F**。移动与短跳同样参与挣扎。
- **救援绳索**：需手持使用。首次右键挂接；挂接后按住右键收绳、潜行右键放绳；辅助键 **R** 收绳、**X** 释放同样要求手持，均可改键。
- **救生衣**：穿戴时潜行可临时关闭浮力。
- **中文配置界面**：可在游戏内模组列表打开 MFQM 配置，调整服务端玩法开关（如 `creativeGroundPhysics`、黏连距离、留靴率、世界生成、长棍/工具开关，配方开关支持 `/reload` 重载）及客户端画面选项（全局/单材质覆盖透明强度、胶层微起伏、黏丝数量上限）。

详情请参阅 [胶水与粘鼠板玩法说明](docs/adhesive-gameplay.md) 与 [光影兼容说明](docs/shader-compatibility.md)。

---

## 开发者构建与验证

### 环境要求
- **JDK 21**（配置 `JAVA_HOME`）
- **Python 3.11+**（推荐安装 `pillow` 与 `numpy` 以执行贴图、蒙版和拼接校验）
- 本仓库含 `gradlew.bat`（Windows）与 `gradlew`（POSIX，需通过 `sh ./gradlew` 调用）

### 构建与运行
```powershell
# Windows (PowerShell)
.\gradlew.bat build
.\gradlew.bat runClient
.\gradlew.bat runServer
```

```bash
# macOS / Linux
sh ./gradlew build
sh ./gradlew runClient
sh ./gradlew runServer
```

构建产物输出至 `build/libs/MFQM-neoforge-1.21.11-0.7.6-inside.jar`。`src/generated/resources/` 中的已生成 JSON 属于源码输入（排除 `.cache/`），修改数据生成输入后需运行 `runData` 并提交更新。

### 分层验证命令

**1. 离线构建与静态/单元测试（已接入 [GitHub Actions CI](.github/workflows/ci.yml)）**
```powershell
.\gradlew.bat build
python tools/verify_jar.py build/libs/MFQM-neoforge-1.21.11-0.7.6-inside.jar
python tools/verify_port.py build/libs/MFQM-neoforge-1.21.11-0.7.6-inside.jar
python tools/connected_boards.py --verify
python tools/coating_height.py --verify
python tools/refresh_textures.py --verify
python tools/refresh_adhesive_textures.py --verify
python -m unittest discover -s tools -p "test_*.py" -v
```
- `build` 会自动执行 `src/test/` 下的独立 Java 检查，覆盖运动、阻力、黏连、短跳、像素胶膜、贴肤接触、黏丝、气泡、光影与 YSM 几何。默认构建无需安装 YSM。另可按 [YSM 兼容文档](docs/ysm-compatibility.md#验证) 核对 2.6.5 内置模型的骨链。

**2. 隔离实机冒烟测试（本地按需串行运行，隔离于 `run/1.21.11/`）**
```powershell
# 专用服务端实机与 /reload 回归（另有手动触发的 GitHub Actions workflow）
python tools/smoke_port.py --reload
python tools/smoke_port.py --reload --natural-glue
python tools/smoke_port.py --disable-long-stick --reload --compat-fixture
python tools/smoke_port.py --reload --persistence-phase prepare
python tools/smoke_port.py --reload --persistence-phase recover

# 客户端与安装态 JAR 实机回归（需图形界面，严禁并发）
python tools/smoke_client_port.py
.\gradlew.bat prepareInstalledClient -PmfqmClientChecks -PmfqmTextureChecks
python tools/smoke_installed_client.py
.\gradlew.bat prepareInstalledClient -PmfqmClientChecks
python tools/smoke_viscosity_client.py --creative-ground-traps
python tools/smoke_viscosity_client.py --coating-only --skin-layers --first-person --animations
python tools/smoke_shader_client.py --instance <path-to-instance> --all
```
- 第三方兼容测试 JAR（3D Skin Layers、FirstPersonModel、Not Enough Animations、Iris、Sodium）仅放于被 Git 忽略的 `run/compat/` 或只读参考实例中，不入库、不打包。
- 完整的三层自动化验证架构与 CI 边界见 [CI 自动化说明](docs/ci-automation.md)。

---

## 文档与版本记录

| 文档 | 内容说明 |
| --- | --- |
| [release-notes-0.7.6.zh-CN.md](release-notes-0.7.6.zh-CN.md) | 0.7.6-inside 预发布说明（渲染优化与方形图标） |
| [docs/adhesive-gameplay.md](docs/adhesive-gameplay.md) | 胶水、粘鼠板、挣扎与救援玩法手册 |
| [docs/shader-compatibility.md](docs/shader-compatibility.md) | Iris / Sodium / ITT / ITPR 光影兼容范围与限制 |
| [docs/ysm-compatibility.md](docs/ysm-compatibility.md) | 1.20.1 Forge 的 YSM 2.6.5 表面覆膜、足点、受困步态与光影兼容 |
| [docs/texture-refresh/README.md](docs/texture-refresh/README.md) | 100 张重制贴图的烘焙流程与校验规范 |
| [docs/ci-automation.md](docs/ci-automation.md) | GitHub Actions CI、手动服务端冒烟与手动发 Release 工作流说明 |

<details>
<summary>历史版本更新日志与各阶段设计/验收归档（0.6.0 ～ 0.7.6-inside）</summary>

### 历史更新日志
- [0.7.5-inside 更新日志](release-notes-0.7.5.zh-CN.md)
- [0.7.4-dev 更新日志](release-notes-0.7.4.zh-CN.md)
- [0.7.3-dev 更新日志](release-notes-0.7.3.zh-CN.md)
- [0.7.2-dev 更新日志](release-notes-0.7.2.zh-CN.md)
- [0.7.1-dev 更新日志](release-notes-0.7.1.zh-CN.md)
- [0.7.0-dev 更新日志](release-notes-0.7.0.zh-CN.md)
- [0.6.5-dev 更新日志](release-notes-0.6.5.zh-CN.md)
- [0.6.0 更新日志](release-notes-0.6.0.zh-CN.md)

### 阶段验收与技术档案
- [0.7.6 渲染优化、图标与全代码评估](docs/superpowers/2026-10-11-render-optimization/final_report.md)
- [0.7.5 专用挣扎默认关闭修订](docs/superpowers/2026-10-11-struggle-opt-in/final_report.md)
- [0.7.5 贴肤胶层与黏丝表面附着](docs/superpowers/2026-10-10-skin-film/final_report.md)
- [0.7.4 全项目审查与修复](docs/superpowers/2026-10-10-full-audit/final_report.md)
- [0.7.2 小腿高位黏丝与光影池面验证](docs/superpowers/2026-10-09-leg-height-shaders/final_report.md)
- [0.7.1 黏丝根部与粘鼠板拼接修正](docs/superpowers/2026-10-09-adhesive-visual-fix/final_report.md)
- [0.6.11 相邻粘鼠板拼接](docs/superpowers/2026-10-09-connected-boards/final_report.md)
- [0.6.10 浓密独立黏丝与身体连接点](docs/superpowers/2026-10-09-dense-strands/final_report.md)
- [0.6.9 根部浸没与立体胶带](docs/superpowers/2026-10-08-anchored-strands/final_report.md)
- [0.6.8 湿黏薄壳与连续截面黏丝](docs/superpowers/2026-10-08-wet-adhesive/final_report.md)
- [0.6.7 第一人称足点对齐与短密黏丝](docs/superpowers/2026-10-08-compact-strands/final_report.md)
- [0.6.6 第一人称兼容与动态黏丝](docs/superpowers/2026-10-08-dynamic-adhesion/final_report.md)
- [0.6.5 胶膜浓度与身体覆盖高度](docs/superpowers/2026-10-08-coating-height/final_report.md)
- [0.6.4 活动范围与立体胶水](docs/superpowers/2026-10-08-glue-coating-3d/final_report.md)
- [0.6.3 视角、有限走跳与粘鼠板](docs/superpowers/2026-10-07-bounded-adhesion/final_report.md)
- [0.6.2 黏度、跳跃与汉化](docs/superpowers/2026-10-07-viscosity/final_report.md)（补充记录：[黏度修复](docs/superpowers/2026-10-07-viscosity-fix.md)）
- [胶水与黏连设计](docs/superpowers/2026-10-06-adhesive-gameplay/design.md) / [验收报告](docs/superpowers/2026-10-06-adhesive-gameplay/final_report.md)
- [1.21.11 玩法移植与验证报告](docs/superpowers/2026-10-06-gameplay-port/final_report.md) / [独立审查](docs/superpowers/2026-10-06-gameplay-port/review.md) / [跨模组配方映射](docs/superpowers/2026-10-06-gameplay-port/compat-recipes.md)
- [1.7.10 内容对照基线](docs/superpowers/2026-10-05-legacy-content-audit/comparison.md) / [实现路线图](docs/superpowers/plans/2026-07-29-mfqm-neoforge-port-plan.md) / [1.21.11 迁移记录](docs/superpowers/2026-10-05-minecraft-1.21.11-migration/final_report.md)

</details>

---

## 适配边界与许可

- 本项目恢复了原版内容清单并针对现代 Minecraft 架构重写核心物理与渲染：现代运动/AI、随机地貌生成密度、原版奖励战利品池及部分辅助实体渲染存在适配差异，并不保证与 1.7.10 的每个数值或像素完全一致。
- 跨模组旧 metadata 配方需通过标签显式映射；并非所有第三方模组组合或双人实机联机场景均已完成全量验证。
- 项目采用 [MIT License](LICENSE)，原作者与第三方素材声明见 [NOTICE.md](NOTICE.md)。
