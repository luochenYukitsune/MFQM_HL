package com.mfqm.morefunquicksandmod.entity;

import java.lang.ref.WeakReference;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Synced, bounded surface effects; probing is evaluated once on the server. */
public final class SurfaceEffectEntity extends Entity {
    private static final EntityDataAccessor<BlockState> MATERIAL = SynchedEntityData.defineId(SurfaceEffectEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(SurfaceEffectEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LIFE = SynchedEntityData.defineId(SurfaceEffectEntity.class, EntityDataSerializers.INT);
    private UUID targetUuid;
    private WeakReference<Entity> targetRef;
    public SurfaceEffectEntity(EntityType<? extends SurfaceEffectEntity> type, Level level) { super(type, level); setNoGravity(true); }
    public String kind() { return BuiltInRegistries.ENTITY_TYPE.getKey(getType()).getPath(); }
    public void configure(BlockState material, Entity attached, int lifetime) {
        entityData.set(MATERIAL, material); entityData.set(LIFE, net.minecraft.util.Mth.clamp(lifetime, 1, 200));
        targetUuid = attached == null ? null : attached.getUUID();
        targetRef = attached == null ? null : new WeakReference<>(attached);
        entityData.set(TARGET, attached == null ? -1 : attached.getId());
    }
    public BlockState material() { return entityData.get(MATERIAL); }
    public int lifetime() { return entityData.get(LIFE); }
    public Entity target() {
        if (level().isClientSide()) return level().getEntity(entityData.get(TARGET));
        Entity cached = targetRef == null ? null : targetRef.get();
        if (cached != null) {
            if (!cached.isRemoved()) return cached;
            targetRef = null;
        }
        if (targetUuid != null && level() instanceof ServerLevel server) {
            Entity resolved = server.getEntity(targetUuid);
            if (resolved != null) {
                targetRef = new WeakReference<>(resolved);
                return resolved;
            }
        }
        return null;
    }
    @Override protected void defineSynchedData() { entityData.define(MATERIAL, Blocks.SAND.defaultBlockState()); entityData.define(TARGET, -1); entityData.define(LIFE, 40); }
    @Override public void tick() {
        super.tick();
        if (level() instanceof ServerLevel server) {
            Entity attached = target();
            if (attached != null) entityData.set(TARGET, attached.getId());
            if (kind().equals("long_stick") && tickCount == 1) {
                int depth = 0;
                BlockPos below = blockPosition();
                while (depth < 16 && server.hasChunkAt(below) && server.getBlockState(below).is(material().getBlock())) { ++depth; below = below.below(); }
                playSound(depth > 2 ? SoundEvents.SLIME_SQUISH : SoundEvents.WOOD_HIT, 0.7F, depth > 2 ? 0.5F : 1.2F);
                server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material()), getX(), getY()+0.5, getZ(), 10,0.15,0.1,0.15,0.04);
                if (attached instanceof net.minecraft.server.level.ServerPlayer player)
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.mfqm.probe_depth", depth), true);
            }
            if (kind().equals("tar_treads") && (attached == null || !attached.isAlive() || attached.level()!=level()
                    || attached.position().distanceToSqr(position()) > 9)) { discard(); return; }
            // Legacy tar_treads IDs remain readable; aggregate adhesion is applied only by the controller.
            if (tickCount >= lifetime()) {
                if (kind().equals("bubble")) { server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, material()), getX(),getY(),getZ(),6,0.1,0.02,0.1,0.03); playSound(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, 0.25F, 0.8F); }
                discard();
            }
        }
    }
    @Override public boolean hurt(DamageSource source, float amount) { return false; }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Material", NbtUtils.writeBlockState(material()));
        tag.putInt("Lifetime", lifetime());
        if (targetUuid != null) tag.putUUID("Target", targetUuid);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        entityData.set(MATERIAL, tag.contains("Material", Tag.TAG_COMPOUND) ? NbtUtils.readBlockState(level().holderLookup(Registries.BLOCK), tag.getCompound("Material")) : Blocks.SAND.defaultBlockState());
        entityData.set(LIFE, net.minecraft.util.Mth.clamp(tag.contains("Lifetime", Tag.TAG_ANY_NUMERIC) ? tag.getInt("Lifetime") : 40, 1, 200));
        targetUuid = tag.hasUUID("Target") ? tag.getUUID("Target") : null;
        targetRef = null;
    }
}
