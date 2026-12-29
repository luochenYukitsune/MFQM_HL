package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.ModConfig.YsmMode;
import com.mfqm.morefunquicksandmod.gameplay.AdhesionController;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.fml.ModList;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Client render thread only. YSM cancels RenderPlayerEvent.Pre and posts its own living events. */
public final class YsmCompatibility {
    private static final String ID = "yes_steve_model";
    private static final boolean INSTALLED = ModList.get().isLoaded(ID);
    private static Ysm265 api;
    private static Ysm265.BodyAccess bodies;
    private static Ysm265.Skeleton skeleton;
    private static Ysm265.BoneRig boneRig;
    private static boolean unavailable, noBody, noFeet, noFilm, noBoneRig;
    private static boolean loggedFeet, loggedFilm, loggedBoneRig;
    private static PoseStack world;
    private static Capture current;
    private static final Map<AbstractClientPlayer, Boolean> BODIES = new IdentityHashMap<>();
    private static final Map<Entity, Feet> FEET = new IdentityHashMap<>();
    private static final Map<Entity, CapturedFeet> LAST_FEET = new IdentityHashMap<>();
    private static final Map<AbstractClientPlayer, StrugglePose.MaterialFeel> LAST_FEEL = new WeakHashMap<>();
    private static final YsmCoating FILM = new YsmCoating();
    private static final Map<AbstractClientPlayer, Stain> STAINS = new LinkedHashMap<>(16, .75f, true);
    private static long frame;
    private static boolean inWorld;

    private static final class Stain {
        final WeakReference<Object> mesh;
        final String material;
        final int color;
        final YsmResidue residue = new YsmResidue();
        long used;

        Stain(Capture pass) {
            mesh = new WeakReference<>(pass.body.mesh());
            material = pass.coat.material();
            color = pass.coat.glueColor();
        }
    }

    private record Feet(AdhesiveFeetSampler.Foot right, AdhesiveFeetSampler.Foot left) {}
    private record CapturedFeet(Feet feet, long gameTime) {}

    private static final class Capture {
        final AbstractClientPlayer player;
        final Ysm265.Body body;
        final MuddyPlayerLayer.Coating coat;
        final Matrix4f inverse;
        final Vec3 origin;
        final double depth;
        final boolean pushedPose;
        final YsmBonePose.Frame boneFrame;
        final double rightArmScale;
        final double leftArmScale;
        Ysm265.SavedPose savedBones;
        boolean seen, drawing, ready;

        Capture(AbstractClientPlayer player, Ysm265.Body body, MuddyPlayerLayer.Coating coat,
                double depth, float tick, Matrix4f inverse, boolean pushedPose,
                YsmBonePose.Frame boneFrame, double rightArmScale, double leftArmScale) {
            this.player = player;
            this.body = body;
            this.coat = coat;
            this.depth = depth;
            this.inverse = inverse;
            this.pushedPose = pushedPose;
            this.boneFrame = boneFrame;
            this.rightArmScale = rightArmScale;
            this.leftArmScale = leftArmScale;
            origin = FirstPersonCompatibility.renderPosition(player, tick);
        }
    }

    private static Object model(AbstractClientPlayer player, boolean hands) {
        if (!INSTALLED || unavailable || player.isSpectator()) return null;
        try {
            if (api == null) {
                String version = ModList.get().getModContainerById(ID).orElseThrow().getModInfo().getVersion().toString();
                if (!(version.equals("2.6.5") || version.startsWith("2.6.5-forge"))) {
                    unavailable = true;
                    return null;
                }
                api = new Ysm265();
                MFQM.LOGGER.info("YSM 2.6.5 player bridge resolved");
            }
            return api.model(player, player == Minecraft.getInstance().player, hands);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            unavailable = true;
            MFQM.LOGGER.warn("YSM player lookup unavailable, respecting Forge render cancellations", error);
            return null;
        }
    }

    static boolean replaces(Entity entity, boolean hands) {
        if (!(entity instanceof AbstractClientPlayer player)) return false;
        return switch (ModConfig.CLIENT.ysmCompatibility.get()) {
            case OFF -> false;
            case FORCE -> true;
            case AUTO -> INSTALLED && (hands || world == null ? model(player, hands) != null
                    : BODIES.computeIfAbsent(player, p -> model(p, false) != null));
        };
    }

    // YSM's run predicate uses the sprint flag alone. Match its walk threshold at a tether limit.
    public static boolean suppressRun(LivingEntity entity) {
        return entity.walkAnimation.speed() <= .05F && restrained(entity, true);
    }

