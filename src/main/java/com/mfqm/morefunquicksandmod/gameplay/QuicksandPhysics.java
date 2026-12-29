package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.block.LegacyStateBlock;
import com.mfqm.morefunquicksandmod.fluid.SinkingLiquidBlock;
import com.mfqm.morefunquicksandmod.entity.BlobEntity;
import com.mfqm.morefunquicksandmod.registry.ModDamageTypes;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mfqm.morefunquicksandmod.registry.ModSounds;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.WeakHashMap;
import java.lang.ref.WeakReference;
import org.joml.Vector3f;

/** Server authority for physical contact, oxygen, equipment, coating, and validated rescue. */
@Mod.EventBusSubscriber(modid = MFQM.MOD_ID)
public final class QuicksandPhysics {
    public interface JumpState {
        boolean mfqm$isJumping();
    }

    private static java.lang.reflect.Field jumpingField;
    private static final UUID DRAG_ID = UUID.nameUUIDFromBytes("mfqm:quicksand_drag".getBytes(StandardCharsets.UTF_8));
    private static final UUID GLUE_GRAVITY_ID = UUID.nameUUIDFromBytes("mfqm:glue_gravity".getBytes(StandardCharsets.UTF_8));
    private static final TagKey<Item> WADING_BOOTS = itemTag("wading_boots");
    private static final TagKey<Item> LIFE_JACKETS = itemTag("life_jackets");
    private static final TagKey<Item> GAS_MASKS = itemTag("gas_masks");
    private static final TagKey<Item> HEAVY_EQUIPMENT = itemTag("heavy_equipment");
    /** Client-only bookkeeping survives replacement of synchronized attachments. */
    private static final WeakHashMap<LivingEntity, Prediction> CLIENT_PREDICTIONS = new WeakHashMap<>();
    private static final class Prediction {
        final WeakReference<net.minecraft.world.level.Level> level;
        long clock, rescueSequence, rescueUntil, externalSequence, externalUntil;
        final SinkingMotion.SinkLedger sink;
        float previousYaw;
        long travelTick=Long.MIN_VALUE;
        Vec3 velocity=Vec3.ZERO,remainder=Vec3.ZERO;
        String travelMaterial="";
        Vec3 bindingOrigin;
        String bindingMaterial="";
        AdhesiveMotion.Jump jump=new AdhesiveMotion.Jump();
        String material = "";
        Prediction(LivingEntity living, SinkingState state) {
            level=new WeakReference<>(living.level());clock=living.level().getGameTime();sink=new SinkingMotion.SinkLedger(state.totalStruggleSink);
            rescueSequence=state.rescueSequence;rescueUntil=clock+state.rescueTicks;
            externalSequence=state.externalMotionSequence;externalUntil=clock+state.externalMotionTicks;
            previousYaw=living.getYRot();
        }
        void observe(SinkingState state,long tick) {
            if(state.rescueSequence!=rescueSequence) {
                rescueSequence=state.rescueSequence;rescueUntil=tick+state.rescueTicks;
            }
            if(state.externalMotionSequence!=externalSequence) {
                externalSequence=state.externalMotionSequence;externalUntil=tick+state.externalMotionTicks;
            }
            clock=tick;
        }
        double consumeSink(SinkingState state) {
            return sink.consume(state.totalStruggleSink);
        }
    }
    private QuicksandPhysics() {}

    private static TagKey<Item> itemTag(String id) { return TagKey.create(Registries.ITEM, MFQM.id(id)); }
    public static SinkingState state(Entity entity) { return SinkingStateCapability.get(entity); }
    public static boolean isSinking(Entity entity) { return !state(entity).material.isEmpty(); }
    public static boolean isEntityJumping(LivingEntity living) {
        if (living instanceof JumpState jumpState) return jumpState.mfqm$isJumping();
        try {
            if (jumpingField == null) {
                jumpingField = net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(LivingEntity.class, "f_20899_");
            }
            return jumpingField.getBoolean(living);
        } catch (ReflectiveOperationException ignored) {
            return false;
        }
    }
    private static double gravity(LivingEntity living) {
        var attr = living.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        return attr != null ? attr.getValue() : 0.08D;
    }
    private static boolean canSimulateMovement(LivingEntity living) {
        return living.level().isClientSide()
                ? living.isControlledByLocalInstance()
                : !(living.getControllingPassenger() instanceof Player);
    }
    public static void setInput(ServerPlayer player, boolean jump, boolean sneak) {
        setInput(player,jump,sneak,false);
    }
    public static void setInput(ServerPlayer player, boolean jump, boolean sneak, boolean moving) {
        setInput(player, jump, sneak, moving, moving ? 1 : 0, 0, false);
    }
    public static void setInput(ServerPlayer player, boolean jump, boolean sneak, boolean moving,
                                int moveForward, int moveStrafe, boolean sprint) {
        var state = state(player);
        int clampedForward = moving ? CompatMath.clamp(moveForward, -1, 1) : 0;
        int clampedStrafe = moving ? CompatMath.clamp(moveStrafe, -1, 1) : 0;
        boolean effectiveSprint = moving && !sneak && sprint;
        boolean inputChanged = state.jumpInput != jump
                || state.sneakInput != sneak
                || state.movingInput != moving
                || state.moveForwardInput != clampedForward
                || state.moveStrafeInput != clampedStrafe
                || state.sprintInput != effectiveSprint;
        state.jumpInput = jump;
        state.sneakInput = sneak;
        state.movingInput = moving;
        state.moveForwardInput = clampedForward;
        state.moveStrafeInput = clampedStrafe;
        state.sprintInput = effectiveSprint;
        state.inputTick = player.level().getGameTime();
        if (inputChanged && (!state.material.isEmpty() || state.adhesiveConnections > 0)) {
            SinkingStateCapability.sync(player);
        }
    }
    public static void coat(Entity entity, String kind, int level, int ticks) {
        var state = state(entity);
        int next = CompatMath.clamp(level, 0, 10);
        if (next >= state.coatingLevel || state.coatingTicks < 40) {
            state.coatingType = kind;
            state.coatingLevel = next;
        }
        state.coatingTicks = Math.max(state.coatingTicks, Math.max(0, ticks));
        if (!entity.level().isClientSide()) SinkingStateCapability.sync(entity);
    }

    /** Connectors call this after resolving their server-owned target and anchor. */
    public static void rescue(Entity target, Vec3 anchor, double strength) {
        if (!(target.level() instanceof ServerLevel) || !target.isAlive() || !Double.isFinite(strength)) return;
        Vec3 direction = anchor.subtract(target.position());
        if (!Double.isFinite(direction.lengthSqr()) || direction.lengthSqr() > 128 * 128) return;
        if (target.getVehicle() instanceof BlobEntity blob) { blob.rescuePassenger(target, CompatMath.clamp(strength, 0, 1)); return; }
        if (direction.lengthSqr() < .0001) direction = new Vec3(0, 1, 0);
        double amount = CompatMath.clamp(strength, .005, .25);
        Vec3 pull = direction.normalize().scale(amount);
        var motion = target.getDeltaMovement();
        target.setDeltaMovement(motion.x * .7 + pull.x, Math.max(motion.y, Math.max(.035, pull.y)), motion.z * .7 + pull.z);
        target.hurtMarked = true;
        target.fallDistance = 0;
        var state=state(target);state.rescueTicks = 6;state.rescueSequence++;
        // Send the preservation window before the corresponding velocity packet.
        SinkingStateCapability.sync(target);
    }
    public static void applyRescue(Entity target, double lift) { rescue(target, target.position().add(0, 2, 0), lift); }

