package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;

/**
 * Optional zero-dependency reflective bridge to {@code playeranimator} (1.0.2 on Forge 1.20.1).
 * When installed and enabled, drives the 12 bundled keyframe struggle and trapped-idle clips for non-YSM players
 * via per-clip child {@code ModifierLayer} wrappers ({@code SpeedModifier} + {@code MirrorModifier});
 * otherwise cleanly yields to {@link StruggleClient}'s procedural multi-stage pose engine.
 */
public final class PlayerAnimatorCompatibility {
    private static final String MOD_ID = "playeranimator";
    private static final int LAYER_PRIORITY = 1000;
    private static final int CONFIG_DISABLE_FADE_TICKS = 4;
    private static final Map<AbstractClientPlayer, PlayerAnimatorPlan.Session> SESSIONS = new WeakHashMap<>();

    private static Boolean modLoaded;
    private static ResourceLocation layerId;
    private static boolean initialized;
    private static boolean unavailable;

    private static Class<?> modifierLayerClass;
    private static Class<?> keyframeAnimClass;
    private static Class<?> abstractModifierClass;
    private static Method getPlayerAssociatedData;
    private static Method dataStackGet;
    private static Method getAnimation;
    private static Method setAnimation;
    private static Method addModifierLast;
    private static Method modifierLayerSize;
    private static Method removeModifier;
    private static Method replaceAnimationWithFade3;
    private static Method replaceAnimationWithFade2;
    private static Method standardFadeIn;
    private static Method isActive;
    private static Method setFirstPersonMode;
    private static Method mirrorModifierSetEnabled;
    private static Field speedModifierField;
    private static Constructor<?> modifierLayerCtor;
    private static Constructor<?> modifierLayerWithModifiersCtor;
    private static Constructor<?> keyframePlayerCtor;
    private static Constructor<?> speedModifierCtor;
    private static Constructor<?> speedModifierNoArgCtor;
    private static Constructor<?> mirrorModifierCtor;
    private static Constructor<?> mirrorModifierNoArgCtor;
    private static Object easeInOutSine;
    private static Object firstPersonModeNone;

    private PlayerAnimatorCompatibility() {}

    /** Lazily checks whether {@code playeranimator} is loaded without touching Forge in static initializers. */
    public static boolean isModLoaded() {
        Boolean cached = modLoaded;
        if (cached != null) {
            return cached;
        }
        try {
            ModList list = ModList.get();
            if (list == null) {
                return false;
            }
            boolean loaded = list.isLoaded(MOD_ID);
            modLoaded = loaded;
            return loaded;
        } catch (RuntimeException | LinkageError ignored) {
            modLoaded = Boolean.FALSE;
            return false;
        }
    }

    /** True when {@code playeranimator} is loaded and the reflective bridge initialized without errors. */
    public static boolean isAvailable() {
        return isModLoaded() && initialized && !unavailable;
    }

    private static ResourceLocation layerId() {
        ResourceLocation id = layerId;
        if (id == null) {
            id = MFQM.id("struggle_layer");
            layerId = id;
        }
        return id;
    }