    // A suspended player is physically off the ground. Keep real hops, falling and rescue airborne.
    public static boolean suppressJump(LivingEntity entity) {
        return Math.abs(entity.getY() - entity.yo) < .003 && restrained(entity, false);
    }

    private static boolean restrained(LivingEntity entity, boolean includeTethers) {
        if (!(entity instanceof AbstractClientPlayer player) || !player.isAlive() || player.isPassenger()
                || player.isSwimming() || player.isFallFlying() || player.getAbilities().flying
                || ModConfig.CLIENT.ysmCompatibility.get() == YsmMode.OFF) return false;
        var state = QuicksandPhysics.state(player);
        // A live tether can still stop a sprint on dry land beyond the edge. Only an actual
        // immersion can support a suspended pose, so leave off-board jumps alone.
        boolean immersed = state.depth > 0 && state.contactTicks > 0;
        boolean tethered = includeTethers && state.adhesiveConnections > 0;
        return (immersed || tethered) && state.rescueTicks == 0 && state.externalMotionTicks == 0
                && model(player, false) != null;
    }

    static void beginFrame() {
        if (!INSTALLED) return;
        frame++;
        var world = Minecraft.getInstance().level;
        if (world == null) {
            if (inWorld) clear();
            inWorld = false;
            return;
        }
        inWorld = true;
        YsmFilmTextures.beginFrame();
        if (ModConfig.CLIENT.ysmCompatibility.get() == YsmMode.OFF) {
            STAINS.clear();
            LAST_FEEL.clear();
            return;
        }
        LAST_FEEL.entrySet().removeIf(entry -> {
            var player = entry.getKey();
            return player == null || player.isRemoved() || player.level() != world;
        });
        // A hidden model no longer posts a YSM living event. A wash may also finish off camera.
        if (!coatingEnabled()) {
            STAINS.clear();
            return;
        }
        STAINS.entrySet().removeIf(entry -> {
            var player = entry.getKey();
            var stain = entry.getValue();
            if (player.isRemoved() || player.level() != world
                    || (player != Minecraft.getInstance().player && frame - stain.used > 300)
                    || stain.mesh.get() == null) return true;
            var state = QuicksandPhysics.state(player);
            return state.coatingLevel <= 0 || state.coatingTicks <= 50 || stain.color != state.glueColor
                    || !stain.material.equals(state.coatingType) || model(player, false) == null;
        });
        long now = world.getGameTime();
        LAST_FEET.entrySet().removeIf(entry -> {
            Entity entity = entry.getKey();
            return entity.isRemoved() || entity.level() != world || now - entry.getValue().gameTime() > 4;
        });
    }

    private static boolean coatingEnabled() {
        return !noFilm && ModConfig.CLIENT.ysmCoating.get() && ModConfig.CLIENT.coverPlayerWithMud.get();
    }

    private static boolean ysmStruggleAnimationEnabled() {
        return !ModConfig.CLIENT_SPEC.isLoaded()
                || (ModConfig.CLIENT.struggleAnimation.get() && ModConfig.CLIENT.ysmStruggleAnimation.get());
    }

    static void clear() {
        end();
        STAINS.clear();
        LAST_FEET.clear();
        LAST_FEEL.clear();
        YsmFilmTextures.clear();
        skeleton = null;
        boneRig = null;
        bodies = null;
        noBody = noFeet = noFilm = noBoneRig = false;
        loggedBoneRig = false;
    }

    static void begin(PoseStack pose) {
        restoreBones(current);
        current = null;
        world = pose;
        FEET.clear();
        BODIES.clear();
    }

    static void end() {
        begin(null);
    }

    /** Public pure, side-effect-free query helpers for external Java / custom animation integrations. */
    public static boolean isTrapped(LivingEntity entity) {
        return struggleStage(entity) != StrugglePose.Stage.NONE;
    }

    public static boolean isStruggling(LivingEntity entity) {
        if (entity == null || entity.level() == null) return false;
        StrugglePose.Stage stage = struggleStage(entity);
        if (stage == StrugglePose.Stage.NONE) return false;
        var state = QuicksandPhysics.state(entity);
        if (state == null) return false;
        return YsmStruggleTransform.isStrugglingActive(
                stage, state.struggleAnimationTick, entity.level().getGameTime(), foodLevel(entity, state));
    }

    public static StrugglePose.Stage struggleStage(LivingEntity entity) {
        if (entity == null || !entity.isAlive() || AdhesionController.exempt(entity)) {
            return StrugglePose.Stage.NONE;
        }
        var state = QuicksandPhysics.state(entity);
        if (state == null) {
            return StrugglePose.Stage.NONE;
        }
        String mat = state.material == null ? "" : state.material;
        if (state.boardReleased && (mat.isEmpty() || mat.equals("sticky_board"))) {
            return StrugglePose.Stage.NONE;
        }
        return StrugglePose.classifyForEntity(
                mat, state.depth, state.adhesiveConnections > 0, entity.getBbHeight(), state.eyesCovered);
    }

