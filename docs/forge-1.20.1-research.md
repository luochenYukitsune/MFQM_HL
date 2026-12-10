# MFQM 1.20.1 Forge 反向移植技术调研报告

> **定位与范围**：本文档面向与 `main`（Minecraft `1.21.11` / NeoForge `21.11.45` / Java `21`）同等待遇权重的平行长期分支 **`1.20.1-forge`**（Minecraft `1.20.1` / Forge `47.4.x` / Java `17`）。所有结论均基于真实构建验证、MC `1.20.1` + Forge `47.4.28` 反编译源码及 Modrinth 官方 `1.20.1` Forge 模组包字节码分析（`javap`）。

---

## 一、核心结论与关键发现摘要

1. **工具链已实机跑通（无需降级 Gradle Wrapper）**：
   - 使用 **`net.neoforged.moddev.legacyforge` `2.0.150`** + **Gradle `9.2.1`** + **Forge `1.20.1-47.4.28`** + **Temurin JDK `17.0.21.1+2`** 在独立探针工程成功完成反编译工件生成、Java 17 编译、Mixin `0.8.5` 注解处理（生成 `refmap` 与 `namedToIntermediate.tsrg`）以及 `:reobfJar`（SRG 重混淆）全链路（`BUILD SUCCESSFUL in 16s`）。
   - **关键坑点**：在 `LegacyForge` 中只要声明 `mixin { add ... }`，若源码里尚未包含任何 `@Mixin` 类，`:reobfJar` 会因缺少 `build/mixin/<refmap>.mappings.tsrg` 报错；引入至少一个有效 Mixin 后立即闭环通过。
2. **光影与三方模型兼容远比预期乐观**：
   - **Oculus `1.20.1-1.8.0`** 已采用 **`net.irisshaders.iris`** 包名（与 1.21.11 的 Iris 1.10.8 一致），且 `IrisApi`、`IdMap.readProperties(Path, String)`、`ProgramSource.getVertexSource()/getFragmentSource()`、`WorldRenderingSettings.INSTANCE` 与现行 `IrisIdMapMixin` / `IrisWaterProgramMixin` / `ShaderCompatibility` 基本一致（仅需在模组检测处兼容 `ModList.get().isLoaded("oculus")`）。
   - **3D Skin Layers `1.11.4`**（Forge 1.20.1）保留完全相同的 `dev.tr7zw.skinlayers.api.Mesh` / `OffsetProvider` / `ModelPartInjector` 接口与方法签名；`NativeSkinSurface` 只需把内部 `Capture` 实现的 `VertexConsumer` 从 1.21 `addVertex/setUv/setNormal` 改回 1.20.1 接口，并把 `NativeImage.getPixel` 改为 `getPixelRGBA`。
   - **Embeddium `0.3.31+mc1.20.1`** 使用 `me.jellysquid.mods.sodium.*` 包，当前 MFQM 主线零直接耦合，无需专项适配。
   - **FirstPersonModel `2.7.3`**（Forge 1.20.1）因 1.20.1 无 `EntityRenderState`，`FirstPersonCompatibility` 需改为读取 `FirstPersonAPI.isRenderingPlayer()` / `FirstPersonModelCore.instance.isRenderingPlayer()` 或在 `RenderPlayerEvent.Pre` 中采样。
3. **纯净核心算法零依赖复用率较高，渲染与数据层为主要工程量**：
   - 全仓 `src/main/java` 共 `155` 个类（另 `src/test/java` `18` 个纯 Java 校验套件）；其中 **`21` 个核心算法与样式类完全不导入 Minecraft / NeoForge / Mojang 包**，除去 `Math.clamp`（Java 21 才引入）后可近乎原封不动复用。
   - 真正耗时的大块改造集中在：**54 个客户端文件（尤其 24 个依赖 1.21 `EntityRenderState`/`SubmitNodeCollector` 的渲染与姿态采样器）**、**16 个涉及 `DataComponents` 的物品/配方/方块实体类**、**Forge `Capability` 与 `SimpleChannel` 网络同步**，以及 **1.20.1 复数数据包路径与护甲分层贴图降级**。
