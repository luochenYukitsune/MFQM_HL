package com.mfqm.morefunquicksandmod.network;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SyncedAdhesiveConfig;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/** Clients report button intent. Geometry, air, damage and rescue forces remain server-owned. */
public final class ModNetworking {
    public record InputPayload(boolean jump, boolean sneak, boolean moving) implements CustomPacketPayload {
        public static final Type<InputPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "sinking_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, InputPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, InputPayload::jump, ByteBufCodecs.BOOL, InputPayload::sneak,
                ByteBufCodecs.BOOL, InputPayload::moving, InputPayload::new);
        @Override public Type<InputPayload> type() { return TYPE; }
    }
    public record StrugglePayload() implements CustomPacketPayload {
        public static final Type<StrugglePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "struggle"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StrugglePayload> CODEC = StreamCodec.unit(new StrugglePayload());
        @Override public Type<StrugglePayload> type() { return TYPE; }
    }
    public record ControlPayload(int entityId, int action) implements CustomPacketPayload {
        public static final Type<ControlPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "connector_control"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ControlPayload> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ControlPayload::entityId, ByteBufCodecs.VAR_INT, ControlPayload::action, ControlPayload::new);
        @Override public Type<ControlPayload> type() { return TYPE; }
    }
    public record SyncConfigPayload(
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
    ) implements CustomPacketPayload {
        public static final Type<SyncConfigPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(MFQM.MOD_ID, "sync_adhesive_config"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncConfigPayload> CODEC = new StreamCodec<>() {
            @Override public SyncConfigPayload decode(RegistryFriendlyByteBuf buffer) {
                return new SyncConfigPayload(
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readBoolean(),
                        buffer.readDouble(),
                        buffer.readBoolean(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble(),
                        buffer.readDouble()
                );
            }
            @Override public void encode(RegistryFriendlyByteBuf buffer, SyncConfigPayload value) {
                buffer.writeDouble(value.glueViscosity);
                buffer.writeDouble(value.boardViscosity);
                buffer.writeDouble(value.tarViscosity);
                buffer.writeDouble(value.honeyViscosity);
                buffer.writeDouble(value.slimeViscosity);
                buffer.writeBoolean(value.residualStickyDrag);
                buffer.writeDouble(value.residualDragMultiplier);
                buffer.writeBoolean(value.residualJumpReduction);
                buffer.writeDouble(value.residualJumpMultiplier);
                buffer.writeDouble(value.glueResidualDragMultiplier);
                buffer.writeDouble(value.boardResidualDragMultiplier);
                buffer.writeDouble(value.tarResidualDragMultiplier);
                buffer.writeDouble(value.honeyResidualDragMultiplier);
                buffer.writeDouble(value.slimeResidualDragMultiplier);
            }
        };
        @Override public Type<SyncConfigPayload> type() { return TYPE; }
    }
    public static void register(IEventBus bus) {
        bus.addListener(ModNetworking::payloads);
        bus.addListener(ModNetworking::configReloaded);
        NeoForge.EVENT_BUS.addListener(ModNetworking::playerLoggedIn);
    }
    private static void payloads(RegisterPayloadHandlersEvent event) {
        // Protocol 9 adds per-material residual drag/jump reduction config sync.
        var registrar = event.registrar("9");
        registrar.playToClient(SyncConfigPayload.TYPE, SyncConfigPayload.CODEC, (data, context) -> SyncedAdhesiveConfig.apply(data));
        registrar.playToServer(InputPayload.TYPE, InputPayload.CODEC, (data, context) -> {
            if (context.player() instanceof ServerPlayer player && player.isAlive()) QuicksandPhysics.setInput(player, data.jump(), data.sneak(), data.moving());
        });
        registrar.playToServer(StrugglePayload.TYPE, StrugglePayload.CODEC, (data, context) -> {
            if (context.player() instanceof ServerPlayer player && player.isAlive()) AdhesionRequest.request(player);
        });
        registrar.playToServer(ControlPayload.TYPE, ControlPayload.CODEC, (data, context) -> {
            if (data.action() >= 0 && data.action() <= 3 && context.player() instanceof ServerPlayer player && player.isAlive())
                ModEntities.controlConnector(player, data.entityId(), data.action());
        });
    }
    private static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            PacketDistributor.sendToPlayer(player, SyncedAdhesiveConfig.fromServerConfig());
        }
    }
    private static void configReloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != ModConfig.SERVER_SPEC) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        server.execute(() -> {
            if (ServerLifecycleHooks.getCurrentServer() == server) {
                PacketDistributor.sendToAllPlayers(SyncedAdhesiveConfig.fromServerConfig());
            }
        });
    }
    private static final class AdhesionRequest {
        static void request(ServerPlayer player) { com.mfqm.morefunquicksandmod.gameplay.AdhesionController.requestStruggle(player); }
    }
    private ModNetworking() {}
}