    public static double strugglePulse(LivingEntity entity, float partialTick) {
        if (entity == null || entity.level() == null) return 0.0;
        StrugglePose.Stage stage = struggleStage(entity);
        if (stage == StrugglePose.Stage.NONE) return 0.0;
        var state = QuicksandPhysics.state(entity);
        if (state == null) return 0.0;
        String material = effectiveMaterial(state);
        return YsmStruggleTransform.strugglePulseAt(
                stage,
                StrugglePose.feelOf(material),
                state.struggleAnimationTick,
                entity.level().getGameTime(),
                partialTick,
                foodLevel(entity, state),
                state.depth);
    }

    private static String effectiveMaterial(SinkingState state) {
        if (state == null) return "";
        if (state.material != null && !state.material.isEmpty()) return state.material;
        if (state.adhesiveConnections > 0 && state.adhesiveMaterial != null && !state.adhesiveMaterial.isEmpty()) {
            return state.adhesiveMaterial;
        }
        return "";
    }

    private static int foodLevel(LivingEntity entity, SinkingState state) {
        if (entity instanceof LocalPlayer lp) {
            return lp.getFoodData().getFoodLevel();
        }
        return entity instanceof Player ? state.syncedFoodLevel : 20;
    }

    static void livingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (!INSTALLED || noBody || world == null || event.getPoseStack() != world
                || !(event.getEntity() instanceof AbstractClientPlayer player)
                || !event.getRenderer().getClass().getName().startsWith(Ysm265.PREFIX)
                || ShaderCompatibility.shadowPass()) return;
        restoreBones(current);
        current = null;
        if (player.isInvisible() || event.getMultiBufferSource() instanceof OutlineBufferSource) return;
        if (ModConfig.CLIENT.ysmCompatibility.get() == YsmMode.OFF) {
            STAINS.remove(player);
            LAST_FEEL.remove(player);
            return;
        }
        var state = QuicksandPhysics.state(player);
        boolean coat = coatingEnabled() && state.coatingLevel > 0 && state.coatingTicks > 50;
        if (!coat) STAINS.remove(player);
        StrugglePose.BodyPose struggle = ysmStruggleAnimationEnabled()
                ? StruggleClient.bodyPose(player, event.getPartialTick())
                : StrugglePose.BodyPose.ZERO;
        YsmStruggleTransform.Parameters params = YsmStruggleTransform.fromPose(struggle, state.depth);
        YsmBonePose.Frame candidateBoneFrame = YsmBonePose.Frame.ZERO;
        double rightArmScale = 1.0;
        double leftArmScale = 1.0;
        if (struggle.weight() > 1.0e-4) {
            String material = effectiveMaterial(state);
            StrugglePose.MaterialFeel feel;
            if (!material.isEmpty()) {
                feel = StrugglePose.feelOf(material);
                LAST_FEEL.put(player, feel);
            } else {
                feel = LAST_FEEL.getOrDefault(player, StrugglePose.MaterialFeel.GRANULAR);
            }
            StrugglePose.ActionContext action = StruggleClient.actionContext(player, event.getPartialTick());
            StrugglePose.Style style = StruggleClient.activeStyle(player);
            StrugglePose.IdleAct idleAct = StruggleClient.activeIdleAct(player, event.getPartialTick());
            double idleActStrength = StruggleClient.idleActStrength(player, event.getPartialTick());
            candidateBoneFrame = YsmBonePose.fromBodyPose(
                    struggle, feel, action, style, idleAct, idleActStrength);
            rightArmScale = StruggleClient.armPreserveScale(player, true, event.getPartialTick());
            leftArmScale = StruggleClient.armPreserveScale(player, false, event.getPartialTick());
        } else {
            LAST_FEEL.remove(player);
        }
        boolean hasRigid = !event.isCanceled() && !params.isZero();
        boolean hasBones = !event.isCanceled() && candidateBoneFrame != null && !candidateBoneFrame.isZero();
        boolean animate = hasRigid || hasBones;
        if (!coat && !animate && state.adhesiveConnections <= 0 && state.soleResidueTicks <= 0 && state.material.isEmpty()) return;
        Object model = model(player, false);
        if (model == null) return;
        boolean pushed = false;
        boolean committed = false;
        try {
            if (bodies == null) bodies = new Ysm265.BodyAccess();
            var body = bodies.body(model);
            if (body == null || body.mesh() == null) return;
            BODIES.put(player, true);
            Matrix4f preStruggleInverse = new Matrix4f(world.last().pose()).invert();
            YsmBonePose.Frame activeBoneFrame = YsmBonePose.Frame.ZERO;
            boolean articulated = false;
            if (hasBones && !noBoneRig) {
                try {
                    if (boneRig == null) boneRig = new Ysm265.BoneRig(bodies);
                    articulated = boneRig.supports(body);
                } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                    noBoneRig = true;
                    MFQM.LOGGER.warn("YSM bone rig unavailable, falling back to whole-body transform", failure);
                }
            }
            if (articulated) {
                activeBoneFrame = candidateBoneFrame;
            } else if (hasRigid) {
                PoseStack pose = event.getPoseStack();
                float rawBodyRot = Mth.rotLerp(event.getPartialTick(), player.yBodyRotO, player.yBodyRot);
                float bodyRot = Float.isFinite(rawBodyRot) ? rawBodyRot : 0.0F;
                pose.pushPose();
                pushed = true;
                pose.translate(0.0, params.bobY() + params.pivotY(), 0.0);
                pose.mulPose(Axis.YP.rotationDegrees(-bodyRot));
                pose.mulPose(Axis.YP.rotation((float) params.yawRad()));
                pose.mulPose(Axis.XP.rotation((float) params.pitchRad()));
                pose.mulPose(Axis.ZP.rotation((float) params.rollRad()));
                pose.mulPose(Axis.YP.rotationDegrees(bodyRot));
                pose.translate(0.0, -params.pivotY(), 0.0);
            }
            current = new Capture(player, body, coat && body.texture() != null
                    ? MuddyPlayerLayer.Coating.snapshot(state) : null,
                    YsmResidue.contactDepth(state.material, state.coatingType, state.coatingLevel, state.depth),
                    event.getPartialTick(), preStruggleInverse, pushed,
                    activeBoneFrame, rightArmScale, leftArmScale);
            committed = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            noBody = true;
            MFQM.LOGGER.warn("YSM body unavailable, using approximate feet", failure);
        } finally {
            if (pushed && !committed) {
                event.getPoseStack().popPose();
            }
        }
    }

    // Observe exactly the body submit. Ignore hand, attachment, outline and shadow passes.
    public static void beforeDraw(VertexConsumer consumer, PoseStack.Pose pose, Object mesh) {
        var pass = current;
        if (pass == null || pass.seen || mesh != pass.body.mesh() || world == null || world.last() != pose) return;
        pass.seen = true;
        if (pass.boneFrame != null && !pass.boneFrame.isZero() && !noBoneRig && boneRig != null) {
            try {
                pass.savedBones = boneRig.apply(pass.body, pass.boneFrame, pass.rightArmScale, pass.leftArmScale);
                if (pass.savedBones != null && !loggedBoneRig) {
                    loggedBoneRig = true;
                    MFQM.LOGGER.info("YSM 2.6.5 articulated struggle skeleton active");
                }
            } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
                noBoneRig = true;
                MFQM.LOGGER.warn("YSM bone pose apply unavailable, falling back to whole-body transform", failure);
            }
        }
        if (!noFeet) captureFeet(pass, pose);
        if (pass.coat == null || noFilm) return;
        try {
            FILM.begin(consumer);
            pass.drawing = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disableFilm(failure);
        }
    }

    public static void afterDraw(VertexConsumer consumer, Object mesh) {
        var pass = current;
        if (pass == null || !pass.drawing || mesh != pass.body.mesh()) return;
        pass.drawing = false;
        try {
            FILM.end(consumer, pass.inverse);
            pass.ready = true;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            disableFilm(failure);
        }
    }

    static void livingPost(RenderLivingEvent.Post<?, ?> event) {
        var pass = current;
        if (pass == null || event.getEntity() != pass.player || event.getPoseStack() != world) return;
        current = null;
        boolean popped = false;
        try {
            if (pass.pushedPose) {
                event.getPoseStack().popPose();
                popped = true;
            }
            if (pass.ready && !ShaderCompatibility.shadowPass()) {
                float standing = pass.player.getDimensions(Pose.STANDING).height;
                float height = YsmResidue.surface(pass.coat.level(), standing, pass.depth);
                boolean nearby = Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(pass.player) < 256;
                YsmResidue residue = nearby ? residue(pass) : null;
                if (FILM.draw(world.last(), event.getMultiBufferSource(), event.getPackedLight(),
                        pass.body.texture(), pass.coat, height, residue,
                        (float) Math.min(pass.depth, standing * 2), nearby) && !loggedFilm) {
                    loggedFilm = true;
                    MFQM.LOGGER.info("YSM height coating submitted");
                }
            }
        } finally {
            try {
                if (pass.pushedPose && !popped) {
                    event.getPoseStack().popPose();
                }
            } finally {
                restoreBones(pass);
            }
        }
    }

    private static void restoreBones(Capture pass) {
        if (pass == null || pass.savedBones == null) return;
        Ysm265.SavedPose saved = pass.savedBones;
        pass.savedBones = null;
        try {
            saved.restore();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            noBoneRig = true;
            MFQM.LOGGER.warn("YSM bone restore unavailable, falling back to whole-body transform", failure);
        }
    }

    private static YsmResidue residue(Capture pass) {
        Stain old = STAINS.get(pass.player);
        if (old == null || old.mesh.get() != pass.body.mesh() || old.color != pass.coat.glueColor()
                || !old.material.equals(pass.coat.material())) {
            // Keep full face history only for nearby players. Do not thrash it in crowds.
            if (old == null && STAINS.size() >= 12) {
                var it = STAINS.values().iterator();
                if (it.next().used >= frame - 1) return null;
                it.remove();
            }
            old = new Stain(pass);
            STAINS.put(pass.player, old);
        }
        old.used = frame;
        return old.residue;
    }

    private static AdhesiveFeetSampler.Foot foot(Matrix4f frame, Vec3 origin) {
        Vector3f up = frame.transformDirection(new Vector3f(0, 1, 0)).normalize();
        Vector3f right = frame.transformDirection(new Vector3f(1, 0, 0)).normalize();
        Vector3f front = new Vector3f(right).cross(up).normalize();
        Vec3 ankle = new Vec3(frame.m30(), frame.m31(), frame.m32());
        Vec3 shin = ankle.add(up.x * .24, up.y * .24, up.z * .24);
        var surface = new WetAdhesiveStyle.Frame(new CoatingVoxels.Vec(ankle.x, ankle.y, ankle.z),
                vector(up), vector(right), vector(front), .075, .085, .24);
        return new AdhesiveFeetSampler.Foot(ankle, shin, surface).translated(origin);
    }

    private static CoatingVoxels.Vec vector(Vector3f p) {
        return new CoatingVoxels.Vec(p.x, p.y, p.z);
    }

    static boolean captured(Entity player) {
        return FEET.containsKey(player);
    }

    static AdhesiveFeetSampler.Foot foot(AbstractClientPlayer player, int side, float tick) {
        Feet feet = FEET.get(player);
        if (feet == null) {
            CapturedFeet cached = LAST_FEET.get(player);
            if (cached != null && player.level() != null && player.level().getGameTime() - cached.gameTime() <= 2) {
                feet = cached.feet();
            }
        }
        if (feet == null) return AdhesiveFeetSampler.approximate(player, side, tick);
        return (side == 0 ? feet.right() : feet.left()).translated(player.getPosition(tick).scale(-1));
    }

    /** Returns the most recently captured world-space YSM sole position, or null when unavailable/stale. */
    static Vec3 latestWorldSole(AbstractClientPlayer player, boolean leftFoot) {
        Feet feet = FEET.get(player);
        if (feet == null) {
            CapturedFeet cached = LAST_FEET.get(player);
            if (cached != null && player.level() != null && player.level().getGameTime() - cached.gameTime() <= 3) {
                feet = cached.feet();
            }
        }
        if (feet == null) return null;
        return (leftFoot ? feet.left() : feet.right()).ankle();
    }

    private static void captureFeet(Capture pass, PoseStack.Pose pose) {
        try {
            if (skeleton == null) skeleton = new Ysm265.Skeleton(bodies);
            var frames = skeleton.feet(pass.body, YsmStruggleTransform.capturedModelMatrix(pass.inverse, pose.pose()));
            if (frames == null) return;
            Feet captured = new Feet(foot(frames[0], pass.origin), foot(frames[1], pass.origin));
            FEET.put(pass.player, captured);
            LAST_FEET.put(pass.player, new CapturedFeet(captured, pass.player.level().getGameTime()));
            if (!loggedFeet) {
                loggedFeet = true;
                MFQM.LOGGER.info("YSM animated foot pair captured");
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            noFeet = true;
            MFQM.LOGGER.warn("YSM bone helpers unavailable, using approximate feet", failure);
        }
    }

    private static void disableFilm(Throwable failure) {
        noFilm = true;
        MFQM.LOGGER.warn("YSM coating unavailable, keeping adhesive strands", failure);
    }

    private YsmCompatibility() {}
}