4. **MixinExtras 不会由 Forge 47.4.28 自带**：
   - 经检查 `.dev-cache/forge-1.20.1/gradle` 无 `MixinExtras` 工件。`GlueJumpMixin`（`@WrapWithCondition`）与 `OptionalStruggle*Mixin`（`@ModifyExpressionValue`）在 1.20.1 需二选一：**显式通过 `jarJar` 打包 `io.github.llamalad7:mixinextras-forge`**，或把这 3 个简洁 Mixin 改写为原生 Sponge Mixin `@Redirect` / `@Inject(..., cancellable = true)`（推荐后者以减小依赖体积与冲突面）。

---

## 二、一手验证基准与环境规格

### 2.1 官方核心版本（已验证）

| 组件 | 实测版本 / 标识 | 一手来源 |
| :--- | :--- | :--- |
| **Minecraft** | `1.20.1`（`pack_format: 15`） | Forge 1.20.1 工件 |
| **MinecraftForge** | 推荐版 **`47.4.28`**（最新 `47.4.29`） | `files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json` |
| **构建插件** | `net.neoforged.moddev.legacyforge` **`2.0.150`** | `maven.neoforged.net/releases/net/neoforged/moddev/legacyforge/.../maven-metadata.xml` |
| **Gradle / Java** | Gradle **`9.2.1`** + Temurin JDK **`17.0.21.1+2`**（字节码主版本 `61`） | Adoptium API v3 + 探针构建实测 |
| **Java 最小语言级别** | Java `17`（NeoForge `mods.toml` `loaderVersion="[47,)"`） | `forge-1.20.1-47.4.28-sources.jar` |

### 2.2 1.20.1 Forge 生态兼容模组样本（Modrinth 一手字节码核查）

| 模组 | 实测版本号 | 工件名（仅放工作区只读缓存） | 一手关键发现（`javap` 验证） |
| :--- | :--- | :--- | :--- |
| **Oculus** | `1.20.1-1.8.0` | `oculus-mc1.20.1-1.8.0.jar` | `modId="oculus"`（`provides=["iris"]`）；核心包名 **`net.irisshaders.iris`**；`IrisApi`、`IdMap.readProperties(Path, String)`、`ProgramSource`、`WorldRenderingSettings.INSTANCE`（字段 `blockTypeIds` 为 Forge `ChunkRenderTypeSet`）、`ShadowRenderingState.areShadowsCurrentlyBeingRendered()` 均存在且方法签名兼容 |
| **Embeddium** | `0.3.31+mc1.20.1` | `embeddium-0.3.31+mc1.20.1.jar` | `modId="embeddium"`（含 `rubidium` stub）；包名 `me.jellysquid.mods.sodium.*`；无 MFQM 直接耦合点 |
| **3D Skin Layers** | `1.11.4` | `skinlayers3d-forge-1.11.4-mc1.20.1.jar` | `dev.tr7zw.skinlayers.api.Mesh.render(ModelPart, PoseStack, VertexConsumer, int, int, int)`、`OffsetProvider.applyOffset(PoseStack, Mesh)`、`ModelPartInjector.getInjectedMesh()/getOffsetProvider()` 与 1.21.11 `1.11.3` 一致；兼容包内嵌 Java 21 backport stub |
| **FirstPersonModel** | `2.7.3` | `firstperson-forge-2.7.3-mc1.20.1.jar` | `modId="firstperson"`；暴露 `FirstPersonAPI.isRenderingPlayer()`、`FirstPersonModelCore.instance.isRenderingPlayer()`、`LivingEntityRenderStateAccess`；`firstperson.refmap.mixins.json` 对接 1.20.1 SRG 方法 `m_*` |
| **Not Enough Animations** | `1.12.8` | `notenoughanimations-forge-1.12.8-mc1.20.1.jar` | `modId="notenoughanimations"`；Hook `PlayerModel.setupAnim(LivingEntity, float, float, float, float, float)`（`m_6973_`）与 `LevelRenderer.renderLevel`（`m_109599_`），交互方式与 1.21.11 类似 |

---

## 三、全仓静态审计数据（Java & API 变更面）

基于 `src/main/java`（`155` 文件）与 `src/test/java`（`18` 文件）的精确扫描：

### 3.1 Java 21 → Java 17 语法与标准库降级点