    private static void externalImpulse(LivingEntity living) {
        if(!(living.level() instanceof ServerLevel) || AdhesionController.exempt(living) || findContact(living,living.level())==null)return;
        var state=state(living);state.externalMotionTicks=4;state.externalMotionSequence++;
        clearGlueGravity(living);
        SinkingStateCapability.sync(living);
    }
    @SubscribeEvent public static void knockedBack(LivingKnockBackEvent event) {
        if(!event.isCanceled() && event.getStrength()>0)externalImpulse(event.getEntity());
    }
    @SubscribeEvent public static void explosionImpulse(ExplosionEvent.Detonate event) {
        for (Entity entity : event.getAffectedEntities()) {
            if (entity instanceof LivingEntity living && !entity.ignoreExplosion()) externalImpulse(living);
        }
    }

    /** Vanilla client prediction must obey the same resting glue depth as the server. */
    public static boolean isHeldByGlue(LivingEntity living) {
        if(!living.isAlive() || AdhesionController.exempt(living))return false;
        var contact=findContact(living,living.level());
        return contact!=null && contact.material()==SinkingMaterial.GLUE && !materialImmune(living,contact.material());
    }
    /** Consult actual contact first so depleted, replaced and re-coated boards cannot use stale release data. */
    public static boolean isJumpHeld(LivingEntity living) {
        if(!living.isAlive() || AdhesionController.exempt(living))return false;
        var contact=findContact(living,living.level());
        if(contact!=null && !living.isPassenger() && !materialImmune(living,contact.material))return true;
        var board=AdhesionController.boardUnder(living,living.level());
        if(board==null)return false;
        var state=state(living);
        int actualCharge=AdhesionController.charge(living.level().getBlockState(board));
        boolean sameReleasedCoating=state.boardReleased && board.equals(state.episodeBoard)
                && actualCharge<=state.previousBoardCharge;
        return !sameReleasedCoating;
    }
    @SubscribeEvent public static void beforeEntityTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if(living.level() instanceof ServerLevel level && living.isAlive())prepare(living,level);
        else if(living.level().isClientSide() && canSimulateMovement(living)) {
            var state=state(living);long tick=living.level().getGameTime();
            var prediction=CLIENT_PREDICTIONS.get(living);
            if(prediction==null || prediction.level.get()!=living.level() || tick<prediction.clock) {
                prediction=new Prediction(living,state);CLIENT_PREDICTIONS.put(living,prediction);
            }
            prediction.observe(state,tick);
            if(AdhesionController.exempt(living) || findContact(living,living.level())==null
                    && AdhesionController.boardUnder(living,living.level())==null && state.adhesiveConnections==0) {
                prediction.sink.discard(state.totalStruggleSink);prediction.material="";
                prediction.travelTick=Long.MIN_VALUE;prediction.velocity=Vec3.ZERO;prediction.remainder=Vec3.ZERO;prediction.travelMaterial="";
                prediction.bindingOrigin=null;prediction.bindingMaterial="";prediction.jump=new AdhesiveMotion.Jump();
            }
        }
        var gravity=living.getAttribute(ForgeMod.ENTITY_GRAVITY.get());
        if(gravity==null)return;
        var state=state(living);
        var prediction=living.level().isClientSide()?CLIENT_PREDICTIONS.get(living):null;
        boolean external=prediction==null?state.externalMotionTicks>0:living.level().getGameTime()<prediction.externalUntil;
        boolean held=isHeldByGlue(living) && !external;
        if(held && gravity.getModifier(GLUE_GRAVITY_ID)==null) {
            gravity.addTransientModifier(new AttributeModifier(GLUE_GRAVITY_ID,"mfqm:glue_gravity",-1.0D,AttributeModifier.Operation.MULTIPLY_TOTAL));
        } else if(!held)gravity.removeModifier(GLUE_GRAVITY_ID);
    }
    public static void clearGlueGravity(LivingEntity living) {
        var gravity=living.getAttribute(ForgeMod.ENTITY_GRAVITY.get());if(gravity!=null)gravity.removeModifier(GLUE_GRAVITY_ID);
    }

    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if(event.getEntity() instanceof ServerPlayer player) {
            var server = player.getServer();
            AdhesionController.changedDimension(player,server==null?null:server.getLevel(event.getFrom()),player.serverLevel());
            removeDrag(player);
            SinkingStateCapability.sync(player);
        }
    }

    public static void onLivingTickPost(LivingEntity living) {
        if (living.level() instanceof ServerLevel level && living.isAlive()) {
            tick(living, level);
        }
    }

    public static void onItemTickPost(ItemEntity item) {
        if (item.level() instanceof ServerLevel level && item.isAlive()) {
            tick(item, level);
        }
    }

    /** Resolve server intent before aiStep/travel, once, including direct developer tick callers. */
    private static void prepare(LivingEntity living,ServerLevel level) {
        var state=state(living);long time=level.getGameTime();
        if(state.physicsDimension!=null && !state.physicsDimension.equals(level.dimension())) {
            AdhesionController.changedDimension(living,level.getServer().getLevel(state.physicsDimension),level);
            removeDrag(living);
        }
        state.physicsDimension=level.dimension();
        if(state.preparedTick==time)return;
        state.preparedTick=time;
        var contact=AdhesionController.exempt(living)?null:findContact(living,level);
        String previous=state.material;
        boolean previousEyes=state.eyesCovered;
        int previousFood=state.syncedFoodLevel;
        boolean previousMoving=state.movingInput;
        boolean previousJump=state.jumpInput;
        boolean previousSneak=state.sneakInput;
        boolean previousSprint=state.sprintInput;
        int previousMoveForward=state.moveForwardInput;
        int previousMoveStrafe=state.moveStrafeInput;
        state.material=contact==null?"":contact.material.id;
        state.depth=contact==null?0:contact.depth;state.eyesCovered=contact!=null && contact.eyesCovered;
        if(state.rescueTicks>0)state.rescueTicks--;
        if(state.externalMotionTicks>0)state.externalMotionTicks--;
        if(contact!=null && (time%32==0 || state.contactTicks==0))state.cachedLoad=inventoryWeight(living);
        AdhesionController.prepare(living,level,contact,contact!=null && materialImmune(living,contact.material));
        if(state.struggleResult!=null)state.totalStruggleSink+=state.struggleResult.sinkDelta();
        boolean trapped=!state.material.isEmpty() || state.adhesiveConnections>0;
        if(!previous.equals(state.material) || previousEyes!=state.eyesCovered || state.struggleAnimationTick==time
                || trapped && (previousFood!=state.syncedFoodLevel || previousMoving!=state.movingInput
                        || previousJump!=state.jumpInput || previousSneak!=state.sneakInput
                        || previousSprint!=state.sprintInput || previousMoveForward!=state.moveForwardInput
                        || previousMoveStrafe!=state.moveStrafeInput)
                || state.struggleResult!=null && (state.struggleResult.acceptedPress() || state.struggleResult.sinkDelta()>=.01)) {
            SinkingStateCapability.sync(living);
        }
    }

    /** One call per entity and world tick, independent of how many sinking blocks overlap the body. */
    public static void tick(Entity entity, ServerLevel level) {
        var state = state(entity);
        // Detect direct level changes by other mods as well, before the same-clock early return.
        if(state.physicsDimension!=null && !state.physicsDimension.equals(level.dimension())) {
            if(entity instanceof LivingEntity living) {
                AdhesionController.changedDimension(living,level.getServer().getLevel(state.physicsDimension),level);
                removeDrag(living);
                SinkingStateCapability.sync(entity);
            } else state.lastTick=Long.MIN_VALUE;
        }
        state.physicsDimension=level.dimension();
        long time = level.getGameTime();
        if (state.lastTick == time) return;
        state.lastTick = time;
        int previousFood = state.syncedFoodLevel;
        boolean previousMoving = state.movingInput;
        boolean previousJump = state.jumpInput;
        boolean previousSneak = state.sneakInput;
        boolean previousSprint = state.sprintInput;
        int previousMoveForward = state.moveForwardInput;
        int previousMoveStrafe = state.moveStrafeInput;
        if(entity instanceof LivingEntity living)prepare(living,level);
        boolean previousEye = state.eyesCovered;
        String previousMaterial = state.material;
        int previousSole = state.soleResidueTicks;
        String previousSoleType = state.soleResidueType;
        int previousColor = state.glueColor;
        var contact = findContact(entity, level);
        if (entity instanceof LivingEntity living && AdhesionController.exempt(living)) contact = null;
        state.material = contact == null ? "" : contact.material.id;
        state.depth = contact == null ? 0 : contact.depth;
        state.eyesCovered = contact != null && contact.eyesCovered;
        state.contactTicks = contact == null ? 0 : state.contactTicks + 1;

        if (entity instanceof LivingEntity living) {
            boolean immune = contact != null && materialImmune(living, contact.material);
            // Preparation ran before native travel; a board has no SinkingMaterial contact.
            if(contact==null && AdhesionController.boardUnder(living,level)!=null) {state.material="sticky_board";state.depth=.08;}
            boolean buffered = living instanceof Player ? ModConfig.SERVER.realisticSuffocation.get() : ModConfig.SERVER.realisticMobSuffocation.get();
            boolean spendsAir = contact != null && contact.airImmersion && !immune;
            state.air = SinkingMotion.nextAir(state.air, spendsAir);
            if (spendsAir && (!buffered || state.air < 0) && time % 16 == 0 && !invulnerablePlayer(living)) {
                damage(living, level, ModDamageTypes.QUICKSAND_SUFFOCATION, Math.max(living.getMaxHealth() * .1f, 2));
            }
            if (contact != null && !immune) {
                if(state.nativeTravelTick!=time)applyMotion(living, contact, state, level);
            }
            else removeDrag(living);
            environmentalContact(living, level);
            if (contact != null && !immune) {
                updateCoating(living, contact, state);
                if (ResidualDragRules.isStickyCoating(contact.material.id)) {
                    state.soleResidueTicks = ResidualDragRules.MAX_SOLE_RESIDUE_TICKS;
                    state.soleResidueType = contact.material.id;
                } else if (ResidualDragRules.clearsStickySole(contact.material.id)) {
                    state.soleResidueTicks = 0;
                    state.soleResidueType = "";
                    state.residualStepDistance = 0;
                }
                if (contact.material == SinkingMaterial.GLUE) {
                    state.glueColor = GlueColors.colorOfBlockId(id(contact.block)).getId();
                    playGlueWadeSound(living, state, level, time);
                }
                contactDamage(living, contact, state, level);
                terrainContact(living, contact, state, level);
                visualEntities(living, contact, state, level);
            } else if (state.material.equals("sticky_board")) {
                state.soleResidueTicks = ResidualDragRules.MAX_SOLE_RESIDUE_TICKS;
                state.soleResidueType = "sticky_board";
            }
            washCoating(living, contact, state, time);
            AdhesionController.finish(living,level);
        } else if (contact != null) {
            Vec3 motion = entity.getDeltaMovement();
            entity.setDeltaMovement(motion.x * .6, Math.max(-.055, motion.y * .2 - .012), motion.z * .6);
            entity.fallDistance = 0;
            if (contact.material == SinkingMaterial.ACID || contact.material == SinkingMaterial.LARVAE || contact.material == SinkingMaterial.SWALLOWING_FLESH)
                if (state.contactTicks > 200) entity.discard();
        }
        state.previousYaw = entity.getYRot();
        state.previousX = entity.getX();
        state.previousY = entity.getY();
        state.previousZ = entity.getZ();
        boolean trapped = !state.material.isEmpty() || state.adhesiveConnections > 0;
        if (entity instanceof LivingEntity && (time % 5 == 0 || previousEye != state.eyesCovered
                || !previousMaterial.equals(state.material)
                || (previousSole == 0) != (state.soleResidueTicks == 0)
                || !previousSoleType.equals(state.soleResidueType)
                || previousColor != state.glueColor
                || trapped && (previousFood != state.syncedFoodLevel || previousMoving != state.movingInput
                        || previousJump != state.jumpInput || previousSneak != state.sneakInput
                        || previousSprint != state.sprintInput || previousMoveForward != state.moveForwardInput
                        || previousMoveStrafe != state.moveStrafeInput))) {
            SinkingStateCapability.sync(entity);
        }
    }

    public record Contact(SinkingMaterial material, BlockPos pos, BlockState block, double surface, double depth, boolean eyesCovered, boolean airImmersion) {}
    private static SinkingMaterial materialOf(String id) {
        return GlueColors.isGlueId(id) ? SinkingMaterial.GLUE : SinkingMaterial.byId(id);
    }
    public static Contact findContact(Entity entity, net.minecraft.world.level.Level level) {
        AABB box = entity.getBoundingBox().deflate(.001);
        var eyeState = immersedEyeBlock(entity);
        var eyeMaterial = materialOf(id(eyeState));
        boolean eyeCovered = eyeMaterial != null;
        Contact best = null;
        int count = 0;
        for (var cursor : BlockPos.betweenClosed(Mth.floor(box.minX), Mth.floor(box.minY), Mth.floor(box.minZ),
                Mth.floor(box.maxX), Mth.floor(box.maxY) + 1, Mth.floor(box.maxZ))) {
            if (++count > 256) break;
            if (!level.hasChunkAt(cursor)) continue;
            var block = level.getBlockState(cursor);
            String id = id(block);
            var material = materialOf(id);
            if (material == null) continue;
            double bottom = cursor.getY() + solidBottom(block);
            double localSurface = surface(level, cursor, block);
            if (box.minY >= localSurface || box.maxY <= bottom) continue;
            var top = cursor.immutable();
            var topState = block;
            double topSurface = localSurface;
            // Find the actual connected surface. Full cubes below a fluid/other medium are immersed too.
            for (int up = 0; up < 8 && top.getY() < level.getMaxBuildHeight(); up++) {
                var next = top.above();
                if (!level.hasChunkAt(next)) break;
                var nextState = level.getBlockState(next);
                if (materialOf(id(nextState)) != material
                        || next.getY() + solidBottom(nextState) > topSurface + .015) break;
                top = next;
                topState = nextState;
                topSurface = surface(level, top, topState);
            }
            double depth = Math.max(0, topSurface - entity.getY());
            if (best == null || depth > best.depth) best = new Contact(material, cursor.immutable(), block, topSurface, depth, eyeCovered, eyeCovered && eyeMaterial.usesAir);
        }
        return best;
    }
    public static String id(BlockState state) {
        if (state.getBlock() instanceof LegacyStateBlock block) return block.legacyId;
        if (state.getBlock() instanceof SinkingLiquidBlock block) return block.legacyId;
        return "";
    }
    private static double solidHeight(BlockState state) {
        String id = id(state);
        if (id.equals("tangleroot_moss")) return LegacyStateBlock.mossTop(state);
        return 1;
    }
    private static double solidBottom(BlockState state) {
        return id(state).equals("tangleroot_moss") ? LegacyStateBlock.mossBottom(state) : 0;
    }
    private static double surface(net.minecraft.world.level.BlockGetter level, BlockPos pos, BlockState state) {
        return pos.getY() + (state.getFluidState().isEmpty() ? solidHeight(state) : state.getFluidState().getHeight(level, pos));
    }
    /** Hanging moss occupies part of the cell below its anchor, on both logical sides. */
    public static BlockState immersedEyeBlock(Entity entity) {
        BlockPos eyes = BlockPos.containing(entity.getEyePosition());
        for (int up = 0; up <= 1; up++) {
            BlockPos at = eyes.above(up);
            var block = entity.level().getBlockState(at);
            if (materialOf(id(block)) != null && entity.getEyeY() >= at.getY() + solidBottom(block)
                    && entity.getEyeY() < surface(entity.level(), at, block) - .015) return block;
        }
        return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
    }

    private record Motion(SinkingMotion.Result result,double sink,boolean boots) {}
    private static Motion motion(LivingEntity living,Contact contact,SinkingState state,double extraSink,Vec3 input) {
        var level=living.level();
        Vec3 movement = living.position().subtract(new Vec3(living.xo, living.yo, living.zo));
        double horizontal = Math.sqrt(movement.x * movement.x + movement.z * movement.z);
        // Before move(), this tick's displacement is still zero. Include the small,
        // viscosity-limited intended step rather than treating raw W as a full block.
        if(input!=null)horizontal=Math.max(horizontal,input.horizontalDistance()*.02*contact.material.motion.shallowMobility());
        if (Math.abs(Mth.wrapDegrees(living.getYRot() - state.previousYaw)) > 10) horizontal += .045;
        boolean freshInput = !level.isClientSide() && state.inputTick != Long.MIN_VALUE && level.getGameTime() - state.inputTick >= 0 && level.getGameTime() - state.inputTick < 10;
        boolean jump = freshInput ? state.jumpInput : isEntityJumping(living) || movement.y > .15;
        boolean sneak = freshInput ? state.sneakInput : living.isShiftKeyDown();
        boolean boots = contact.material != SinkingMaterial.GLUE && hasWadingBoots(living);
        if (contact.material == SinkingMaterial.MIRE && MediumReactions.variant(contact.block) >= 6) boots = false;
        boolean jacket = contact.material != SinkingMaterial.GLUE && hasLifeJacket(living);
        var resistance = LegacyResistance.forMaterial(contact.material.id, MediumReactions.variant(contact.block));
        var result = SinkingMotion.calculate(contact.material.motion, resistance, living instanceof Player ? 1.62 : 1.5,
                contact.depth, horizontal, jump, sneak, state.cachedLoad, boots, jacket);
        double sink = result.downwardSpeed();
        sink+=extraSink;
        // Glue has no passive suction, load sink or flotation. Its accepted struggle delta is authoritative.
        if(contact.material==SinkingMaterial.GLUE)sink=extraSink;
        // A still dry surface supports a shallow body; movement and jumping progressively rupture it.
        boolean crust = (contact.material == SinkingMaterial.MIRE || contact.material == SinkingMaterial.SINKING_CLAY)
                && MediumReactions.variant(contact.block) < 4 && contact.depth < .35;
        if (crust && state.cachedLoad < .5 && !jump) sink = contact.depth > .12 ? -.01 : .002;
        boolean stick = living instanceof Player player && player.isUsingItem()
                && itemId(player.getUseItem()).equals("long_stick") && player.getFoodData().getFoodLevel() > 6;
        if (stick && contact.depth < 2.5) sink -= .022;
        return new Motion(result,sink,boots);
    }

    /** Applies footwear residual sticky drag to horizontal input during ordinary ground travel. */
    public static Vec3 applyResidualDragInput(LivingEntity living, Vec3 input) {
        if (input == null || !living.isAlive() || living.isPassenger() || !canSimulateMovement(living)
                || AdhesionController.exempt(living)) {
            return input;
        }
        if (!living.onGround() || living.isInWaterOrRain() || living.isInLava()
                || living.onClimbable() || living.isFallFlying() || living.isSwimming()) {
            return input;
        }
        var contact = findContact(living, living.level());
        var state = state(living);
        var board = contact == null ? AdhesionController.boardUnder(living, living.level()) : null;
        if (!activeBinding(living, state, contact, board).isEmpty() || contact != null && !materialImmune(living, contact.material)) {
            return input;
        }
        if (state.soleResidueTicks <= 0) {
            return input;
        }
        boolean client = living.level().isClientSide();
        if (!SyncedAdhesiveConfig.residualStickyDrag(client)) {
            return input;
        }
        String soleMat = soleMaterial(state);
        double drag = ResidualDragRules.dragFactor(soleMat, state.soleResidueTicks,
                SyncedAdhesiveConfig.residualDragMultiplier(client),
                SyncedAdhesiveConfig.residualMaterialMultiplier(soleMat, client));
        if (drag <= 0.0) {
            return input;
        }
        double scale = 1.0 - drag;
        return new Vec3(input.x * scale, input.y, input.z * scale);
    }

    /** Reduces jump height and sprint-jump horizontal burst while sticky residue remains on footwear. */
    public static void applyResidualJumpDamping(LivingEntity living) {
        if (!living.isAlive() || living.isPassenger() || !canSimulateMovement(living)
                || AdhesionController.exempt(living)) {
            return;
        }
        if (living.isInWaterOrRain() || living.isInLava()
                || living.onClimbable() || living.isFallFlying() || living.isSwimming()) {
            return;
        }
        var contact = findContact(living, living.level());
        var state = state(living);
        var board = contact == null ? AdhesionController.boardUnder(living, living.level()) : null;
        if (!activeBinding(living, state, contact, board).isEmpty() || contact != null && !materialImmune(living, contact.material)) {
            return;
        }
        if (state.soleResidueTicks <= 0) {
            return;
        }
        Vec3 delta = living.getDeltaMovement();
        if (delta.y <= 0.0) {
            return;
        }
        boolean client = living.level().isClientSide();
        String soleMat = soleMaterial(state);
        double materialMul = SyncedAdhesiveConfig.residualMaterialMultiplier(soleMat, client);
        double jumpScale = SyncedAdhesiveConfig.residualJumpReduction(client)
                ? ResidualDragRules.jumpVelocityScale(soleMat, state.soleResidueTicks,
                        SyncedAdhesiveConfig.residualJumpMultiplier(client), materialMul)
                : 1.0;
        double drag = SyncedAdhesiveConfig.residualStickyDrag(client)
                ? ResidualDragRules.dragFactor(soleMat, state.soleResidueTicks,
                        SyncedAdhesiveConfig.residualDragMultiplier(client), materialMul)
                : 0.0;
        double horizScale = ResidualDragRules.jumpHorizontalScale(drag);
        if (jumpScale < 1.0 || horizScale < 1.0) {
            living.setDeltaMovement(delta.x * horizScale, delta.y * jumpScale, delta.z * horizScale);
        }
    }

    /** Clears sticky sole residue when scraped clean with the glue scraper tool. */
    public static boolean scrapeSoleResidue(ServerPlayer player) {
        var state = state(player);
        if (state.soleResidueTicks <= 0) return false;
        state.soleResidueTicks = 0;
        state.soleResidueType = "";
        state.residualStepDistance = 0;
        if (state.coatingLevel == 1 && ResidualDragRules.isStickyCoating(state.coatingType)) {
            state.coatingLevel = 0;
            state.coatingType = "";
            state.coatingTicks = 0;
        }
        SinkingStateCapability.sync(player);
        return true;
    }

    private static String activeBinding(LivingEntity living, SinkingState state, Contact contact, BlockPos board) {
        boolean client = living.level().isClientSide();
        boolean releasedBoard = board != null && state.boardReleased && board.equals(state.episodeBoard)
                && AdhesionController.charge(living.level().getBlockState(board)) <= state.previousBoardCharge;
        String binding = contact != null && AdhesionController.profile(contact.material.id, client) != null ? contact.material.id :
                board != null && !releasedBoard ? "sticky_board" : state.adhesiveConnections > 0 ? state.adhesiveMaterial : "";
        if (ModConfig.SERVER_SPEC.isLoaded() && !ModConfig.SERVER.adhesiveBonds.get()) binding = "";
        if (binding.equals("tar") && ModConfig.SERVER_SPEC.isLoaded() && !ModConfig.SERVER.tarTreads.get()) binding = "";
        if (binding.equals("sticky_board") && board == null && (state.episodeBoard == null
                || !living.level().hasChunkAt(state.episodeBoard)
                || !com.mfqm.morefunquicksandmod.block.StickyBoardBlock.isCoated(living.level().getBlockState(state.episodeBoard)))) binding = "";
        return binding;
    }

    /** Called at LivingEntity.travel HEAD on both sides, before any water/lava displacement. */
    public static boolean travel(LivingEntity living,Vec3 input) {
        if(!living.isAlive() || living.isPassenger() || !canSimulateMovement(living) || AdhesionController.exempt(living))return false;
        var contact=findContact(living,living.level());
        var state=state(living);
        var board=contact==null?AdhesionController.boardUnder(living,living.level()):null;
        String binding=activeBinding(living,state,contact,board);
        if(contact==null && binding.isEmpty() || contact!=null && materialImmune(living,contact.material))return false;
        // Connection.tickPlayer calls ServerPlayer.doTick after the world's Post
        // event, then restores its position. It must not simulate or damp a second
        // time: this player receives one server fallback plus local prediction.
        if(living instanceof ServerPlayer)return true;
        long tick=living.level().getGameTime();
        boolean client=living.level().isClientSide();
        double extra=0;boolean rescued=state.rescueTicks>0,external=state.externalMotionTicks>0;
        Prediction prediction=null;
        if(client) {
            prediction=CLIENT_PREDICTIONS.get(living);
            if(prediction==null || prediction.level.get()!=living.level() || tick<prediction.clock) {
                prediction=new Prediction(living,state);CLIENT_PREDICTIONS.put(living,prediction);
            }
            prediction.observe(state,tick);
            String material=contact==null?binding:contact.material.id;
            if(!prediction.material.isEmpty() && !prediction.material.equals(material))prediction.sink.discard(state.totalStruggleSink);
            prediction.material=material;
            state.previousYaw=prediction.previousYaw;prediction.previousYaw=living.getYRot();
            extra=prediction.consumeSink(state);rescued=tick<prediction.rescueUntil;
            external=tick<prediction.externalUntil;
        } else {
            if(living.level() instanceof ServerLevel level)prepare(living,level);
            if(state.nativeTravelTick!=tick && state.struggleResult!=null)extra=state.struggleResult.sinkDelta();
        }
        Vec3 bindingOrigin=null;
        if(!binding.isEmpty()) {
            bindingOrigin=state.adhesiveOrigin;
            if(client) {
                if(!prediction.bindingMaterial.equals(binding)) {
                    prediction.bindingMaterial=binding;prediction.bindingOrigin=living.position();prediction.jump=new AdhesiveMotion.Jump();
                }
                if(bindingOrigin!=null)prediction.bindingOrigin=bindingOrigin;
                bindingOrigin=prediction.bindingOrigin;
            } else if(bindingOrigin==null)bindingOrigin=living.position();
        }
        String travelMaterial=contact==null?binding:contact.material.id;
        long previousTravel=client?prediction.travelTick:state.nativeTravelTick;
        String previousTravelMaterial=client?prediction.travelMaterial:state.travelMaterial;
        Vec3 previousVelocity=client?prediction.velocity:state.lowSpeedVelocity;
        Vec3 remainder=client?prediction.remainder:state.motionRemainder;
        boolean continuing=previousTravel!=Long.MIN_VALUE && tick-previousTravel==1 && travelMaterial.equals(previousTravelMaterial);
        if(!continuing)remainder=Vec3.ZERO;
        var motion=contact==null?new Motion(new SinkingMotion.Result(0,1,.55),0,false):motion(living,contact,state,extra,input);
        Vec3 velocity=living.getDeltaMovement();
        // aiStep discards velocity below .003 before calling travel. Restore only
        // our own consecutive, sub-threshold viscous momentum; real impulse windows
        // always use the newly received authoritative velocity instead.
        if(continuing && !rescued && !external) {
            if(living instanceof Player) {
                if(velocity.horizontalDistanceSqr()==0 && previousVelocity.horizontalDistanceSqr()<9e-6)
                    velocity=new Vec3(previousVelocity.x,velocity.y,previousVelocity.z);
            } else {
                velocity=new Vec3(velocity.x==0 && Math.abs(previousVelocity.x)<.003?previousVelocity.x:velocity.x,
                        velocity.y,velocity.z==0 && Math.abs(previousVelocity.z)<.003?previousVelocity.z:velocity.z);
            }
        }
        double retention=rescued || external?.7:motion.result.momentumRetention();
        if(!binding.isEmpty() && !rescued && !external)retention=.35;
        double vertical=-motion.sink;
        if(rescued)vertical=Math.max(velocity.y,Math.max(.025,vertical));
        else if(external)vertical=velocity.y-gravity(living);
        else if(contact!=null && contact.material!=SinkingMaterial.GLUE && velocity.y<-.15 && state.contactTicks<4)vertical=Math.max(-.12,velocity.y*.35);
        if(!binding.isEmpty() && !rescued && !external) {
            var jump=client?prediction.jump:state.adhesiveJump;
            // World time is periodically corrected by the server. A hop follows
            // this entity's consecutive simulation ticks, so a clock correction
            // cannot count a held key as a new press or restart its ascent.
            var hop=jump.step(living.tickCount,isEntityJumping(living),.26/(1+(contact==null?0:contact.depth)*.2));
            if(contact==null)vertical=hop.active()?hop.delta():velocity.y-gravity(living);
            else if(hop.active())vertical=hop.delta()-Math.max(0,extra);
        }
        // rescue()/externalImpulse() send their preservation window before the
        // matching velocity packet on the ordered connection. Treating every
        // positive velocity as a pull would turn a short knockback into flight.
        var force=state.adhesiveConnections>0 && state.adhesiveMaterial.equals(binding)?state.adhesiveForce:Vec3.ZERO;
        // A finite hop owns its vertical displacement; adhesive pull constrains
        // the feet horizontally rather than stretching the arc into a hover.
        if(!binding.isEmpty())force=new Vec3(force.x,0,force.z);
        // Dampen existing drift once before this tick's displacement. Resetting it
        // in Post lets ordinary water acceleration move first and bypass viscosity.
        living.setDeltaMovement(velocity.x*retention,vertical,velocity.z*retention);
        double inputScale=binding.isEmpty()?motion.result.horizontalScale():AdhesiveMotion.inputScale(binding,contact==null?0:contact.depth,state.adhesiveStrength,SyncedAdhesiveConfig.viscosity(binding,client));
        float acceleration=(float)(.02*movementSpeedWithoutDrag(living)/.1*inputScale);
        living.moveRelative(acceleration,new Vec3(input.x,0,input.z));
        living.setDeltaMovement(living.getDeltaMovement().add(force));
        Vec3 requested=living.getDeltaMovement().add(remainder.x,0,remainder.z);
        if(bindingOrigin!=null && !rescued && !external) {
            double range=AdhesiveMotion.radius(AdhesionController.activityRadius(binding),AdhesionController.profile(binding,client).maxDistance(),state.adhesiveStrength);
            var allowed=AdhesiveMotion.limit(point(bindingOrigin),point(living.position()),point(requested),range);
            Vec3 bounded=new Vec3(allowed.x(),allowed.y(),allowed.z());
            if(bounded.subtract(requested).horizontalDistanceSqr()>1e-14) {
                remainder=Vec3.ZERO;var speed=living.getDeltaMovement();living.setDeltaMovement(bounded.x,speed.y,bounded.z);
            }
            requested=bounded;
        }
        // Entity.move skips an entire tiny step when its sinking Y collides with
        // the pool floor. Batch only the sub-pixel horizontal remainder, preserving
        // the model's mean speed and vanilla collision/step handling.
        if(requested.horizontalDistanceSqr()>0 && requested.horizontalDistanceSqr()<1.6e-7) {
            remainder=new Vec3(requested.x,0,requested.z);
            living.move(MoverType.SELF,new Vec3(0,requested.y,0));
        } else {
            remainder=Vec3.ZERO;living.move(MoverType.SELF,requested);
        }
        // We cancel LivingEntity.travel, including its final gait update. Use the displacement
        // after collision and tether limits so a captured mid-stride speed can settle to idle.
        living.calculateEntityAnimation(living instanceof FlyingAnimal);
        // Glue costs are displacements, not persistent velocities to replay while resting.
        if(contact!=null && contact.material==SinkingMaterial.GLUE && !rescued && !external) {
            var after=living.getDeltaMovement();living.setDeltaMovement(after.x,0,after.z);
        }
        living.fallDistance=0;
        if(contact!=null && motion.boots && contact.depth<contact.material.motion.bootLimit())living.setOnGround(true);
        if(client) {
            prediction.travelTick=tick;prediction.travelMaterial=travelMaterial;
            prediction.velocity=living.getDeltaMovement();prediction.remainder=remainder;
        } else {
            state.nativeTravelTick=tick;state.travelMaterial=travelMaterial;
            state.lowSpeedVelocity=living.getDeltaMovement();state.motionRemainder=remainder;
        }
        return true;
    }
    private static AdhesiveMotion.Point point(Vec3 value){return new AdhesiveMotion.Point(value.x,value.y,value.z);}

    /** Ordinary air/water travel continues after leaving the edge; surviving bonds still pull. */
    public static void predictOutsidePull(LivingEntity living) {
        if(!living.level().isClientSide() || !canSimulateMovement(living) || living.isPassenger()
                || AdhesionController.exempt(living) || findContact(living,living.level())!=null)return;
        var state=state(living);
        if(state.adhesiveConnections>0 && state.adhesiveForce.lengthSqr()>0) {
            living.setDeltaMovement(living.getDeltaMovement().add(state.adhesiveForce));
        }
    }

    private static double movementSpeedWithoutDrag(LivingEntity living) {
        var speed=living.getAttribute(Attributes.MOVEMENT_SPEED);
        if(speed==null)return .1;
        var drag=speed.getModifier(DRAG_ID);
        return speed.getValue()/(drag==null?1:Math.max(.005,1+drag.getAmount()));
    }

    private static void applyMotion(LivingEntity living, Contact contact, SinkingState state, ServerLevel level) {
        if (AdhesionController.exempt(living)) { removeDrag(living); return; }
        var calculated=motion(living,contact,state,state.struggleResult==null?0:state.struggleResult.sinkDelta(),null);
        var result=calculated.result;
        double sink=state.rescueTicks>0?-.025:calculated.sink;
        Vec3 velocity = living.getDeltaMovement();
        double vertical = -sink;
        if (contact.material!=SinkingMaterial.GLUE && velocity.y < -.15 && state.contactTicks < 4) vertical = Math.max(-.12, velocity.y * .35);
        if (state.rescueTicks > 0) vertical = Math.max(velocity.y, vertical);
        else if(state.externalMotionTicks>0)vertical=velocity.y-gravity(living);
        // Native travel controls input acceleration; this fallback only damps momentum.
        // Rescue pulls must retain horizontal movement even in media that normally stop drift.
        double retention = state.rescueTicks > 0 || state.externalMotionTicks>0 ? .7 : result.momentumRetention();
        living.setDeltaMovement(velocity.x * retention, vertical, velocity.z * retention);
        living.fallDistance = 0;
        if (calculated.boots && contact.depth < contact.material.motion.bootLimit()) living.setOnGround(true);
        // LocalPlayer predicts ordinary viscosity and consumes synchronized costs.
        // Sending our zero/input-less server delta every tick would erase its input
        // and replay the already synchronized adhesive force. Genuine pulls/damage
        // mark their own velocity packets.
        if (!(living instanceof ServerPlayer)) living.hurtMarked = true;
        removeDrag(living);
    }
    private static void removeDrag(LivingEntity living) {
        var speed = living.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.removeModifier(DRAG_ID);
    }
    private static boolean invulnerablePlayer(LivingEntity living) {
        return living instanceof Player player && (player.isCreative() || player.isSpectator());
    }
    private static boolean materialImmune(LivingEntity living, SinkingMaterial material) {
        if (material == SinkingMaterial.DENSE_WEB && living instanceof net.minecraft.world.entity.monster.Spider) return true;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(living.getType());
        if (!id.getNamespace().equals(MFQM.MOD_ID)) return false;
        return switch (id.getPath()) {
            case "sand_blob" -> material == SinkingMaterial.QUICKSAND || material == SinkingMaterial.DRY_QUICKSAND || material == SinkingMaterial.SOFT_QUICKSAND;
            case "muddy_blob" -> material == SinkingMaterial.MUD || material == SinkingMaterial.MIRE || material == SinkingMaterial.MOOR || material == SinkingMaterial.BOG || material == SinkingMaterial.LIQUID_MIRE || material == SinkingMaterial.STABLE_LIQUID_MIRE || material == SinkingMaterial.SINKY_LIQUID;
            case "tar_slime" -> material == SinkingMaterial.TAR;
            case "vore_slime" -> material == SinkingMaterial.SINKING_SLIME || material == SinkingMaterial.MUCUS || material == SinkingMaterial.SWALLOWING_FLESH;
            default -> false;
        };
    }
    public static boolean hasWadingBoots(LivingEntity entity) {
        var boots = entity.getItemBySlot(EquipmentSlot.FEET);
        String id = itemId(boots);
        return boots.is(WADING_BOOTS) || id.equals("wading_boots");
    }
    public static boolean hasLifeJacket(LivingEntity entity) {
        var chest = entity.getItemBySlot(EquipmentSlot.CHEST);
        return chest.is(LIFE_JACKETS) || itemId(chest).equals("life_jacket");
    }
    public static boolean breathProtected(LivingEntity entity) {
        var helmet = entity.getItemBySlot(EquipmentSlot.HEAD);
        return helmet.is(GAS_MASKS) || itemId(helmet).equals("gas_mask");
    }
    private static String itemId(ItemStack stack) {
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id.getNamespace().equals(MFQM.MOD_ID) ? id.getPath() : "";
    }
    private static double inventoryWeight(LivingEntity entity) {
        double load = 0;
        if (ModConfig.SERVER.realisticArmor.get()) for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            var item = entity.getItemBySlot(slot);
            if (item.isEmpty() || itemId(item).equals("wading_boots") || itemId(item).equals("life_jacket")) continue;
            var id = BuiltInRegistries.ITEM.getKey(item.getItem()).getPath();
            load += item.is(HEAVY_EQUIPMENT) ? .7 : id.contains("netherite") || id.contains("iron") || id.contains("gold") ? .45 : .15;
        }
        if (ModConfig.SERVER.weightCalc.get() && entity instanceof Player player) {
            for (int slot = 0; slot < 36; slot++) {
                var item = player.getInventory().getItem(slot);
                if (item.isEmpty()) continue;
                double coefficient = item.getItem() instanceof BlockItem ? .012 : item.isDamageableItem() ? .009 : .003;
                if (item.is(HEAVY_EQUIPMENT)) coefficient *= 3;
                load += item.getCount() * coefficient;
            }
        }
        if (ModConfig.SERVER.realisticBoots.get()) {
            var boots = entity.getItemBySlot(EquipmentSlot.FEET);
            if (!boots.isEmpty() && !hasWadingBoots(entity)) load += .12;
        }
        return Math.min(4, load);
    }

    public static String soleMaterial(SinkingState state) {
        if (state.soleResidueType != null && !state.soleResidueType.isEmpty()) {
            return ResidualDragRules.isStickyCoating(state.soleResidueType) ? state.soleResidueType : "";
        }
        return ResidualDragRules.isStickyCoating(state.coatingType) ? state.coatingType : "";
    }

    private static void updateCoating(LivingEntity living, Contact contact, SinkingState state) {
        if (!(living instanceof Player) || contact.material == SinkingMaterial.ACID || contact.material == SinkingMaterial.SOFT_SNOW || contact.material == SinkingMaterial.SINKING_RUG) return;
        // Crouching changes the collision height, not the skin's leg/torso UV.
        int level = SinkingMotion.coatingLevel(contact.depth, living.getDimensions(net.minecraft.world.entity.Pose.STANDING).height);
        if (level >= state.coatingLevel || state.coatingTicks < 40) {
            state.coatingLevel = level;
            state.coatingType = contact.material.id;
            if (contact.material == SinkingMaterial.GLUE) {
                state.glueColor = GlueColors.colorOfBlockId(id(contact.block)).getId();
            }
        }
        state.coatingTicks = Math.max(state.coatingTicks, 1200 + level * 120);
    }
    private static void washCoating(LivingEntity living, Contact contact, SinkingState state, long time) {
        boolean mire = contact != null && (contact.material == SinkingMaterial.LIQUID_MIRE || contact.material == SinkingMaterial.STABLE_LIQUID_MIRE);
        boolean inWaterOrRain = living.isInWaterOrRain() && !mire;
        boolean onStickyBoard = contact == null && state.material.equals("sticky_board");
        boolean persistentSole = !ModConfig.SERVER_SPEC.isLoaded() || ModConfig.SERVER.persistentSoleResidue.get();
        String soleMaterial = soleMaterial(state);
        if (inWaterOrRain) {
            if (state.soleResidueTicks > 0) {
                state.soleResidueTicks = ResidualDragRules.nextSoleResidue(state.soleResidueTicks, 0, true, persistentSole);
                state.residualStepDistance = 0;
            }
            if (state.soleResidueTicks <= 0) state.soleResidueType = "";
            if (state.coatingLevel > 0) {
                state.coatingTicks = Math.max(0, state.coatingTicks - 40);
                if (time % 16 == 0) state.coatingLevel--;
            }
        } else if (contact == null && !onStickyBoard) {
            if (state.coatingLevel > 0) {
                if (ResidualDragRules.keepSoleCoating(state.coatingType, state.coatingLevel, state.soleResidueTicks, persistentSole)) {
                    state.coatingTicks = Math.max(state.coatingTicks, ResidualDragRules.MAX_SOLE_RESIDUE_TICKS);
                } else if (state.coatingTicks > 0) {
                    state.coatingTicks--;
                } else if (time % 40 == 0) {
                    state.coatingLevel--;
                    if (ResidualDragRules.keepSoleCoating(state.coatingType, state.coatingLevel, state.soleResidueTicks, persistentSole)) {
                        state.coatingTicks = ResidualDragRules.MAX_SOLE_RESIDUE_TICKS;
                    }
                }
            }
            if (state.soleResidueTicks > 0 && soleMaterial.isEmpty()) {
                state.soleResidueTicks = 0;
                state.soleResidueType = "";
                state.residualStepDistance = 0;
            } else if (state.soleResidueTicks > 0 && living.onGround() && !AdhesionController.exempt(living)
                    && Double.isFinite(state.previousX) && Double.isFinite(state.previousZ)) {
                double stepMove = Math.hypot(living.getX() - state.previousX, living.getZ() - state.previousZ);
                if (stepMove > 1e-4 && stepMove < 2.0) {
                    state.residualStepDistance += stepMove;
                    if (state.residualStepDistance >= ResidualDragRules.STEP_DISTANCE) {
                        int steps = (int) (state.residualStepDistance / ResidualDragRules.STEP_DISTANCE);
                        state.residualStepDistance -= steps * ResidualDragRules.STEP_DISTANCE;
                        state.soleResidueTicks = ResidualDragRules.nextSoleResidue(state.soleResidueTicks, steps, false, persistentSole);
                        if (state.soleResidueTicks <= 0) state.soleResidueType = "";
                        if (!persistentSole && state.coatingLevel == 1 && state.coatingTicks > 0
                                && ResidualDragRules.isStickyCoating(state.coatingType)) {
                            state.coatingTicks = Math.max(0, state.coatingTicks - steps * ResidualDragRules.STEP_DEPLETION_TICKS);
                            if (state.coatingTicks == 0) {
                                state.coatingLevel = 0;
                                state.coatingType = "";
                            }
                        }
                        if (living.level() instanceof ServerLevel server) {
                            SoundSource source = living instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL;
                            if (StruggleFeedback.isGlueOrBoard(soleMaterial)) {
                                if (state.anchors.isEmpty()
                                        && StruggleFeedback.cooldownReady(state.lastTetherStretchSoundTick, time, 10L)
                                        && StruggleFeedback.cooldownReady(state.lastRescueFeedbackTick, time, 10L)) {
                                    float pitch = StruggleFeedback.soleStepPitch(
                                            state.soleResidueTicks,
                                            ResidualDragRules.MAX_SOLE_RESIDUE_TICKS,
                                            server.random.nextDouble());
                                    server.playSound(null, living.blockPosition(), ModSounds.GLUE_SOLE_STEP.get(),
                                            source, 0.28F, pitch);
                                }
                            } else {
                                server.playSound(null, living.blockPosition(), SoundEvents.SLIME_SQUISH_SMALL,
                                        source, 0.08F, 1.1F + server.random.nextFloat() * 0.2F);
                            }
                            emitSoleStepParticles(server, living, state, soleMaterial);
                        }
                    }
                }
            } else if (state.soleResidueTicks <= 0) {
                state.residualStepDistance = 0;
                state.soleResidueType = "";
            }
        }
        if (state.coatingLevel <= 0) { state.coatingType = ""; state.coatingTicks = 0; }
    }

    private static void emitSoleStepParticles(ServerLevel server, LivingEntity living, SinkingState state, String soleMaterial) {
        int count = state.soleResidueTicks > ResidualDragRules.MAX_SOLE_RESIDUE_TICKS / 2 ? 2 : 1;
        ParticleOptions particle;
        if (StruggleFeedback.isGlueOrBoard(soleMaterial)) {
            int colorId = GlueColors.Pure.clampId(state.glueColor);
            particle = colorId != 0
                    ? coloredDust(GlueColors.Pure.coatingRgb(colorId), 0.60F)
                    : ParticleTypes.ITEM_SNOWBALL;
        } else if (soleMaterial.equals("honey")) {
            particle = ParticleTypes.LANDING_HONEY;
        } else if (soleMaterial.equals("sinking_slime") || soleMaterial.equals("mucus")) {
            particle = ParticleTypes.ITEM_SLIME;
        } else if (soleMaterial.equals("tar")) {
            particle = coloredDust(0x201711, 0.55F);
        } else if (soleMaterial.equals("dense_web")) {
            particle = coloredDust(0xeef0f2, 0.50F);
        } else {
            return;
        }
        server.sendParticles(particle, living.getX(), living.getY() + 0.06, living.getZ(),
                count, 0.14, 0.02, 0.14, 0.008);
    }

    private static DustParticleOptions coloredDust(int rgb, float scale) {
        float r = ((rgb >> 16) & 0xFF) / 255.0F;
        float g = ((rgb >> 8) & 0xFF) / 255.0F;
        float b = (rgb & 0xFF) / 255.0F;
        return new DustParticleOptions(new Vector3f(r, g, b), scale);
    }

    private static void playGlueWadeSound(LivingEntity living, SinkingState state, ServerLevel level, long time) {
        if (!StruggleFeedback.cooldownReady(state.struggleAnimationTick, time, 14L)
                || !StruggleFeedback.cooldownReady(state.lastGlueMoveSoundTick, time, 18L)
                || !StruggleFeedback.cooldownReady(state.lastTrappedMoveFeedbackTick, time, 12L)
                || !StruggleFeedback.cooldownReady(state.lastTetherStretchSoundTick, time, 10L)
                || !StruggleFeedback.cooldownReady(state.lastRescueFeedbackTick, time, 10L)) {
            return;
        }
        boolean wading = false;
        if (Double.isFinite(state.previousX) && Double.isFinite(state.previousZ)) {
            double horiz = Math.hypot(living.getX() - state.previousX, living.getZ() - state.previousZ);
            if (horiz > 0.008 && horiz < 2.0) {
                wading = true;
            }
        }
        if (!wading && Double.isFinite(state.previousY)) {
            double sink = state.previousY - living.getY();
            if (sink > 0.015 && sink < 2.0) {
                wading = true;
            }
        }
        if (!wading && state.struggleResult != null && state.struggleResult.sinkDelta() >= 0.01) {
            wading = true;
        }
        if (!wading && living.getDeltaMovement().horizontalDistanceSqr() > 0.0001) {
            wading = true;
        }
        if (wading) {
            level.playSound(null, living.blockPosition(), ModSounds.GLUE_WADE.get(),
                    living instanceof Player ? SoundSource.PLAYERS : SoundSource.NEUTRAL,
                    0.38F, 0.88F + level.random.nextFloat() * 0.16F);
            state.lastGlueMoveSoundTick = time;
        }
    }

    private static void contactDamage(LivingEntity living, Contact contact, SinkingState state, ServerLevel level) {
        if (invulnerablePlayer(living)) return;
        long tick = level.getGameTime();
        switch (contact.material) {
            case ACID -> { if (tick % 10 == 0) damage(living, level, ModDamageTypes.ACID_DISSOLVE, 2); }
            case TAR -> { if (ModConfig.SERVER.hotTar.get() && tick % 20 == 0) damage(living, level, ModDamageTypes.TAR_BURN, 1); }
            case MUCUS, LARVAE -> { if (tick % 20 == 0 && contact.depth > .3) damage(living, level, ModDamageTypes.FLESH_CONSUMPTION, 1); }
            case VORE_HOLE, MEAT_HOLE -> {
                living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false));
                if (state.contactTicks > 60 && tick % 16 == 0) damage(living, level, ModDamageTypes.FLESH_CONSUMPTION, 2);
            }
            case SWALLOWING_FLESH, CORRUPTED_SAND -> { if (contact.eyesCovered && state.air < 0 && tick % 16 == 0) damage(living, level, ModDamageTypes.FLESH_CONSUMPTION, 1); }
            case LIQUID_MIRE, STABLE_LIQUID_MIRE -> {
                if (contact.eyesCovered && living.canBreatheUnderwater() && tick % 16 == 0) damage(living, level, ModDamageTypes.QUICKSAND_SUFFOCATION, 2);
            }
            case SINKY_LIQUID -> { if (tick % 40 == 0) living.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0)); }
            case SLURRY -> {
                if (ModConfig.SERVER.gasSlurry.get() && !breathProtected(living) && tick % 40 == 0) {
                    living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 100, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.HUNGER, 100, 1));
                    if (contact.eyesCovered) { living.addEffect(new MobEffectInstance(MobEffects.POISON, 100, 0)); living.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0)); }
                }
            }
            case BROWN_CLAY -> {
                if (MediumReactions.variant(contact.block) >= 4 && contact.depth > .5 && tick % 40 == 0) {
                    living.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 0));
                }
            }
            default -> {}
        }
    }
    private static void damage(LivingEntity living, ServerLevel level, ResourceKey<DamageType> type, float amount) {
        var source = new DamageSource(level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(type));
        living.hurt(source, amount * ModConfig.SERVER.damageMultiplier.get().floatValue());
    }
    private static void terrainContact(LivingEntity living, Contact contact, SinkingState state, ServerLevel level) {
        int variant = MediumReactions.variant(contact.block);
        if ((contact.material == SinkingMaterial.MIRE || contact.material == SinkingMaterial.SINKING_CLAY) && variant < 4 && state.contactTicks % 10 == 0) {
            double moving = living.position().distanceToSqr(living.xo, living.yo, living.zo);
            if (moving > .001 || state.cachedLoad > .5 || isEntityJumping(living)) MediumReactions.soften(level, contact.pos, contact.material.id, Math.min(7, variant + 1));
        }
        if (contact.material == SinkingMaterial.MORASS && state.contactTicks > 20 && variant >= 2) level.setBlock(contact.pos, MediumReactions.block("mire", 6), 3);
        if (contact.material == SinkingMaterial.SOFT_GRAVEL) {
            Vec3 velocity = living.getDeltaMovement();
            for (var direction : Direction.Plane.HORIZONTAL) if (level.isEmptyBlock(contact.pos.relative(direction)) && living.position().distanceToSqr(Vec3.atCenterOf(contact.pos.relative(direction))) < 1) {
                living.setDeltaMovement(velocity.add(direction.getStepX() * .045, -.015, direction.getStepZ() * .045));
                break;
            }
        }
    }
    private static void environmentalContact(LivingEntity living, ServerLevel level) {
        AABB box = living.getBoundingBox().deflate(.001);
        for (var cursor : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var block = level.getBlockState(cursor);
            String id = id(block);
            if (id.equals("gas") && ModConfig.SERVER.gasSlurry.get() && !breathProtected(living) && !invulnerablePlayer(living)) {
                int concentration = MediumReactions.variant(block);
                if (level.getGameTime() % 80 == concentration * 5) {
                    living.addEffect(new MobEffectInstance(MobEffects.HUNGER, 120, 1));
                    living.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 120, 0));
                    if (concentration >= 4) living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
                    if (concentration >= 6) living.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 100, 1));
                    if (concentration >= 8) living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
                    if (concentration >= 10) living.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0));
                    if (concentration >= 12) living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                    if (concentration >= 14) living.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
                }
                break;
            } else if (id.equals("tendrils")) {
                living.setDeltaMovement(living.getDeltaMovement().multiply(.12, .2, .12));
            } else if (id.equals("blossom_slab") && !hasWadingBoots(living)) {
                Vec3 velocity = living.getDeltaMovement();
                living.setDeltaMovement(switch (MediumReactions.variant(block)) {
                    case 1 -> new Vec3(velocity.x, velocity.y, -.15);
                    case 2 -> new Vec3(.15, velocity.y, velocity.z);
                    case 3 -> new Vec3(velocity.x, velocity.y, .15);
                    case 4 -> new Vec3(-.15, velocity.y, velocity.z);
                    default -> velocity;
                });
            }
        }
    }
    private static void visualEntities(LivingEntity living, Contact contact, SinkingState state, ServerLevel level) {
        long time = level.getGameTime();
        if (ModConfig.SERVER.bubblesOnSurface.get() && time % 64 == 0 && level.random.nextInt(3) == 0) {
            ModEntities.spawnEffect(level, "bubble", new Vec3(living.getX(), contact.surface, living.getZ()), contact.block, living, 30);
        }
        // Foot membranes and strands are generated by the bounded adhesion controller.
        if (contact.material == SinkingMaterial.SINKING_SLIME && time % 48 == 0 && contact.depth > .3) {
            ModEntities.spawnEffect(level, "slime_hole", new Vec3(living.getX(), contact.surface, living.getZ()), contact.block, living, 48);
        }
        if (living instanceof Player && time % 80 == 0 && contact.depth > .5 && !invulnerablePlayer(living)) {
            boolean flesh = com.mfqm.morefunquicksandmod.entity.TentacleEntity.acceptsPit(contact.material.id, false);
            boolean mud = com.mfqm.morefunquicksandmod.entity.TentacleEntity.acceptsPit(contact.material.id, true);
            if (level.random.nextInt(flesh ? 18 : 30) == 0 && (flesh && ModConfig.SERVER.tentaclesInFlesh.get() || mud && ModConfig.SERVER.mudTentacles.get())) {
                ModEntities.spawnTentacle(living, BlockPos.containing(living.getX(), contact.surface - .05, living.getZ()), !flesh);
            }
        }
    }
    @SubscribeEvent public static void handRescue(PlayerInteractEvent.EntityInteract event) {
        if (!ModConfig.SERVER.enableHandRescue.get() || !event.getItemStack().isEmpty()) return;
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getTarget() instanceof LivingEntity target)) return;
        if (!(target instanceof Player) && !player.isShiftKeyDown()) return;
        if (player.distanceToSqr(target) > 6.25 || !player.hasLineOfSight(target)) return;
        if (ModEntities.startHandRescue(player, target)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }
}
