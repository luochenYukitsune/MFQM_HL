package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.ResidualDragRules;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mfqm.morefunquicksandmod.registry.ModParticles;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Client-side tracker that stamps alternating footprints at actual grounded shoe soles when walking with sticky or muddy soles. */
public final class ClientFootprintTracker {
    private static final double SURFACE_LIFT = 0.008;
    private static final double MAX_STEP_SQR = 16.0;
    private static final double PLANTED_TOLERANCE = 0.045;
    private static final double LIFT_THRESHOLD = 0.035;
    private static final double MIN_FOOT_TRAVEL_SQR = 0.45 * 0.45;
    private static final WeakHashMap<Player, TrackState> TRACKERS = new WeakHashMap<>();

    private static final class FootTrack {
        double minClearance = Double.POSITIVE_INFINITY;
        boolean lifted;
        double lastStampX = Double.NaN;
        double lastStampZ = Double.NaN;

        void reset() {
            minClearance = Double.POSITIVE_INFINITY;
            lifted = false;
            lastStampX = Double.NaN;
            lastStampZ = Double.NaN;
        }
    }

    private static final class TrackState {
        final WeakReference<ClientLevel> level;
        final FootTrack right = new FootTrack();
        final FootTrack left = new FootTrack();
        double lastX;
        double lastZ;
        double distance;
        boolean leftFoot;
        String lastCoatingType = "";
        int lastGlueColor;

        TrackState(ClientLevel level, double x, double z) {
            this.level = new WeakReference<>(level);
            this.lastX = x;
            this.lastZ = z;
        }

        void resetSteps() {
            distance = 0.0;
            right.reset();
            left.reset();
        }
    }

    private ClientFootprintTracker() {}