| API / 语法点 | 命中文件数 | 总出现次数 | 处理方案 |
| :--- | :---: | :---: | :--- |
| `Math.clamp(...)` | `29` | `85` | 新增共享轻量工具 `CompatMath.clamp(double/float/int/long, min, max)`（或 `Mth.clamp`）统一替换，纯 Java 算法类继续保持零 MC 依赖 |
| `List.getFirst()` / `getLast()` / `reversed()` | `10` | `15` | 替换为 `list.get(0)` / `list.get(list.size() - 1)` / 逆序循环 |
| `java.util.HexFormat` | `1`（`IterationShaderContracts.java`） | `2` | **`HexFormat` 为 Java 17 原生引入**，无需修改，可直接保留 |
| `SequencedCollection` / Switch 模式匹配 / Record 模式匹配 | `0` | `0` | 未使用 |

> **零 MC/Mojang 依赖可直复用的 `21` 个纯 Java 类**：
> - `client/`（11 个）：`CoatingAppearance`、`CoatingVoxels`、`CompactStrandStyle`、`FootprintStrandStyle`、`IterationFluidCompatibility`、`IterationShaderBridge`、`IterationShaderContracts`、`SkinSurfaceContact`、`StrugglePose`、`SurfaceBubbleStyle`、`WetAdhesiveStyle`（仅替换其中 `Math.clamp`）。
> - `gameplay/`（8 个）：`AdhesiveContact`、`AdhesiveMotion`、`AdhesiveRules`、`LegacyResistance`、`ResidualDragRules`、`SinkingMaterial`、`SinkingMotion`、`StruggleRules`。
> - `worldgen/`（2 个）：`MucusBlossomLayout`、`VanillaStructureBoardRules`。
> - 对应 `src/test/java/` 下所有无 MC 启动依赖的独立 Java 断言测试均可继续由 `.\gradlew.bat build` 驱动运行。

### 3.2 1.21.11 NeoForge → 1.20.1 Forge API 变更面分布

| 变更类别 | 命中文件数 | 命中次数 | 1.20.1 Forge 对应替换路径（已核实源码） |
| :--- | :---: | :---: | :--- |
| `net.neoforged.*` 包与事件总线 | `62` | `231` | `net.minecraftforge.*`、`DeferredRegister`、`FMLJavaModLoadingContext.get().getModEventBus()`、`MinecraftForge.EVENT_BUS`（部分事件签名略有差异，如 Forge 实体 tick/living tick 为 `LivingEvent.LivingTickEvent`、客户端 tick 为 `TickEvent.ClientTickEvent` 等） |
| `Identifier` | `41` | `169` | `net.minecraft.resources.ResourceLocation`（静态构造 `new ResourceLocation(...)` / `ResourceLocation.tryParse(...)`） |
| `EntityRenderState` / `SubmitNodeCollector` / `RenderTypes` | `24` | `131` | **最大重写块**：退回 1.20.1 `EntityRenderer.render(T, float yaw, float partialTick, PoseStack, MultiBufferSource, int light)` 与 `RenderLayer.render(...)` 即时提交管线（详情见第四节） |
| `EntitySpawnReason` | `17` | `58` | 替换为 `MobSpawnType` / 无 spawn reason 的 `EntityType.create(Level)` |
| `DataComponents` / `BlockItemStateProperties` | `16` | `54` | **无组件系统**：退回 `ItemStack.getOrCreateTag()` / `CompoundTag` 存储靴子绑定色、液体枪弹药等；`StickyBoardItem` 自定义 `BlockEntityTag` 或覆写 `place` 状态读写 |
| `RegistryAccess.lookupOrThrow` / `HolderLookup.Provider` | `14` | `21` | `registryAccess().registryOrThrow(Registries.*)` |
| `TagValueInput` / `ValueOutput` | `13` | `43` | 替换为 `CompoundTag` 的 `saveAdditional(CompoundTag)` / `load(CompoundTag)`、`addAdditionalSaveData(CompoundTag)` / `readAdditionalSaveData(CompoundTag)` |
| `Item/BlockBehaviour.Properties.setId(...)` | `10` | `19` | **1.20.1 无 `.setId(...)`**，直接移除相关调用，由 `DeferredRegister` 自动命名 |
| `VertexConsumer.addVertex / setUv / setNormal` | `5` | `19` | 1.20.1 `VertexConsumer`：`vertex(x,y,z).color(r,g,b,a).uv(u,v).overlayCoords(u,v).uv2(u,v).normal(nx,ny,nz).endVertex()`，注意**必须显式调用 `.endVertex()`** 且 `matrix.normal()` 变换用 `pose.normal()` |
| `StreamCodec` / `CustomPacketPayload` | `5` | `33` | 替换为 `NetworkRegistry.newSimpleChannel(ResourceLocation, ...)` + `FriendlyByteBuf` 编解码与 `NetworkEvent.Context` |
| `AttachmentType` | `4` | `18` | 替换为 Forge **`Capability<SinkingState>` + `AttachCapabilitiesEvent<Entity>` + `ICapabilitySerializable<CompoundTag>` + `PlayerEvent.Clone` + 同步包** |
| `FluidType` / `RegisterClientExtensionsEvent` | `4` | `24` | `net.minecraftforge.fluids.FluidType` + 覆写 `FluidType.initializeClient(Consumer<IClientFluidTypeExtensions>)` + `ForgeFlowingFluid.Source` / `Flowing` |
| `BiomeModifier` | `3` | `12` | `net.minecraftforge.common.world.BiomeModifier` + `ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS` + `Codec`（`ExtraCodecs` / `RecordCodecBuilder`，而非 NeoForge 1.21 `MapCodec` 的注册方式） |

