package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.network.ModNetworking;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityManager;
import net.minecraftforge.common.capabilities.CapabilityToken;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.capabilities.RegisterCapabilitiesEvent;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Persistent, synchronized sinking state for living entities and transient contact for server-side drops. */
public final class SinkingStateCapability {
    public static final ResourceLocation ID = MFQM.id("sinking_state");
    public static final Capability<SinkingState> CAPABILITY = CapabilityManager.get(new CapabilityToken<>() {});

    public static void register(IEventBus modBus, IEventBus forgeBus) {
        modBus.addListener(SinkingStateCapability::registerCapabilities);
        forgeBus.addGenericListener(Entity.class, SinkingStateCapability::attachCapabilities);
        forgeBus.addListener(SinkingStateCapability::playerClone);
        forgeBus.addListener(SinkingStateCapability::startTracking);
        forgeBus.addListener(SinkingStateCapability::playerLoggedIn);
        forgeBus.addListener(SinkingStateCapability::playerRespawn);
        forgeBus.addListener(SinkingStateCapability::playerChangedDimension);
    }

    public static SinkingState get(Entity entity) {
        if (entity == null) return new SinkingState();
        return entity.getCapability(CAPABILITY).orElseGet(SinkingState::new);
    }

    public static void sync(Entity entity) {
        if (entity == null || entity.level().isClientSide() || !(entity instanceof LivingEntity)) return;
        ModNetworking.sendToTrackingAndSelf(entity, new ModNetworking.SyncSinkingStatePacket(entity.getId(), get(entity)));
    }

    public static void syncTo(ServerPlayer recipient, Entity target) {
        if (recipient == null || target == null || target.level().isClientSide() || !(target instanceof LivingEntity)) return;
        ModNetworking.sendToPlayer(recipient, new ModNetworking.SyncSinkingStatePacket(target.getId(), get(target)));
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.register(SinkingState.class);
    }

    private static void attachCapabilities(AttachCapabilitiesEvent<Entity> event) {
        Entity entity = event.getObject();
        boolean living = entity instanceof LivingEntity;
        if (!living && (!(entity instanceof ItemEntity) || entity.level().isClientSide())) return;
        // Item contact belongs to the current entity instance, not to the save or sync packet.
        TransientProvider provider = living ? new Provider() : new TransientProvider();
        event.addCapability(ID, provider);
        event.addListener(provider::invalidate);
    }

    private static void playerClone(PlayerEvent.Clone event) {
        if (event.isWasDeath()) return;
        event.getOriginal().reviveCaps();
        try {
            event.getOriginal().getCapability(CAPABILITY).ifPresent(oldState ->
                    event.getEntity().getCapability(CAPABILITY).ifPresent(newState ->
                            newState.deserializeNBT(oldState.serializeNBT())));
        } finally {
            event.getOriginal().invalidateCaps();
        }
    }

    private static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer tracker && event.getTarget() instanceof LivingEntity target) {
            syncTo(tracker, target);
        }
    }

    private static void playerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    private static void playerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    private static void playerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sync(player);
        }
    }

    private static class TransientProvider implements ICapabilityProvider {
        final SinkingState state = new SinkingState();
        private LazyOptional<SinkingState> optional = LazyOptional.of(() -> state);

        @Override
        public <T> @NotNull LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
            if (cap == CAPABILITY) {
                if (!optional.isPresent()) {
                    optional = LazyOptional.of(() -> state);
                }
                return optional.cast();
            }
            return LazyOptional.empty();
        }

        public void invalidate() {
            optional.invalidate();
        }
    }

    public static final class Provider extends TransientProvider implements ICapabilitySerializable<CompoundTag> {
        @Override
        public CompoundTag serializeNBT() {
            return state.serializeNBT();
        }

        @Override
        public void deserializeNBT(CompoundTag nbt) {
            state.deserializeNBT(nbt);
        }
    }

    private SinkingStateCapability() {}
}
