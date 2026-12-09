package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Vec;
import com.mfqm.morefunquicksandmod.gameplay.ResidualDragRules;

/** Pure geometry and lifecycle rules for short sticky strands pulled from fresh footprints. */
public final class FootprintStrandStyle {
    public static final int MAX_ANCHORS_PER_PLAYER = 3;
    public static final int MAX_ACTIVE_TICKS = 28;
    public static final int BREAK_TICKS = 6;
    private static final double BASE_SURFACE_HEIGHT = 0.025;

    private FootprintStrandStyle() {}

    public static boolean supportsMaterial(String coatingType) {
        return ResidualDragRules.isStickyCoating(coatingType);
    }

    public static double maxHorizontal(double strength) {
        if (!Double.isFinite(strength) || strength <= 0.0) return 0.0;
        double clamped = CompatMath.clamp(strength, 0.0, 1.0);
        return 0.55 + 0.45 * clamped;
    }

    public static double maxVertical(double strength) {
        if (!Double.isFinite(strength) || strength <= 0.0) return 0.0;
        double clamped = CompatMath.clamp(strength, 0.0, 1.0);
        return 0.65 + 0.45 * clamped;
    }

    public static int strandCount(double strength) {
        if (!Double.isFinite(strength) || strength <= 0.0) return 0;
        double clamped = CompatMath.clamp(strength, 0.0, 1.0);
        if (clamped >= 0.68) return 4;
        if (clamped >= 0.34) return 3;
        return 2;
    }

    public static double footWidth(double length, double strength, int variation, String material) {
        if (!Double.isFinite(length) || !Double.isFinite(strength) || strength <= 0.0) return 0.0;
        double clamped = CompatMath.clamp(strength, 0.0, 1.0);
        double base = WetAdhesiveStyle.width(Math.max(0.0, length), variation, material);
        // Keep footprint strands slenderer than deep-pool tethers while scaling smoothly with residue.
        return base * (0.42 + 0.34 * clamped);
    }

    public static double rootWidth(double footWidth) {
        if (!Double.isFinite(footWidth) || footWidth <= 0.0) return 0.0;
        return WetAdhesiveStyle.rootWidth(footWidth, 0.045);
    }

    public static double rootVerticalLimit() {
        return BASE_SURFACE_HEIGHT * 0.25;
    }

    public static long stepSeed(int playerId, boolean leftFoot, long gameTime) {
        long mixed = ((long) playerId << 32) ^ (leftFoot ? 0x9E3779B97F4A7C15L : 0xC2B2AE3D27D4EB4FL) ^ gameTime;
        mixed ^= mixed >>> 30;
        mixed *= 0xBF58476D1CE4E5B9L;
        mixed ^= mixed >>> 27;
        mixed *= 0x94D049BB133111EBL;
        return mixed ^ (mixed >>> 31);
    }

    public static Vec rootOffset(long seed, int index) {
        int safeIndex = Math.floorMod(index, CompactStrandStyle.MAX_DENSITY);
        double angle = CompactStrandStyle.angle(seed ^ 0x517CC1B727220A95L, safeIndex);
        double radius = 0.015 + 0.045 * CompactStrandStyle.variation(seed ^ ((safeIndex + 1L) * 0x9E3779B97F4A7C15L));
        return new Vec(radius * Math.cos(angle), 0.0, radius * Math.sin(angle));
    }

    public static double opacity(double horizontal, double vertical, double strength, double recoil, String material) {
        if (!Double.isFinite(horizontal + vertical + strength + recoil) || strength <= 0.0 || recoil >= 1.0) return 0.0;
        double maxH = maxHorizontal(strength);
        double maxV = maxVertical(strength);
        if (maxH <= 0.0 || maxV <= 0.0) return 0.0;
        if (horizontal >= maxH || Math.abs(vertical) >= maxV) return 0.0;
        double ratio = Math.max(horizontal / maxH, Math.abs(vertical) / maxV);
        double stretchFade = ratio <= 0.72 ? 1.0 : CompatMath.clamp(1.0 - (ratio - 0.72) / 0.28, 0.0, 1.0);
        if (stretchFade <= 0.0) return 0.0;
        double residueFade = 0.35 + 0.65 * CompatMath.clamp(strength, 0.0, 1.0);
        double breakFade = 1.0 - CompatMath.clamp(recoil, 0.0, 1.0);
        return CompatMath.clamp(stretchFade * residueFade * breakFade * CoatingAppearance.strandOpacity(material), 0.0, 1.0);
    }

    public static boolean shouldRetire(double horizontal, double vertical, int ageTicks, double strength) {
        if (!Double.isFinite(horizontal + vertical + strength) || strength <= 0.0) return true;
        if (ageTicks >= MAX_ACTIVE_TICKS) return true;
        return horizontal > maxHorizontal(strength) || Math.abs(vertical) > maxVertical(strength);
    }
}