---

## 四、关键子系统逐项移植方案与源码核查细节

### 4.1 构建、入口、Mixin 与 Access Transformer
1. **Gradle 与 Meta**：
   - `settings.gradle` 增加 `https://maven.minecraftforge.net/` 与 `https://maven.neoforged.net/releases`。
   - `build.gradle` 使用 `id 'net.neoforged.moddev.legacyforge' version '2.0.150'`、`java.toolchain.languageVersion = JavaLanguageVersion.of(17)`、`archivesName = "MFQM-forge-${minecraft_version}"`、`mixin { add sourceSets.main, 'mfqm.refmap.json' }`。
   - `src/main/resources/META-INF/mods.toml` 替代 `neoforge.mods.toml`（移除 `enumExtensions` 字段，依赖声明改为 `forge` `[47.4,)` 与 `minecraft` `[1.20.1]`）。
   - `src/main/java/.../mixin/StruggleArmPoseMixin.java`：在 Forge 的右臂姿势阶段应用一次性挣扎姿势，不使用 `META-INF/enumextensions.json`。正式客户端可能先初始化原版姿势的枚举分发表，运行时再新增 `ArmPose` 会越界。
   - 手动从 Forge 任务分支触发 `CI`，可在 GitHub 的 Linux runner 用独立 Xvfb 和 Mesa 软件 OpenGL 串行验证纯 Forge 与 FirstPersonModel。`tools/smoke_forge_offscreen.py` 装载经过重混淆的发布 JAR，校验官方 Forge/FirstPersonModel 工件，不使用开发映射，也不启动本机游戏窗口。自动 PR CI 仍只跑无头构建与静态校验。
2. **`mfqm.mixins.json`（极关键差异）**：
   - **SRG 重混淆**：1.20.1 运行时使用 SRG 混淆名，`mfqm.mixins.json` 必须设 `"compatibilityLevel": "JAVA_17"` 且声明 `"refmap": "mfqm.refmap.json"`。
   - **Vanilla/Forge Mixin 必须移除 `remap = false`**，由 Mixin AP 借助 `namedToIntermediate.tsrg` 生成 `refmap`：
     - `GlueJumpMixin`：目标 `LivingEntity.aiStep()` 中 exact 3 处 `jumpInFluid(Lnet/minecraftforge/fluids/FluidType;)V`（已确认 1.20.1 源码刚好也是 3 处：通用流体、`LAVA_TYPE`、`WATER_TYPE`）与 `jumpFromGround()V`、`travel(Lnet/minecraft/world/phys/Vec3;)V`。建议将 `@WrapWithCondition` 改为 `@Redirect`（对 `jumpInFluid` 与 `jumpFromGround` 条件跳过），避免强制引入 MixinExtras 依赖。
     - `CaptureTeleportMixin` & `CaptureEntityTeleportMixin`：1.20.1 **不存在 `TeleportTransition`**；需改注入 `ServerPlayer.changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;`、`Entity.changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;` 及同维度/跨维 `teleportTo(Lnet/minecraft/server/level/ServerLevel;...)`。
     - `OptionalStruggleMenuMixin` & `OptionalStruggleConflictMixin`：**包名变更**——1.20.1 为 `net.minecraft.client.gui.screens.controls.KeyBindsList`（而非 1.21 的 `...screens.options.controls...`），`<init>` 与 `KeyEntry.refreshEntry()` 中读取 `Options.keyMappings` 的结构已确认完全存在（2 处）。将 `@ModifyExpressionValue` 改为 `@Redirect` 拦截 `GETFIELD net/minecraft/client/Options.keyMappings:[Lnet/minecraft/client/KeyMapping;` 或同样按需启用 MixinExtras。
     - `StructureStartMixin`（如从 PR #5 合并后合入 1.20.1）：`StructureStart.placeInChunk(WorldGenLevel, StructureManager, ChunkGenerator, RandomSource, BoundingBox, ChunkPos)` 签名在 1.20.1 **完全一致**，仅需去掉 `remap = false` 让其重映射至 `m_226851_`（对应 SRG）。
   - **第三方 Mod `@Pseudo` Mixin 保留 `remap = false`**：`IrisIdMapMixin`（`net.irisshaders.iris.shaderpack.IdMap`）与 `IrisWaterProgramMixin`（`net.irisshaders.iris.shaderpack.programs.ProgramSource`）在 Oculus 1.8.0 中签名经 `javap` 验证一致。
