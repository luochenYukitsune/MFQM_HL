package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.network.ModNetworking;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Client-synchronized adhesive physics settings with safe fallback to local SERVER config.
 */
public final class SyncedAdhesiveConfig {
    private record Snapshot(
            double glueViscosity,
            double boardViscosity,
            double tarViscosity,
            double honeyViscosity,
            double slimeViscosity,
            boolean residualStickyDrag,
            double residualDragMultiplier,
            boolean residualJumpReduction,
            double residualJumpMultiplier,
            double glueResidualDragMultiplier,
            double boardResidualDragMultiplier,
            double tarResidualDragMultiplier,
            double honeyResidualDragMultiplier,
            double slimeResidualDragMultiplier
    ) {
        static final Snapshot DEFAULT = new Snapshot(1.0, 1.0, 1.0, 1.0, 1.0, true, 1.0, true, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0);
    }

    private static volatile Snapshot syncedSnapshot;

    private SyncedAdhesiveConfig() {}

    public static ModNetworking.SyncConfigPayload fromServerConfig() {
        if (!ModConfig.SERVER_SPEC.isLoaded()) {
            return new ModNetworking.SyncConfigPayload(1.0, 1.0, 1.0, 1.0, 1.0, true, 1.0, true, 1.0, 1.0, 1.0, 1.0, 1.0, 1.0);
        }
        return new ModNetworking.SyncConfigPayload(
                ModConfig.SERVER.glueViscosityMultiplier.get(),
                ModConfig.SERVER.boardViscosityMultiplier.get(),
                ModConfig.SERVER.tarViscosityMultiplier.get(),
                ModConfig.SERVER.honeyViscosityMultiplier.get(),
                ModConfig.SERVER.slimeViscosityMultiplier.get(),
                ModConfig.SERVER.residualStickyDrag.get(),
                ModConfig.SERVER.residualDragMultiplier.get(),
                ModConfig.SERVER.residualJumpReduction.get(),
                ModConfig.SERVER.residualJumpMultiplier.get(),
                ModConfig.SERVER.glueResidualDragMultiplier.get(),
                ModConfig.SERVER.boardResidualDragMultiplier.get(),
                ModConfig.SERVER.tarResidualDragMultiplier.get(),
                ModConfig.SERVER.honeyResidualDragMultiplier.get(),
                ModConfig.SERVER.slimeResidualDragMultiplier.get()
        );
    }

    public static void apply(ModNetworking.SyncConfigPayload payload) {
        if (payload == null) {
            reset();
            return;
        }
        syncedSnapshot = new Snapshot(
                clampViscosity(payload.glueViscosity()),
                clampViscosity(payload.boardViscosity()),
                clampViscosity(payload.tarViscosity()),
                clampViscosity(payload.honeyViscosity()),
                clampViscosity(payload.slimeViscosity()),
                payload.residualStickyDrag(),
                clampDragMultiplier(payload.residualDragMultiplier()),
                payload.residualJumpReduction(),
                clampDragMultiplier(payload.residualJumpMultiplier()),
                clampMaterialResidualMultiplier(payload.glueResidualDragMultiplier()),
                clampMaterialResidualMultiplier(payload.boardResidualDragMultiplier()),
                clampMaterialResidualMultiplier(payload.tarResidualDragMultiplier()),
                clampMaterialResidualMultiplier(payload.honeyResidualDragMultiplier()),
                clampMaterialResidualMultiplier(payload.slimeResidualDragMultiplier())
        );
    }

    public static void reset() {
        syncedSnapshot = null;
    }

    public static boolean isSynced() {
        return syncedSnapshot != null;
    }

    public static double viscosity(String material) {
        return viscosity(material, true);
    }

