package com.mfqm.morefunquicksandmod.gameplay;

import com.mfqm.morefunquicksandmod.CompatMath;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;

/** Persistent coating and synchronized contact data; death creates a clean state. */
public final class SinkingState {
    public int air = 300;
    public int coatingLevel;
    public int coatingTicks;
    public String coatingType = "";
    public String material = "";
    public double depth;
    public boolean eyesCovered;
    public int contactTicks;
    public long lastTick = Long.MIN_VALUE;
    /** Transient identity: positions and action clocks must never cross a world boundary. */
    public net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> physicsDimension;
    public double cachedLoad;
    public float previousYaw;
    public double previousY;
    public boolean jumpInput;
    public boolean sneakInput;
    public boolean sprintInput;
    public int moveForwardInput;
    public int moveStrafeInput;
    public long inputTick = Long.MIN_VALUE;
    public int rescueTicks;
    /** Cumulative motion costs let local prediction consume each accepted cost once. */
    public double totalStruggleSink;
    public long rescueSequence;
    public int externalMotionTicks;
    public long externalMotionSequence;
    public net.minecraft.world.phys.Vec3 adhesiveForce = net.minecraft.world.phys.Vec3.ZERO;
    public net.minecraft.world.phys.Vec3 adhesiveOrigin;
    public double adhesiveStrength = 1;
    public String adhesiveMaterial = "";
    public AdhesiveMotion.Jump adhesiveJump = new AdhesiveMotion.Jump();
    public long preparedTick = Long.MIN_VALUE;
    public long nativeTravelTick = Long.MIN_VALUE;
    public net.minecraft.world.phys.Vec3 lowSpeedVelocity = net.minecraft.world.phys.Vec3.ZERO;
    public net.minecraft.world.phys.Vec3 motionRemainder = net.minecraft.world.phys.Vec3.ZERO;
    public String travelMaterial = "";
    public boolean movingInput;
    public int syncedFoodLevel = 20;
    public long struggleRequestTick = Long.MIN_VALUE;
    public StruggleRules.State struggle = StruggleRules.State.initial();
    public StruggleRules.Result struggleResult;
    public String episodeMaterial = "";
    public int dryTicks;
    public long struggleAnimationTick = Long.MIN_VALUE;
    public int struggleSide;
    public int adhesiveConnections;
    public int consumedBoardSteps;
    public net.minecraft.core.BlockPos episodeBoard;
    public int previousBoardCharge;
    /** Synchronized release snapshot; meaningful only for the same board and coating episode. */
    public boolean boardReleased;
    public final java.util.List<AdhesionController.Anchor> anchors = new java.util.ArrayList<>();
    public long lastAnchorTick = Long.MIN_VALUE;
    public net.minecraft.world.phys.Vec3 lastAnchorPosition;
    public int glueColor = 0;
    public int soleResidueTicks = 0;
    public String soleResidueType = "";
    /** Transient walk distance accumulator and previous XZ for sole residue depletion. */
    public double residualStepDistance;
    public double previousX = Double.NaN;
    public double previousZ = Double.NaN;
    /** Transient server-only sound rate-limit clocks (never serialized over network). */
    public long lastGlueMoveSoundTick = Long.MIN_VALUE;
    public long lastTetherStretchSoundTick = Long.MIN_VALUE;
    public long lastTrappedMoveFeedbackTick = Long.MIN_VALUE;
    public long lastRescueFeedbackTick = Long.MIN_VALUE;