3. **Access Transformer (`META-INF/accesstransformer.cfg`)**：
   - `RecipeManager.recipes`：`LegacyForge` / Forge 1.20.1 需注意 SRG 字段名 `f_44007_`（`public net.minecraft.world.item.crafting.RecipeManager f_44007_ # recipes`，类型为 `Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>>`，需同步修改 `CompatRecipes` 中直接读写 `recipes` 的逻辑，不再有 1.21 `RecipeMap`）。
   - `ItemInHandRenderer.renderArmWithItem`：在 1.20.1 参数类型为 `MultiBufferSource` 而非 `SubmitNodeCollector`（SRG `m_109346_`），检查实际调用点后按 `LegacyForge` AT 命名规范测试验证。

### 4.2 服务端逻辑、存储与网络（`gameplay/`、`entity/`、`registry/`、`compat/`）
- **状态存储（`AttachmentType` → `Capability`）**：
  - 定义 `Capability<SinkingState>` + `CapabilityManager.get(new CapabilityToken<>() {})`。
  - `AttachCapabilitiesEvent<Entity>` 对 `LivingEntity`（以及需要状态追踪的实体）附加 `SinkingStateProvider`（实现 `ICapabilitySerializable<CompoundTag>`），`PlayerEvent.Clone` 按需复制/重置状态。
- **网络与配置同步（`ModNetworking` + `SinkingState`）**：
  - 使用 `NetworkRegistry.newSimpleChannel(new ResourceLocation(MOD_ID, "main"), () -> PROTOCOL_VERSION, ...)`（沿用协议版本号概念）。
  - 所有封包（粘着同步、挣扎动作、配置同步 `SyncedAdhesiveConfig`）从 `StreamCodec` 改写为静态 `encode(Packet, FriendlyByteBuf)` / `decode(FriendlyByteBuf)` + `handle(Supplier<NetworkEvent.Context>)`（注意在 `ctx.enqueueWork(...)` 内分发）。
- **实体与方块的物品 NBT 持久化**：
  - `StuckBootsEntity` / `BootRecovery` / `LiquidGunItem` / `Consumables` / `StickyBoardItem`：`DataComponents.CUSTOM_DATA`、`DAMAGE`、`DYED_COLOR` 等全部切换为 1.20.1 `ItemStack` Tag（`CompoundTag`）与 `DyedItemColor`（`DyeableLeatherItem` 逻辑或 `display.color`）；实体序列化采用 1.20.1 `CompoundTag` API。
- **配方兼容性系统（`CompatRecipes` / `CompatConditions`）**：
  - 1.20.1 没有 1.21 的 `ConditionCodec` / `ICondition` 注册方式，改为 Forge **`ICondition` + `IConditionSerializer<T>`**（通过 `CraftingHelper.register(serializer)`）。
  - `RecipeManager.recipes` 在 1.20.1 是 `Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>>`（外层为 `ImmutableMap` 或可替换 Map，`byName` 为 `f_199900_`），需同步替换 `CompatRecipes` 与 `ModPortChecks` 的静态/运行时替换逻辑。
