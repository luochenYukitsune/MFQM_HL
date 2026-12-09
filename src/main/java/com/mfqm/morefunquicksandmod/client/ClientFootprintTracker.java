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

/** Client-side tracker that stamps alternating footprints when walking with sticky or muddy soles. */
public final class ClientFootprintTracker {
    private static final double LATERAL_OFFSET = 0.14;
    private static final double SURFACE_LIFT = 0.008;
    private static final double MAX_STEP_SQR = 16.0;
    private static final WeakHashMap<Player, TrackState> TRACKERS = new WeakHashMap<>();

    private static final class TrackState {
        final WeakReference<ClientLevel> level;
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
            track.distance = 0.0;
            return;
        }
        SinkingState state = QuicksandPhysics.state(player);
        String soleMaterial = state.soleResidueTicks > 0 ? QuicksandPhysics.soleMaterial(state) : "";
        boolean hasSoleResidue = !soleMaterial.isEmpty();
        boolean hasBodyCoating = state.coatingLevel > 0 && state.coatingTicks > 50;
        boolean hasResidue = hasSoleResidue || hasBodyCoating;
        if (!hasResidue) {
            track.distance = 0.0;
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

        track.distance += Math.sqrt(distSqr);
        if (track.distance < ResidualDragRules.STEP_DISTANCE) return;
        track.distance = Math.min(ResidualDragRules.STEP_DISTANCE * 0.5, track.distance - ResidualDragRules.STEP_DISTANCE);
        track.leftFoot = !track.leftFoot;

        float yaw = player.yBodyRot;
        float yawRad = yaw * Mth.DEG_TO_RAD;
        double rightX = -Math.cos(yawRad);
        double rightZ = -Math.sin(yawRad);
        double side = track.leftFoot ? -LATERAL_OFFSET : LATERAL_OFFSET;
        double footX = x + rightX * side;
        double footZ = z + rightZ * side;

        Double surfaceY = resolveSupportY(level, footX, player.getY(), footZ);
        if (surfaceY == null) {
            footX = x;
            footZ = z;
            surfaceY = resolveSupportY(level, footX, player.getY(), footZ);
        }
        if (surfaceY == null) return;

        String coating = (activeMaterial != null && !activeMaterial.isEmpty()) ? activeMaterial : track.lastCoatingType;
        int glueColorId = (activeMaterial != null && !activeMaterial.isEmpty()) ? state.glueColor : track.lastGlueColor;
        int rgb = footprintRgb(coating, glueColorId);
        level.addParticle(
                new ModParticles.StickyFootprintOptions(rgb, yaw, track.leftFoot),
                footX, surfaceY + SURFACE_LIFT, footZ,
                0.0, 0.0, 0.0
        );
        int residueTicks = state.soleResidueTicks > 0 ? state.soleResidueTicks : ResidualDragRules.MAX_SOLE_RESIDUE_TICKS / 2;
        FootprintStrandRenderer.recordStep(
                level,
                player,
                new Vec3(footX, surfaceY, footZ),
                track.leftFoot,
                coating,
                rgb,
                residueTicks
        );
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
