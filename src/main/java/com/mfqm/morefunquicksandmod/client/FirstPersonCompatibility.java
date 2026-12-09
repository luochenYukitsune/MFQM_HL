package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.fml.ModList;

/** Optional read-only bridge for FirstPersonModel in 1.20.1 (immediate-mode rendering without EntityRenderState). */
public final class FirstPersonCompatibility {
    private static boolean resolved, failed;
    private static Method isRenderingPlayer;
    private static AdhesiveFeetSampler sampler;
    private record Feet(java.lang.ref.WeakReference<Entity> entity, AdhesiveFeetSampler.Foot right, AdhesiveFeetSampler.Foot left) {}
    private static Feet feet;

    static void sampler(AdhesiveFeetSampler value) { sampler = value; feet = null; }
    static AdhesiveFeetSampler sampler() { return sampler; }
    static void beginFrame() { feet = null; }
    static boolean hasCameraFeet() { return feet != null; }

    public static void capture(AbstractClientPlayer player, float partialTick) {
        if (ShaderCompatibility.shadowPass() || sampler == null || !camera(player)) return;
        Vec3 origin = player.getPosition(partialTick);
        // FirstPersonModel shifts the camera entity's position while rendering the first-person body
        // and restores it immediately after LevelRenderer.renderEntity returns.
        // Preserve its actual model-space pose AND shifted world origin while both are available.
        var right = sampler.avatar(player, 0, partialTick);
        var left = sampler.avatar(player, 1, partialTick);
        feet = new Feet(new java.lang.ref.WeakReference<>(player), right.translated(origin), left.translated(origin));
    }

    static AdhesiveFeetSampler.Foot localFeet(Entity entity, int side, float partialTick) {
        var game = Minecraft.getInstance();
        if (ShaderCompatibility.shadowPass() || feet == null || feet.entity().get() != entity
                || game.getCameraEntity() != entity || !game.options.getCameraType().isFirstPerson()) {
            return null;
        }
        var world = side == 0 ? feet.right() : feet.left();
        var origin = entity.getPosition(partialTick);
        return world.translated(origin.scale(-1));
    }

    public static boolean present() { return ModList.get().isLoaded("firstperson"); }

    public static boolean camera(Entity entity) {
        if (!present() || failed || entity == null) return false;
        var game = Minecraft.getInstance();
        if (game.getCameraEntity() != entity || !game.options.getCameraType().isFirstPerson()) return false;
        try {
            if (!resolved) {
                Class<?> api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
                isRenderingPlayer = api.getMethod("isRenderingPlayer");
                resolved = true;
            }
            return (boolean) isRenderingPlayer.invoke(null);
        } catch (ReflectiveOperationException | LinkageError e) {
            failed = true;
            MFQM.LOGGER.warn("FirstPersonModel API unavailable; native model visibility remains respected", e);
            return false;
        }
    }

    private FirstPersonCompatibility() {}
}
