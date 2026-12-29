package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.entity.ConnectorEntity;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.registry.ModBlockEntities;
import com.mfqm.morefunquicksandmod.registry.ModBlocks;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mfqm.morefunquicksandmod.registry.ModFluids;
import com.mfqm.morefunquicksandmod.registry.ModItems;
import com.mfqm.morefunquicksandmod.registry.ModParticles;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EndermanModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ConfigScreenHandler;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RegisterParticleProvidersEvent;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.ItemTooltipEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.lwjgl.glfw.GLFW;

/** Dist-gated client entry point. No client classes are referenced by the common mod constructor. */
@Mod.EventBusSubscriber(modid = MFQM.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class MfqmClient {
    public static final ModelLayerLocation BLOB_MODEL = new ModelLayerLocation(MFQM.id("blob"), "main");
    public static final ModelLayerLocation BEE_MODEL = new ModelLayerLocation(MFQM.id("bee"), "main");
    private static final ResourceLocation GUI_ICONS_LOCATION = new ResourceLocation("textures/gui/icons.png");
    private static final String CONTROLS = "key.categories.mfqm.controls";
    private static final KeyMapping REEL = new KeyMapping("key.mfqm.reel_in", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, CONTROLS);
    private static final KeyMapping STRUGGLE = new KeyMapping("key.mfqm.struggle", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, CONTROLS);
    private static final KeyMapping RELEASE = new KeyMapping("key.mfqm.release", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, CONTROLS);
    private static final StrugglePrompt.Tracker PROMPT_TRACKER = new StrugglePrompt.Tracker();
    private static boolean previousJump, previousSneak, previousMoving, previousSprint, pendingStruggle, pendingSwapSuppression;
    private static int previousMoveForward, previousMoveStrafe;
    private static int inputTicks;
    private static final LegacyCoatingModel WIDE_COATING = new LegacyCoatingModel(false);
    private static final LegacyCoatingModel SLIM_COATING = new LegacyCoatingModel(true);

    @Mod.EventBusSubscriber(modid = MFQM.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModEvents {
        @SubscribeEvent
        public static void setup(FMLClientSetupEvent event) {
            ModList.get().getModContainerById(MFQM.MOD_ID).ifPresent(container ->
                    container.registerExtensionPoint(ConfigScreenHandler.ConfigScreenFactory.class,
                            () -> new ConfigScreenHandler.ConfigScreenFactory((minecraft, parent) -> new MfqmConfigScreen(parent))));
            PlayerAnimatorCompatibility.init();
            com.mfqm.morefunquicksandmod.block.StickyBoardBlock.clientConcealedHint = (level, pos) -> {
                var player = Minecraft.getInstance().player;
                if (player != null && (player.isCreative() || player.isSpectator())) {
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD,
                            pos.getX() + 0.5, pos.getY() + 0.14, pos.getZ() + 0.5, 0.0, 0.005, 0.0);
                }
            };
        }

        @SubscribeEvent
        public static void keys(RegisterKeyMappingsEvent event) {
            event.register(REEL);
            event.register(STRUGGLE);
            event.register(RELEASE);
        }

        @SubscribeEvent
        public static void models(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(BLOB_MODEL, LegacyBlobModel::layer);
            event.registerLayerDefinition(BEE_MODEL, LegacyBeeModel::layer);
        }

        @SubscribeEvent
        public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(ModEntities.VORE_SLIME.get(), BlobRenderer::new);
            event.registerEntityRenderer(ModEntities.MUDDY_BLOB.get(), BlobRenderer::new);
            event.registerEntityRenderer(ModEntities.SAND_BLOB.get(), BlobRenderer::new);
            event.registerEntityRenderer(ModEntities.TAR_SLIME.get(), BlobRenderer::new);
            event.registerEntityRenderer(ModEntities.BEE.get(), MfqmBeeRenderer::new);
            event.registerEntityRenderer(ModEntities.TENTACLES.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.MUD_TENTACLES.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.BUBBLE.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.TAR_TREADS.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.SLIME_HOLE.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.LONG_STICK.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.ROPE.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.HOOK.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.RESCUE.get(), HelperRenderer::new);
            event.registerEntityRenderer(ModEntities.SINKING_POTION.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(ModEntities.LIQUID_BALL.get(), ThrownItemRenderer::new);
            event.registerEntityRenderer(ModEntities.ADHESIVE_TETHER.get(), AdhesiveTetherRenderer::new);
            event.registerEntityRenderer(ModEntities.STUCK_BOOTS.get(), StuckBootsRenderer::new);
            for (String type : new String[]{"blossom", "larvae", "meat_wall"}) {
                event.registerBlockEntityRenderer(ModBlockEntities.byId(type), MechanismRenderer::new);
            }
        }

        @SubscribeEvent
        public static void particles(RegisterParticleProvidersEvent event) {
            event.registerSpriteSet(ModParticles.MUD_BUBBLE.get(), MudBubbleParticle.Provider::new);
            event.registerSpriteSet(ModParticles.STICKY_FOOTPRINT.get(), StickyFootprintParticle.Provider::new);
        }

        @SubscribeEvent
        public static void itemColors(RegisterColorHandlersEvent.Item event) {
            event.register(LegacyFluidRendering::glueBucketItemColor, ModItems.byId("glue_bucket"));
            event.register(LegacyFluidRendering::stickyBoardItemColor, ModItems.byId("sticky_board"));
        }

        @SubscribeEvent
        public static void blockColors(RegisterColorHandlersEvent.Block event) {
            event.register(LegacyFluidRendering::stickyBoardBlockColor, ModBlocks.byId("sticky_board"));
        }

        @SubscribeEvent
        public static void coatingReload(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener(new SimplePreparableReloadListener<Void>() {
                @Override
                protected Void prepare(ResourceManager resources, ProfilerFiller profiler) {
                    return null;
                }

                @Override
                protected void apply(Void unused, ResourceManager resources, ProfilerFiller profiler) {
                    GlueCoatingRenderer.clear();
                    YsmCompatibility.clear();
                    StruggleClient.clear();
                    PlayerAnimatorCompatibility.clear();
                }
            });
        }

        @SubscribeEvent
        public static void playerLayers(EntityRenderersEvent.AddLayers event) {
            for (String skin : event.getSkins()) {
                var renderer = event.getSkin(skin);
                if (renderer instanceof PlayerRenderer playerRenderer) {
                    playerRenderer.addLayer(new MuddyPlayerLayer(playerRenderer, "slim".equals(skin)));
                }
            }
        }

        private ModEvents() {}
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void ysmPre(RenderLivingEvent.Pre<?, ?> event) {
        YsmCompatibility.livingPre(event);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void ysmPost(RenderLivingEvent.Post<?, ?> event) {
        YsmCompatibility.livingPost(event);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void mobRenderPre(RenderLivingEvent.Pre<?, ?> event) {
        if (event.isCanceled() || event.getEntity() instanceof Player || ShaderCompatibility.shadowPass()) return;
        if (event.getRenderer().getModel() instanceof HumanoidModel<?> model && !(model instanceof EndermanModel<?>)) {
            StruggleClient.captureMob(event.getEntity(), model, event.getPartialTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void mobRenderPost(RenderLivingEvent.Post<?, ?> event) {
        if (!(event.getEntity() instanceof Player) && event.getRenderer().getModel() instanceof HumanoidModel<?> model) {
            StruggleClient.clearModelPose(model);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void playerRenderPre(RenderPlayerEvent.Pre event) {
        if (YsmCompatibility.replaces(event.getEntity(), false)) return;
        StruggleClient.capture(event.getEntity(), event.getRenderer().getModel(), event.getPartialTick());
        if (event.getEntity() instanceof AbstractClientPlayer player) {
            FirstPersonCompatibility.beginCapture(player);
        }
    }

    @SubscribeEvent
    public static void playerRenderPost(RenderPlayerEvent.Post event) {
        StruggleClient.clearModelPose(event.getRenderer().getModel());
        if (event.getEntity() instanceof AbstractClientPlayer player) {
            FirstPersonCompatibility.capture(player, event.getPartialTick());
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void struggleHand(RenderHandEvent event) {
        StruggleClient.hand(event);
    }

    @SubscribeEvent
    public static void struggleCamera(ViewportEvent.ComputeCameraAngles event) {
        StruggleClient.camera(event);
    }

    @SubscribeEvent
    public static void worldRenderStage(RenderLevelStageEvent event) {
        // Some shader pipelines skip the sky stage. Both entry points precede entity drawing.
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY
                || event.getStage() == RenderLevelStageEvent.Stage.AFTER_CUTOUT_BLOCKS) {
            AdhesiveTetherRenderer.beginEntityPass(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !ShaderCompatibility.shadowPass()) {
            try {
                AdhesiveTetherRenderer.renderDeferred(event);
                FootprintStrandRenderer.render(event);
            } finally {
                YsmCompatibility.end();
            }
        }
    }

    @SubscribeEvent
    public static void renderFrame(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            FirstPersonCompatibility.beginFrame();
            AdhesiveTetherRenderer.beginFrame();
            FirstPersonTetherProof.beginFrame();
            FlatCoatingTextures.beginFrame();
            YsmCompatibility.beginFrame();
        }
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        resetInputState();
        StruggleClient.clear();
        PlayerAnimatorCompatibility.clear();
    }

    @SubscribeEvent
    public static void onPlayerClone(ClientPlayerNetworkEvent.Clone event) {
        resetInputState();
        StruggleClient.clear();
        PlayerAnimatorCompatibility.clear();
    }

    @SubscribeEvent
    public static void adhesiveTooltip(ItemTooltipEvent event) {
        var item = event.getItemStack().getItem();
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        if (!key.getNamespace().equals(MFQM.MOD_ID)) return;
        String[] hints = switch (key.getPath()) {
            case "glue_bucket" -> new String[]{"tooltip.mfqm.glue"};
            case "sticky_board" -> new String[]{"tooltip.mfqm.sticky_board"};
            case "gas_mask" -> new String[]{"itemGasMask.instruction"};
            case "life_jacket" -> new String[]{"tooltip.mfqm.life_jacket"};
            case "wading_boots" -> new String[]{"tooltip.mfqm.wading_boots"};
            case "sinking_potion" -> new String[]{"itemSinkingPotion.Text"};
            case "splash_sinking_potion" -> new String[]{"itemSPotion.Text"};
            case "hot_chocolate" -> new String[]{"itemHotChocolate.Text"};
            case "broken_grappling_hook" -> new String[]{"itemGrapplingHookBRK.instruction1", "itemGrapplingHookBRK.instruction2"};
            default -> new String[0];
        };
        for (String hint : hints) {
            event.getToolTip().add(Component.translatable(hint).withStyle(ChatFormatting.GRAY));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void arm(RenderArmEvent event) {
        if (!ModConfig.CLIENT.coverPlayerWithMud.get() || YsmCompatibility.replaces(event.getPlayer(), true)) return;
        var coat = MuddyPlayerLayer.Coating.snapshot(QuicksandPhysics.state(event.getPlayer()));
        if (coat.level() <= 0 || coat.ticks() <= 50) return;
        boolean slim = "slim".equals(event.getPlayer().getModelName());
        var model = slim ? SLIM_COATING : WIDE_COATING;
        var arm = event.getArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        arm.resetPose();
        arm.visible = true;
        arm.zRot = event.getArm() == HumanoidArm.RIGHT ? 0.1F : -0.1F;
        if (Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(event.getPlayer()) instanceof PlayerRenderer nativeRenderer) {
            var sleeve = event.getArm() == HumanoidArm.RIGHT ? nativeRenderer.getModel().rightSleeve : nativeRenderer.getModel().leftSleeve;
            GlueCoatingRenderer.submit(arm, event.getArm() == HumanoidArm.RIGHT ? "right_arm" : "left_arm", slim, coat,
                    event.getPoseStack(), event.getMultiBufferSource(), event.getPackedLight(), true, true, sleeve,
                    event.getPlayer().getSkinTextureLocation());
        }
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            beforeTick();
        } else if (event.phase == TickEvent.Phase.END) {
            tick();
        }
    }

    static boolean isLocallyTrapped(Player player) {
        if (player == null || !player.isAlive() || AdhesionController.exempt(player)) return false;
        var state = QuicksandPhysics.state(player);
        if (!state.material.isEmpty() || state.adhesiveConnections > 0) return true;
        return player.level() != null && AdhesionController.trappingBoard(player, player.level()) != null;
    }

    /** Returns the rebindable struggle KeyMapping (never hardcoded to a specific key). */
    public static KeyMapping struggleKeyMapping() {
        return STRUGGLE;
    }

    /** Live translated label for the player's currently bound struggle key (or jump fallback when disabled/unbound). */
    public static Component activeStruggleKeyLabel(Minecraft minecraft, StrugglePrompt.Kind kind) {
        if (kind != null && kind.usesDedicatedKey() && !STRUGGLE.isUnbound()) {
            return STRUGGLE.getTranslatedKeyMessage();
        }
        return minecraft != null && minecraft.options != null
                ? minecraft.options.keyJump.getTranslatedKeyMessage()
                : Component.empty();
    }

    static StrugglePrompt.Tracker promptTracker() {
        return PROMPT_TRACKER;
    }

    public static void beforeTick() {
        var game = Minecraft.getInstance();
        boolean suppress = pendingSwapSuppression;
        pendingSwapSuppression = false;
        if (ModConfig.CLIENT.enableStruggleKey.get() && suppress && game.player != null && game.screen == null
                && !STRUGGLE.isUnbound()
                && isLocallyTrapped(game.player)
                && !game.options.keySwapOffhand.isUnbound()
                && STRUGGLE.getKey().equals(game.options.keySwapOffhand.getKey())) {
            while (game.options.keySwapOffhand.consumeClick()) {} // Suppress shared offhand-swap key only while trapped.
        }
    }

    @SubscribeEvent
    public static void key(InputEvent.Key event) {
        recordPress(InputConstants.getKey(event.getKey(), event.getScanCode()), event.getAction());
    }

    @SubscribeEvent
    public static void mouse(InputEvent.MouseButton.Post event) {
        recordPress(InputConstants.Type.MOUSE.getOrCreate(event.getButton()), event.getAction());
    }

    private static void recordPress(InputConstants.Key key, int action) {
        var game = Minecraft.getInstance();
        if (ModConfig.CLIENT.enableStruggleKey.get() && game.screen == null && game.player != null
                && !STRUGGLE.isUnbound() && STRUGGLE.isActiveAndMatches(key)) {
            if (action == GLFW.GLFW_PRESS) pendingStruggle = true;
            // Vanilla also queues offhand swaps on REPEAT. Suppress those without repeating a struggle.
            if (action == GLFW.GLFW_PRESS || action == GLFW.GLFW_REPEAT) pendingSwapSuppression = true;
        }
    }

    static boolean takeStrugglePress() {
        boolean press = pendingStruggle;
        pendingStruggle = false;
        pendingSwapSuppression = false;
        return ModConfig.CLIENT.enableStruggleKey.get() && press;
    }

    /** Filter only menu reads: Options retains every binding for saving and resetting custom keys. */
    public static KeyMapping[] visibleKeyMappings(KeyMapping[] mappings) {
        return ModConfig.CLIENT.enableStruggleKey.get() ? mappings :
                java.util.Arrays.stream(mappings).filter(mapping -> !mapping.getName().equals("key.mfqm.struggle")).toArray(KeyMapping[]::new);
    }

    private static void resetInputState() {
        inputTicks = 0;
        previousJump = false;
        previousSneak = false;
        previousMoving = false;
        previousSprint = false;
        previousMoveForward = 0;
        previousMoveStrafe = 0;
        pendingStruggle = false;
        pendingSwapSuppression = false;
        PROMPT_TRACKER.reset();
    }

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            resetInputState();
            StruggleClient.tick();
            ClientFootprintTracker.tick();
            return;
        }
        var input = minecraft.player.input;
        boolean noScreen = minecraft.screen == null;
        boolean jump = noScreen && input != null && input.jumping;
        boolean sneak = noScreen && input != null && input.shiftKeyDown;
        int moveForward = noScreen && input != null ? (input.up ? 1 : 0) - (input.down ? 1 : 0) : 0;
        int moveStrafe = noScreen && input != null ? (input.right ? 1 : 0) - (input.left ? 1 : 0) : 0;
        boolean moving = moveForward != 0 || moveStrafe != 0;
        boolean sprintKeyActive = minecraft.options.keySprint.isDown()
                && (!Boolean.TRUE.equals(minecraft.options.toggleSprint().get()) || moveForward > 0);
        boolean sprint = noScreen && moving && !sneak
                && !minecraft.player.isCrouching() && !minecraft.player.isUsingItem()
                && (minecraft.player.isSprinting() || sprintKeyActive);
        if (inputTicks++ % 5 == 0
                || jump != previousJump
                || sneak != previousSneak
                || moving != previousMoving
                || moveForward != previousMoveForward
                || moveStrafe != previousMoveStrafe
                || sprint != previousSprint) {
            ClientNetworking.sendInput(jump, sneak, moving, moveForward, moveStrafe, sprint);
            previousJump = jump;
            previousSneak = sneak;
            previousMoving = moving;
            previousMoveForward = moveForward;
            previousMoveStrafe = moveStrafe;
            previousSprint = sprint;
        }
        while (STRUGGLE.consumeClick()) {} // Raw PRESS events retain short taps and exclude operating-system REPEAT.
        boolean struggle = takeStrugglePress();
        boolean trapped = isLocallyTrapped(minecraft.player);
        if (minecraft.screen == null && struggle && trapped) ClientNetworking.sendStruggle();
        var localState = QuicksandPhysics.state(minecraft.player);
        boolean onStickyBoard = trapped && minecraft.level != null
                && AdhesionController.trappingBoard(minecraft.player, minecraft.level) != null;
        PROMPT_TRACKER.tick(new StrugglePrompt.Input(
                ModConfig.CLIENT.struggleHint.get(),
                trapped,
                localState.material,
                localState.adhesiveMaterial,
                onStickyBoard,
                localState.eyesCovered,
                Math.min(localState.air, minecraft.player.getAirSupply()),
                ModConfig.CLIENT.enableStruggleKey.get(),
                !STRUGGLE.isUnbound()
        ));
        int control = RELEASE.consumeClick() ? 2 : REEL.isDown() ? 0 : -1;
        if (minecraft.screen == null && control >= 0) {
            for (ConnectorEntity connector : minecraft.level.getEntitiesOfClass(ConnectorEntity.class, minecraft.player.getBoundingBox().inflate(52))) {
                if (connector.visibleOwner() == minecraft.player) {
                    ClientNetworking.sendControl(connector.getId(), control);
                    break;
                }
            }
        }
        if (QuicksandPhysics.state(minecraft.player).eyesCovered && ModConfig.CLIENT.forceFirstPerson.get()) {
            minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        }
        StruggleClient.tick();
        PlayerAnimatorCompatibility.tick();
        ClientFootprintTracker.tick();
    }

    @SubscribeEvent
    public static void obstruction(RenderGuiEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || !minecraft.options.getCameraType().isFirstPerson()) return;
        var state = QuicksandPhysics.state(minecraft.player);
        var gui = event.getGuiGraphics();
        if (state.eyesCovered && ModConfig.CLIENT.quicksandOpacity.get()) {
            var block = QuicksandPhysics.immersedEyeBlock(minecraft.player);
            var sprite = minecraft.getBlockRenderer().getBlockModelShaper().getTexture(block, minecraft.level, minecraft.player.blockPosition());
            var name = sprite.contents().name();
            var texture = new ResourceLocation(name.getNamespace(), "textures/" + name.getPath() + ".png");
            RenderSystem.enableBlend();
            gui.setColor(0x30 / 255.0F, 0x30 / 255.0F, 0x30 / 255.0F, 0xE0 / 255.0F);
            gui.blit(texture, 0, 0, 0.0F, 0.0F, gui.guiWidth(), gui.guiHeight(), 16, 16);
            gui.setColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.disableBlend();
        }
    }

    @SubscribeEvent
    public static void hud(RenderGuiEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui) return;
        var state = QuicksandPhysics.state(minecraft.player);
        var gui = event.getGuiGraphics();
        boolean mire = ModFluids.isWaterMire(state.material);
        boolean customAirVisible = ModConfig.CLIENT.customAirHud.get()
                && (state.air < 300 || (mire && minecraft.player.getAirSupply() < 300))
                && !minecraft.player.getAbilities().instabuild;
        if (customAirVisible) {
            int air = Mth.clamp(Math.min(state.air, minecraft.player.getAirSupply()), 0, 300);
            int filled = (air + 29) / 30;
            int x = gui.guiWidth() / 2 + 91;
            int y = gui.guiHeight() - 49;
            RenderSystem.enableBlend();
            for (int i = 0; i < 10; i++) {
                gui.blit(GUI_ICONS_LOCATION, x - i * 8 - 9, y, i < filled ? 16 : 25, 18, 9, 9);
            }
            RenderSystem.disableBlend();
        }
        if (ModConfig.CLIENT.struggleHint.get() && minecraft.screen == null && minecraft.level != null) {
            var snapshot = PROMPT_TRACKER.snapshot(
                    minecraft.level.getGameTime(), state.struggleAnimationTick, event.getPartialTick());
            if (snapshot.visible()) {
                renderStrugglePrompt(minecraft, gui, snapshot, customAirVisible || minecraft.player.getAirSupply() < 300);
            }
        }
    }

    private static void renderStrugglePrompt(
            Minecraft minecraft,
            net.minecraft.client.gui.GuiGraphics gui,
            StrugglePrompt.Snapshot snapshot,
            boolean airBarVisible
    ) {
        Component rawKey = activeStruggleKeyLabel(minecraft, snapshot.kind());
        ChatFormatting keyStyle = snapshot.pulse() > 0.35 ? ChatFormatting.WHITE
                : (snapshot.urgent() ? ChatFormatting.RED : ChatFormatting.GOLD);
        Component styledKey = rawKey.copy().withStyle(keyStyle, ChatFormatting.BOLD);
        Component message = Component.translatable(snapshot.kind().translationKey(), styledKey);

        int textWidth = minecraft.font.width(message);
        int textHeight = minecraft.font.lineHeight;
        int padX = 7;
        int padY = 4;
        int boxWidth = textWidth + padX * 2;
        int boxHeight = textHeight + padY * 2;
        int x = (gui.guiWidth() - boxWidth) / 2;
        int baseBottom = airBarVisible ? 78 : 66;
        int y = Math.max(16, gui.guiHeight() - baseBottom - boxHeight);

        float alpha = (float) snapshot.alpha();
        int bgAlpha = Mth.clamp(Math.round(alpha * 145.0F), 0, 255);
        int accentAlpha = Mth.clamp(Math.round(alpha * 235.0F), 0, 255);
        int textAlpha = Mth.clamp(Math.round(alpha * 255.0F), 4, 255);
        int bgColor = (bgAlpha << 24) | 0x0F1116;
        int borderAlpha = Mth.clamp(Math.round(alpha * 95.0F), 0, 255);
        int borderColor = (borderAlpha << 24) | (snapshot.accentRgb() & 0x00FFFFFF);
        int accentBarColor = (accentAlpha << 24) | (snapshot.accentRgb() & 0x00FFFFFF);
        int textColor = (textAlpha << 24) | 0x00F6F6F2;

        RenderSystem.enableBlend();
        gui.fill(x, y, x + boxWidth, y + boxHeight, bgColor);
        gui.fill(x, y, x + 2, y + boxHeight, accentBarColor);
        gui.fill(x, y + boxHeight - 1, x + boxWidth, y + boxHeight, borderColor);
        gui.drawString(minecraft.font, message, x + padX + 1, y + padY, textColor, true);
        RenderSystem.disableBlend();
    }

    private MfqmClient() {}
}