- **世界生成（`worldgen/`）**：
  - `TerrainBiomeModifier` 与 `GluePoolBiomeModifier`：使用 Forge `BiomeModifier`（`net.minecraftforge.common.world.BiomeModifier` + `ModifiableBiomeInfo.BiomeInfo.Builder`）与 `ForgeRegistries.Keys.BIOME_MODIFIER_SERIALIZERS`，JSON `"type"` 由 `"neoforge:..."` 改为 `"forge:..."` / `"mfqm:..."`。
  - **PR #5 同步提醒**：当前 `main` 上 PR #5（4 项改进：粘鼠板胶丝锁底与深度分层、原版结构 `StructureStartMixin`、`persistentSoleResidue` 持久开关、`LegacyTerrainFeature` 河海/水面过滤）待审核合并后，应在 `1.20.1-forge` 立项/实施期一并纳入基线，避免老坑重现。

### 4.3 客户端渲染全量降级（最大工作量：`client/` 共 `54` 个文件）
1.21.11 采用先在 `extractRenderState` 提取不可变 `EntityRenderState` 再由 `SubmitNodeCollector` 延迟提交的两段式管线；1.20.1 Forge 采用经典的即时 `PoseStack` + `MultiBufferSource` 管线：

| 客户端模块 | 1.21.11 现况 | 1.20.1 Forge 改造策略 |
| :--- | :--- | :--- |
| **`AdhesiveTetherRenderer`、`FootprintStrandRenderer`、`HelperRenderer`** | 继承 1.21 `EntityRenderer<E, State>` + `submit(State, PoseStack, SubmitNodeCollector, CameraRenderState)` | 改回 `EntityRenderer<E>` 的 `render(E entity, float entityYaw, float partialTick, PoseStack pose, MultiBufferSource buffer, int packedLight)`，直接从 `buffer.getBuffer(RenderType.entityTranslucent(...))` 发射顶点；纯几何内核（`WetAdhesiveStyle` / `CompactStrandStyle` / `FootprintStrandStyle` / `SurfaceBubbleStyle` / `PackedQuads` / 空间分桶优化）**100% 保留复用** |
| **`MuddyPlayerLayer` + `GlueCoatingRenderer`** | `RenderLayer<AvatarRenderState, PlayerModel>` + 1.21 延迟提交 | 改回 `RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>` 挂接于 `EntityRenderersEvent.AddLayers`；`render(PoseStack, MultiBufferSource, int, AbstractClientPlayer, ...)` |
| **`AdhesiveFeetSampler` + `NativeSkinSurface`** | 采样 `AvatarRenderState` 与多种 `AnimalRenderState`（含 1.21 暖/冷猪牛鸡变种模型） | **重点适配**：1.20.1 **没有 `WARM_COW` / `COLD_COW` / `COLD_PIG` / `COLD_CHICKEN` 变种模型**（仅 `COW`、`PIG`、`SHEEP`、`CHICKEN`、`CAT`、`WOLF`、`RABBIT` 及幼年型），采样 `EntityRendererProvider.Context` 烘焙模型后直接调用 `model.prepareMobModel` + `setupAnim(entity, ...)`；`NativeSkinSurface` 的 `Capture` 改写为 1.20.1 `VertexConsumer`（含 `endVertex()`），`NativeImage.getPixel` → `getPixelRGBA` |
| **`FirstPersonCompatibility` & `FirstPersonTetherProof`** | 读取 `AvatarRenderState` 上的 `LivingEntityRenderStateAccess.isCameraEntity()` | 1.20.1 `LivingEntityRenderer` 无 `RenderState` 参数传给第三方（`PlayerRenderer` 直接绘）；改由 `FirstPersonAPI.isRenderingPlayer()` / `FirstPersonModelCore.instance.isRenderingPlayer()` 与 `Minecraft.getInstance().options.getCameraType().isFirstPerson()` 配合渲染回调完成第一人称腿部矩阵对齐与隐藏控制 |
| **`FlatCoatingTextures` / `TranslucentGeometry`** | `vertexConsumer.addVertex(...)` | 统一替换为 1.20.1 `vertex(...).color(...).uv(...).overlayCoords(...).uv2(...).normal(...).endVertex()` |
| **`StruggleClient` / `StrugglePose`** | Hook `AvatarRenderState` | 在 `PlayerModel.setupAnim` 或 `RenderPlayerEvent.Pre` 中注入挣扎姿态参数；`StrugglePose` 纯数学可完全复用 |
| **流体客户端外观 & 染色（`ModFluids` + `ClientModEvents`）** | `RegisterClientExtensionsEvent` | 改用 `FluidType.initializeClient(Consumer<IClientFluidTypeExtensions>)`（内置 16 色 `getTintColor` 与流动/静止贴图路径）；16 色流体与桶颜色注册改用 `RegisterColorHandlersEvent.Item` / `Block` |
| **泥沼草皮/黏土粒、脚印粒子、客户端事件** | NeoForge client events | 迁移至 `ParticleEngine` / `RegisterParticleProvidersEvent`、`RenderLevelStageEvent`、`TickEvent.ClientTickEvent`、`InputEvent` |