    public static double viscosity(String material, boolean clientSide) {
        if (material == null || material.isEmpty()) return 1.0;
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) {
            return selectViscosity(material, active);
        }
        if (!ModConfig.SERVER_SPEC.isLoaded()) return 1.0;
        if (material.equals("glue") || GlueColors.isGlueId(material)) {
            return clampViscosity(ModConfig.SERVER.glueViscosityMultiplier.get());
        }
        return switch (material) {
            case "sticky_board" -> clampViscosity(ModConfig.SERVER.boardViscosityMultiplier.get());
            case "tar" -> clampViscosity(ModConfig.SERVER.tarViscosityMultiplier.get());
            case "honey" -> clampViscosity(ModConfig.SERVER.honeyViscosityMultiplier.get());
            case "sinking_slime", "mucus" -> clampViscosity(ModConfig.SERVER.slimeViscosityMultiplier.get());
            default -> 1.0;
        };
    }

    public static double hookResistance(String material) {
        if (material == null || material.isEmpty() || !ModConfig.SERVER_SPEC.isLoaded()) return 1.0;
        if (material.equals("glue") || GlueColors.isGlueId(material)) {
            return clampHookResistance(ModConfig.SERVER.glueHookResistanceMultiplier.get());
        }
        return switch (material) {
            case "sticky_board" -> clampHookResistance(ModConfig.SERVER.boardHookResistanceMultiplier.get());
            case "tar" -> clampHookResistance(ModConfig.SERVER.tarHookResistanceMultiplier.get());
            case "honey" -> clampHookResistance(ModConfig.SERVER.honeyHookResistanceMultiplier.get());
            case "sinking_slime", "mucus" -> clampHookResistance(ModConfig.SERVER.slimeHookResistanceMultiplier.get());
            default -> 1.0;
        };
    }

    public static boolean residualStickyDrag(boolean clientSide) {
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) return active.residualStickyDrag();
        return !ModConfig.SERVER_SPEC.isLoaded() || ModConfig.SERVER.residualStickyDrag.get();
    }

    public static double residualDragMultiplier(boolean clientSide) {
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) return active.residualDragMultiplier();
        return ModConfig.SERVER_SPEC.isLoaded() ? clampDragMultiplier(ModConfig.SERVER.residualDragMultiplier.get()) : 1.0;
    }

    public static boolean residualJumpReduction(boolean clientSide) {
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) return active.residualJumpReduction();
        return !ModConfig.SERVER_SPEC.isLoaded() || ModConfig.SERVER.residualJumpReduction.get();
    }

    public static double residualJumpMultiplier(boolean clientSide) {
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) return active.residualJumpMultiplier();
        return ModConfig.SERVER_SPEC.isLoaded() ? clampDragMultiplier(ModConfig.SERVER.residualJumpMultiplier.get()) : 1.0;
    }

    public static double residualMaterialMultiplier(String material, boolean clientSide) {
        if (material == null || material.isEmpty()) return 1.0;
        Snapshot active = clientSide ? syncedSnapshot : null;
        if (active != null) {
            if (material.equals("glue") || GlueColors.isGlueId(material)) return active.glueResidualDragMultiplier();
            return switch (material) {
                case "sticky_board" -> active.boardResidualDragMultiplier();
                case "tar" -> active.tarResidualDragMultiplier();
                case "honey" -> active.honeyResidualDragMultiplier();
                case "sinking_slime", "mucus" -> active.slimeResidualDragMultiplier();
                default -> 1.0;
            };
        }
        if (!ModConfig.SERVER_SPEC.isLoaded()) return 1.0;
        if (material.equals("glue") || GlueColors.isGlueId(material)) {
            return clampMaterialResidualMultiplier(ModConfig.SERVER.glueResidualDragMultiplier.get());
        }
        return switch (material) {
            case "sticky_board" -> clampMaterialResidualMultiplier(ModConfig.SERVER.boardResidualDragMultiplier.get());
            case "tar" -> clampMaterialResidualMultiplier(ModConfig.SERVER.tarResidualDragMultiplier.get());
            case "honey" -> clampMaterialResidualMultiplier(ModConfig.SERVER.honeyResidualDragMultiplier.get());
            case "sinking_slime", "mucus" -> clampMaterialResidualMultiplier(ModConfig.SERVER.slimeResidualDragMultiplier.get());
            default -> 1.0;
        };
    }

    private static double selectViscosity(String material, Snapshot snapshot) {
        if (material.equals("glue") || GlueColors.isGlueId(material)) return snapshot.glueViscosity();
        return switch (material) {
            case "sticky_board" -> snapshot.boardViscosity();
            case "tar" -> snapshot.tarViscosity();
            case "honey" -> snapshot.honeyViscosity();
            case "sinking_slime", "mucus" -> snapshot.slimeViscosity();
            default -> 1.0;
        };
    }

    private static double clampViscosity(double value) {
        return Double.isFinite(value) ? CompatMath.clamp(value, 0.1, 10.0) : 1.0;
    }

    private static double clampHookResistance(double value) {
        return Double.isFinite(value) ? CompatMath.clamp(value, 0.0, 100.0) : 1.0;
    }

    private static double clampDragMultiplier(double value) {
        return Double.isFinite(value) ? CompatMath.clamp(value, 0.0, 2.0) : 1.0;
    }

    private static double clampMaterialResidualMultiplier(double value) {
        return Double.isFinite(value) ? CompatMath.clamp(value, 0.0, 3.0) : 1.0;
    }

    @Mod.EventBusSubscriber(modid = MFQM.MOD_ID, value = Dist.CLIENT)
    public static final class ClientEvents {
        @SubscribeEvent
        public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
            reset();
        }
    }
}