    public static void tick() {
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || !ModConfig.CLIENT.stickyFootprints.get()) {
            TRACKERS.clear();
            FootprintStrandRenderer.clear();
            return;
        }
        FootprintStrandRenderer.tick(level);
        for (Player player : level.players()) {
            trackPlayer(level, player);
        }
    }

    private static void trackPlayer(ClientLevel level, Player player) {
        if (!player.isAlive() || player.isSpectator() || player.isPassenger()) {
            TRACKERS.remove(player);
            return;
        }
        TrackState track = TRACKERS.get(player);
        double x = player.getX();
        double z = player.getZ();
        if (track == null || track.level.get() != level) {
            TRACKERS.put(player, new TrackState(level, x, z));
            return;
        }
        double dx = x - track.lastX;
        double dz = z - track.lastZ;
        track.lastX = x;
        track.lastZ = z;
        double distSqr = dx * dx + dz * dz;
        if (distSqr > MAX_STEP_SQR) {
            track.resetSteps();
            return;
        }
        SinkingState state = QuicksandPhysics.state(player);
        String soleMaterial = state.soleResidueTicks > 0 ? QuicksandPhysics.soleMaterial(state) : "";
        boolean hasSoleResidue = !soleMaterial.isEmpty();
        boolean hasBodyCoating = state.coatingLevel > 0 && state.coatingTicks > 50;
        boolean hasResidue = hasSoleResidue || hasBodyCoating;
        if (!hasResidue) {
            track.resetSteps();
            track.lastCoatingType = "";
            track.lastGlueColor = 0;
            return;
        }
        String activeMaterial = hasSoleResidue ? soleMaterial : state.coatingType;
        if (activeMaterial != null && !activeMaterial.isEmpty()) {
            track.lastCoatingType = activeMaterial;
            track.lastGlueColor = state.glueColor;
        }
        if (!player.onGround() || player.isInWater()) return;
        if (!state.material.isEmpty()) return;
        if (QuicksandPhysics.findContact(player, level) != null || AdhesionController.boardUnder(player, level) != null) return;
        if (distSqr < 1.0e-8) return;

        Vec3 rightSole = sampleSoleWorld(player, false);
        Vec3 leftSole = sampleSoleWorld(player, true);
        double feetY = player.getY();
        double rightClearance = rightSole.y - feetY;
        double leftClearance = leftSole.y - feetY;

        updateFootTrack(track.right, rightClearance);
        updateFootTrack(track.left, leftClearance);

        boolean rightTouchdown = isTouchdownReady(track.right, rightSole, rightClearance, leftClearance);
        boolean leftTouchdown = isTouchdownReady(track.left, leftSole, leftClearance, rightClearance);

        track.distance += Math.sqrt(distSqr);
        Boolean chosenLeft = null;
        if (rightTouchdown && leftTouchdown) {
            chosenLeft = leftClearance <= rightClearance;
        } else if (leftTouchdown) {
            chosenLeft = true;
        } else if (rightTouchdown) {
            chosenLeft = false;
        } else if (track.distance >= ResidualDragRules.STEP_DISTANCE) {
            // Fallback for rigid / uncaptured models whose feet do not lift vertically:
            // prefer whichever foot is currently lower (closer to the ground).
            if (Math.abs(leftClearance - rightClearance) > 0.015) {
                chosenLeft = leftClearance < rightClearance;
            } else {
                chosenLeft = !track.leftFoot;
            }
        }
        if (chosenLeft == null) return;

        Vec3 chosenSole = chosenLeft ? leftSole : rightSole;
        FootTrack chosenTrack = chosenLeft ? track.left : track.right;
        double footX = chosenSole.x;
        double footZ = chosenSole.z;

        Double surfaceY = resolveSupportY(level, footX, feetY, footZ);
        if (surfaceY == null) {
            footX = x;
            footZ = z;
            surfaceY = resolveSupportY(level, footX, feetY, footZ);
        }
        if (surfaceY == null) return;

        track.leftFoot = chosenLeft;
        track.distance = Math.min(ResidualDragRules.STEP_DISTANCE * 0.5, Math.max(0.0, track.distance - ResidualDragRules.STEP_DISTANCE));
        chosenTrack.lifted = false;
        chosenTrack.lastStampX = footX;
        chosenTrack.lastStampZ = footZ;

        String coating = (activeMaterial != null && !activeMaterial.isEmpty()) ? activeMaterial : track.lastCoatingType;
        int glueColorId = (activeMaterial != null && !activeMaterial.isEmpty()) ? state.glueColor : track.lastGlueColor;
        int rgb = footprintRgb(coating, glueColorId);
        float yaw = player.yBodyRot;
        level.addParticle(
                new ModParticles.StickyFootprintOptions(rgb, yaw, chosenLeft),
                footX, surfaceY + SURFACE_LIFT, footZ,
                0.0, 0.0, 0.0
        );
        int residueTicks = state.soleResidueTicks > 0 ? state.soleResidueTicks : ResidualDragRules.MAX_SOLE_RESIDUE_TICKS / 2;
        FootprintStrandRenderer.recordStep(
                level,
                player,
                new Vec3(footX, surfaceY, footZ),
                chosenLeft,
                coating,
                rgb,
                residueTicks
        );
    }

    private static void updateFootTrack(FootTrack foot, double clearance) {
        if (!Double.isFinite(clearance)) return;
        if (!Double.isFinite(foot.minClearance)) {
            foot.minClearance = clearance;
        } else if (clearance < foot.minClearance) {
            foot.minClearance = clearance;
        } else {
            // Gently relax minClearance upward so temporary terrain dips do not lock the baseline.
            foot.minClearance = Mth.lerp(0.02, foot.minClearance, clearance);
        }
        if (clearance > foot.minClearance + LIFT_THRESHOLD) {
            foot.lifted = true;
        }
    }

    private static boolean isTouchdownReady(FootTrack foot, Vec3 sole, double clearance, double otherClearance) {
        if (!foot.lifted || !Double.isFinite(foot.minClearance)) return false;
        if (clearance > foot.minClearance + PLANTED_TOLERANCE) return false;
        if (clearance > otherClearance + 0.025) return false;
        if (Double.isFinite(foot.lastStampX) && Double.isFinite(foot.lastStampZ)) {
            double dx = sole.x - foot.lastStampX;
            double dz = sole.z - foot.lastStampZ;
            if (dx * dx + dz * dz < MIN_FOOT_TRAVEL_SQR) return false;
        }
        return true;
    }

    private static Vec3 sampleSoleWorld(Player player, boolean leftFoot) {
        if (player instanceof AbstractClientPlayer clientPlayer && YsmCompatibility.replaces(clientPlayer, false)) {
            Vec3 ysmSole = YsmCompatibility.latestWorldSole(clientPlayer, leftFoot);
            if (ysmSole != null) return ysmSole;
        }
        int side = leftFoot ? 1 : 0;
        Vec3 basePos = player.position();
        AdhesiveFeetSampler sampler = FirstPersonCompatibility.sampler();
        if (sampler != null) {
            try {
                return basePos.add(sampler.sample(player, side, 1.0F).ankle());
            } catch (RuntimeException ignored) {
                // Fall back to deterministic sole offset if model sampler is unavailable mid-tick.
            }
        }
        return basePos.add(AdhesiveFeetSampler.approximate(player, side, 1.0F).ankle());
    }

    private static Double resolveSupportY(ClientLevel level, double x, double feetY, double z) {
        for (double probeY : new double[]{feetY - 0.02, feetY - 0.55}) {
            BlockPos pos = BlockPos.containing(x, probeY, z);
            if (!level.hasChunkAt(pos)) continue;
            BlockState block = level.getBlockState(pos);
            VoxelShape shape = block.getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double localX = x - pos.getX();
            double localZ = z - pos.getZ();
            double localTop = shape.max(Direction.Axis.Y, localZ, localX);
            if (!Double.isFinite(localTop) || localTop < 0.0) continue;
            double worldTop = pos.getY() + localTop;
            if (Math.abs(worldTop - feetY) <= 0.25) {
                return worldTop;
            }
        }
        return null;
    }

    private static int footprintRgb(String coatingType, int glueColorId) {
        if (coatingType == null || coatingType.isEmpty() || coatingType.equals("glue") || coatingType.equals("sticky_board")) {
            DyeColor color = GlueColors.byId(glueColorId);
            return color == DyeColor.WHITE ? 0xf5f4ee : GlueColors.coatingRgb(color);
        }
        return switch (coatingType) {
            case "dense_web" -> 0xe6e8eb;
            case "tar" -> 0x201711;
            case "honey", "wax" -> 0xd99b25;
            case "sinking_slime", "mucus", "sinky_liquid", "larvae" -> 0x91b34a;
            case "swallowing_flesh", "meat", "meat_hole", "vore_hole" -> 0x99403d;
            case "quicksand", "soft_quicksand", "dry_quicksand", "jungle_quicksand" -> 0xbcb28d;
            case "liquid_chocolate", "chocolate" -> 0x5b3520;
            case "tangleroot_moss" -> 0x4d6b3c;
            default -> 0x70513a;
        };
    }
}