    public void writeSync(FriendlyByteBuf buffer) {
        buffer.writeVarInt(air);
        buffer.writeVarInt(coatingLevel);
        buffer.writeVarInt(coatingTicks);
        buffer.writeUtf(coatingType, 64);
        buffer.writeUtf(material, 64);
        buffer.writeDouble(depth);
        buffer.writeBoolean(eyesCovered);
        buffer.writeLong(struggleAnimationTick);
        buffer.writeVarInt(struggleSide);
        buffer.writeVarInt(adhesiveConnections);
        buffer.writeBoolean(boardReleased);
        buffer.writeBoolean(episodeBoard != null);
        if (episodeBoard != null) buffer.writeBlockPos(episodeBoard);
        buffer.writeVarInt(previousBoardCharge);
        buffer.writeDouble(cachedLoad);
        buffer.writeVarInt(rescueTicks);
        buffer.writeLong(rescueSequence);
        buffer.writeDouble(totalStruggleSink);
        buffer.writeDouble(adhesiveForce.x);
        buffer.writeDouble(adhesiveForce.y);
        buffer.writeDouble(adhesiveForce.z);
        buffer.writeVarInt(contactTicks);
        buffer.writeVarInt(externalMotionTicks);
        buffer.writeLong(externalMotionSequence);
        buffer.writeBoolean(adhesiveOrigin != null);
        if (adhesiveOrigin != null) {
            buffer.writeDouble(adhesiveOrigin.x);
            buffer.writeDouble(adhesiveOrigin.y);
            buffer.writeDouble(adhesiveOrigin.z);
        }
        buffer.writeDouble(adhesiveStrength);
        buffer.writeUtf(adhesiveMaterial, 64);
        buffer.writeVarInt(CompatMath.clamp(glueColor, 0, 15));
        buffer.writeVarInt(CompatMath.clamp(soleResidueTicks, 0, 1200));
        buffer.writeUtf(soleResidueType == null ? "" : soleResidueType, 64);
        buffer.writeBoolean(movingInput);
        buffer.writeBoolean(jumpInput);
        buffer.writeBoolean(sneakInput);
        buffer.writeBoolean(sprintInput);
        buffer.writeByte(CompatMath.clamp(moveForwardInput, -1, 1));
        buffer.writeByte(CompatMath.clamp(moveStrafeInput, -1, 1));
        buffer.writeVarInt(CompatMath.clamp(syncedFoodLevel, 0, 20));
    }

