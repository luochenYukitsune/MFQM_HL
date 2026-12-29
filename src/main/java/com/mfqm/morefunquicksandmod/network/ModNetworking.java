package com.mfqm.morefunquicksandmod.network;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mfqm.morefunquicksandmod.gameplay.SinkingStateCapability;
import com.mfqm.morefunquicksandmod.gameplay.SyncedAdhesiveConfig;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.event.config.ModConfigEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.server.ServerLifecycleHooks;

/** Clients report button intent. Geometry, air, damage and rescue forces remain server-owned. */
public final class ModNetworking {
    public static final String PROTOCOL_VERSION = "11";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            MFQM.id("main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    public record InputPayload(
            boolean jump,
            boolean sneak,
            boolean moving,
            byte moveForward,
            byte moveStrafe,
            boolean sprint
    ) {
        public InputPayload(boolean jump, boolean sneak, boolean moving) {
            this(jump, sneak, moving, (byte) (moving ? 1 : 0), (byte) 0, false);
        }

        public static void encode(InputPayload msg, FriendlyByteBuf buffer) {
            buffer.writeBoolean(msg.jump);
            buffer.writeBoolean(msg.sneak);
            buffer.writeBoolean(msg.moving);
            buffer.writeByte(CompatMath.clamp(msg.moveForward, -1, 1));
            buffer.writeByte(CompatMath.clamp(msg.moveStrafe, -1, 1));
            buffer.writeBoolean(msg.sprint);
        }

        public static InputPayload decode(FriendlyByteBuf buffer) {
            return new InputPayload(
                    buffer.readBoolean(),
                    buffer.readBoolean(),
                    buffer.readBoolean(),
                    (byte) CompatMath.clamp(buffer.readByte(), -1, 1),
                    (byte) CompatMath.clamp(buffer.readByte(), -1, 1),
                    buffer.readBoolean()
            );
        }
    }

    public record StrugglePayload() {
        public static void encode(StrugglePayload msg, FriendlyByteBuf buffer) {}

        public static StrugglePayload decode(FriendlyByteBuf buffer) {
            return new StrugglePayload();
        }
    }

    public record ControlPayload(int entityId, int action) {
        public static void encode(ControlPayload msg, FriendlyByteBuf buffer) {
            buffer.writeVarInt(msg.entityId);
            buffer.writeVarInt(msg.action);
        }

