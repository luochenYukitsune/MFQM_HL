package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

/** Optional read-only bridge for FirstPersonModel in 1.20.1 (immediate-mode rendering without EntityRenderState). */
public final class FirstPersonCompatibility {
    private static boolean resolved, failed;
    private static Method isEnabled, isRenderingPlayer;
    private static AdhesiveFeetSampler sampler;
    private static AbstractClientPlayer capturing;
    private record Feet(java.lang.ref.WeakReference<Entity> entity, AdhesiveFeetSampler.Foot right, AdhesiveFeetSampler.Foot left) {}
    private static Feet feet;

    static void sampler(AdhesiveFeetSampler value) { sampler = value; feet = null; }
    static AdhesiveFeetSampler sampler() { return sampler; }
    static void beginFrame() { capturing = null; feet = null; }
    static boolean hasCameraFeet() { return feet != null; }

    static void beginCapture(AbstractClientPlayer player) {
        if (ShaderCompatibility.shadowPass() || !firstPersonCamera(player)) return;
        capturing = sampler != null && camera(player) ? player : null;
    }

    public static void capture(AbstractClientPlayer player, float partialTick) {
        // FPM 2.7.3 clears isRenderingPlayer() on return from LivingEntityRenderer,
        // before Forge posts RenderPlayerEvent.Post. Only accept the paired FPM render.
        if (capturing != player || ShaderCompatibility.shadowPass()) return;
        capturing = null;
        if (sampler == null || !firstPersonCamera(player) || YsmCompatibility.replaces(player, false)) return;
        Vec3 origin = renderPosition(player, partialTick);
        // FirstPersonModel shifts the camera entity's position while rendering the first-person body
        // and restores it immediately after LevelRenderer.renderEntity returns.
        // Preserve its actual model-space pose AND shifted world origin while both are available.
        var right = sampler.avatar(player, 0, partialTick);
        var left = sampler.avatar(player, 1, partialTick);
        feet = new Feet(new java.lang.ref.WeakReference<>(player), right.translated(origin), left.translated(origin));
    }

    static Vec3 renderPosition(Entity entity, float partialTick) {
        // LevelRenderer.renderEntity interpolates xOld/yOld/zOld, not getPosition()'s xo/yo/zo.
        return new Vec3(Mth.lerp((double) partialTick, entity.xOld, entity.getX()),
                Mth.lerp((double) partialTick, entity.yOld, entity.getY()),
                Mth.lerp((double) partialTick, entity.zOld, entity.getZ()));
    }

    static AdhesiveFeetSampler.Foot localFeet(Entity entity, int side, float partialTick) {
        if (ShaderCompatibility.shadowPass() || feet == null || feet.entity().get() != entity
                || !firstPersonCamera(entity)) {
            return null;
        }
        var world = side == 0 ? feet.right() : feet.left();
        var origin = entity.getPosition(partialTick);
        return world.translated(origin.scale(-1));
    }

    public static boolean present() { return ModList.get().isLoaded("firstperson"); }

    public static boolean camera(Entity entity) { return query(entity, true); }

    static boolean enabledForCamera(Entity entity) {
        return sampler != null && entity instanceof AbstractClientPlayer && query(entity, false);
    }

    private static boolean firstPersonCamera(Entity entity) {
        var game = Minecraft.getInstance();
        return entity != null && game.getCameraEntity() == entity && game.options.getCameraType().isFirstPerson();
    }

    private static boolean query(Entity entity, boolean rendering) {
        if (failed || !firstPersonCamera(entity) || !present()) return false;
        try {
            if (!resolved) {
                Class<?> api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
                isEnabled = api.getMethod("isEnabled");
                isRenderingPlayer = api.getMethod("isRenderingPlayer");
                resolved = true;
            }
            return (boolean) (rendering ? isRenderingPlayer : isEnabled).invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            failed = true;
            MFQM.LOGGER.warn("FirstPersonModel API unavailable; native model visibility remains respected", e);
            return false;
        }
    }

    private FirstPersonCompatibility() {}
}