    /** Registers our animation layer factory during {@code FMLClientSetupEvent} if playerAnimator is present. */
    public static void init() {
        if (!isModLoaded() || initialized || unavailable) {
            return;
        }
        initialized = true;
        try {
            ClassLoader cl = PlayerAnimatorCompatibility.class.getClassLoader();
            Class<?> factoryClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory", false, cl);
            Class<?> accessClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess", false, cl);
            Class<?> registryClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry", false, cl);
            Class<?> iAnimationClass = Class.forName("dev.kosmx.playerAnim.api.layered.IAnimation", false, cl);
            modifierLayerClass = Class.forName("dev.kosmx.playerAnim.api.layered.ModifierLayer", false, cl);
            keyframeAnimClass = Class.forName("dev.kosmx.playerAnim.core.data.KeyframeAnimation", false, cl);
            Class<?> keyframePlayerClass = Class.forName("dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer", false, cl);
            abstractModifierClass = Class.forName("dev.kosmx.playerAnim.api.layered.modifier.AbstractModifier", false, cl);
            Class<?> speedModifierClass = Class.forName("dev.kosmx.playerAnim.api.layered.modifier.SpeedModifier", false, cl);
            Class<?> mirrorModifierClass = Class.forName("dev.kosmx.playerAnim.api.layered.modifier.MirrorModifier", false, cl);
            Class<?> fadeClass = Class.forName("dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier", false, cl);
            Class<?> easeClass = Class.forName("dev.kosmx.playerAnim.core.util.Ease", false, cl);

            Class<?> modifierArrayClass = Array.newInstance(abstractModifierClass, 0).getClass();
            modifierLayerCtor = modifierLayerClass.getConstructor();
            modifierLayerWithModifiersCtor = findConstructor(modifierLayerClass, iAnimationClass, modifierArrayClass);
            keyframePlayerCtor = keyframePlayerClass.getConstructor(keyframeAnimClass);

            speedModifierCtor = findConstructor(speedModifierClass, float.class);
            if (speedModifierCtor == null) {
                speedModifierNoArgCtor = findConstructor(speedModifierClass);
                speedModifierField = findField(speedModifierClass, "speed");
                if (speedModifierNoArgCtor == null || speedModifierField == null) {
                    throw new NoSuchMethodException("SpeedModifier(float) or SpeedModifier()+speed");
                }
            }

            mirrorModifierCtor = findConstructor(mirrorModifierClass, boolean.class);
            if (mirrorModifierCtor == null) {
                mirrorModifierNoArgCtor = findConstructor(mirrorModifierClass);
                mirrorModifierSetEnabled = findMethod(mirrorModifierClass, "setEnabled", boolean.class);
                if (mirrorModifierNoArgCtor == null) {
                    throw new NoSuchMethodException("MirrorModifier(boolean) or MirrorModifier()");
                }
            }

            // Explicitly keep FirstPersonMode.NONE when available so vanilla hands & FPM 2.7.3 never conflict.
            try {
                Class<?> fpModeClass = Class.forName("dev.kosmx.playerAnim.api.firstPerson.FirstPersonMode", false, cl);
                Method fpSetter = findMethod(keyframePlayerClass, "setFirstPersonMode", fpModeClass);
                if (fpSetter != null) {
                    firstPersonModeNone = resolveEnum(fpModeClass, "NONE");
                    setFirstPersonMode = fpSetter;
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
                setFirstPersonMode = null;
                firstPersonModeNone = null;
            }

            getPlayerAssociatedData = accessClass.getMethod("getPlayerAssociatedData", AbstractClientPlayer.class);
            dataStackGet = getPlayerAssociatedData.getReturnType().getMethod("get", ResourceLocation.class);
            getAnimation = registryClass.getMethod("getAnimation", ResourceLocation.class);
            setAnimation = modifierLayerClass.getMethod("setAnimation", iAnimationClass);
            addModifierLast = findMethod(modifierLayerClass, "addModifierLast", abstractModifierClass);
            modifierLayerSize = findMethod(modifierLayerClass, "size");
            removeModifier = findMethod(modifierLayerClass, "removeModifier", int.class);
            if (modifierLayerWithModifiersCtor == null && addModifierLast == null) {
                throw new NoSuchMethodException("ModifierLayer(IAnimation, AbstractModifier[]) or addModifierLast(AbstractModifier)");
            }
            replaceAnimationWithFade3 = findMethod(modifierLayerClass, "replaceAnimationWithFade", fadeClass, iAnimationClass, boolean.class);
            replaceAnimationWithFade2 = findMethod(modifierLayerClass, "replaceAnimationWithFade", fadeClass, iAnimationClass);
            if (replaceAnimationWithFade3 == null && replaceAnimationWithFade2 == null) {
                throw new NoSuchMethodException("ModifierLayer.replaceAnimationWithFade");
            }
            standardFadeIn = fadeClass.getMethod("standardFadeIn", int.class, easeClass);
            isActive = modifierLayerClass.getMethod("isActive");
            easeInOutSine = resolveEnum(easeClass, "INOUTSINE");

            Field factoryField = factoryClass.getField("ANIMATION_DATA_FACTORY");
            Object factoryRegistry = factoryField.get(null);
            Method registerFactory = findRegisterFactory(factoryField.getType());
            if (registerFactory == null && factoryRegistry != null) {
                registerFactory = findRegisterFactory(factoryRegistry.getClass());
            }
            if (registerFactory == null) {
                throw new NoSuchMethodException("PlayerAnimationFactory.registerFactory(ResourceLocation, int, Factory)");
            }
            Class<?> factoryInterface = registerFactory.getParameterTypes()[2];
            Object factoryProxy = Proxy.newProxyInstance(cl, new Class<?>[]{factoryInterface}, (proxy, method, args) -> {
                if (method.getDeclaringClass() == Object.class) {
                    return switch (method.getName()) {
                        case "toString" -> "MFQMPlayerAnimatorFactory";
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "equals" -> args != null && args.length > 0 && proxy == args[0];
                        default -> null;
                    };
                }
                try {
                    return modifierLayerCtor.newInstance();
                } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
                    disable(error);
                    return null;
                }
            });
            registerFactory.invoke(factoryRegistry, layerId(), LAYER_PRIORITY, factoryProxy);
            MFQM.LOGGER.info("PlayerAnimator struggle animation bridge initialized");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unavailable = true;
            MFQM.LOGGER.warn("PlayerAnimator bridge unavailable, using procedural struggle animations", error);
        }
    }

