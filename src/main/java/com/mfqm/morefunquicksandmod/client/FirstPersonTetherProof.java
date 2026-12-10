package com.mfqm.morefunquicksandmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Opt-in proof from the actual submitted native leg matrices, independent of the sampler. */
final class FirstPersonTetherProof {
    private static final boolean ENABLED = Boolean.getBoolean("mfqm.firstPersonExpected") || Boolean.getBoolean("mfqm.coatingChecks");
    private static final Vec3[] nativeFeet = new Vec3[2];
    private static final Set<Integer> drawnThisFrame = new HashSet<>();
    private static long samples, immediate, deferred, duplicates, shadowSubmissions;
    private static double maxError;

    static void beginFrame() {
        nativeFeet[0] = null;
        nativeFeet[1] = null;
        drawnThisFrame.clear();
    }

    static void body(PoseStack pose, PlayerModel<?> model, Entity entity) {
        if (!ENABLED || ShaderCompatibility.shadowPass() || !FirstPersonCompatibility.camera(entity)) return;
        for (int side = 0; side < 2; side++) {
            pose.pushPose();
            (side == 0 ? model.rightLeg : model.leftLeg).translateAndRotate(pose);
            nativeFeet[side] = point(pose, new Vec3(0, 11.5 / 16, 0));
            pose.popPose();
        }
    }

    static void tether(PoseStack pose, Vec3 foot, int side, boolean local, int entityId, boolean late) {
        if (!ENABLED) return;
        if (ShaderCompatibility.shadowPass()) {
            shadowSubmissions++;
            return;
        }
        if (!local) return;
        if (!drawnThisFrame.add(entityId)) duplicates++;
        if (late) deferred++; else immediate++;
        if (nativeFeet[side] == null) return;
        // Both positions come from the live world stack plus their respective
        // camera-relative translation; do not compare a world point to a view-space point.
        samples++;
        maxError = Math.max(maxError, point(pose, foot).distanceTo(nativeFeet[side]));
    }

    static void reset() { samples = immediate = deferred = duplicates = shadowSubmissions = 0; maxError = 0; }
    static long samples() { return samples; }
    static double error() { return maxError; }
    static long immediate() { return immediate; }
    static long deferred() { return deferred; }
    static long duplicates() { return duplicates; }
    static long shadowSubmissions() { return shadowSubmissions; }

    private static Vec3 point(PoseStack pose, Vec3 point) {
        var p = pose.last().pose().transformPosition(new Vector3f((float) point.x, (float) point.y, (float) point.z));
        return new Vec3(p.x, p.y, p.z);
    }

    private FirstPersonTetherProof() {}
}
