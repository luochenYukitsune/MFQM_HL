package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.ModConfig.YsmMode;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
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
    private static boolean unavailable, noBody, noFeet, noFilm;
    private static boolean loggedFeet, loggedFilm;
    private static PoseStack world;
    private static Capture current;
    private static final Map<AbstractClientPlayer, Boolean> BODIES = new IdentityHashMap<>();
    private static final Map<Entity, Feet> FEET = new IdentityHashMap<>();
    private static final Map<Entity, CapturedFeet> LAST_FEET = new IdentityHashMap<>();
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
        boolean seen, drawing, ready;

        Capture(AbstractClientPlayer player, Ysm265.Body body, MuddyPlayerLayer.Coating coat,
                double depth, float tick, boolean pushedPose) {
            this.player = player;
            this.body = body;
            this.coat = coat;
            this.depth = depth;
            this.pushedPose = pushedPose;
            inverse = new Matrix4f(world.last().pose()).invert();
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
        // A hidden model no longer posts a YSM living event. A wash may also finish off camera.
        if (!coatingEnabled() || ModConfig.CLIENT.ysmCompatibility.get() == YsmMode.OFF) {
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

    static void clear() {
        end();
        STAINS.clear();
        LAST_FEET.clear();
        YsmFilmTextures.clear();
        skeleton = null;
        bodies = null;
        noBody = noFeet = noFilm = false;
    }

    static void begin(PoseStack pose) {
        current = null;
        world = pose;
        FEET.clear();
        BODIES.clear();
    }

    static void end() {
        begin(null);
    }

    /** Public query helpers for YSM / Molang animation integrations. */
    public static boolean isTrapped(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return false;
        var state = QuicksandPhysics.state(entity);
        return StrugglePose.classify(state.material, state.depth, state.adhesiveConnections > 0) != StrugglePose.Stage.NONE;
    }

    public static boolean isStruggling(LivingEntity entity) {
        if (entity == null || entity.level() == null || !entity.isAlive()) return false;
        return StruggleClient.bodyPose(entity, 0.0F).pulse() > 0.02;
    }

    public static StrugglePose.Stage struggleStage(LivingEntity entity) {
        if (entity == null || !entity.isAlive()) return StrugglePose.Stage.NONE;
        var state = QuicksandPhysics.state(entity);
        return StrugglePose.classify(state.material, state.depth, state.adhesiveConnections > 0);
    }

    public static double strugglePulse(LivingEntity entity, float partialTick) {
        if (entity == null || entity.level() == null || !entity.isAlive()) return 0.0;
        return StruggleClient.bodyPose(entity, partialTick).pulse();
    }

    static void livingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (!INSTALLED || noBody || world == null || event.getPoseStack() != world
                || !(event.getEntity() instanceof AbstractClientPlayer player)
                || !event.getRenderer().getClass().getName().startsWith(Ysm265.PREFIX)
                || ShaderCompatibility.shadowPass()) return;
        current = null;
        if (player.isInvisible() || event.getMultiBufferSource() instanceof OutlineBufferSource) return;
        if (ModConfig.CLIENT.ysmCompatibility.get() == YsmMode.OFF) {
            STAINS.remove(player);
            return;
        }
        var state = QuicksandPhysics.state(player);
        boolean coat = coatingEnabled() && state.coatingLevel > 0 && state.coatingTicks > 50;
        if (!coat) STAINS.remove(player);
        StrugglePose.BodyPose struggle = ModConfig.CLIENT.ysmStruggleAnimation.get()
                ? StruggleClient.bodyPose(player, event.getPartialTick())
                : StrugglePose.BodyPose.ZERO;
        boolean animate = !event.isCanceled() && struggle.weight() > 1.0e-4;
        if (!coat && !animate && state.adhesiveConnections <= 0 && state.soleResidueTicks <= 0 && state.material.isEmpty()) return;
        Object model = model(player, false);
        if (model == null) return;
        boolean pushed = false;
        try {
            if (bodies == null) bodies = new Ysm265.BodyAccess();
            var body = bodies.body(model);
            if (body == null || body.mesh() == null) return;
            BODIES.put(player, true);
            if (animate) {
                PoseStack pose = event.getPoseStack();
                pose.pushPose();
                pushed = true;
                double swayBoost = struggle.pulse() > 0.01 ? 1.0 : 1.6;
                pose.translate(0.0, struggle.bodyBobY() * 1.45, 0.0);
                pose.mulPose(Axis.YP.rotation((float) (struggle.bodyYaw() * 1.15)));
                pose.mulPose(Axis.XP.rotation((float) (struggle.bodyPitch() * 1.05)));
                pose.mulPose(Axis.ZP.rotation((float) (struggle.bodyRoll() * 1.25 * swayBoost)));
            }
            current = new Capture(player, body, coat && body.texture() != null
                    ? MuddyPlayerLayer.Coating.snapshot(state) : null,
                    YsmResidue.contactDepth(state.material, state.coatingType, state.coatingLevel, state.depth),
                    event.getPartialTick(), pushed);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            if (pushed) event.getPoseStack().popPose();
            noBody = true;
            MFQM.LOGGER.warn("YSM body unavailable, using approximate feet", failure);
        }
    }

    // Observe exactly the body submit. Ignore hand, attachment, outline and shadow passes.
    public static void beforeDraw(VertexConsumer consumer, PoseStack.Pose pose, Object mesh) {
        var pass = current;
        if (pass == null || pass.seen || mesh != pass.body.mesh() || world.last() != pose) return;
        pass.seen = true;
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
        try {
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
            if (pass.pushedPose) {
                event.getPoseStack().popPose();
            }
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
            var frames = skeleton.feet(pass.body, new Matrix4f(pass.inverse).mul(pose.pose()));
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