        public static ControlPayload decode(FriendlyByteBuf buffer) {
            return new ControlPayload(buffer.readVarInt(), buffer.readVarInt());
        }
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
    ) {
        public static void encode(SyncConfigPayload msg, FriendlyByteBuf buffer) {
            buffer.writeDouble(msg.glueViscosity);
            buffer.writeDouble(msg.boardViscosity);
            buffer.writeDouble(msg.tarViscosity);
            buffer.writeDouble(msg.honeyViscosity);
            buffer.writeDouble(msg.slimeViscosity);
            buffer.writeBoolean(msg.residualStickyDrag);
            buffer.writeDouble(msg.residualDragMultiplier);
            buffer.writeBoolean(msg.residualJumpReduction);
            buffer.writeDouble(msg.residualJumpMultiplier);
            buffer.writeDouble(msg.glueResidualDragMultiplier);
            buffer.writeDouble(msg.boardResidualDragMultiplier);
            buffer.writeDouble(msg.tarResidualDragMultiplier);
            buffer.writeDouble(msg.honeyResidualDragMultiplier);
            buffer.writeDouble(msg.slimeResidualDragMultiplier);
        }

        public static SyncConfigPayload decode(FriendlyByteBuf buffer) {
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
    }

    public record SyncSinkingStatePacket(int entityId, SinkingState state) {
        public static void encode(SyncSinkingStatePacket msg, FriendlyByteBuf buffer) {
            buffer.writeVarInt(msg.entityId);
            msg.state.writeSync(buffer);
        }

        public static SyncSinkingStatePacket decode(FriendlyByteBuf buffer) {
            int entityId = buffer.readVarInt();
            SinkingState state = SinkingState.readSync(buffer);
            return new SyncSinkingStatePacket(entityId, state);
        }
    }

    public static void register(IEventBus modBus, IEventBus forgeBus) {
        if (REGISTERED.compareAndSet(false, true)) {
            int nextId = 0;
            CHANNEL.messageBuilder(SyncConfigPayload.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(SyncConfigPayload::encode)
                    .decoder(SyncConfigPayload::decode)
                    .consumerMainThread((data, ctx) -> SyncedAdhesiveConfig.apply(data))
                    .add();
            CHANNEL.messageBuilder(SyncSinkingStatePacket.class, nextId++, NetworkDirection.PLAY_TO_CLIENT)
                    .encoder(SyncSinkingStatePacket::encode)
                    .decoder(SyncSinkingStatePacket::decode)
                    .consumerMainThread((data, ctx) -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientSyncHandler.apply(data)))
                    .add();
            CHANNEL.messageBuilder(InputPayload.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(InputPayload::encode)
                    .decoder(InputPayload::decode)
                    .consumerMainThread((data, ctx) -> {
                        ServerPlayer player = ctx.get().getSender();
                        if (player != null && player.isAlive()) {
                            QuicksandPhysics.setInput(
                                    player,
                                    data.jump(),
                                    data.sneak(),
                                    data.moving(),
                                    data.moveForward(),
                                    data.moveStrafe(),
                                    data.sprint()
                            );
                        }
                    })
                    .add();
            CHANNEL.messageBuilder(StrugglePayload.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(StrugglePayload::encode)
                    .decoder(StrugglePayload::decode)
                    .consumerMainThread((data, ctx) -> {
                        ServerPlayer player = ctx.get().getSender();
                        if (player != null && player.isAlive()) {
                            AdhesionRequest.request(player);
                        }
                    })
                    .add();
            CHANNEL.messageBuilder(ControlPayload.class, nextId++, NetworkDirection.PLAY_TO_SERVER)
                    .encoder(ControlPayload::encode)
                    .decoder(ControlPayload::decode)
                    .consumerMainThread((data, ctx) -> {
                        ServerPlayer player = ctx.get().getSender();
                        if (data.action() >= 0 && data.action() <= 3 && player != null && player.isAlive()) {
                            ModEntities.controlConnector(player, data.entityId(), data.action());
                        }
                    })
                    .add();
        }
        modBus.addListener(ModNetworking::configReloaded);
        forgeBus.addListener(ModNetworking::playerLoggedIn);
    }

    public static void sendToServer(Object packet) {
        CHANNEL.sendToServer(packet);
    }

    public static void sendToPlayer(ServerPlayer player, Object packet) {
        if (player == null) return;
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);
    }

    public static void sendToAllPlayers(Object packet) {
        CHANNEL.send(PacketDistributor.ALL.noArg(), packet);
    }

    public static void sendToTrackingAndSelf(Entity entity, Object packet) {
        if (entity == null) return;
        CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);
    }

    private static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendToPlayer(player, SyncedAdhesiveConfig.fromServerConfig());
        }
    }

    private static void configReloaded(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() != ModConfig.SERVER_SPEC) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        server.execute(() -> {
            if (ServerLifecycleHooks.getCurrentServer() == server) {
                sendToAllPlayers(SyncedAdhesiveConfig.fromServerConfig());
            }
        });
    }

    private static final class AdhesionRequest {
        static void request(ServerPlayer player) {
            AdhesionController.requestStruggle(player);
        }
    }

    private static final class ClientSyncHandler {
        static void apply(SyncSinkingStatePacket msg) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            var entity = level.getEntity(msg.entityId());
            if (entity == null) return;
            SinkingStateCapability.get(entity).copySyncFrom(msg.state());
        }
    }

    private ModNetworking() {}
}
