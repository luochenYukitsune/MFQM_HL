package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Vec;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.ResidualDragRules;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Client-only volumetric strands pulled briefly between fresh sticky footprints and lifting soles. */
final class FootprintStrandRenderer {
    private static final double BASE_LIFT = 0.004;
    private static final List<Anchor> ANCHORS = new ArrayList<>();

    private static final class Anchor {
        final WeakReference<ClientLevel> level;
        final WeakReference<Player> player;
        final Vec3 root;
        final boolean leftFoot;
        final String material;
        final int rgb;
        final double strength;
        final long seed;
        int age;
        boolean breaking;
        int breakAge;

        Anchor(ClientLevel level, Player player, Vec3 root, boolean leftFoot,
               String material, int rgb, double strength, long seed) {
            this.level = new WeakReference<>(level);
            this.player = new WeakReference<>(player);
            this.root = root;
            this.leftFoot = leftFoot;
            this.material = material;
            this.rgb = rgb & 0xffffff;
            this.strength = CompatMath.clamp(strength, 0.0, 1.0);
            this.seed = seed;
        }
    }

    private FootprintStrandRenderer() {}

    static void clear() {
        ANCHORS.clear();
    }

    static void recordStep(ClientLevel level, Player player, Vec3 footSurfacePos, boolean leftFoot,
                           String material, int rgb, int soleResidueTicks) {
        if (level == null || player == null || !FootprintStrandStyle.supportsMaterial(material)) return;
        if (!ModConfig.CLIENT.stickyFootprints.get() || !ModConfig.CLIENT.adhesiveTethers.get()) return;
        if (material.equals("tar") && !ModConfig.CLIENT.tarTreadsEffect.get()) return;
        double strength = CompatMath.clamp(soleResidueTicks / (double) ResidualDragRules.MAX_SOLE_RESIDUE_TICKS, 0.0, 1.0);
        if (strength <= 0.0) return;

        int existingForPlayer = 0;
        Anchor oldestActive = null;
        for (Anchor anchor : ANCHORS) {
            if (anchor.player.get() != player || anchor.breaking) continue;
            existingForPlayer++;
            if (oldestActive == null) oldestActive = anchor;
        }
        if (existingForPlayer >= FootprintStrandStyle.MAX_ANCHORS_PER_PLAYER && oldestActive != null) {
            oldestActive.breaking = true;
        }
        long seed = FootprintStrandStyle.stepSeed(player.getId(), leftFoot, level.getGameTime());
        ANCHORS.add(new Anchor(level, player, footSurfacePos.add(0.0, BASE_LIFT, 0.0), leftFoot, material, rgb, strength, seed));
    }

    static void tick(ClientLevel level) {
        if (level == null || !ModConfig.CLIENT.stickyFootprints.get() || !ModConfig.CLIENT.adhesiveTethers.get()) {
            ANCHORS.clear();
            return;
        }
        Iterator<Anchor> iterator = ANCHORS.iterator();
        while (iterator.hasNext()) {
            Anchor anchor = iterator.next();
            Player player = anchor.player.get();
            if (anchor.level.get() != level || player == null || !player.isAlive()
                    || player.isSpectator() || player.isPassenger() || player.isInWater()) {
                iterator.remove();
                continue;
            }
            if (anchor.breaking) {
                anchor.breakAge++;
                if (anchor.breakAge >= FootprintStrandStyle.BREAK_TICKS) {
                    iterator.remove();
                }
                continue;
            }
            anchor.age++;
            SinkingState state = QuicksandPhysics.state(player);
            boolean enteredMedium = !state.material.isEmpty() || AdhesionController.exempt(player);
            if (enteredMedium || (anchor.material.equals("tar") && !ModConfig.CLIENT.tarTreadsEffect.get())) {
                anchor.breaking = true;
                continue;
            }
            Vec3 sole = resolveFootWorld(player, anchor.leftFoot, 1.0F);
            Vec3 delta = sole.subtract(anchor.root);
            if (FootprintStrandStyle.shouldRetire(delta.horizontalDistance(), delta.y, anchor.age, anchor.strength)) {
                anchor.breaking = true;
            }
        }
    }

    static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        if (ANCHORS.isEmpty() || ShaderCompatibility.shadowPass()) return;
        if (!ModConfig.CLIENT.stickyFootprints.get() || !ModConfig.CLIENT.adhesiveTethers.get()) return;
        Minecraft game = Minecraft.getInstance();
        ClientLevel level = game.level;
        if (level == null) return;

        float partialTick = event.getPartialTick();
        Vec3 camPos = event.getCamera().getPosition();
        if (camPos == null) return;
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = game.renderBuffers().bufferSource();
        var renderType = RenderType.entityTranslucent(TranslucentGeometry.TEXTURE);
        VertexConsumer vertices = bufferSource.getBuffer(renderType);

        PoseStack.Pose matrix = pose.last();
        boolean drewAny = false;