    public static SinkingState readSync(FriendlyByteBuf buffer) {
        var state = new SinkingState();
        state.air = buffer.readVarInt();
        state.coatingLevel = buffer.readVarInt();
        state.coatingTicks = buffer.readVarInt();
        state.coatingType = buffer.readUtf(64);
        state.material = buffer.readUtf(64);
        state.depth = buffer.readDouble();
        state.eyesCovered = buffer.readBoolean();
        state.struggleAnimationTick = buffer.readLong();
        state.struggleSide = buffer.readVarInt();
        state.adhesiveConnections = buffer.readVarInt();
        state.boardReleased = buffer.readBoolean();
        state.episodeBoard = buffer.readBoolean() ? buffer.readBlockPos() : null;
        state.previousBoardCharge = buffer.readVarInt();
        state.cachedLoad = CompatMath.clamp(buffer.readDouble(), 0, 4);
        state.rescueTicks = CompatMath.clamp(buffer.readVarInt(), 0, 6);
        state.rescueSequence = buffer.readLong();
        state.totalStruggleSink = Math.max(0, buffer.readDouble());
        state.adhesiveForce = new net.minecraft.world.phys.Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
        state.contactTicks = Math.max(0, buffer.readVarInt());
        state.externalMotionTicks = CompatMath.clamp(buffer.readVarInt(), 0, 4);
        state.externalMotionSequence = buffer.readLong();
        state.adhesiveOrigin = buffer.readBoolean()
                ? new net.minecraft.world.phys.Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())
                : null;
        state.adhesiveStrength = buffer.readDouble();
        state.adhesiveMaterial = buffer.readUtf(64);
        state.glueColor = CompatMath.clamp(buffer.readVarInt(), 0, 15);
        state.soleResidueTicks = CompatMath.clamp(buffer.readVarInt(), 0, 1200);
        state.soleResidueType = buffer.readUtf(64);
        state.movingInput = buffer.readBoolean();
        state.jumpInput = buffer.readBoolean();
        state.sneakInput = buffer.readBoolean();
        state.sprintInput = buffer.readBoolean();
        state.moveForwardInput = CompatMath.clamp(buffer.readByte(), -1, 1);
        state.moveStrafeInput = CompatMath.clamp(buffer.readByte(), -1, 1);
        state.syncedFoodLevel = CompatMath.clamp(buffer.readVarInt(), 0, 20);
        return state;
    }

    public void copySyncFrom(SinkingState source) {
        if (source == null) return;
        air = source.air;
        coatingLevel = source.coatingLevel;
        coatingTicks = source.coatingTicks;
        coatingType = source.coatingType;
        material = source.material;
        depth = source.depth;
        eyesCovered = source.eyesCovered;
        struggleAnimationTick = source.struggleAnimationTick;
        struggleSide = source.struggleSide;
        adhesiveConnections = source.adhesiveConnections;
        boardReleased = source.boardReleased;
        episodeBoard = source.episodeBoard;
        previousBoardCharge = source.previousBoardCharge;
        cachedLoad = source.cachedLoad;
        rescueTicks = source.rescueTicks;
        rescueSequence = source.rescueSequence;
        totalStruggleSink = source.totalStruggleSink;
        adhesiveForce = source.adhesiveForce;
        contactTicks = source.contactTicks;
        externalMotionTicks = source.externalMotionTicks;
        externalMotionSequence = source.externalMotionSequence;
        adhesiveOrigin = source.adhesiveOrigin;
        adhesiveStrength = source.adhesiveStrength;
        adhesiveMaterial = source.adhesiveMaterial;
        glueColor = source.glueColor;
        soleResidueTicks = source.soleResidueTicks;
        soleResidueType = source.soleResidueType == null ? "" : source.soleResidueType;
        movingInput = source.movingInput;
        jumpInput = source.jumpInput;
        sneakInput = source.sneakInput;
        sprintInput = source.sprintInput;
        moveForwardInput = CompatMath.clamp(source.moveForwardInput, -1, 1);
        moveStrafeInput = CompatMath.clamp(source.moveStrafeInput, -1, 1);
        syncedFoodLevel = CompatMath.clamp(source.syncedFoodLevel, 0, 20);
    }

    public CompoundTag serializeNBT() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("air", air);
        tag.putInt("coating_level", coatingLevel);
        tag.putInt("coating_ticks", coatingTicks);
        tag.putString("coating_type", coatingType);
        tag.putInt("glue_color", CompatMath.clamp(glueColor, 0, 15));
        tag.putInt("sole_residue_ticks", CompatMath.clamp(soleResidueTicks, 0, 1200));
        tag.putString("sole_residue_type", soleResidueType == null ? "" : soleResidueType);
        return tag;
    }

    public void deserializeNBT(CompoundTag tag) {
        if (tag == null) return;
        air = CompatMath.clamp(intOr(tag, "air", 300), -1, 300);
        coatingLevel = CompatMath.clamp(intOr(tag, "coating_level", 0), 0, 10);
        coatingTicks = Math.max(0, intOr(tag, "coating_ticks", 0));
        coatingType = stringOr(tag, "coating_type", "");
        if (coatingType.length() > 64) coatingType = "";
        glueColor = CompatMath.clamp(intOr(tag, "glue_color", 0), 0, 15);
        soleResidueTicks = CompatMath.clamp(intOr(tag, "sole_residue_ticks", 0), 0, 1200);
        soleResidueType = stringOr(tag, "sole_residue_type", "");
        if (soleResidueType.length() > 64) soleResidueType = "";
    }

    private static int intOr(CompoundTag tag, String key, int fallback) {
        return tag.contains(key, Tag.TAG_ANY_NUMERIC) ? tag.getInt(key) : fallback;
    }

    private static String stringOr(CompoundTag tag, String key, String fallback) {
        return tag.contains(key, Tag.TAG_STRING) ? tag.getString(key) : fallback;
    }
}