    /**
     * True while PlayerAnimator is actively driving or smoothly fading out an MFQM clip for this entity.
     * Staying {@code true} through exit fade-out prevents {@link StruggleClient} from double-blending procedural poses.
     */
    public static boolean isAnimating(Entity entity) {
        if (!enabled() || !(entity instanceof AbstractClientPlayer player) || YsmCompatibility.replaces(player, false)) {
            return false;
        }
        PlayerAnimatorPlan.Session session = SESSIONS.get(player);
        if (session == null) {
            return false;
        }
        return session.isAnimating(sinkFor(player));
    }

    /** Updates keyframe clip playback once per client tick for visible players. */
    public static void tick() {
        if (!enabled()) {
            // If procedural struggle animations remain enabled, stop PlayerAnimator immediately (0 ticks)
            // so StruggleClient takes over cleanly without double-blending during a fade-out.
            boolean proceduralActive = ModConfig.CLIENT_SPEC.isLoaded() && ModConfig.CLIENT.struggleAnimation.get();
            stopAllTracked(proceduralActive ? 0 : CONFIG_DISABLE_FADE_TICKS);
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft != null ? minecraft.level : null;
        if (level == null) {
            SESSIONS.clear();
            return;
        }
        long now = level.getGameTime();
        for (AbstractClientPlayer clientPlayer : level.players()) {
            if (unavailable) {
                break;
            }
            updatePlayer(clientPlayer, now);
        }
        if (!SESSIONS.isEmpty()) {
            SESSIONS.entrySet().removeIf(entry -> {
                AbstractClientPlayer player = entry.getKey();
                PlayerAnimatorPlan.Session session = entry.getValue();
                return player == null
                        || session == null
                        || player.isRemoved()
                        || player.level() != level
                        || (session.active() == null && !session.isFadingOut());
            });
        }
    }

    private static void updatePlayer(AbstractClientPlayer player, long now) {
        SinkingState state = QuicksandPhysics.state(player);
        boolean eligible = isEligible(player, state);
        PlayerAnimatorPlan.ClipSpec desired = PlayerAnimatorPlan.ClipSpec.NONE;
        if (eligible) {
            StrugglePose.Stage stage = classifyStage(player, state);
            if (stage != StrugglePose.Stage.NONE) {
                int foodLevel = player instanceof LocalPlayer
                        ? CompatMath.clamp(player.getFoodData().getFoodLevel(), 0, 20)
                        : CompatMath.clamp(state.syncedFoodLevel, 0, 20);
                PlayerAnimatorPlan.ActivityMode mode = classifyActivityMode(player, state);
                StrugglePose.Style style = StruggleClient.activeStyle(player);
                desired = PlayerAnimatorPlan.decide(
                        stage,
                        now,
                        state.struggleAnimationTick,
                        state.struggleSide,
                        foodLevel,
                        mode,
                        style
                );
            }
        }

        PlayerAnimatorPlan.Session session = SESSIONS.get(player);
        if (session == null) {
            if (!eligible || desired.isEmpty()) {
                return;
            }
            session = new PlayerAnimatorPlan.Session();
            SESSIONS.put(player, session);
        }
        session.update(eligible, desired, sinkFor(player));
    }

    private static boolean isEligible(AbstractClientPlayer player, SinkingState state) {
        return player.isAlive()
                && !player.isSpectator()
                && !player.isPassenger()
                && !player.isFallFlying()
                && !player.isUsingItem()
                && !player.isSleeping()
                && !player.isAutoSpinAttack()
                && !player.onClimbable()
                && !player.isVisuallySwimming()
                && !AdhesionController.exempt(player)
                && !YsmCompatibility.replaces(player, false)
                && state != null;
    }

    private static StrugglePose.Stage classifyStage(AbstractClientPlayer player, SinkingState state) {
        if (state == null) {
            return StrugglePose.Stage.NONE;
        }
        String mat = state.material == null ? "" : state.material;
        if (state.boardReleased && (mat.isEmpty() || mat.equals("sticky_board"))) {
            return StrugglePose.Stage.NONE;
        }
        return StrugglePose.classifyForEntity(
                mat,
                state.depth,
                state.adhesiveConnections > 0,
                player.getBbHeight(),
                state.eyesCovered
        );
    }

    private static PlayerAnimatorPlan.ActivityMode classifyActivityMode(AbstractClientPlayer player, SinkingState state) {
        if (player == null) {
            return PlayerAnimatorPlan.ActivityMode.IDLE;
        }
        if (state != null && state.rescueTicks > 0) {
            return PlayerAnimatorPlan.ActivityMode.RESCUE;
        }
        boolean moving;
        boolean crouching;
        boolean sprinting;
        if (player instanceof LocalPlayer local) {
            Minecraft minecraft = Minecraft.getInstance();
            boolean screenOpen = minecraft == null || minecraft.screen != null;
            int moveForward = !screenOpen && local.input != null
                    ? (local.input.up ? 1 : 0) - (local.input.down ? 1 : 0)
                    : 0;
            int moveStrafe = !screenOpen && local.input != null
                    ? (local.input.right ? 1 : 0) - (local.input.left ? 1 : 0)
                    : 0;
            moving = moveForward != 0 || moveStrafe != 0;
            crouching = (!screenOpen && local.input != null && local.input.shiftKeyDown) || local.isCrouching();
            boolean sprintKeyActive = !screenOpen
                    && minecraft.options != null
                    && minecraft.options.keySprint.isDown()
                    && (!Boolean.TRUE.equals(minecraft.options.toggleSprint().get()) || moveForward > 0);
            sprinting = moving
                    && !crouching
                    && !local.isUsingItem()
                    && (local.isSprinting() || sprintKeyActive);
        } else {
            moving = state != null
                    && (state.movingInput || state.moveForwardInput != 0 || state.moveStrafeInput != 0);
            crouching = (state != null && state.sneakInput) || player.isCrouching();
            sprinting = moving
                    && !crouching
                    && !player.isUsingItem()
                    && (player.isSprinting() || (state != null && state.sprintInput));
        }
        if (crouching) {
            return PlayerAnimatorPlan.ActivityMode.CROUCHING;
        }
        if (sprinting) {
            return PlayerAnimatorPlan.ActivityMode.SPRINTING;
        }
        return moving ? PlayerAnimatorPlan.ActivityMode.WALKING : PlayerAnimatorPlan.ActivityMode.IDLE;
    }

    private static PlayerAnimatorPlan.PlaybackSink sinkFor(AbstractClientPlayer player) {
        return new PlayerAnimatorPlan.PlaybackSink() {
            @Override
            public boolean play(PlayerAnimatorPlan.ClipSpec spec) {
                return playClip(player, spec);
            }

            @Override
            public void stop(int fadeTicks) {
                stopClip(player, fadeTicks);
            }

            @Override
            public boolean isLayerActive() {
                return isLayerActiveFor(player);
            }
        };
    }

    private static boolean playClip(AbstractClientPlayer player, PlayerAnimatorPlan.ClipSpec spec) {
        if (unavailable || spec == null || spec.isEmpty()) {
            return false;
        }
        try {
            Object layer = layerFor(player);
            if (layer == null) {
                return false;
            }
            Object anim = getAnimation.invoke(null, MFQM.id(spec.clipId()));
            if (anim == null || !keyframeAnimClass.isInstance(anim)) {
                return false;
            }
            Object animPlayer = keyframePlayerCtor.newInstance(anim);
            if (setFirstPersonMode != null && firstPersonModeNone != null) {
                setFirstPersonMode.invoke(animPlayer, firstPersonModeNone);
            }
            Object childLayer = wrapWithModifiers(animPlayer, spec.speed(), spec.mirrored());
            applyLayerAnimation(layer, childLayer, spec.fadeTicks(), true);
            return true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            disable(error);
            return false;
        }
    }

    private static Object wrapWithModifiers(Object animPlayer, float speed, boolean mirrored)
            throws ReflectiveOperationException {
        Object speedModifier = createSpeedModifier(speed);
        Object mirrorModifier = createMirrorModifier(mirrored);
        if (modifierLayerWithModifiersCtor != null) {
            int count = mirrorModifier != null ? 2 : 1;
            Object modifiers = Array.newInstance(abstractModifierClass, count);
            Array.set(modifiers, 0, speedModifier);
            if (mirrorModifier != null) {
                Array.set(modifiers, 1, mirrorModifier);
            }
            return modifierLayerWithModifiersCtor.newInstance(animPlayer, modifiers);
        }
        Object childLayer = modifierLayerCtor.newInstance();
        setAnimation.invoke(childLayer, animPlayer);
        addModifierLast.invoke(childLayer, speedModifier);
        if (mirrorModifier != null) {
            addModifierLast.invoke(childLayer, mirrorModifier);
        }
        return childLayer;
    }

    private static Object createSpeedModifier(float speed) throws ReflectiveOperationException {
        float safeSpeed = Float.isFinite(speed) && speed > 0.0F ? speed : 1.0F;
        if (speedModifierCtor != null) {
            return speedModifierCtor.newInstance(safeSpeed);
        }
        Object modifier = speedModifierNoArgCtor.newInstance();
        speedModifierField.setFloat(modifier, safeSpeed);
        return modifier;
    }

    private static Object createMirrorModifier(boolean mirrored) throws ReflectiveOperationException {
        if (mirrorModifierCtor != null) {
            return mirrorModifierCtor.newInstance(mirrored);
        }
        if (mirrorModifierSetEnabled != null) {
            Object modifier = mirrorModifierNoArgCtor.newInstance();
            mirrorModifierSetEnabled.invoke(modifier, mirrored);
            return modifier;
        }
        return mirrored ? mirrorModifierNoArgCtor.newInstance() : null;
    }

    private static void stopClip(AbstractClientPlayer player, int fadeTicks) {
        if (unavailable) {
            return;
        }
        try {
            Object layer = layerFor(player);
            if (layer == null) {
                return;
            }
            applyLayerAnimation(layer, null, fadeTicks, false);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            disable(error);
        }
    }

    private static void applyLayerAnimation(Object layer, Object animation, int fadeTicks, boolean fadeFromNothing)
            throws ReflectiveOperationException {
        if (fadeTicks <= 0) {
            if (animation == null && modifierLayerSize != null && removeModifier != null) {
                int count = ((Number) modifierLayerSize.invoke(layer)).intValue();
                for (int i = count - 1; i >= 0; i--) {
                    removeModifier.invoke(layer, i);
                }
            }
            setAnimation.invoke(layer, new Object[]{animation});
            return;
        }
        Object fade = standardFadeIn.invoke(null, fadeTicks, easeInOutSine);
        if (replaceAnimationWithFade3 != null) {
            replaceAnimationWithFade3.invoke(layer, fade, animation, fadeFromNothing);
        } else {
            replaceAnimationWithFade2.invoke(layer, fade, animation);
        }
    }

    private static boolean isLayerActiveFor(AbstractClientPlayer player) {
        if (unavailable) {
            return false;
        }
        try {
            Object layer = layerFor(player);
            return layer != null && Boolean.TRUE.equals(isActive.invoke(layer));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            disable(error);
            return false;
        }
    }

    private static Object layerFor(AbstractClientPlayer player) throws ReflectiveOperationException {
        Object associated = getPlayerAssociatedData.invoke(null, player);
        if (associated == null) {
            return null;
        }
        Object layer = dataStackGet.invoke(associated, layerId());
        return layer != null && modifierLayerClass.isInstance(layer) ? layer : null;
    }

    /** Pure mapping from trapping stage and pulse state to bundled {@code player_animation} clip name. */
    public static String clipFor(StrugglePose.Stage stage, boolean pulsing) {
        return PlayerAnimatorPlan.clipFor(stage, pulsing);
    }

    private static boolean enabled() {
        return isAvailable()
                && ModConfig.CLIENT_SPEC.isLoaded()
                && ModConfig.CLIENT.struggleAnimation.get()
                && ModConfig.CLIENT.playerAnimatorCompatibility.get();
    }

    private static void disable(Throwable error) {
        unavailable = true;
        SESSIONS.clear();
        MFQM.LOGGER.warn("PlayerAnimator bridge disabled after runtime error, falling back to procedural struggle poses", error);
    }

    /** Immediately clears active PlayerAnimator layers for tracked live players in the current level, then clears sessions. */
    public static void clear() {
        stopAllTracked(0);
    }

    private static void stopAllTracked(int fadeTicks) {
        if (SESSIONS.isEmpty()) {
            return;
        }
        if (!initialized || unavailable) {
            SESSIONS.clear();
            return;
        }
        ClientLevel currentLevel;
        try {
            Minecraft minecraft = Minecraft.getInstance();
            currentLevel = minecraft != null ? minecraft.level : null;
        } catch (RuntimeException | LinkageError ignored) {
            currentLevel = null;
        }
        try {
            if (currentLevel != null) {
                List<Map.Entry<AbstractClientPlayer, PlayerAnimatorPlan.Session>> snapshot = new ArrayList<>(SESSIONS.entrySet());
                for (Map.Entry<AbstractClientPlayer, PlayerAnimatorPlan.Session> entry : snapshot) {
                    if (unavailable) {
                        break;
                    }
                    AbstractClientPlayer player = entry.getKey();
                    PlayerAnimatorPlan.Session session = entry.getValue();
                    if (player == null || session == null || player.isRemoved() || player.level() != currentLevel) {
                        continue;
                    }
                    session.forceStop(sinkFor(player), fadeTicks);
                }
            }
        } finally {
            SESSIONS.clear();
        }
    }

    private static Method findRegisterFactory(Class<?> registryClass) {
        for (Method method : registryClass.getMethods()) {
            if (method.getName().equals("registerFactory") && method.getParameterCount() == 3) {
                Class<?>[] params = method.getParameterTypes();
                if (params[0].isAssignableFrom(ResourceLocation.class)
                        && params[1] == int.class
                        && params[2].isInterface()) {
                    return method;
                }
            }
        }
        return null;
    }

    private static Constructor<?> findConstructor(Class<?> type, Class<?>... parameterTypes) {
        try {
            return type.getConstructor(parameterTypes);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Method findMethod(Class<?> type, String name, Class<?>... parameterTypes) {
        try {
            return type.getMethod(name, parameterTypes);
        } catch (NoSuchMethodException ignored) {
            return null;
        }
    }

    private static Field findField(Class<?> type, String name) {
        try {
            return type.getField(name);
        } catch (NoSuchFieldException ignored) {
            return null;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object resolveEnum(Class<?> enumClass, String name) {
        return Enum.valueOf((Class<? extends Enum>) enumClass.asSubclass(Enum.class), name);
    }
}