        for (Anchor anchor : ANCHORS) {
            if (anchor.level.get() != level) continue;
            Player player = anchor.player.get();
            if (player == null || !player.isAlive() || player.isInvisible() || player.isSpectator()) continue;
            if (anchor.material.equals("tar") && !ModConfig.CLIENT.tarTreadsEffect.get()) continue;

            double recoil = anchor.breaking
                    ? CompatMath.clamp((anchor.breakAge + partialTick) / FootprintStrandStyle.BREAK_TICKS, 0.0, 1.0)
                    : 0.0;
            double remaining = anchor.breaking ? WetAdhesiveStyle.contraction(recoil) : 1.0;
            if (remaining <= 0.01) continue;

            Vec3 targetFoot = resolveFootWorld(player, anchor.leftFoot, partialTick);
            if (player == game.getCameraEntity()
                    && game.options.getCameraType().isFirstPerson()
                    && !FirstPersonCompatibility.present()) {
                // In vanilla first-person (no body rendered), pull slightly ahead of camera center below eye line so looking down stays visible.
                float yawRad = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
                targetFoot = targetFoot.add(-Mth.sin(yawRad) * 0.08, 0.0, Mth.cos(yawRad) * 0.08);
            }
            Vec3 end = anchor.root.add(targetFoot.subtract(anchor.root).scale(remaining));
            Vec3 delta = end.subtract(anchor.root);
            double length = delta.length();
            if (length < 0.01) continue;

            double opacity = FootprintStrandStyle.opacity(
                    delta.horizontalDistance(), delta.y, anchor.strength, recoil, anchor.material);
            if (opacity <= 0.01) continue;

            int strands = FootprintStrandStyle.strandCount(anchor.strength);
            int light = sampleLight(level, anchor.root, player);
            int baseColor = CoatingAppearance.tint((0xff << 24) | anchor.rgb, 0xffebebeb, opacity);
            // Subtract camera position in double precision before emitting geometry and casting to float.
            Vec3 cameraRoot = anchor.root.subtract(camPos);
            Vec3 cameraEnd = end.subtract(camPos);

            for (int i = 0; i < strands; i++) {
                long strandSeed = anchor.seed ^ (i * 0x9E3779B97F4A7C15L);
                int widthSeed = (int) (strandSeed ^ (strandSeed >>> 32));
                CoatingVoxels.Vec offset = FootprintStrandStyle.rootOffset(anchor.seed, i);
                Vec3 rootPos = cameraRoot.add(offset.x(), 0.0, offset.z());
                Vec3 tipOffset = new Vec3(offset.x() * 0.35, 0.0, offset.z() * 0.35);
                Vec3 tipPos = cameraEnd.add(tipOffset.scale(remaining));
                double footWidth = FootprintStrandStyle.footWidth(length, anchor.strength, widthSeed, anchor.material)
                        * Math.max(0.08, remaining);
                double rootWidth = FootprintStrandStyle.rootWidth(footWidth) * Math.max(0.12, remaining);
                if (footWidth <= 1.0e-5 || rootWidth <= 1.0e-5) continue;

                boolean[] emitted = {false};
                WetAdhesiveStyle.emitTube(
                        vector(rootPos),
                        vector(tipPos),
                        3,
                        rootWidth,
                        footWidth,
                        strandSeed,
                        FootprintStrandStyle.rootVerticalLimit(),
                        (ax, ay, az, bx, by, bz, cx, cy, cz, dx, dy, dz, nx, ny, nz, quadColor) -> {
                            TranslucentGeometry.quadRaw(vertices, matrix,
                                    (float) ax, (float) ay, (float) az,
                                    (float) bx, (float) by, (float) bz,
                                    (float) cx, (float) cy, (float) cz,
                                    (float) dx, (float) dy, (float) dz,
                                    (float) nx, (float) ny, (float) nz,
                                    quadColor, baseColor, light, 0.72);
                            emitted[0] = true;
                        }
                );
                if (emitted[0]) drewAny = true;
            }
        }

        if (drewAny) {
            bufferSource.endBatch(renderType);
        }
    }

    private static Vec3 resolveFootWorld(Player player, boolean leftFoot, float partialTick) {
        int side = leftFoot ? 1 : 0;
        Vec3 basePos = player.getPosition(partialTick);
        AdhesiveFeetSampler sampler = FirstPersonCompatibility.sampler();
        if (sampler != null) {
            try {
                var sampled = sampler.sample(player, side, partialTick);
                return basePos.add(sampled.ankle());
            } catch (RuntimeException ignored) {
                // Fall back to deterministic sole offset if model sampler is unavailable mid-frame.
            }
        }
        double yawRad = Math.toRadians(Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot));
        double lateral = leftFoot ? 0.14 : -0.14;
        return basePos.add(-Math.cos(yawRad) * lateral, 0.03, -Math.sin(yawRad) * lateral);
    }

    private static int sampleLight(ClientLevel level, Vec3 root, Player player) {
        int rootLight = LevelRenderer.getLightColor(level, BlockPos.containing(root.x, root.y + 0.1, root.z));
        int eyeLight = LevelRenderer.getLightColor(level, BlockPos.containing(player.getEyePosition()));
        return LightTexture.pack(
                Math.max(LightTexture.block(rootLight), LightTexture.block(eyeLight)),
                Math.max(LightTexture.sky(rootLight), LightTexture.sky(eyeLight))
        );
    }

    private static CoatingVoxels.Vec vector(Vec3 p) {
        return new CoatingVoxels.Vec(p.x, p.y, p.z);
    }
}