---

## 五、资源文件、数据生成与 CI 工具降级清单

1. **资源包格式与 Mojang 资产规范（`1.21.11` → `1.20.1`）**：
   - `pack.mcmeta`：`pack_format` 由新版降为 **`15`**，移除 1.21 新增的高版本 `supported_formats` 字段以免旧版加载器警告。
   - **物品定义（重大结构差异）**：当前仓库 `src/main/resources/assets/mfqm/items/*.json` 有 **`642` 个**（1.21.4+ 新增 `items/` 定义体系），而 `models/item/*.json` 仅有 `54` 个——共有 **`589` 个方块/变体物品（主要是各颜色流体方块、变种流沙方块等）仅有 `items/*.json` 而没有 `models/item/*.json`**！**1.20.1 完全不识别 `assets/mfqm/items/*.json`**，必须在移植数据生成/脚本补全全套 `models/item/*.json`（并在清理后移除无用的 `items/*.json` 或保留脚本生成）。
   - **护甲模型贴图（重要遗漏风险）**：当前仓库使用 1.21.2+ 的 `assets/mfqm/equipment/*.json`（共 `5` 组：救生衣、涉水靴、防毒面具等）；**1.20.1 不识别 `equipment/*.json`**，必须将现有护甲贴图按原版路径规范放到 `assets/mfqm/textures/models/armor/<name>_layer_1.png` / `_layer_2.png`，并在 `ArmorItem.getArmorTexture(...)`（`IForgeItem`）返回完整贴图路径。
2. **数据包（`data/mfqm/`）目录复数化与 Schema 降级**：
   - **全部奇数年 → 复数目录**（MC `1.20.1` 要求复数，MC `1.21` 改成了单数）：
     - `data/mfqm/recipe/`（208 个） → `data/mfqm/recipes/`
     - `data/mfqm/loot_table/`（53 个） → `data/mfqm/loot_tables/`
     - `data/mfqm/tags/block/`、`tags/item/`、`tags/fluid/`、`tags/entity_type/`、`tags/damage_type/` → 改为 `tags/blocks/`、`tags/items/`、`tags/fluids/`、`tags/entity_types/`、`tags/damage_types/`（注意连同 `data/minecraft/tags/damage_type/` 一并改复数，且 Datagen Provider 需同步改用 1.20.1 构造器）。
     - `data/mfqm/neoforge/biome_modifier/`（6 个） → `data/mfqm/forge/biome_modifier/`。
   - **配方 JSON 字段差异**：1.20.1 配方输出字段为 `"result": { "item": "..." }`（而非 1.21 的 `"id"`）；条件字段为 `"forge:conditions"`（而非 `"neoforge:conditions"`）；`minecraft:crafting_shaped` `key` 支持 `{"item": ...}` / `{"tag": ...}`；有/无序合成及自定义配方序列化器 `RecipeSerializer` / `Recipe` 也需按 1.20.1 接口重写。
   - **`ArmorItem` 材料 & 配方**：1.20.1 使用 `ArmorMaterial` 接口枚举实现，而非 1.21 的 `Holder<ArmorMaterial>` 注册表机制。
