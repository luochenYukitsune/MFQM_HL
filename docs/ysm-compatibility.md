# Yes Steve Model 2.6.5 客户端兼容

适用于 Minecraft 1.20.1、Forge 47.4.28 和 [Yes Steve Model 2.6.5 Forge 正式版](https://modrinth.com/mod/yes-steve-model/version/Zqooxsd2)。联测组合为 FirstPersonModel 2.7.3、Oculus 1.8.0 和 Embeddium 0.3.31。MFQM 不附带这些模组、模型或光影包。服务端物理和网络协议保持不变。

## 客户端设置

| 渲染选项 | 默认值 | 作用 |
| --- | --- | --- |
| `rendering.ysmCompatibility` | `AUTO` | 逐玩家识别当前模型，分别遵循 YSM 本人、其他玩家及本人手部显示开关。 |
| `rendering.ysmCoating` | `true` | 实验性表面覆膜。需要开启玩家泥浆覆盖。单独关闭该项仍保留骨骼取点和拉丝。 |
| `rendering.ysmStruggleAnimation` | `true` | 为受支持的 YSM 2.6.5 玩家模型驱动 14 关节受困与挣扎骨骼动画；缺少标准人形臂/腿骨骼的自定义模型自动回退为刚体变换（需同时开启 `rendering.struggleAnimation` 且 `ysmCompatibility` 不为 `OFF`）。单独关闭后仍保留步态修正、骨骼取点、拉丝与覆膜。 |

`FORCE` 为所有玩家停用原版人体覆膜、腿箍和挣扎姿势覆写，适合自动识别异常时排查。只有 YSM 真正提交的身体才可能获得骨骼取点、挣扎骨骼/姿态驱动和表面覆膜。`OFF` 关闭 MFQM 的 YSM 适配，Forge 已取消的渲染事件仍受尊重。

YSM 接管手部时，空手和持物交给原有渲染流程。挣扎输入、镜头反馈、HUD 和拉丝开关保持有效。遇到异常颜色或透明度，优先单独关闭 YSM 表面覆膜。

## 受困时的步态

MFQM 接管移动后，按碰撞和拉丝限制后的实际位移更新一次原版步态。进板前的步速会自然衰减，解除拘束后沿用原版走跑。这个修正也适用于未启用 YSM 的实体。

YSM 2.6.5 的默认玩家动画和自定义控制器都能单凭疾跑标志选中跑步。兼容开启时，受困玩家的步速降到 YSM 的行走阈值以下后，两个控制器都停止选择跑步。即使双脚已经离开板面或池面，只要拉丝仍在限制移动，这个判断依然有效。稳定悬在介质中时，YSM 的跳跃判断和模型动画查询 `q.is_on_ground` 允许返回待机。实际落地标记、按键、跳跃和救援冲量保持不变。模型自带的急停或落地过渡仍会播放，直接读取按键或自定义变量的动画可能另有表现。

## 受困与挣扎动画

开启 `rendering.ysmStruggleAnimation` 后，MFQM 优先通过 **14 关节人形骨骼驱动**为标准 YSM 2.6.5 模型呈现四肢与躯干联动的受困与挣扎动画；对缺少标准人形臂/腿骨骼的非标准自定义 YSM 模型，则严格回退为 `YsmStruggleTransform` 纯刚体变换。

### 主路径：14 关节骨骼驱动（`YsmBonePose` + `Ysm265.BoneRig`）

- **经 2.6.5 正式版核验的骨骼视图**：`Ysm265.BoneRig` 映射标准人形核心骨骼（全部 27 个内置预设均包含 `AllBody`、`UpBody`、`Head`、`RightArm`、`RightForeArm`、`RightHand`、`LeftArm`、`LeftForeArm`、`LeftHand`、`RightLeg`、`RightLowerLeg`、`RightFoot`、`LeftLeg`、`LeftLowerLeg`、`LeftFoot`），由 YSM 2.6.5 正式版中持有原生绘制 `float[] bones` 数组的姿态/状态容器 `OOOO0O0O000O000000oOOO0o` 提供每骨视图接口 `Oo0o00oOOo0OO000000O0oO0`（由 `OO0oo000o00O0O0oo00oO000` 实现并直接写入该数组），执行骨骼读取与姿态混合。
- **在 `livingPre` 采样并在 `beforeDraw` 混合、保留非零绑定姿势**：在 `livingPre` 渲染前事件中，MFQM 通过 `StruggleClient.activeStyle(player)` 读取当前锁定的挣扎招式，通过 `StruggleClient.activeIdleAct(player, partialTick)` 与 `StruggleClient.idleActStrength(player, partialTick)` 查询当前受困待机演绎及移动衰减后的包络强度，并由 6 参 `YsmBonePose.fromBodyPose(BodyPose, MaterialFeel, ActionContext, StrugglePose.Style, StrugglePose.IdleAct, double)`（2/3/4 参重载均向后兼容并委托 `idleAct = null, idleActStrength = 0.0`）综合受困阶段、介质手感、多动作上下文（含 `W`/`S`/`A`/`D` 及斜向八向移动、疾跑、受困跳拉、蹲伏下蹲、向上救援拉拽/悬空与受击畏缩）、全部 18 套通用 `StrugglePose.Style` 挣扎编舞（`KNEE_YANK`、`BOTH_ARMS_HEAVE`、`TORSO_WRENCH`、`DOUBLE_JERK`、`SURFACE_CLAW`、`HEEL_DRAG_PULL`、`LATERAL_PRY`、`FRANTIC_THRASH`、`EXHAUSTED_SLUMP_PULL`、`SILK_RIP_SHRED`、`BREASTSTROKE_SWEEP`、`CROSS_REACH_LUNGE`、`HIGH_FLAIL_REACH`、`CROUCH_SPRING_SURGE`、`BACK_ARCH_THRUST`、`TRIPLE_STUTTER_TUG`、`SHOULDER_SHOVE_ROLL`、`DESPERATE_CLIMB_SCRAMBLE`；全部招式偏移均按 `pulse` 线性缩放、`pulse == 0` 时与待机完全一致）以及 10 套受困待机演绎 `StrugglePose.IdleAct`（`SCAN_FOR_HELP`、`TEST_FOOT_TUG`、`BALANCE_WINDMILL`、`SURFACE_PAT_CHECK`、`EXHAUSTED_SLUMP_SIGH`、`SHOULDER_TWIST_TEST`、`WIPE_OR_SHIELD_FACE`、`DESPERATE_WAVE_UP`、`WEB_SHIVER_PICK`、`ANKLE_SHIFT_ROCK`；按 `idleActStrength * (1 - crouch) * (1 - min(1, 2 * rescue)) * (1 - min(1, 2.5 * pulse))` 门控，在 `idleAct == null`、强度 `<= 1e-5`、蹲伏、救援或主动挣扎时严格归零，且全部严格通用适配 27 个预设）生成 14 个关节的有界姿态并缓存于帧上下文 `pass.boneFrame`，随后在主身体绘制边界 `beforeDraw` 内应用混合：`Head` 采用加性混合（`blendAdditive`）保留实时鼠标转头，其余 13 个躯干与四肢关节线性混合至 `bind + targetDelta`（`blendToTarget`，肩部抬举过头时经 `blendShoulderZ` 平滑衰减向下的 `bindZ`），完整保留模型预设自带的非零绑定旋转（如 Wine Fox 系列的 `±18°` 肩部静息角与 `21_saint` 的 `22.5°` 高跟鞋足部倾角），避免断肩、错骨或高跟鞋翻折；`AllBody.posY` 通过线性混合（`blendPosY`）平滑替代 YSM 原生 `sneak` 等垂直偏移，避免与原生下蹲双重叠加沉地。
- **在 `livingPost` / `end()` 按位精确还原**：修改前记录被驱动关节在 `float[] bones` 中的原始位值，并在 `livingPost` 与 `end()`（含提前结束或异常路径）中按位（bit-for-bit）精确还原，确保不污染 YSM 动画控制器状态、后续渲染通道或脱困后的正常待机与过渡动画。
- **鼠标视角、持物定位点、双足拉丝与高度覆膜保持对齐**：
  - **鼠标视角**：头部采用加性混合（`blendAdditive`），与躯干协同驱动时保留玩家鼠标转头朝向，不锁死或覆盖玩家视角观察；
  - **持物定位点与分臂让渡**：`BoneRig.apply(body, frame, rightArmScale, leftArmScale)` 按左右臂独立使用 `StruggleClient.armPreserveScale(player, rightArm, partialTick)`，单手物品使用或单臂挥动时仅让渡活动侧手臂（另一侧维持受困支撑），而弓、弩、盾牌等双手武器/物品使用动作同时让渡双臂；未让渡的手臂、小臂与手掌变换直接体现在绘制骨架中，全部 27 个内置预设在 `ysm.json` 中均为 `"render_layers_first": false`，手持物品定位点随动作自动对齐；若第三方社区模型在 `ysm.json` 中将 `"render_layers_first"` 设为 `true`，则手持物品/鞘翅附加层会在 `beforeDraw` 之前提交，不随该帧骨骼混合同步偏移；
  - **双足拉丝与脚印**：`captureFeet` 在骨骼驱动生效期间读取已摆好姿势的双足骨骼矩阵，黏液拉丝与粘脚印紧贴摆动中的鞋面；
  - **高度覆膜**：`YsmCoating` / `YsmResidue` 直接采样骨骼驱动后的主身体提交顶点，并在水平世界对齐坐标系下裁切，液面始终保持水平并与肢体贴合。

### 回退路径：非标准自定义模型的纯刚体变换（`YsmStruggleTransform`）

仅当自定义 YSM 模型缺少标准人形臂/腿骨骼（或 `BoneRig` 不可用）时，MFQM 回退至 `YsmStruggleTransform`，将 `StrugglePose.BodyPose` 映射为克制、有界的纯刚体变换（不引入缩放或剪切）：

- **参数缩放与限幅**：待机晃动在无脉冲时略作增强（`swayBoost = pulse > 0.01 ? 1.0 : 1.35`），垂直起伏 `bobY ∈ [-0.06, 0.08]`，偏航 `yaw ∈ [-0.55, 0.55]`，俯仰 `pitch ∈ [-0.45, 0.45]`，侧倾 `roll ∈ [-0.38, 0.38]`。所有非有限输入均安全归零。
- **玩家局部朝向共轭轴系**：依据玩家当前躯干朝向 `yBodyRot`（`bodyRotDeg`）构造共轭刚体矩阵：

  `S = T(0, bobY + pivotY, 0) · Ry(-bodyRotRad) · Ry(yaw) · Rx(pitch) · Rz(roll) · Ry(+bodyRotRad) · T(0, -pivotY, 0)`

  正向前倾（`pitch > 0`）始终朝玩家自身正前方 `(-sin(bodyRot), 0, +cos(bodyRot))` 倾斜，侧倾（`roll`）始终沿玩家左右轴作用，不会固定偏向世界正南或世界固定轴。非有限的 `bodyRotDeg` 回退为 `0`。
- **分阶段自适应枢轴（`pivotY`）**：
  - `STICKY_BOARD` 与 `SHALLOW` 阶段固定 `pivotY = 0.0`，将旋转中心锚定在脚底，避免双脚在板面或浅池上空乱晃。
  - `WAIST`、`CHEST`、`SUBMERGED` 与 `WEB` 阶段取 `pivotY = clamp(depth * 0.65, 0.0, 0.85)`，围绕浸没在介质中的腰胸位置摆动，抑制深陷时头部大幅甩动。
- **推栈前逆矩阵（Pre-Struggle Inverse）对齐脚部与覆膜**：
  - 在 `RenderLivingEvent.Pre` 压入回退刚体矩阵 `S` **之前**捕获世界视图矩阵逆 `preStruggleInverse = M_world⁻¹`。
  - YSM 提交身体网格时的矩阵为 `drawPose = M_world · S · M_model`，经 `capturedModelMatrix(preStruggleInverse, drawPose) = M_world⁻¹ · (M_world · S · M_model) = S · M_model` 完整保留 `S`：
    - `captureFeet` 在包含 `S` 的玩家相对空间中读取双足骨骼，黏液拉丝与粘脚印实时跟随晃动中的 YSM 鞋面，不脱节；
    - 覆膜采样（`FILM.end`）把顶点反投影至包含 `S` 的水平世界对齐坐标系，确保 `YsmResidue` 的液面裁切始终保持真实世界水平面，而非随身体斜切；
    - 在 `RenderLivingEvent.Post`（`EventPriority.HIGHEST`）中**先弹出 `S`**（恢复栈顶为 `M_world`）再执行 `FILM.draw`，使覆膜绘制矩阵 `M_world · (S · M_model)` 与 YSM 身体绘制矩阵 `M_world · S · M_model` 精确重合，避免双重叠加。

## 公开 Java 状态查询接口

`YsmCompatibility` 为外部 Java 扩展或自定义动画集成提供 4 个只读、无副作用的查询方法（底层核心计算由 `YsmStruggleTransform` 的纯函数提供，不调用 `StruggleClient.bodyPose`、不读写客户端 `BlendState`，且不触碰 YSM 内部类型）：

| 方法 | 返回值与语义 |
| --- | --- |
| `YsmCompatibility.isTrapped(LivingEntity)` | 实体存活、非豁免、未处于已解除粘鼠板后的脱困状态且处于非 `NONE` 的受困阶段时返回 `true`。 |
| `YsmCompatibility.isStruggling(LivingEntity)` | 委托 `YsmStruggleTransform.isStrugglingActive(...)`，在有效受困阶段且 `0 <= gameTime - struggleAnimationTick < StrugglePose.struggleDuration(stamina)` 时返回 `true`。包含第 0 tick（`elapsed == 0`），避免因连续包络起点为 0 而漏判。 |
| `YsmCompatibility.struggleStage(LivingEntity)` | 按实体碰撞箱高度与视线掩埋状态（`StrugglePose.classifyForEntity`）返回当前 `StrugglePose.Stage`（`NONE` / `STICKY_BOARD` / `SHALLOW` / `WAIST` / `CHEST` / `SUBMERGED` / `WEB`）；实体无效、豁免，或已解除粘鼠板且仅处于空介质/粘鼠板状态时返回 `NONE`。 |
| `YsmCompatibility.strugglePulse(LivingEntity, float partialTick)` | 委托 `YsmStruggleTransform.strugglePulseAt(...)`，以 `blend = 1.0` 纯函数求值当前帧插值后的连续挣扎发力强度 `[0.0, 1.0]`，不读写 `BlendState`。 |

## 为什么能跟随动作

1. **读取已摆好姿势的身体。** YSM 可取消原版玩家的渲染事件。MFQM 监听 YSM 自己发出的生物渲染事件，在主身体绘制边界 `beforeDraw` 中应用 14 关节骨骼驱动（非标准自定义模型则在压入回退刚体变换之前记录世界矩阵逆），并仅在对应身体绘制调用前后读取当前批次新增的四边形，复制位置、UV 和面透明度。跳过隐身、轮廓和光影阴影通道。骨骼驱动在 `livingPost` / `end()` 按位精确还原，不会改动 YSM 原始渲染缓冲或接管原生绘制。
2. **按实际接触取样。** 在保持世界水平对齐的玩家相对坐标中使用同种介质的同步浸入深度。粘鼠板上的一级胶膜使用板面同步深度 0.08 格。身材较小的模型会更早被同样深的液面覆盖。缺少接触信息时用站立碰撞高度的十分之一分级估算。
3. **把胶痕留在接触过的表面。** 每次接触都在四边形自身的坐标中记录沾湿范围。鞋尖和鞋跟可分别沾胶，中间未接触的部分仍能保持干燥，重叠区域只画一次。抬腿、转身或离池后用当前姿势和 UV 重建这些区域。再踩浅胶时保留先前的深痕，水洗时按同步等级降低覆盖。
4. **单独绘制泥和胶。** 首次需要时从已加载的二维皮肤读取透明通道，产生独立的浅色膜纹理。泥有颗粒，近处的湿胶有随视角变化的高光。颜色、显示强度和厚度使用 MFQM 客户端设置。普通渲染使用顶点透明度。启用光影时把强度按 32 级写进膜纹理，兼容忽略实体顶点透明度的着色器。所有缓存仅驻留内存，模型文件、原贴图和光影包都不改写。
5. **拉丝跟随脚部。** 已知人形骨链使用包含 14 关节骨骼驱动或回退刚体变换（`S · M_model`）后的 YSM 姿态矩阵。对于把空脚骨设在地下、鞋子画在小腿上的预设，用小腿骨和静止枢轴高度估算落点。第一人称保留身体临时偏移。缺骨、变换异常或本帧没有身体时回退到碰撞箱双足，踝部尺寸仍为近似值。

## 边界和回退

- 反射符号和可选 Mixin 仅针对 `yes_steve_model` 的 2.6.5 Forge 发行版。其他版本没有兼容保证。无 YSM 时保持原版渲染路径。骨骼工具不可用时仍能尝试覆膜，覆膜不可用时仍能绘制拉丝。
- **仅使用经 2.6.5 正式版字节码核验的骨骼视图，不注入私有 Molang 变量。** 14 关节骨骼驱动严格限定于 YSM 2.6.5 Forge 正式发行版核验过的接口：姿态/状态容器 `OOOO0O0O000O000000oOOO0o` 持有原生 `float[] bones` 缓冲区，每骨视图接口 `Oo0o00oOOo0OO000000O0oO0`（实现类 `OO0oo000o00O0O0oo00oO000`）直接读写该数组；MFQM 在 `beforeDraw` 中对 `Head` 采用加性混合（`blendAdditive`）、对其余 13 个躯干与四肢关节采用保留非零绑定姿势的目标线性混合（`blendToTarget` / `blendShoulderZ`），并对 `AllBody.posY` 线性混合替代原生 `sneak` 垂直偏移（`blendPosY`），在 `livingPost` / `end()` 按位精确还原，不向 YSM 私有 Molang 查询上下文注入自定义变量，也不修改模型文件。缺少标准人形臂/腿骨骼的非标准自定义模型严格回退至 `RenderLivingEvent` 层的 `YsmStruggleTransform` 纯刚体变换；反射或骨骼接口异常时自动安全降级，防止错骨、闪退或渲染污染。
- 仅支持主身体提交和可识别的四边形格式，单批最多 131072 个顶点。独立手模、额外配件和另行绘制的发光层不会单独覆膜。复杂半透明材质、动态修改的透明通道、重叠或动画 UV 可能不完全一致。YSM 的 Java 接口没有任意父子层级，同名异构的骨架可能偏移。
- 相机 16 格内最多为 12 名玩家保存接触记录。更远、超预算或无法配对时按高度显示。模型网格、介质或染色变化会重新取样。洗净、停用模型、重载资源、离开世界或其他玩家长时间不可见会清理记录。
- 视角切换、眨眼或第一人称藏头会改变可见面。用每个面的四角 UV 和相邻顺序重新配对。客户端首次看见某个面时若玩家已离池，只能根据当时姿势估算一次。重复使用同一组 UV 且缺少定位依据时，不能保证胶痕跟随对应骨骼。
- 每人最多记录 32768 个面，每面最多保留 6 条裁切边界。持续翻滚遇到更多边界时会移除冗余边界，或裁去干燥区域最小的可合并边角。此时边缘覆盖会略有扩大。
- 最多缓存 24 个膜纹理键，合计 4194304 个像素。单张 2048 × 2048 皮肤可占满预算。只在帧间回收空闲纹理。超过预算、切换大图等待回收、纹理不可读或像素传输状态不安全时沿用原纹理叠色，深色衣料上的白胶可能偏暗。
- 日志中的 `YSM 2.6.5 player bridge resolved`、`YSM animated foot pair captured` 和 `YSM height coating submitted` 分别表示接口解析、取得双足和提交覆膜。每个标记只记录一次，画面另行验收。

## 验证

- `./gradlew verifyYsmGeometry` 检查缓冲区边界、坐标变换、裁切、材质、接触保持和脚骨回退。`./gradlew verifyYsmGeometry -PysmJar=run/compat/ysm-2.6.5-forge+mc1.20.1-release.jar` 额外只读核对正式包中全部 27 个内置预设（含全部 `wine_fox` 模型）的足部骨链、网格预算，以及 15 个核心挣扎骨骼（`AllBody`、`UpBody`、`Head`、`RightArm`、`RightForeArm`、`RightHand`、`LeftArm`、`LeftForeArm`、`LeftHand`、`RightLeg`、`RightLowerLeg`、`RightFoot`、`LeftLeg`、`LeftLowerLeg`、`LeftFoot`）的 100% 覆盖率。该参数不会把 YSM 加入编译、运行或打包依赖。
- `./gradlew verifyYsmBonePose` 运行纯 Java 姿态数学测试 `YsmBonePoseTest`，验证 `YsmBonePose` 在 6 个受困阶段 × 6 种介质手感、全部 18 套通用 `StrugglePose.Style` 挣扎编舞以及全部 10 套 `StrugglePose.IdleAct` 受困待机演绎下的有限有界输出、2/3/4/6 参重载与 `null` 招式/待机回退一致性、`pulse == 0` 招式不变性与无跳变平滑起势、全部 153 组招式两两区分度、全部 45 组待机演绎两两区分度、蹲伏/救援/挣扎对受困待机演绎的按位抑制、完整 `ActionContext` 八向移动与多动作运动学（前后左右及斜向移动、疾跑、跳拉、蹲伏、救援、受击畏缩）、`SHALLOW -> WAIST` 蹲伏膝角连续性与蹲伏迈步单调无下插、`AllBody.posY` 线性替代混合、解剖学肘/膝/踝关节限位与跨腿长比例垂直抬腿轨迹（无前踢）、左右 `1e-12` 镜像对称性、无二次衰减的线性混合，以及非零绑定姿势（如 Wine Fox 系列的 `±18°` 肩部静息角与 `21_saint` 的 `22.5°` 高跟鞋足部倾角）保留；`Ysm265.BoneRig` / `SavedPose` 与 `beforeDraw` / `livingPost` 写入还原生命周期通过反射与实机 YSM 客户端验收核对，不由 `YsmBonePoseTest` 覆盖。
- `./gradlew verifyYsmStruggleTransform` 验证非标准自定义模型回退所用的玩家局部朝向共轭刚体变换（`0° / 90° / 180° / 270°` 等角度下正向前倾始终沿玩家朝向）、7 步 `PoseStack` 与 `localMatrix` 等价性、浅陷/粘鼠板与深陷阶段枢轴不变性、`preStruggleInverse * (M_world * S * M_model) == S * M_model` 与 `popPose()` 后覆膜矩阵重合，以及 `isStrugglingActive`（含第 0 tick）和 `strugglePulseAt` 的纯函数与边界安全性。

离屏验收时使用隔离的已安装客户端，逐项观察下面的场景。

- 无 YSM、使用原版皮肤、切换 YSM 模型、同屏多人、三个兼容模式、`ysmStruggleAnimation` 开关切换及资源重载。切回原版后检查旧附着记录已清除。
- 面向东南西北四个方向在粘鼠板、浅池与深陷介质中触发挣扎，检查标准预设（含 Wine Fox 系列的 `±18°` 肩部与高跟鞋预设）的 14 关节手臂/躯干/腿部协同动画，以及非标准自定义模型的回退刚体变换：确认鼠标转头视角自然、手持物品定位点与手部对齐、脱困或渲染结束后骨骼按位还原无残留漂移、脚底在板面不乱飘、深陷时头部不剧烈甩动，且拉丝与表面覆膜始终贴合活动中的模型、液面裁切保持水平且无双重位移。
- 同一姿势比较白胶、染色胶、泥浆、淡出和强度归零。分别在不开光影和实际启用光影的情况下观察暗色衣物、裁切边缘、透明孔洞及阴影。
- 从干地正常走入、疾跑进入粘鼠板和胶池。顶到活动范围边缘后先保持按键，再松键。观察急停结束后双脚不再原地迈步。持续按键并耗尽板面胶量，确认步态随实际移动恢复。另外走出窄板或池边，保持拉丝连接并继续疾跑，检查干地上的拘束。单独测试受困小跳、救援和离开后的正常跳跃。
- 分别踩粘鼠板和浅胶池，检查接触中与离开后两脚轮流抬起的胶痕。转身、切换视角后再回看鞋面。走上干地，俯视检查两侧交替出现的同色脚印。入水洗净后检查新脚印停止生成。
- 检查低头、空手和持物、断丝。分别关闭本人模型、其他模型和手部渲染，检查镜头和拉丝是否与各自模型一致。
