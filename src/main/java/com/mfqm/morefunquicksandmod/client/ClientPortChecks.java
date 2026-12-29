package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.registry.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.controls.KeyBindsList;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.extensions.common.IClientFluidTypeExtensions;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** Enabled only by -PmfqmClientChecks in a copied isolated save. */
@Mod.EventBusSubscriber(modid = MFQM.MOD_ID, value = Dist.CLIENT)
public final class ClientPortChecks {
    private static int readyTicks;
    private static boolean finished;
    private static boolean preview;
    private static boolean requestedScreenshot;
    private static int previewTicks;
    private static int previewPass;
    private static volatile boolean sceneBuilt;
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (preview) {
            Minecraft game=Minecraft.getInstance();
            if (!sceneBuilt || game.level==null || game.player==null || requestedScreenshot) return;
            var sample=game.level.getBlockState(new net.minecraft.core.BlockPos(2,253,10));
            if (!sample.is(ModBlocks.byId("tar")) || ++previewTicks<120) return;
            requestedScreenshot=true;
            String screenshot=previewPass==0?"mfqm-texture-scene.png":"mfqm-texture-flow.png";
            net.minecraft.client.Screenshot.grab(game.gameDirectory,screenshot,game.getMainRenderTarget(),
                    message -> game.execute(() -> {
                        MFQM.LOGGER.info("MFQM_TEXTURE_SCENE_SAVED {}",message.getString());
                        if(previewPass++==0) {
                            var server=game.getSingleplayerServer();
                            if(server==null){game.stop();return;}
                            var id=game.player.getUUID();
                            server.execute(() -> {
                                var player=server.getPlayerList().getPlayer(id);
                                if(player==null){game.execute(game::stop);return;}
                                player.teleportTo(player.serverLevel(),11,266,32,java.util.Set.of(),180,34);
                                game.execute(() -> {previewTicks=0;requestedScreenshot=false;});
                            });
                        } else { preview=false;AdhesiveClientScene.start(game); }
                    }));
            return;
        }
        if (!Boolean.getBoolean("mfqm.clientChecks") || finished) return;
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || game.player == null || readyTicks++ < 40) return;
        finished = true;
        try {
            if(Boolean.getBoolean("mfqm.installedChecks")) {
                var modPath=net.minecraftforge.fml.ModList.get().getModFileById(MFQM.MOD_ID).getFile().getFilePath();
                require(java.nio.file.Files.isRegularFile(modPath) && modPath.getFileName().toString().endsWith(".jar"),
                        "installed validation must load the packaged JAR: "+modPath);
                MFQM.LOGGER.info("MFQM_INSTALLED_JAR_LOADED {}",modPath);
                try(var jar=new java.util.zip.ZipFile(modPath.toFile());
                    var stream=jar.getInputStream(jar.getEntry("icon.png"));
                    var icon=com.mojang.blaze3d.platform.NativeImage.read(stream)) {
                    require(icon.getWidth()==256 && icon.getHeight()==256,"packaged icon is actually decoded by the game");
                    MFQM.LOGGER.info("MFQM_MOD_ICON_VERIFIED pngDecoded=true width=256 height=256");
                }
            }
            CreativeModeTabs.tryRebuildTabContents(game.level.enabledFeatures(), true, game.level.registryAccess());
            int visible = ModCreativeTabs.MFQM_TAB.get().getDisplayItems().size();
            long expected = ModItems.entries().keySet().stream().filter(ModItems::isCreativeVisible).count() + 32; // 1 white + 1 concealed + 15 dyed coated boards + 15 dyed glue buckets.
            require(visible == expected && visible > 140, "creative category count " + visible + " expected " + expected);
            var displayed=new java.util.ArrayList<>(ModCreativeTabs.MFQM_TAB.get().getDisplayItems());
            int coated=-1,concealed=-1,empty=-1;
            for(int i=0;i<displayed.size();i++)if(displayed.get(i).is(ModItems.byId("sticky_board"))) {
                var stack=displayed.get(i);
                int amount=com.mfqm.morefunquicksandmod.item.StickyBoardItem.charge(stack);
                if(amount==7) {
                    if(com.mfqm.morefunquicksandmod.item.StickyBoardItem.concealed(stack)) concealed=i;
                    else coated=i;
                } else if(amount==0) empty=i;
            }
            require(coated>=0 && concealed==coated+1 && empty==concealed+1,"creative tab lists coated, concealed and empty boards contiguously");
            String coatedName=displayed.get(coated).getHoverName().getString();
            String concealedName=displayed.get(concealed).getHoverName().getString();
            String emptyName=displayed.get(empty).getHoverName().getString();
            require(!coatedName.equals(emptyName) && !concealedName.equals(coatedName) && !concealedName.equals(emptyName),"board variant names visibly differ");
            MFQM.LOGGER.info("MFQM_CREATIVE_BOARD_VARIANTS_COMPLETE coated={} concealed={} empty={} adjacent=true",coatedName,concealedName,emptyName);
            for (var entry : ModItems.entries().entrySet()) {
                ResourceLocation id = MFQM.id(entry.getKey());
                require(game.getResourceManager().getResource(id.withPath("models/item/" + id.getPath() + ".json")).isPresent(), "item model " + id);
                var itemModel = game.getItemRenderer().getItemModelShaper().getItemModel(entry.getValue().get());
                require(itemModel != null && itemModel != game.getModelManager().getMissingModel(), "baked item model " + id);
            }
            for (var holder : ModBlocks.entries().values()) for (var state : holder.get().getStateDefinition().getPossibleStates()) {
                var shaper = game.getBlockRenderer().getBlockModelShaper();
                require(shaper.getBlockModel(state) != game.getModelManager().getMissingModel(), "state model " + state);
                require(!shaper.getParticleIcon(state).contents().name().equals(MissingTextureAtlasSprite.getLocation()), "state texture " + state);
            }
            for (var fluid : ModFluids.entries().values()) {
                var extension = IClientFluidTypeExtensions.of(fluid.type().get());
                for (var texture : new ResourceLocation[]{extension.getStillTexture(), extension.getFlowingTexture()}) {
                    require(!texture.equals(MissingTextureAtlasSprite.getLocation()), "fluid extension " + fluid.id());
                    require(game.getResourceManager().getResource(texture.withPath("textures/" + texture.getPath() + ".png")).isPresent(), "fluid texture " + texture);
                }
            }
            for (var holder : ModEntities.ENTITIES.getEntries()) {
                var entity = holder.get().create(game.level);
                require(entity != null && game.getEntityRenderDispatcher().getRenderer(entity) != null, "renderer " + holder.getId());
            }
            for (String medium : new String[]{"mud", "mucus", "tar", "honey", "glue"}) for (int coverage=1; coverage<=10; coverage++) {
                var coating=new MuddyPlayerLayer.Coating(coverage, 1000, medium);
                var texture=coating.texture();
                require(game.getResourceManager().getResource(texture).isPresent(), "coating texture " + texture);
                var gpu=game.getTextureManager().getTexture(texture);
                gpu.bind();
                int width=org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,org.lwjgl.opengl.GL11.GL_TEXTURE_WIDTH);
                int height=org.lwjgl.opengl.GL11.glGetTexLevelParameteri(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,org.lwjgl.opengl.GL11.GL_TEXTURE_HEIGHT);
                require(width==128 && height==64, "loaded coating UV size " + texture);
            }
            require(!new MuddyPlayerLayer.Coating(10,1000,"tar").texture().equals(
                    new MuddyPlayerLayer.Coating(10,1000,"honey").texture()), "tar and honey use distinct coatings");
            var soundEntries = ModSounds.SOUNDS.getEntries();
            int soundCount = soundEntries.size();
            require(soundCount == 20, "registered sound event count " + soundCount + " expected 20");
            RandomSource soundRandom = RandomSource.create(0L);
            for (var holder : soundEntries) {
                ResourceLocation id = holder.getId();
                WeighedSoundEvents soundEvents = game.getSoundManager().getSoundEvent(id);
                require(soundEvents != null, "sound event " + id);
                require(soundEvents.getSubtitle() != null, "sound subtitle " + id);
                require(soundEvents.getWeight() > 0, "sound event weight " + id);
                var resolved = soundEvents.getSound(soundRandom);
                require(resolved != null
                        && resolved != SoundManager.EMPTY_SOUND
                        && resolved != SoundManager.INTENTIONALLY_EMPTY_SOUND,
                        "resolved sound " + id);
                require(game.getResourceManager().getResource(resolved.getPath()).isPresent(),
                        "sound asset " + resolved.getPath());
            }
            require(PlayerAnimatorPlan.ALL_CLIPS.size() == 12,
                    "player animation clip count " + PlayerAnimatorPlan.ALL_CLIPS.size() + " expected 12");
            for (String clip : PlayerAnimatorPlan.ALL_CLIPS) {
                ResourceLocation clipPath = MFQM.id("player_animation/" + clip + ".json");
                require(game.getResourceManager().getResource(clipPath).isPresent(),
                        "player animation resource " + clipPath);
            }
            MFQM.LOGGER.info("MFQM_SOUND_CHECKS_COMPLETE sounds={} playerAnimatorAvailable={} playerAnimatorClips={}",
                    soundCount, PlayerAnimatorCompatibility.isAvailable(), PlayerAnimatorPlan.ALL_CLIPS.size());
            StruggleVisualChecks.run(game);
            verifyInput(game);
            ChineseLanguageChecks.run(game);
            MFQM.LOGGER.info("MFQM_CLIENT_CHECKS_COMPLETE items={} visible={} blocks={} fluids={} entities=18",
                    ModItems.entries().size(), visible, ModBlocks.entries().size(), ModFluids.entries().size());
        } catch (Throwable failure) { MFQM.LOGGER.error("MFQM_CLIENT_CHECKS_FAILED", failure); }
        if (Boolean.getBoolean("mfqm.shaderChecks")) { ShaderClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.adhesiveVisualChecks")) { AdhesiveVisualClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.coatingChecks")) { CoatingClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.dynamicAdhesionChecks")) { DynamicAdhesionClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.boundedOnly")) { BoundedAdhesionClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.actionsOnly")) { ViscosityActionChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.viscosityChecks")) { ViscosityClientChecks.start(game); return; }
        if (Boolean.getBoolean("mfqm.textureChecks")) { prepareTextureScene(game); return; }
        game.stop();
    }
    private static void verifyInput(Minecraft game) {
        boolean savedEnableStruggleKey = com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.get();
        boolean savedStruggleHint = com.mfqm.morefunquicksandmod.ModConfig.CLIENT.struggleHint.get();
        require(savedEnableStruggleKey, "dedicated struggle input defaults on");
        require(savedStruggleHint, "trapped struggle HUD prompt defaults on");
        var state=com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics.state(game.player);
        String material=state.material;int connections=state.adhesiveConnections;
        var originalMappings=game.options.keyMappings;
        var struggle=java.util.Arrays.stream(originalMappings).filter(mapping->mapping.getName().equals("key.mfqm.struggle")).findFirst().orElseThrow();
        var savedKey=struggle.getKey();
        var savedModifier=struggle.getKeyModifier();
        try {
        state.material="";state.adhesiveConnections=1;
        int visibleEntries=verifyKeyMenu(game,true);
        verifyActionbarPreservedAndPromptDynamic(game,struggle);
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(false);
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_RELEASE,0));
        require(!MfqmClient.takeStrugglePress(),"disabled dedicated struggle input ignores presses");
        net.minecraft.client.KeyMapping.click(game.options.keySwapOffhand.getKey());
        MfqmClient.beforeTick();
        require(game.options.keySwapOffhand.consumeClick(),"disabled dedicated struggle preserves vanilla offhand swap while tethered");
        int hiddenEntries=verifyKeyMenu(game,false);
        require(visibleEntries==hiddenEntries+1,"enabling adds exactly one editable key entry");
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(true);
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_RELEASE,0));
        require(MfqmClient.takeStrugglePress(),"short PRESS+RELEASE between ticks retains one request");
        require(!MfqmClient.takeStrugglePress(),"request consumed only once");
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_REPEAT,0));
        require(!MfqmClient.takeStrugglePress(),"held operating-system REPEAT cannot struggle again");
        net.minecraft.client.KeyMapping.click(game.options.keySwapOffhand.getKey());
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_RELEASE,0));
        MfqmClient.beforeTick();
        require(!game.options.keySwapOffhand.consumeClick(),"shared swap key cannot exchange offhand while trapped with a live tether");
        require(MfqmClient.takeStrugglePress(),"matched short tap remains queued after swap suppression");
        net.minecraft.client.KeyMapping.click(game.options.keySwapOffhand.getKey());
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_REPEAT,0));
        MfqmClient.beforeTick();
        require(!game.options.keySwapOffhand.consumeClick() && !MfqmClient.takeStrugglePress(),"held repeat cannot swap or create an extra struggle");
        require(!net.minecraft.client.gui.screens.Screen.hasControlDown(),"isolated modifier case does not hold physical Ctrl");
        struggle.setKeyModifierAndCode(net.minecraftforge.client.settings.KeyModifier.CONTROL,savedKey);
        net.minecraft.client.KeyMapping.resetMapping();
        net.minecraft.client.KeyMapping.click(game.options.keySwapOffhand.getKey());
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        MfqmClient.beforeTick();
        require(game.options.keySwapOffhand.consumeClick() && !MfqmClient.takeStrugglePress(),"Ctrl+F mapping preserves unmodified F swap while trapped");
        struggle.setKeyModifierAndCode(savedModifier,savedKey);net.minecraft.client.KeyMapping.resetMapping();
        var screen=game.screen;game.screen=new net.minecraft.client.gui.screens.PauseScreen(false);
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        require(!MfqmClient.takeStrugglePress(),"menu keypress does not leak into resumed game");game.screen=screen;
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_F,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(false);
        require(!MfqmClient.takeStrugglePress(),"turning off discards an already queued request");
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(true);
        require(!MfqmClient.takeStrugglePress(),"reenabling cannot replay discarded requests");
        var customKey=com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(org.lwjgl.glfw.GLFW.GLFW_KEY_G);
        struggle.setKey(customKey);net.minecraft.client.KeyMapping.resetMapping();
        require(MfqmClient.activeStruggleKeyLabel(game, StrugglePrompt.Kind.GENERAL).getString()
                .equals(struggle.getTranslatedKeyMessage().getString()),
                "prompt label tracks custom keyboard binding dynamically");
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(false);
        verifyKeyMenu(game,false);
        require(game.options.keyMappings==originalMappings && struggle.getKey().equals(customKey),"hidden menus retain the original options array and customized key");
        com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(true);
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_G,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        require(MfqmClient.takeStrugglePress(),"custom binding remains usable after enabling again");
        struggle.setKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN);net.minecraft.client.KeyMapping.resetMapping();
        MfqmClient.key(new InputEvent.Key(org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN,0,org.lwjgl.glfw.GLFW.GLFW_PRESS,0));
        require(!MfqmClient.takeStrugglePress(),"unbound struggle key never fires");
        MFQM.LOGGER.info("MFQM_STRUGGLE_INPUT_CHECKS_COMPLETE defaultOn=true promptHint=true vanillaSwap=true actionbarPreserved=true hiddenMenu=true noHiddenConflict=true customBindingRetained=true modifierMismatchSwap=true shortTap=true repeat=false heldRepeatSwap=false enabledTetherSwap=false menuLeak=false queuedReplay=false");
        } finally {
            state.material=material;state.adhesiveConnections=connections;
            struggle.setKeyModifierAndCode(savedModifier,savedKey);net.minecraft.client.KeyMapping.resetMapping();game.options.save();
            com.mfqm.morefunquicksandmod.ModConfig.CLIENT.enableStruggleKey.set(savedEnableStruggleKey);
            com.mfqm.morefunquicksandmod.ModConfig.CLIENT.struggleHint.set(savedStruggleHint);
            MfqmClient.promptTracker().reset();
            MfqmClient.takeStrugglePress();
        }
    }
    private static void verifyActionbarPreservedAndPromptDynamic(Minecraft game, net.minecraft.client.KeyMapping struggle) {
        try {
            // Dedicated HUD prompt must not overwrite vanilla actionbar messages.
            var field=ObfuscationReflectionHelper.findField(Gui.class,"f_92990_"); // overlayMessageString
            String sentinel="MFQM actionbar sentinel";
            game.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal(sentinel),false);
            for (int i = 0; i < StrugglePrompt.FADE_IN_DELAY_TICKS + 2; i++) {
                MfqmClient.tick();
            }
            require(((net.minecraft.network.chat.Component)field.get(game.gui)).getString().equals(sentinel),"trapping prompt cannot replace vanilla actionbar");
            require(MfqmClient.promptTracker().activeKind() != StrugglePrompt.Kind.NONE,"trapped player activates dedicated HUD prompt");
            require(MfqmClient.activeStruggleKeyLabel(game, MfqmClient.promptTracker().activeKind()).getString()
                    .equals(struggle.getTranslatedKeyMessage().getString()),"prompt key label matches active KeyMapping");
            game.gui.setOverlayMessage(net.minecraft.network.chat.Component.empty(),false);
        } catch(ReflectiveOperationException failure){throw new IllegalStateException("actionbar hint validation failed",failure);}
    }
    private static int verifyKeyMenu(Minecraft game,boolean enabled) {
        var previous=game.screen;
        try {
            var screen=new net.minecraft.client.gui.screens.controls.KeyBindsScreen(new net.minecraft.client.gui.screens.PauseScreen(false),game.options);
            game.setScreen(screen);
            var list=screen.children().stream().filter(KeyBindsList.class::isInstance)
                    .map(KeyBindsList.class::cast).findFirst().orElseThrow();
            var key=ObfuscationReflectionHelper.findField(KeyBindsList.KeyEntry.class,"f_193910_");
            var hasCollision=ObfuscationReflectionHelper.findField(KeyBindsList.KeyEntry.class,"f_268447_");
            list.refreshEntries();int entries=0,optional=0;
            for(var entry:list.children())if(entry instanceof KeyBindsList.KeyEntry) {
                var mapping=(net.minecraft.client.KeyMapping)key.get(entry);entries++;
                if(mapping.getName().equals("key.mfqm.struggle"))optional++;
                if(!enabled && mapping==game.options.keySwapOffhand) {
                    require(!hasCollision.getBoolean(entry),"disabled F is excluded from actual vanilla menu conflict marking");
                }
            }
            require(optional==(enabled?1:0),"actual key menu visibility follows setting immediately");return entries;
        } catch(ReflectiveOperationException failure){throw new IllegalStateException("actual key menu validation failed",failure);}
        finally {game.setScreen(previous);}
    }
    /** Only used in the copied validation world, never in a normal game. */
    private static void prepareTextureScene(Minecraft game) {
        var server=game.getSingleplayerServer();
        if(server==null || game.player==null){game.stop();return;}
        var playerId=game.player.getUUID();
        game.options.hideGui=true;
        game.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
        preview=true;
        server.execute(() -> {
            try {
                var player=server.getPlayerList().getPlayer(playerId);
                if(player==null)throw new IllegalStateException("missing preview player");
                var level=player.serverLevel();
                level.setDayTime(6000);
                level.setWeatherParameters(6000,0,false,false);
                String[] materials={"mud","mire","moor","tar","honey","bog"};
                for(int n=0;n<materials.length;n++) {
                    int x=n%3*8,z=n/3*8;
                    var block=ModBlocks.byId(materials[n]).defaultBlockState();
                    if(block.hasProperty(com.mfqm.morefunquicksandmod.block.LegacyStateBlock.VARIANT))
                        block=block.setValue(com.mfqm.morefunquicksandmod.block.LegacyStateBlock.VARIANT,materials[n].equals("mire")?5:0);
                    for(int dx=0;dx<7;dx++)for(int dz=0;dz<7;dz++) {
                        var at=new net.minecraft.core.BlockPos(x+dx,253,z+dz);
                        level.getChunk(at);
                        for(int up=0;up<7;up++)level.setBlock(at.above(up),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),2);
                        level.setBlock(at.below(),((dx+dz)%2==0?net.minecraft.world.level.block.Blocks.WHITE_CONCRETE:net.minecraft.world.level.block.Blocks.GRAY_CONCRETE).defaultBlockState(),2);
                        boolean border=dx==0||dx==6||dz==0||dz==6;
                        level.setBlock(at,border?net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState():block,2);
                    }
                    // A lower terrace provides a real source-to-flowing junction for each fluid pool.
                    if(!block.getFluidState().isEmpty()) {
                        var outlet=new net.minecraft.core.BlockPos(x+3,253,z+6);
                        level.setBlock(outlet,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
                        for(int distance=1;distance<=3;distance++) {
                            var lower=outlet.offset(0,-1,distance);
                            level.setBlock(lower.below(),net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState(),2);
                        }
                    }
                }
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.teleportTo(level,11,276,-22,java.util.Set.of(),0,39);
                sceneBuilt=true;
            } catch(Throwable failure) {
                MFQM.LOGGER.error("MFQM_CLIENT_CHECKS_FAILED texture scene",failure);
                game.execute(game::stop);
            }
        });
    }
    private static void require(boolean value, String message) { if (!value) throw new IllegalStateException("Client port validation failed: " + message); }
    private ClientPortChecks() {}
}