3. **验证脚本与 CI/Release 工作流适配**：
   - `tools/verify_jar.py`：改为校验 `META-INF/mods.toml`、`[1.20.1]`、`[47.4,)`、Java `17` 字节码版本 **`61`**、以及复数路径 `data/minecraft/tags/damage_types/`。
   - `tools/verify_port.py`：同步检查 1.20.1 `models/item/` 与 `data/mfqm/recipes/`、`forge/biome_modifier/`。
   - `.github/workflows/ci.yml` & `release.yml`：`setup-java` 改为 JDK `17`（若 `LegacyForge` 需要内部运行器 JDK 21，可按实测确认 setup-java + toolchain 配置），触发分支扩展至 `1.20.1-forge`，打包前缀改为 `MFQM-forge-1.20.1-*`。

---

## 六、双主干分支治理与版本同步策略

1. **平行主干平等权重**：
   - `main`：Minecraft `1.21.11` / NeoForge `21.11.45` / Java `21`（物理工作树 `wt-main/`，仅快进同步 `origin/main`）。
   - `1.20.1-forge`：Minecraft `1.20.1` / Forge `47.4.28` / Java `17`（工作树 `wt-1.20.1-forge/`，与 `main` 平行独立演进）。
2. **单向显式移植，绝不交叉 `git merge`**：
   - 严禁把 `main` 直接 `git merge` 到 `1.20.1-forge`（反之亦然），否则大量 1.21 API 与目录结构会直接污染目标主干。
   - 对“纯规则算法 / 物理常量 / 贴图 / 本地化 / Bugfix”（例如后续 PR #5 合并进 `main` 的 4 项修复），采用人工核对 + `cherry-pick` 纯逻辑补丁或复刻实现的方式双向同步。
3. **隔离工作区环境**：
   - JDK 21 继续由 `.tools/env.ps1` 自动作为默认选择服务于 `main`；
   - 运行 `1.20.1-forge` 构建时显式设置进程级 `$env:JAVA_HOME = '<workspace>\.tools\jdk17\jdk-17.0.21.1+2'` 与独立 `$env:GRADLE_USER_HOME = '<workspace>\.dev-cache\forge-1.20.1\gradle'`，彻底隔离双端 Gradle 缓存与 JDK 工具链。

---

## 七、建议分阶段施工路线图（后续实施参考）

| 阶段 | 目标与交付物 | 预计涵盖范围 | 核心验证门禁 |
| :--- | :--- | :--- | :--- |
| **Phase 1：骨架与纯逻辑地基** | 切通 1.20.1 Forge 编译，跑通全部纯 Java 算法测试 | 替换 `build.gradle`/`mods.toml`/`pack.mcmeta`、`Math.clamp`/Java 17 兼容工具、迁移 `21` 个纯 Java 类与全套 `*Test.java` | `.\gradlew.bat check` 编译通过且所有独立 Java 校验套件全绿 |
| **Phase 2：服务端、注册表与世界生成** | 完整服务端加载、存档、物理与 16 色胶水逻辑 | `ModBlocks`/`ModItems`/`ModFluids`/`ModEntities`、`SinkingState` Capability + `SimpleChannel` 网络包、`QuicksandPhysics`/`AdhesionController`、DataComponents → NBT、`GlueJumpMixin`/`Capture*Mixin`/`StructureStartMixin`、`LegacyTerrainFeature`/`VanillaStructureStickyBoards` + 复数资源与 `models/item/` 生成 | `tools/smoke_port.py` 专用服端全量游戏性断言通过（含结构生成与水洗机制） |
| **Phase 3：客户端即时渲染与第一人称/光影兼容** | 恢复湿膜、立体拉丝、脚印拉丝与三模兼容 | 重写 `AdhesiveTetherRenderer`/`FootprintStrandRenderer`/`GlueCoatingRenderer`/`MuddyPlayerLayer`/`AdhesiveFeetSampler`/`NativeSkinSurface`（含 `FirstPerson` 与 `3D Skin Layers` 兼容）、Oculus `1.8.0` 桥接与 `FluidType` 客户端染色 | 客户端实机/冒烟启动、无材质丢失、`Oculus + Embeddium + FirstPerson + 3D Skin Layers + NEA` 联调验证 |
| **Phase 4：CI、校验工具与发布收口** | 打通 1.20.1 Forge CI 与交付 | 适配 `tools/verify_jar.py`、`tools/verify_port.py`、`.github/workflows/`、合并同步 `main` 已上线的 PR #5 修复，构建首个 1.20.1 Forge 测试 JAR 供实测 | `.\gradlew.bat build` + 全部 Python 验证 + 服务端/客户端烟雾测试通过 |
