package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.fml.ModList;

/**
 * Optional zero-dependency reflective bridge to {@code playeranimator} (1.0.2+ on Forge 1.20.1).
 * When installed and enabled, drives bundled keyframe struggle and trapped-idle animations for non-YSM players;
 * otherwise cleanly yields to {@link StruggleClient}'s procedural multi-stage pose engine.
 */
public final class PlayerAnimatorCompatibility {
    private static final String MOD_ID = "playeranimator";
    private static final ResourceLocation LAYER_ID = MFQM.id("struggle_layer");
    private static final boolean INSTALLED = ModList.get().isLoaded(MOD_ID);
    private static final Map<AbstractClientPlayer, ActiveClip> ACTIVE = new WeakHashMap<>();

    private record ActiveClip(String clipId, long struggleTick) {}

    private static boolean initialized, unavailable;
    private static Method getPlayerAssociatedData;
    private static Method dataStackGet;
    private static Method getAnimation;
    private static Method setAnimation;
    private static Method replaceAnimationWithFade;
    private static Method standardFadeIn;
    private static Method isActive;
    private static Constructor<?> modifierLayerCtor;
    private static Constructor<?> keyframePlayerCtor;
    private static Object easeInOutSine;

    private PlayerAnimatorCompatibility() {}

    /** Registers our animation layer factory during {@code FMLClientSetupEvent} if playerAnimator is present. */
    public static void init() {
        if (!INSTALLED || initialized || unavailable) return;
        initialized = true;
        try {
            ClassLoader cl = PlayerAnimatorCompatibility.class.getClassLoader();
            Class<?> factoryClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory", false, cl);
            Class<?> accessClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationAccess", false, cl);
            Class<?> registryClass = Class.forName("dev.kosmx.playerAnim.minecraftApi.PlayerAnimationRegistry", false, cl);
            Class<?> iAnimationClass = Class.forName("dev.kosmx.playerAnim.api.layered.IAnimation", false, cl);
            Class<?> modifierLayerClass = Class.forName("dev.kosmx.playerAnim.api.layered.ModifierLayer", false, cl);
            Class<?> keyframeAnimClass = Class.forName("dev.kosmx.playerAnim.core.data.KeyframeAnimation", false, cl);
            Class<?> keyframePlayerClass = Class.forName("dev.kosmx.playerAnim.api.layered.KeyframeAnimationPlayer", false, cl);
            Class<?> fadeClass = Class.forName("dev.kosmx.playerAnim.api.layered.modifier.AbstractFadeModifier", false, cl);
            Class<?> easeClass = Class.forName("dev.kosmx.playerAnim.core.util.Ease", false, cl);

            modifierLayerCtor = modifierLayerClass.getConstructor();
            keyframePlayerCtor = keyframePlayerClass.getConstructor(keyframeAnimClass);
            getPlayerAssociatedData = accessClass.getMethod("getPlayerAssociatedData", AbstractClientPlayer.class);
            dataStackGet = getPlayerAssociatedData.getReturnType().getMethod("get", ResourceLocation.class);
            getAnimation = registryClass.getMethod("getAnimation", ResourceLocation.class);
            setAnimation = modifierLayerClass.getMethod("setAnimation", iAnimationClass);
            replaceAnimationWithFade = modifierLayerClass.getMethod("replaceAnimationWithFade", fadeClass, iAnimationClass);
            standardFadeIn = fadeClass.getMethod("standardFadeIn", int.class, easeClass);
            isActive = modifierLayerClass.getMethod("isActive");
            easeInOutSine = Enum.valueOf(easeClass.asSubclass(Enum.class), "INOUTSINE");

            Object factoryRegistry = factoryClass.getField("ANIMATION_DATA_FACTORY").get(null);
            Method registerFactory = null;
            for (Method method : factoryRegistry.getClass().getMethods()) {
                if (method.getName().equals("registerFactory") && method.getParameterCount() == 3) {
                    registerFactory = method;
                    break;
                }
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
                        case "equals" -> proxy == args[0];
                        default -> null;
                    };
                }
                return modifierLayerCtor.newInstance();
            });
            registerFactory.invoke(factoryRegistry, LAYER_ID, 1000, factoryProxy);
            MFQM.LOGGER.info("PlayerAnimator struggle animation bridge initialized");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unavailable = true;
            MFQM.LOGGER.warn("PlayerAnimator bridge unavailable, using procedural struggle animations", error);
        }
    }

    /** True while PlayerAnimator is actively driving a struggle/trapped clip for this entity. */
    public static boolean isAnimating(Entity entity) {
        if (!enabled() || !(entity instanceof AbstractClientPlayer player) || YsmCompatibility.replaces(player, false)) {
            return false;
        }
        ActiveClip active = ACTIVE.get(player);
        if (active == null || active.clipId().isEmpty()) return false;
        try {
            Object layer = layerFor(player);
            return layer != null && Boolean.TRUE.equals(isActive.invoke(layer));
        } catch (ReflectiveOperationException | RuntimeException error) {
            disable(error);
            return false;
        }
    }

    /** Updates keyframe clip playback once per client tick for visible players. */
    public static void tick() {
        if (!enabled()) {
            ACTIVE.clear();
            return;
        }
        var level = Minecraft.getInstance().level;
        if (level == null) {
            ACTIVE.clear();
            return;
        }
        long now = level.getGameTime();
        for (AbstractClientPlayer clientPlayer : level.players()) {
            updatePlayer(clientPlayer, now);
        }
    }

    private static void updatePlayer(AbstractClientPlayer player, long now) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()
                || player.isFallFlying() || player.isUsingItem()
                || AdhesionController.exempt(player) || YsmCompatibility.replaces(player, false)) {
            clearPlayer(player);
            return;
        }
        var state = QuicksandPhysics.state(player);
        StrugglePose.Stage stage = StrugglePose.classify(state.material, state.depth, state.adhesiveConnections > 0);
        if (stage == StrugglePose.Stage.NONE) {
            clearPlayer(player);
            return;
        }
        double stamina = StrugglePose.staminaFactor(player.getFoodData().getFoodLevel());
        double duration = StrugglePose.struggleDuration(stamina);
        boolean pulsing = state.struggleAnimationTick != Long.MIN_VALUE
                && now >= state.struggleAnimationTick
                && (now - state.struggleAnimationTick) < duration;

        String desiredClip = clipFor(stage, pulsing);
        long desiredTick = pulsing ? state.struggleAnimationTick : Long.MIN_VALUE;
        ActiveClip previous = ACTIVE.get(player);
        if (previous != null && previous.clipId().equals(desiredClip) && previous.struggleTick() == desiredTick) {
            return;
        }
        try {
            Object layer = layerFor(player);
            if (layer == null) return;
            Object anim = getAnimation.invoke(null, MFQM.id(desiredClip));
            if (anim == null) {
                // Bundled keyframe missing or not loaded yet -> let procedural pose render seamlessly.
                ACTIVE.remove(player);
                return;
            }
            Object animPlayer = keyframePlayerCtor.newInstance(anim);
            int fadeTicks = pulsing ? 3 : 6;
            Object fade = standardFadeIn.invoke(null, fadeTicks, easeInOutSine);
            replaceAnimationWithFade.invoke(layer, fade, animPlayer);
            ACTIVE.put(player, new ActiveClip(desiredClip, desiredTick));
        } catch (ReflectiveOperationException | RuntimeException error) {
            disable(error);
        }
    }

    private static void clearPlayer(AbstractClientPlayer player) {
        ActiveClip previous = ACTIVE.remove(player);
        if (previous == null) return;
        try {
            Object layer = layerFor(player);
            if (layer != null) {
                Object fade = standardFadeIn.invoke(null, 6, easeInOutSine);
                replaceAnimationWithFade.invoke(layer, fade, null);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            disable(error);
        }
    }

    private static Object layerFor(AbstractClientPlayer player) throws ReflectiveOperationException {
        Object associated = getPlayerAssociatedData.invoke(null, player);
        return associated == null ? null : dataStackGet.invoke(associated, LAYER_ID);
    }

    /** Pure mapping from trapping stage & pulse state to bundled player_animation clip name. */
    public static String clipFor(StrugglePose.Stage stage, boolean pulsing) {
        if (stage == null || stage == StrugglePose.Stage.NONE) return "";
        if (pulsing) {
            return switch (stage) {
                case STICKY_BOARD, SHALLOW -> "struggle_board";
                case WEB -> "struggle_web";
                case WAIST, CHEST, SUBMERGED -> "struggle_deep";
                default -> "";
            };
        }
        return switch (stage) {
            case STICKY_BOARD -> "trapped_board_idle";
            case SHALLOW -> "trapped_shallow_idle";
            case WAIST -> "trapped_waist_idle";
            case CHEST -> "trapped_chest_idle";
            case SUBMERGED -> "trapped_submerged_idle";
            case WEB -> "trapped_web_idle";
            default -> "";
        };
    }

    private static boolean enabled() {
        return INSTALLED && initialized && !unavailable
                && ModConfig.CLIENT_SPEC.isLoaded()
                && ModConfig.CLIENT.struggleAnimation.get()
                && ModConfig.CLIENT.playerAnimatorCompatibility.get();
    }

    private static void disable(Throwable error) {
        unavailable = true;
        ACTIVE.clear();
        MFQM.LOGGER.warn("PlayerAnimator bridge disabled after runtime error, falling back to procedural struggle poses", error);
    }

    static void clear() {
        ACTIVE.clear();
    }
}
