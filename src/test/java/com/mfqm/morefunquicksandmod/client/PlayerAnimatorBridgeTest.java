package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.client.PlayerAnimatorPlan.ActivityMode;
import com.mfqm.morefunquicksandmod.client.PlayerAnimatorPlan.ClipSpec;
import com.mfqm.morefunquicksandmod.client.PlayerAnimatorPlan.PlaybackSink;
import com.mfqm.morefunquicksandmod.client.PlayerAnimatorPlan.Session;
import com.mfqm.morefunquicksandmod.client.StrugglePose.Stage;
import com.mfqm.morefunquicksandmod.client.StrugglePose.Style;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure Java behavioral assertion suite for {@link PlayerAnimatorPlan}. */
public final class PlayerAnimatorBridgeTest {
    private static int checks;

    private static final Stage[] ACTIVE_STAGES = {
            Stage.STICKY_BOARD,
            Stage.SHALLOW,
            Stage.WAIST,
            Stage.CHEST,
            Stage.SUBMERGED,
            Stage.WEB
    };

    public static void main(String[] args) {
        testAllTwelveClipMappings();
        testAuthoredClipTickLengths();
        testMirroredSideAlternation();
        testSpeedScalingAcrossFoodLevels();
        testClipSpecEqualityAndEmptyGuards();
        testSessionEntryFromVanillaIdle();
        testSessionIdleStruggleAlternationAndStageChange();
        testSessionMissingClipFallback();
        testSessionConfigDisableForceStop();
        testSessionResourceReloadForceStop();
        testSessionExitFadeOutPreventsDoubleBlend();
        testInvalidNegativeMinValueAndOverflowTimestamps();
        testFiveArgDecideDelegatesToMovingFalse();
        testMovingIdleResponsivenessAndFatigueScaling();
        testSessionMovingIdleTransitionsAndStrugglePulseIsolation();
        testAllFiveActivityModesSpeedsFadesAndCompatibility();
        testSessionAllFiveActivityModeTransitions();
        testAllEighteenStruggleStylesTempoFadeAndParity();
        testZeroStyleInterferenceWhenNonPulsingAcrossAllActivityModes();
        System.out.println("PlayerAnimatorBridge: " + checks + " behavioral checks passed");
    }

    private static void testAllTwelveClipMappings() {
        checkEqual(PlayerAnimatorPlan.clipFor(null, false), "", "null idle clip is empty");
        checkEqual(PlayerAnimatorPlan.clipFor(null, true), "", "null struggle clip is empty");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.NONE, false), "", "NONE idle clip is empty");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.NONE, true), "", "NONE struggle clip is empty");

        checkEqual(PlayerAnimatorPlan.clipFor(Stage.STICKY_BOARD, false), "trapped_board_idle", "board idle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.SHALLOW, false), "trapped_shallow_idle", "shallow idle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.WAIST, false), "trapped_waist_idle", "waist idle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.CHEST, false), "trapped_chest_idle", "chest idle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.SUBMERGED, false), "trapped_submerged_idle", "submerged idle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.WEB, false), "trapped_web_idle", "web idle clip");

        checkEqual(PlayerAnimatorPlan.clipFor(Stage.STICKY_BOARD, true), "struggle_board", "board struggle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.SHALLOW, true), "struggle_shallow", "shallow struggle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.WAIST, true), "struggle_waist", "waist struggle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.CHEST, true), "struggle_chest", "chest struggle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.SUBMERGED, true), "struggle_submerged", "submerged struggle clip");
        checkEqual(PlayerAnimatorPlan.clipFor(Stage.WEB, true), "struggle_web", "web struggle clip");

        Set<String> allMapped = new HashSet<>();
        for (Stage stage : Stage.values()) {
            if (stage == Stage.NONE) continue;
            String idle = PlayerAnimatorPlan.clipFor(stage, false);
            String struggle = PlayerAnimatorPlan.clipFor(stage, true);
            check(!idle.isEmpty(), stage + " maps to non-empty idle clip");
            check(!struggle.isEmpty(), stage + " maps to non-empty struggle clip");
            check(allMapped.add(idle), "idle clip unique: " + idle);
            check(allMapped.add(struggle), "struggle clip unique: " + struggle);
        }
        checkEqual(allMapped.size(), 12, "exact 12 distinct clip names mapped");
        checkEqual(PlayerAnimatorPlan.ALL_CLIPS.size(), 12, "ALL_CLIPS contains all 12 clips");
        check(allMapped.containsAll(PlayerAnimatorPlan.ALL_CLIPS), "ALL_CLIPS matches clipFor mapping");
    }

    private static void testAuthoredClipTickLengths() {
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_board"), 13.0, 1.0e-9, "struggle_board ticks (0.65s)");
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_shallow"), 13.0, 1.0e-9, "struggle_shallow ticks (0.65s)");
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_waist"), 14.0, 1.0e-9, "struggle_waist ticks (0.70s)");
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_chest"), 14.0, 1.0e-9, "struggle_chest ticks (0.70s)");
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_submerged"), 13.0, 1.0e-9, "struggle_submerged ticks (0.65s)");
        checkNear(PlayerAnimatorPlan.clipTicks("struggle_web"), 12.0, 1.0e-9, "struggle_web ticks (0.60s)");

        checkNear(PlayerAnimatorPlan.clipTicks("trapped_board_idle"), 44.0, 1.0e-9, "trapped_board_idle ticks (2.2s)");
        checkNear(PlayerAnimatorPlan.clipTicks("trapped_shallow_idle"), 44.0, 1.0e-9, "trapped_shallow_idle ticks (2.2s)");
        checkNear(PlayerAnimatorPlan.clipTicks("trapped_waist_idle"), 48.0, 1.0e-9, "trapped_waist_idle ticks (2.4s)");
        checkNear(PlayerAnimatorPlan.clipTicks("trapped_chest_idle"), 36.0, 1.0e-9, "trapped_chest_idle ticks (1.8s)");
        checkNear(PlayerAnimatorPlan.clipTicks("trapped_submerged_idle"), 28.0, 1.0e-9, "trapped_submerged_idle ticks (1.4s)");
        checkNear(PlayerAnimatorPlan.clipTicks("trapped_web_idle"), 32.0, 1.0e-9, "trapped_web_idle ticks (1.6s)");

        checkNear(PlayerAnimatorPlan.clipTicks(null), 0.0, 1.0e-9, "null clipId length is 0");
        checkNear(PlayerAnimatorPlan.clipTicks(""), 0.0, 1.0e-9, "empty clipId length is 0");
        checkNear(PlayerAnimatorPlan.clipTicks("unknown_clip"), 0.0, 1.0e-9, "unknown clipId length is 0");
    }

    private static void testMirroredSideAlternation() {
        int[] sides = {0, 1, 2, 3, -1, -2, Integer.MIN_VALUE, Integer.MAX_VALUE};
        for (Stage stage : ACTIVE_STAGES) {
            for (int side : sides) {
                boolean expectedMirrored = (side & 1) != 0;
                ClipSpec pulsing = PlayerAnimatorPlan.decide(stage, 102L, 100L, side, 20);
                check(pulsing.pulsing(), stage + " side=" + side + " is pulsing");
                checkEqual(pulsing.mirrored(), expectedMirrored,
                        stage + " pulsing side=" + side + " mirrored matches parity");

                ClipSpec idle = PlayerAnimatorPlan.decide(stage, 200L, 100L, side, 20);
                check(!idle.pulsing(), stage + " side=" + side + " is idle");
                check(!idle.mirrored(), stage + " idle side=" + side + " never mirrored");
            }
        }
    }

    private static void testSpeedScalingAcrossFoodLevels() {
        for (Stage stage : ACTIVE_STAGES) {
            float prevStruggleSpeed = -1.0F;
            float prevIdleSpeed = -1.0F;
            for (int food = 0; food <= 20; food++) {
                double stamina = StrugglePose.staminaFactor(food);
                double duration = StrugglePose.struggleDuration(stamina);

                ClipSpec struggle = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, food);
                check(struggle.pulsing(), stage + " food=" + food + " pulsing");
                check(Float.isFinite(struggle.speed()), stage + " food=" + food + " struggle speed finite");
                check(struggle.speed() >= 0.55F && struggle.speed() <= 1.45F,
                        stage + " food=" + food + " struggle speed in [0.55, 1.45]: " + struggle.speed());
                double effectiveTicks = PlayerAnimatorPlan.clipTicks(struggle.clipId()) / (double) struggle.speed();
                checkNear(effectiveTicks, duration, 0.1,
                        stage + " food=" + food + " clipTicks/speed matches struggleDuration within 0.1 tick");
                check(struggle.speed() >= prevStruggleSpeed - 1.0e-6F,
                        stage + " food=" + food + " struggle speed monotonic with food");
                checkEqual(struggle.fadeTicks(), 3, stage + " struggle fadeTicks == 3");
                prevStruggleSpeed = struggle.speed();

                ClipSpec idle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food);
                check(!idle.pulsing(), stage + " food=" + food + " idle");
                check(Float.isFinite(idle.speed()), stage + " food=" + food + " idle speed finite");
                check(idle.speed() >= 0.75F && idle.speed() <= 1.05F,
                        stage + " food=" + food + " idle speed in [0.75, 1.05]: " + idle.speed());
                double expectedIdleSpeed = CompatMath.clamp(0.82 + 0.18 * stamina, 0.75, 1.05);
                checkNear(idle.speed(), expectedIdleSpeed, 1.0e-5,
                        stage + " food=" + food + " idle speed matches stamina curve");
                check(idle.speed() >= prevIdleSpeed - 1.0e-6F,
                        stage + " food=" + food + " idle speed monotonic with food");
                checkEqual(idle.fadeTicks(), 6, stage + " idle fadeTicks == 6");
                checkEqual(idle.struggleTick(), Long.MIN_VALUE, stage + " idle struggleTick == Long.MIN_VALUE");
                prevIdleSpeed = idle.speed();
            }

            // Fresh food=20 must be strictly faster than exhausted food=0 for both struggle and idle.
            ClipSpec exhaustedStruggle = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, 0);
            ClipSpec freshStruggle = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, 20);
            check(freshStruggle.speed() > exhaustedStruggle.speed() + 0.2F,
                    stage + " fresh struggle noticeably faster than exhausted");

            ClipSpec exhaustedIdle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, 0);
            ClipSpec freshIdle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, 20);
            check(freshIdle.speed() > exhaustedIdle.speed() + 0.08F,
                    stage + " exhausted idle breathing gently slower than fresh");

            // Out-of-range and extreme food levels clamp cleanly to [0, 20] bounds.
            ClipSpec underFood = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, -10);
            ClipSpec overFood = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, 50);
            ClipSpec minIntFood = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, Integer.MIN_VALUE);
            ClipSpec maxIntFood = PlayerAnimatorPlan.decide(stage, 101L, 100L, 0, Integer.MAX_VALUE);
            checkNear(underFood.speed(), exhaustedStruggle.speed(), 1.0e-6, stage + " negative food clamps to 0");
            checkNear(overFood.speed(), freshStruggle.speed(), 1.0e-6, stage + " >20 food clamps to 20");
            checkNear(minIntFood.speed(), exhaustedStruggle.speed(), 1.0e-6, stage + " Integer.MIN_VALUE food clamps to 0");
            checkNear(maxIntFood.speed(), freshStruggle.speed(), 1.0e-6, stage + " Integer.MAX_VALUE food clamps to 20");
        }
    }

    private static void testClipSpecEqualityAndEmptyGuards() {
        check(ClipSpec.NONE.isEmpty(), "ClipSpec.NONE is empty");
        checkEqual(ClipSpec.NONE.fadeTicks(), 6, "ClipSpec.NONE fadeTicks == 6");
        checkNear(ClipSpec.NONE.speed(), 1.0, 1.0e-6, "ClipSpec.NONE speed == 1.0");
        checkEqual(ClipSpec.NONE.struggleTick(), Long.MIN_VALUE, "ClipSpec.NONE struggleTick == Long.MIN_VALUE");
        check(!ClipSpec.NONE.moving(), "ClipSpec.NONE moving == false");
        check(new ClipSpec(null, false, 0L, false, 1.0F, 6).isEmpty(), "null clipId spec is empty");
        check(!new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.0F, 6).moving(),
                "6-arg ClipSpec defaults moving to false");
        check(new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.4F, 4, true).moving(),
                "7-arg ClipSpec preserves moving == true");

        // NaN, infinite, non-positive speeds and negative fadeTicks sanitize safely.
        ClipSpec nanSpeed = new ClipSpec("struggle_waist", true, 100L, false, Float.NaN, -5);
        checkNear(nanSpeed.speed(), 1.0, 1.0e-6, "NaN speed sanitizes to 1.0");
        checkEqual(nanSpeed.fadeTicks(), 0, "negative fadeTicks clamps to 0");
        checkNear(new ClipSpec("struggle_waist", true, 100L, false, Float.POSITIVE_INFINITY, 3).speed(),
                1.0, 1.0e-6, "+Infinity speed sanitizes to 1.0");
        checkNear(new ClipSpec("struggle_waist", true, 100L, false, Float.NEGATIVE_INFINITY, 3).speed(),
                1.0, 1.0e-6, "-Infinity speed sanitizes to 1.0");
        checkNear(new ClipSpec("struggle_waist", true, 100L, false, 0.0F, 3).speed(),
                1.0, 1.0e-6, "0.0 speed sanitizes to 1.0");
        checkNear(new ClipSpec("struggle_waist", true, 100L, false, -1.5F, 3).speed(),
                1.0, 1.0e-6, "negative speed sanitizes to 1.0");

        ClipSpec struggleA = new ClipSpec("struggle_waist", true, 100L, false, 1.1666666F, 3);
        ClipSpec struggleNoisySpeed = new ClipSpec("struggle_waist", true, 100L, false, 1.160F, 3);
        ClipSpec struggleMovingFlag = new ClipSpec("struggle_waist", true, 100L, false, 1.1666666F, 3, true);
        ClipSpec struggleDiffTick = new ClipSpec("struggle_waist", true, 101L, false, 1.1666666F, 3);
        ClipSpec struggleDiffSide = new ClipSpec("struggle_waist", true, 100L, true, 1.1666666F, 3);
        ClipSpec struggleDiffClip = new ClipSpec("struggle_chest", true, 100L, false, 1.1666666F, 3);

        check(!struggleA.samePlayback(null), "samePlayback(null) is false");
        check(ClipSpec.NONE.samePlayback(ClipSpec.NONE), "NONE samePlayback NONE");
        check(!ClipSpec.NONE.samePlayback(struggleA), "NONE does not match active spec");
        check(struggleA.samePlayback(struggleNoisySpeed), "pulsing samePlayback ignores tiny speed noise");
        check(struggleA.samePlayback(struggleMovingFlag), "pulsing samePlayback ignores moving flag");
        check(!struggleA.samePlayback(struggleDiffTick), "pulsing samePlayback distinguishes struggleTick");
        check(!struggleA.samePlayback(struggleDiffSide), "pulsing samePlayback distinguishes mirrored");
        check(!struggleA.samePlayback(struggleDiffClip), "pulsing samePlayback distinguishes clipId");

        ClipSpec idleA = new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.0F, 6);
        ClipSpec idleDiffMeta = new ClipSpec("trapped_waist_idle", false, 999L, true, 0.91F, 4);
        ClipSpec idleMoving = new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.4F, 4, true);
        ClipSpec idleMovingDiffMeta = new ClipSpec("trapped_waist_idle", false, 777L, true, 1.31F, 4, true);
        ClipSpec idleDiffClip = new ClipSpec("trapped_chest_idle", false, Long.MIN_VALUE, false, 1.0F, 6);
        check(idleA.samePlayback(idleDiffMeta), "idle samePlayback ignores struggleTick, mirrored, and speed drift");
        check(!idleA.samePlayback(idleMoving), "idle samePlayback distinguishes moving=false vs moving=true");
        check(!idleMoving.samePlayback(idleA), "idle samePlayback distinguishes moving=true vs moving=false");
        check(idleMoving.samePlayback(idleMovingDiffMeta),
                "moving idle samePlayback stays steady across struggleTick, mirrored, and speed drift");
        check(!idleA.samePlayback(idleDiffClip), "idle samePlayback distinguishes clipId");
        check(!idleA.samePlayback(struggleA), "idle does not match pulsing spec");
    }

    private static void testSessionEntryFromVanillaIdle() {
        MockSink sink = new MockSink();
        Session session = new Session();

        check(!session.isAnimating(sink), "fresh session is not animating");
        session.update(false, ClipSpec.NONE, sink);
        session.update(true, ClipSpec.NONE, sink);
        checkEqual(sink.played.size(), 0, "vanilla untrapped ticks do not play");
        checkEqual(sink.stops.size(), 0, "vanilla untrapped ticks do not stop");

        ClipSpec boardIdle = PlayerAnimatorPlan.decide(Stage.STICKY_BOARD, 10L, Long.MIN_VALUE, 0, 20);
        session.update(true, boardIdle, sink);
        checkEqual(sink.played.size(), 1, "entry plays once");
        checkEqual(sink.lastPlayed().clipId(), "trapped_board_idle", "entry plays trapped_board_idle");
        checkEqual(sink.lastPlayed().fadeTicks(), 6, "entry from vanilla uses fadeTicks == 6");
        check(session.isAnimating(sink), "session reports animating once layer active");

        // Subsequent identical idle ticks (even with slight hunger drop) do not re-trigger play.
        ClipSpec boardIdleSlightlyHungry = PlayerAnimatorPlan.decide(Stage.STICKY_BOARD, 11L, Long.MIN_VALUE, 0, 19);
        session.update(true, boardIdleSlightlyHungry, sink);
        checkEqual(sink.played.size(), 1, "repeated idle ticks do not restart clip");

        // If the underlying looping idle layer is cleared externally, the session self-heals on the next tick.
        sink.layerActive = false;
        session.update(true, boardIdleSlightlyHungry, sink);
        checkEqual(sink.played.size(), 2, "externally cleared looping idle self-heals");
        check(session.isAnimating(sink), "self-healed looping idle is active again");
    }

    private static void testSessionIdleStruggleAlternationAndStageChange() {
        MockSink sink = new MockSink();
        Session session = new Session();

        // 1. Enter waist idle
        ClipSpec idle1 = PlayerAnimatorPlan.decide(Stage.WAIST, 100L, Long.MIN_VALUE, 0, 20);
        session.update(true, idle1, sink);
        checkEqual(sink.played.size(), 1, "step 1: enter waist idle");
        checkEqual(sink.lastPlayed().clipId(), "trapped_waist_idle", "step 1 clip");
        checkEqual(sink.lastPlayed().fadeTicks(), 6, "step 1 fadeTicks == 6");

        // 2. First struggle pulse (right side, side=0 -> mirrored=false)
        ClipSpec rightStruggle0 = PlayerAnimatorPlan.decide(Stage.WAIST, 110L, 110L, 0, 20);
        session.update(true, rightStruggle0, sink);
        checkEqual(sink.played.size(), 2, "step 2: idle -> right struggle plays");
        checkEqual(sink.lastPlayed().clipId(), "struggle_waist", "step 2 clip");
        check(!sink.lastPlayed().mirrored(), "step 2 right side mirrored == false");
        checkEqual(sink.lastPlayed().fadeTicks(), 3, "step 2 fadeTicks == 3");

        // Mid-pulse tick with 1 food drop: must NOT replay
        ClipSpec rightStruggleMid = PlayerAnimatorPlan.decide(Stage.WAIST, 115L, 110L, 0, 19);
        session.update(true, rightStruggleMid, sink);
        checkEqual(sink.played.size(), 2, "mid-pulse tick with food jitter does not replay");

        // One-shot struggle clip that finishes slightly early does NOT restart within the same struggleTick.
        sink.layerActive = false;
        session.update(true, rightStruggleMid, sink);
        checkEqual(sink.played.size(), 2, "finished one-shot struggle does not restart for same struggleTick");
        sink.layerActive = true;

        // 3. Opposite-side struggle (left side, side=1 -> mirrored=true)
        ClipSpec leftStruggle = PlayerAnimatorPlan.decide(Stage.WAIST, 120L, 120L, 1, 19);
        session.update(true, leftStruggle, sink);
        checkEqual(sink.played.size(), 3, "step 3: opposite-side struggle plays");
        checkEqual(sink.lastPlayed().clipId(), "struggle_waist", "step 3 clip");
        check(sink.lastPlayed().mirrored(), "step 3 left side mirrored == true");
        checkEqual(sink.lastPlayed().fadeTicks(), 3, "step 3 fadeTicks == 3");

        // 4. Pulse ends -> back to waist idle
        ClipSpec idle2 = PlayerAnimatorPlan.decide(Stage.WAIST, 140L, 120L, 1, 19);
        session.update(true, idle2, sink);
        checkEqual(sink.played.size(), 4, "step 4: struggle -> idle plays");
        checkEqual(sink.lastPlayed().clipId(), "trapped_waist_idle", "step 4 clip");
        check(!sink.lastPlayed().pulsing(), "step 4 pulsing == false");
        checkEqual(sink.lastPlayed().fadeTicks(), 6, "step 4 fadeTicks == 6");

        // 5. Sink deeper -> chest idle
        ClipSpec chestIdle = PlayerAnimatorPlan.decide(Stage.CHEST, 150L, 120L, 1, 19);
        session.update(true, chestIdle, sink);
        checkEqual(sink.played.size(), 5, "step 5: waist -> chest idle plays");
        checkEqual(sink.lastPlayed().clipId(), "trapped_chest_idle", "step 5 clip");
        checkEqual(sink.stops.size(), 0, "continuous trapped transitions never call stop");
    }

    private static void testSessionMissingClipFallback() {
        // Case A: Transition from active idle to missing struggle clip must stop the active layer cleanly!
        MockSink sink = new MockSink();
        Session session = new Session();

        ClipSpec idle = PlayerAnimatorPlan.decide(Stage.WAIST, 100L, Long.MIN_VALUE, 0, 20);
        session.update(true, idle, sink);
        check(session.isAnimating(sink), "active idle animating before missing clip");

        sink.failPlayFor.add("struggle_waist");
        ClipSpec missingStruggle = PlayerAnimatorPlan.decide(Stage.WAIST, 105L, 105L, 0, 20);
        session.update(true, missingStruggle, sink);

        checkEqual(sink.stops.size(), 1, "missing clip stops previously active layer");
        checkEqual(sink.stops.get(0), 4, "missing clip fallback stops with fadeTicks == 4");
        check(session.active() == null, "missing clip clears active spec");
        check(!session.isFadingOut(), "missing clip clears fadingOut so procedural pose takes over");
        check(!session.isAnimating(sink), "missing clip yields immediately (isAnimating == false)");

        // Subsequent tick while clip is still missing must NOT spam stop again.
        session.update(true, missingStruggle, sink);
        checkEqual(sink.stops.size(), 1, "repeated missing clip does not spam stop");

        // Once clip returns, playback recovers cleanly.
        sink.failPlayFor.remove("struggle_waist");
        session.update(true, missingStruggle, sink);
        check(session.isAnimating(sink), "session recovers once clip becomes available");
        checkEqual(session.active().clipId(), "struggle_waist", "recovered clip matches desired");

        // Case B: Initial entry from vanilla with missing idle clip must NOT call stop.
        MockSink freshSink = new MockSink();
        freshSink.failPlayFor.add("trapped_web_idle");
        Session freshSession = new Session();
        ClipSpec missingIdle = PlayerAnimatorPlan.decide(Stage.WEB, 10L, Long.MIN_VALUE, 0, 20);
        freshSession.update(true, missingIdle, freshSink);
        checkEqual(freshSink.stops.size(), 0, "missing initial clip does not call stop");
        check(!freshSession.isAnimating(freshSink), "missing initial clip is not animating");
    }

    private static void testSessionConfigDisableForceStop() {
        MockSink sink = new MockSink();
        Session session = new Session();

        ClipSpec shallowIdle = PlayerAnimatorPlan.decide(Stage.SHALLOW, 50L, Long.MIN_VALUE, 0, 20);
        session.update(true, shallowIdle, sink);
        check(session.isAnimating(sink), "looping idle active before config disable");

        // Config toggled off -> forceStop must stop the looping layer so it never gets stuck!
        session.forceStop(sink, 4);
        checkEqual(sink.stops.size(), 1, "config disable invokes sink.stop");
        checkEqual(sink.stops.get(0), 4, "config disable passes fadeTicks");
        check(session.active() == null, "config disable clears active");
        check(session.isAnimating(sink), "fading out after forceStop(4) stays animating until fade completes");

        sink.advanceFade(4);
        check(!session.isAnimating(sink), "after fade completes, isAnimating flips false");
        check(!session.isFadingOut(), "fadingOut cleared after fade completes");

        // Calling forceStop again when already stopped is a no-op.
        session.forceStop(sink, 4);
        checkEqual(sink.stops.size(), 1, "redundant forceStop on stopped session is a no-op");

        // Negative fadeTicks clamped safely to 0.
        session.update(true, shallowIdle, sink);
        session.forceStop(sink, -3);
        checkEqual(sink.stops.size(), 2, "second forceStop invokes stop");
        checkEqual(sink.stops.get(1), 0, "negative fadeTicks clamped to 0");
        check(!session.isAnimating(sink), "0-tick forceStop stops immediately");
    }

    private static void testSessionResourceReloadForceStop() {
        MockSink sink = new MockSink();
        Session session = new Session();

        ClipSpec struggle = PlayerAnimatorPlan.decide(Stage.SUBMERGED, 200L, 200L, 1, 12);
        session.update(true, struggle, sink);
        check(session.isAnimating(sink), "struggle active before resource reload");

        // Resource reload clears all layers immediately with fadeTicks == 0.
        session.forceStop(sink, 0);
        checkEqual(sink.stops.size(), 1, "resource reload stops active layer");
        checkEqual(sink.stops.get(0), 0, "resource reload uses immediate 0-tick clear");
        check(session.active() == null, "resource reload clears active clip");
        check(!session.isFadingOut(), "resource reload leaves fadingOut == false");
        check(!session.isAnimating(sink), "resource reload clears isAnimating immediately");

        // Next tick after reload cleanly re-acquires the clip from PlayerAnimationRegistry.
        ClipSpec postReload = PlayerAnimatorPlan.decide(Stage.SUBMERGED, 201L, 200L, 1, 12);
        session.update(true, postReload, sink);
        checkEqual(sink.played.size(), 2, "post-reload update re-plays clip");
        check(session.isAnimating(sink), "post-reload session is animating again");
    }

    private static void testSessionExitFadeOutPreventsDoubleBlend() {
        MockSink sink = new MockSink();
        Session session = new Session();

        ClipSpec chestIdle = PlayerAnimatorPlan.decide(Stage.CHEST, 300L, Long.MIN_VALUE, 0, 20);
        session.update(true, chestIdle, sink);
        check(session.isAnimating(sink), "animating while trapped");

        // Player escapes trap -> exit fade-out begins (6 ticks).
        session.update(false, ClipSpec.NONE, sink);
        checkEqual(sink.stops.size(), 1, "exit triggers sink.stop once");
        checkEqual(sink.stops.get(0), 6, "exit fade uses 6 ticks");
        check(session.active() == null, "active cleared on exit");
        check(session.isFadingOut(), "fadingOut becomes true on exit");

        // During all 6 ticks of fade-out, isAnimating MUST remain true to block procedural double-blend.
        for (int t = 0; t < 6; t++) {
            session.update(false, ClipSpec.NONE, sink);
            check(sink.isLayerActive(), "tick " + t + " of exit fade: layer still active");
            check(session.isAnimating(sink), "tick " + t + " of exit fade: isAnimating stays true (no double-blend)");
            checkEqual(sink.stops.size(), 1, "tick " + t + " of exit fade: stop not repeated");
            sink.advanceFade(1);
        }

        // Fade finished -> layer inactive -> isAnimating flips false and clears fadingOut!
        check(!sink.isLayerActive(), "after 6 ticks layer is inactive");
        check(!session.isAnimating(sink), "once fade finishes isAnimating flips false");
        check(!session.isFadingOut(), "once fade finishes fadingOut automatically clears to false");

        // Even if another mod activates the layer later, our cleared session must NOT claim isAnimating.
        sink.layerActive = true;
        check(!session.isAnimating(sink), "unrelated external layer activity after fade does not trigger isAnimating");

        // Exit when underlying layer was already inactive must NOT enter phantom fadingOut state.
        sink.layerActive = false;
        session.update(true, chestIdle, sink);
        sink.layerActive = false;
        session.update(false, ClipSpec.NONE, sink);
        check(!session.isFadingOut(), "exit with already-inactive layer does not set phantom fadingOut");
        check(!session.isAnimating(sink), "exit with already-inactive layer reports not animating");

        // Re-entering a trap mid-fade-out cleanly resumes playback and clears fadingOut.
        sink.layerActive = false;
        session.update(true, chestIdle, sink);
        session.update(false, ClipSpec.NONE, sink);
        sink.advanceFade(2);
        check(session.isFadingOut() && session.isAnimating(sink), "mid-fade-out state active");
        ClipSpec shallowReenter = PlayerAnimatorPlan.decide(Stage.SHALLOW, 320L, Long.MIN_VALUE, 0, 20);
        session.update(true, shallowReenter, sink);
        check(!session.isFadingOut(), "re-entry mid-fade clears fadingOut");
        checkEqual(session.active().clipId(), "trapped_shallow_idle", "re-entry mid-fade activates new clip");
        check(session.isAnimating(sink), "re-entry mid-fade reports animating");
    }

    private static void testInvalidNegativeMinValueAndOverflowTimestamps() {
        // Null / NONE stage always returns ClipSpec.NONE regardless of timestamps.
        checkEqual(PlayerAnimatorPlan.decide(null, 100L, 100L, 0, 20), ClipSpec.NONE, "null stage -> NONE");
        checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 100L, 100L, 0, 20), ClipSpec.NONE, "NONE stage -> NONE");

        // Long.MIN_VALUE sentinel never pulses.
        assertIdle(PlayerAnimatorPlan.decide(Stage.WAIST, 0L, Long.MIN_VALUE, 0, 20), "trapped_waist_idle", "MIN_VALUE at now=0");
        assertIdle(PlayerAnimatorPlan.decide(Stage.WAIST, 100L, Long.MIN_VALUE, 0, 20), "trapped_waist_idle", "MIN_VALUE at now=100");
        assertIdle(PlayerAnimatorPlan.decide(Stage.WAIST, Long.MAX_VALUE, Long.MIN_VALUE, 0, 20), "trapped_waist_idle", "MIN_VALUE at now=MAX_VALUE");
        assertIdle(PlayerAnimatorPlan.decide(Stage.WAIST, Long.MIN_VALUE, Long.MIN_VALUE, 0, 20), "trapped_waist_idle", "MIN_VALUE at now=MIN_VALUE");

        // Signed-subtraction overflow hazards: (nowTick - struggleTick) would wrap negative without guards!
        assertIdle(PlayerAnimatorPlan.decide(Stage.CHEST, Long.MAX_VALUE, Long.MIN_VALUE + 1L, 0, 20),
                "trapped_chest_idle", "MAX_VALUE vs MIN_VALUE+1 must not overflow-pulse");
        assertIdle(PlayerAnimatorPlan.decide(Stage.CHEST, Long.MAX_VALUE, -5L, 1, 20),
                "trapped_chest_idle", "MAX_VALUE vs -5 must not overflow-pulse");
        assertIdle(PlayerAnimatorPlan.decide(Stage.CHEST, Long.MAX_VALUE - 10L, -100L, 0, 0),
                "trapped_chest_idle", "MAX_VALUE-10 vs -100 must not overflow-pulse");

        // Negative timestamps are invalid and must cleanly fall back to idle.
        assertIdle(PlayerAnimatorPlan.decide(Stage.WEB, -5L, -10L, 0, 20),
                "trapped_web_idle", "negative nowTick and struggleTick -> idle");
        assertIdle(PlayerAnimatorPlan.decide(Stage.WEB, 5L, -1L, 0, 20),
                "trapped_web_idle", "negative struggleTick -> idle");
        assertIdle(PlayerAnimatorPlan.decide(Stage.WEB, -1L, 0L, 0, 20),
                "trapped_web_idle", "negative nowTick -> idle");

        // Future struggleAnimationTick (clock rollback / dimension reset) must fall back to idle.
        assertIdle(PlayerAnimatorPlan.decide(Stage.SHALLOW, 99L, 100L, 0, 20),
                "trapped_shallow_idle", "future struggleTick -> idle");
        assertIdle(PlayerAnimatorPlan.decide(Stage.SHALLOW, 100L, Long.MAX_VALUE, 0, 20),
                "trapped_shallow_idle", "MAX_VALUE struggleTick at now=100 -> idle");

        // Huge valid elapsed time must fall back to idle.
        assertIdle(PlayerAnimatorPlan.decide(Stage.STICKY_BOARD, Long.MAX_VALUE, 0L, 0, 20),
                "trapped_board_idle", "elapsed == MAX_VALUE -> idle");

        // Valid boundary timestamps: tick 0 and near Long.MAX_VALUE.
        ClipSpec tickZero = PlayerAnimatorPlan.decide(Stage.STICKY_BOARD, 0L, 0L, 0, 20);
        check(tickZero.pulsing(), "tick 0 struggle pulses cleanly");
        checkEqual(tickZero.clipId(), "struggle_board", "tick 0 clipId");

        ClipSpec nearMax = PlayerAnimatorPlan.decide(Stage.SUBMERGED, Long.MAX_VALUE, Long.MAX_VALUE - 5L, 1, 20);
        check(nearMax.pulsing(), "near Long.MAX_VALUE valid delta pulses cleanly");
        check(nearMax.mirrored(), "near Long.MAX_VALUE mirrored preserved");

        // Exact pulse duration boundaries for fresh (12.0 ticks) and exhausted (15.96 ticks).
        check(PlayerAnimatorPlan.decide(Stage.WAIST, 111L, 100L, 0, 20).pulsing(), "fresh elapsed=11 still pulsing");
        check(!PlayerAnimatorPlan.decide(Stage.WAIST, 112L, 100L, 0, 20).pulsing(), "fresh elapsed=12 transitions to idle");
        check(PlayerAnimatorPlan.decide(Stage.WAIST, 115L, 100L, 0, 0).pulsing(), "exhausted elapsed=15 still pulsing");
        check(!PlayerAnimatorPlan.decide(Stage.WAIST, 116L, 100L, 0, 0).pulsing(), "exhausted elapsed=16 transitions to idle");

        // Null sink / null desired safety on Session.
        Session nullSafe = new Session();
        nullSafe.update(true, tickZero, null);
        nullSafe.update(true, null, new MockSink());
        nullSafe.forceStop(null, 6);
        check(!nullSafe.isAnimating(null), "isAnimating(null) returns false");
    }

    private static void testFiveArgDecideDelegatesToMovingFalse() {
        checkEqual(PlayerAnimatorPlan.decide(null, 100L, Long.MIN_VALUE, 0, 20),
                PlayerAnimatorPlan.decide(null, 100L, Long.MIN_VALUE, 0, 20, false),
                "5-arg decide(null) matches moving=false");
        checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 100L, Long.MIN_VALUE, 0, 20),
                PlayerAnimatorPlan.decide(Stage.NONE, 100L, Long.MIN_VALUE, 0, 20, false),
                "5-arg decide(NONE) matches moving=false");
        checkEqual(PlayerAnimatorPlan.decide(null, 100L, Long.MIN_VALUE, 0, 20, true),
                ClipSpec.NONE, "6-arg decide(null, moving=true) returns NONE");
        checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 100L, Long.MIN_VALUE, 0, 20, true),
                ClipSpec.NONE, "6-arg decide(NONE, moving=true) returns NONE");

        int[] foods = {0, 7, 14, 20};
        for (Stage stage : ACTIVE_STAGES) {
            for (int food : foods) {
                ClipSpec idle5 = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food);
                ClipSpec idle6 = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, false);
                checkEqual(idle5, idle6, stage + " food=" + food + " 5-arg idle equals 6-arg moving=false");
                check(!idle5.moving(), stage + " food=" + food + " 5-arg idle has moving == false");

                ClipSpec pulse5 = PlayerAnimatorPlan.decide(stage, 103L, 100L, 1, food);
                ClipSpec pulse6 = PlayerAnimatorPlan.decide(stage, 103L, 100L, 1, food, false);
                checkEqual(pulse5, pulse6, stage + " food=" + food + " 5-arg pulse equals 6-arg moving=false");
                check(!pulse5.moving(), stage + " food=" + food + " 5-arg pulse has moving == false");
            }
        }
    }

    private static void testMovingIdleResponsivenessAndFatigueScaling() {
        checkEqual(PlayerAnimatorPlan.MOVING_FADE_TICKS, 4, "MOVING_FADE_TICKS == 4");

        for (Stage stage : ACTIVE_STAGES) {
            float prevMovingSpeed = -1.0F;
            for (int food = 0; food <= 20; food++) {
                double stamina = StrugglePose.staminaFactor(food);
                ClipSpec calmIdle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, false);
                ClipSpec movingIdle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, true);

                check(!movingIdle.pulsing(), stage + " food=" + food + " moving idle not pulsing");
                check(movingIdle.moving(), stage + " food=" + food + " moving idle sets moving == true");
                check(!calmIdle.moving(), stage + " food=" + food + " calm idle sets moving == false");
                checkEqual(movingIdle.clipId(), calmIdle.clipId(),
                        stage + " food=" + food + " moving idle reuses exact same idle clip");
                checkEqual(movingIdle.struggleTick(), Long.MIN_VALUE,
                        stage + " food=" + food + " moving idle struggleTick == Long.MIN_VALUE");
                check(!movingIdle.mirrored(), stage + " food=" + food + " moving idle never mirrored");
                checkEqual(movingIdle.fadeTicks(), PlayerAnimatorPlan.MOVING_FADE_TICKS,
                        stage + " food=" + food + " moving idle fadeTicks == MOVING_FADE_TICKS");
                check(Float.isFinite(movingIdle.speed()), stage + " food=" + food + " moving idle speed finite");
                check(movingIdle.speed() >= 1.15F && movingIdle.speed() <= 1.42F,
                        stage + " food=" + food + " moving idle speed in [1.15, 1.42]: " + movingIdle.speed());

                double expectedMovingSpeed = CompatMath.clamp(1.24 + 0.16 * stamina, 1.15, 1.42);
                checkNear(movingIdle.speed(), expectedMovingSpeed, 1.0e-5,
                        stage + " food=" + food + " moving idle speed matches stamina curve");
                check(movingIdle.speed() > calmIdle.speed() + 0.35F,
                        stage + " food=" + food + " moving idle meaningfully brisker than calm idle");
                check(movingIdle.speed() >= prevMovingSpeed - 1.0e-6F,
                        stage + " food=" + food + " moving idle speed monotonic with food");
                prevMovingSpeed = movingIdle.speed();

                // Active struggle pulses ignore moving=true completely.
                ClipSpec struggleStill = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, false);
                ClipSpec struggleMoving = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, true);
                check(struggleMoving.pulsing(), stage + " food=" + food + " pulsing with moving=true stays pulsing");
                checkEqual(struggleMoving.fadeTicks(), PlayerAnimatorPlan.STRUGGLE_FADE_TICKS,
                        stage + " food=" + food + " pulsing keeps STRUGGLE_FADE_TICKS");
                checkNear(struggleMoving.speed(), struggleStill.speed(), 1.0e-6,
                        stage + " food=" + food + " pulsing speed ignores moving=true");
                check(struggleStill.samePlayback(struggleMoving),
                        stage + " food=" + food + " pulsing samePlayback ignores moving toggle");
                checkEqual(struggleStill, struggleMoving,
                        stage + " food=" + food + " pulsing ClipSpec unaffected by moving=true");
            }

            ClipSpec exhaustedMoving = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, 0, true);
            ClipSpec freshMoving = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, 20, true);
            check(freshMoving.speed() > exhaustedMoving.speed() + 0.08F,
                    stage + " fresh moving idle noticeably faster than exhausted moving idle");

            ClipSpec underFoodMoving = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, -10, true);
            ClipSpec overFoodMoving = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, 50, true);
            checkNear(underFoodMoving.speed(), exhaustedMoving.speed(), 1.0e-6,
                    stage + " negative food clamps moving idle speed to food=0");
            checkNear(overFoodMoving.speed(), freshMoving.speed(), 1.0e-6,
                    stage + " >20 food clamps moving idle speed to food=20");
        }
    }

    private static void testSessionMovingIdleTransitionsAndStrugglePulseIsolation() {
        MockSink sink = new MockSink();
        Session session = new Session();

        // 1. Enter trapped calm idle (moving = false)
        ClipSpec calmStart = PlayerAnimatorPlan.decide(Stage.WAIST, 100L, Long.MIN_VALUE, 0, 20, false);
        session.update(true, calmStart, sink);
        checkEqual(sink.played.size(), 1, "moving flow step 1: enter calm waist idle");
        check(!sink.lastPlayed().moving(), "moving flow step 1: moving == false");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.IDLE_FADE_TICKS,
                "moving flow step 1: calm idle fadeTicks == 6");

        // Steady calm idle with slight hunger drift must NOT restart.
        ClipSpec calmSteady = PlayerAnimatorPlan.decide(Stage.WAIST, 101L, Long.MIN_VALUE, 0, 19, false);
        session.update(true, calmSteady, sink);
        checkEqual(sink.played.size(), 1, "steady calm idle does not restart");

        // 2. Toggle moving: false -> true triggers smooth MOVING_FADE_TICKS crossfade
        ClipSpec movingStart = PlayerAnimatorPlan.decide(Stage.WAIST, 102L, Long.MIN_VALUE, 0, 19, true);
        session.update(true, movingStart, sink);
        checkEqual(sink.played.size(), 2, "moving flow step 2: false -> true triggers crossfade");
        checkEqual(sink.lastPlayed().clipId(), "trapped_waist_idle", "moving flow step 2: same waist idle clip");
        check(sink.lastPlayed().moving(), "moving flow step 2: moving == true");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.MOVING_FADE_TICKS,
                "moving flow step 2: uses MOVING_FADE_TICKS == 4");
        check(sink.lastPlayed().speed() > calmStart.speed() + 0.35F,
                "moving flow step 2: speed jumps meaningfully above calm idle");

        // Steady moving=true across ticks and food jitter must NOT restart.
        ClipSpec movingSteady1 = PlayerAnimatorPlan.decide(Stage.WAIST, 103L, Long.MIN_VALUE, 0, 19, true);
        ClipSpec movingSteady2 = PlayerAnimatorPlan.decide(Stage.WAIST, 104L, Long.MIN_VALUE, 1, 18, true);
        session.update(true, movingSteady1, sink);
        session.update(true, movingSteady2, sink);
        checkEqual(sink.played.size(), 2, "steady moving=true ticks do not restart clip");

        // External layer clear while moving=true still self-heals cleanly.
        sink.layerActive = false;
        session.update(true, movingSteady2, sink);
        checkEqual(sink.played.size(), 3, "externally cleared moving idle self-heals");
        check(sink.lastPlayed().moving(), "self-healed moving idle retains moving == true");

        // 3. Toggle moving: true -> false crossfades cleanly back to calm idle
        ClipSpec calmReturn = PlayerAnimatorPlan.decide(Stage.WAIST, 106L, Long.MIN_VALUE, 0, 18, false);
        session.update(true, calmReturn, sink);
        checkEqual(sink.played.size(), 4, "moving flow step 3: true -> false crossfades back to calm idle");
        check(!sink.lastPlayed().moving(), "moving flow step 3: moving == false");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.IDLE_FADE_TICKS,
                "moving flow step 3: calm return uses IDLE_FADE_TICKS == 6");

        // Steady calm again must NOT restart.
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 107L, Long.MIN_VALUE, 0, 18, false), sink);
        checkEqual(sink.played.size(), 4, "steady calm return does not restart");

        // 4. Active struggle pulse ignores moving toggles without restarting the pulse
        ClipSpec struggleStart = PlayerAnimatorPlan.decide(Stage.WAIST, 200L, 200L, 0, 20, false);
        session.update(true, struggleStart, sink);
        checkEqual(sink.played.size(), 5, "moving flow step 4: start struggle pulse");
        checkEqual(sink.lastPlayed().clipId(), "struggle_waist", "moving flow step 4: struggle_waist");
        check(sink.lastPlayed().pulsing(), "moving flow step 4: pulsing == true");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.STRUGGLE_FADE_TICKS,
                "moving flow step 4: struggle fadeTicks == 3");

        // Toggle moving false -> true -> false -> true mid-pulse with food jitter: ZERO restarts!
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 202L, 200L, 0, 20, true), sink);
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 204L, 200L, 0, 19, false), sink);
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 206L, 200L, 0, 19, true), sink);
        checkEqual(sink.played.size(), 5, "mid-pulse moving toggles do not restart active struggle pulse");

        // Even if the one-shot struggle clip finishes slightly early, moving toggles must not restart same struggleTick.
        sink.layerActive = false;
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 209L, 200L, 0, 19, false), sink);
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 210L, 200L, 0, 19, true), sink);
        checkEqual(sink.played.size(), 5, "finished one-shot struggle ignores moving toggles for same struggleTick");
        sink.layerActive = true;

        // 5. Pulse ends while player is still holding movement keys -> straight into moving idle
        ClipSpec postPulseMoving = PlayerAnimatorPlan.decide(Stage.WAIST, 220L, 200L, 0, 19, true);
        session.update(true, postPulseMoving, sink);
        checkEqual(sink.played.size(), 6, "moving flow step 5: pulse expiry while moving enters moving idle");
        checkEqual(sink.lastPlayed().clipId(), "trapped_waist_idle", "moving flow step 5: waist idle clip");
        check(!sink.lastPlayed().pulsing(), "moving flow step 5: pulsing == false");
        check(sink.lastPlayed().moving(), "moving flow step 5: moving == true");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.MOVING_FADE_TICKS,
                "moving flow step 5: uses MOVING_FADE_TICKS == 4");

        // 6. New struggle started while moving=true ignores releasing movement keys mid-pulse
        ClipSpec struggleWhileMoving = PlayerAnimatorPlan.decide(Stage.WAIST, 230L, 230L, 1, 19, true);
        session.update(true, struggleWhileMoving, sink);
        checkEqual(sink.played.size(), 7, "moving flow step 6: struggle started while moving plays");
        check(sink.lastPlayed().mirrored(), "moving flow step 6: left-side mirrored == true");
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 233L, 230L, 1, 19, false), sink);
        checkEqual(sink.played.size(), 7, "releasing movement keys mid-pulse does not restart struggle");

        // 7. Sinking deeper while moving=true switches clip with MOVING_FADE_TICKS
        ClipSpec deeperMoving = PlayerAnimatorPlan.decide(Stage.CHEST, 250L, 230L, 1, 19, true);
        session.update(true, deeperMoving, sink);
        checkEqual(sink.played.size(), 8, "moving flow step 7: stage change while moving plays deeper idle");
        checkEqual(sink.lastPlayed().clipId(), "trapped_chest_idle", "moving flow step 7: trapped_chest_idle");
        check(sink.lastPlayed().moving(), "moving flow step 7: deeper idle keeps moving == true");
        checkEqual(sink.lastPlayed().fadeTicks(), PlayerAnimatorPlan.MOVING_FADE_TICKS,
                "moving flow step 7: deeper moving idle uses MOVING_FADE_TICKS == 4");

        checkEqual(sink.stops.size(), 0, "continuous moving/idle/struggle transitions never call stop");
    }

    private static void testAllFiveActivityModesSpeedsFadesAndCompatibility() {
        checkEqual(ActivityMode.values().length, 5, "ActivityMode defines exact 5 modes");
        checkEqual(PlayerAnimatorPlan.SPRINTING_FADE_TICKS, 3, "SPRINTING_FADE_TICKS == 3");
        checkEqual(PlayerAnimatorPlan.CROUCHING_FADE_TICKS, 5, "CROUCHING_FADE_TICKS == 5");
        checkEqual(PlayerAnimatorPlan.RESCUE_FADE_TICKS, 3, "RESCUE_FADE_TICKS == 3");

        // Null / NONE stage always returns ClipSpec.NONE for every ActivityMode (including null).
        for (ActivityMode mode : ActivityMode.values()) {
            checkEqual(PlayerAnimatorPlan.decide(null, 100L, Long.MIN_VALUE, 0, 20, mode),
                    ClipSpec.NONE, "null stage with " + mode + " returns NONE");
            checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 100L, Long.MIN_VALUE, 0, 20, mode),
                    ClipSpec.NONE, "NONE stage with " + mode + " returns NONE");
        }
        checkEqual(PlayerAnimatorPlan.decide(Stage.WAIST, 500L, Long.MIN_VALUE, 0, 20, (ActivityMode) null),
                PlayerAnimatorPlan.decide(Stage.WAIST, 500L, Long.MIN_VALUE, 0, 20, ActivityMode.IDLE),
                "null ActivityMode defaults safely to IDLE");

        // Backward-compatible constructors preserve ActivityMode consistently.
        ClipSpec ctor6 = new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.0F, 6);
        ClipSpec ctor7False = new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.0F, 6, false);
        ClipSpec ctor7True = new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.4F, 4, true);
        checkEqual(ctor6.mode(), ActivityMode.IDLE, "6-arg ClipSpec defaults mode to IDLE");
        checkEqual(ctor7False.mode(), ActivityMode.IDLE, "7-arg moving=false ClipSpec sets mode to IDLE");
        checkEqual(ctor7True.mode(), ActivityMode.WALKING, "7-arg moving=true ClipSpec sets mode to WALKING");
        checkEqual(new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.0F, 6, false, null).mode(),
                ActivityMode.IDLE, "8-arg null mode with moving=false sanitizes to IDLE");
        checkEqual(new ClipSpec("trapped_waist_idle", false, Long.MIN_VALUE, false, 1.4F, 4, true, null).mode(),
                ActivityMode.WALKING, "8-arg null mode with moving=true sanitizes to WALKING");

        // Verify all 5 modes across all 6 active stages and all food levels 0..20.
        for (Stage stage : ACTIVE_STAGES) {
            for (int food = 0; food <= 20; food++) {
                double stamina = StrugglePose.staminaFactor(food);

                ClipSpec idle = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, ActivityMode.IDLE);
                ClipSpec walking = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, ActivityMode.WALKING);
                ClipSpec sprinting = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, ActivityMode.SPRINTING);
                ClipSpec crouching = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, ActivityMode.CROUCHING);
                ClipSpec rescue = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, ActivityMode.RESCUE);

                // Exact compatibility with 5-arg and 6-arg boolean decide.
                checkEqual(idle, PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food),
                        stage + " food=" + food + " IDLE matches 5-arg decide");
                checkEqual(idle, PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, false),
                        stage + " food=" + food + " IDLE matches boolean moving=false");
                checkEqual(walking, PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 0, food, true),
                        stage + " food=" + food + " WALKING matches boolean moving=true");

                checkEqual(idle.mode(), ActivityMode.IDLE, stage + " idle mode");
                checkEqual(walking.mode(), ActivityMode.WALKING, stage + " walking mode");
                checkEqual(sprinting.mode(), ActivityMode.SPRINTING, stage + " sprinting mode");
                checkEqual(crouching.mode(), ActivityMode.CROUCHING, stage + " crouching mode");
                checkEqual(rescue.mode(), ActivityMode.RESCUE, stage + " rescue mode");

                check(!idle.moving(), stage + " IDLE moving == false");
                check(walking.moving(), stage + " WALKING moving == true");
                check(sprinting.moving(), stage + " SPRINTING moving == true");
                check(!crouching.moving(), stage + " CROUCHING moving == false");
                check(!rescue.moving(), stage + " RESCUE moving == false");

                checkEqual(idle.fadeTicks(), 6, stage + " IDLE fade == 6");
                checkEqual(walking.fadeTicks(), 4, stage + " WALKING fade == 4");
                checkEqual(sprinting.fadeTicks(), 3, stage + " SPRINTING fade == 3");
                checkEqual(crouching.fadeTicks(), 5, stage + " CROUCHING fade == 5");
                checkEqual(rescue.fadeTicks(), 3, stage + " RESCUE fade == 3");

                checkNear(idle.speed(), CompatMath.clamp(0.82 + 0.18 * stamina, 0.75, 1.05), 1.0e-5,
                        stage + " food=" + food + " IDLE speed");
                checkNear(walking.speed(), CompatMath.clamp(1.24 + 0.16 * stamina, 1.15, 1.42), 1.0e-5,
                        stage + " food=" + food + " WALKING speed");
                check(sprinting.speed() >= 1.35F && sprinting.speed() <= 1.62F,
                        stage + " food=" + food + " SPRINTING speed in [1.35, 1.62]: " + sprinting.speed());
                checkNear(sprinting.speed(), CompatMath.clamp(1.42 + 0.18 * stamina, 1.35, 1.62), 1.0e-5,
                        stage + " food=" + food + " SPRINTING speed");
                check(crouching.speed() >= 0.68F && crouching.speed() <= 0.86F,
                        stage + " food=" + food + " CROUCHING speed in [0.68, 0.86]: " + crouching.speed());
                checkNear(crouching.speed(), CompatMath.clamp(0.72 + 0.12 * stamina, 0.68, 0.86), 1.0e-5,
                        stage + " food=" + food + " CROUCHING speed");
                checkNear(rescue.speed(), 1.22, 1.0e-5, stage + " food=" + food + " RESCUE speed == 1.22F");

                check(crouching.speed() < idle.speed() && idle.speed() < walking.speed()
                                && walking.speed() < sprinting.speed(),
                        stage + " food=" + food + " tempo ordering CROUCHING < IDLE < WALKING < SPRINTING");

                // Active struggle pulses stay isolated from every ActivityMode.
                ClipSpec basePulse = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, ActivityMode.IDLE);
                for (ActivityMode mode : ActivityMode.values()) {
                    ClipSpec modePulse = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, mode);
                    checkEqual(modePulse, basePulse, stage + " food=" + food + " active pulse unaffected by " + mode);
                }
            }
        }
    }

    private static void testSessionAllFiveActivityModeTransitions() {
        MockSink sink = new MockSink();
        Session session = new Session();

        // IDLE -> WALKING -> SPRINTING -> CROUCHING -> RESCUE -> IDLE (each distinct mode crossfades once).
        ActivityMode[] sequence = {
                ActivityMode.IDLE,
                ActivityMode.WALKING,
                ActivityMode.SPRINTING,
                ActivityMode.CROUCHING,
                ActivityMode.RESCUE,
                ActivityMode.IDLE
        };
        int[] expectedFades = {6, 4, 3, 5, 3, 6};

        for (int i = 0; i < sequence.length; i++) {
            ActivityMode mode = sequence[i];
            long tick = 300L + i * 10L;
            ClipSpec desired = PlayerAnimatorPlan.decide(Stage.CHEST, tick, Long.MIN_VALUE, 0, 20, mode);
            session.update(true, desired, sink);
            checkEqual(sink.played.size(), i + 1, "transition " + i + " to " + mode + " triggers crossfade");
            checkEqual(sink.lastPlayed().mode(), mode, "transition " + i + " records mode " + mode);
            checkEqual(sink.lastPlayed().fadeTicks(), expectedFades[i],
                    "transition " + i + " to " + mode + " uses fadeTicks == " + expectedFades[i]);

            // Repeated tick in same mode with minor hunger drift must NOT restart playback.
            ClipSpec steady = PlayerAnimatorPlan.decide(Stage.CHEST, tick + 1L, Long.MIN_VALUE, 1, 19, mode);
            session.update(true, steady, sink);
            checkEqual(sink.played.size(), i + 1, "steady " + mode + " with hunger drift does not restart");
        }

        // Active struggle pulse ignores every ActivityMode toggle mid-pulse, then lands in SPRINTING on expiry.
        ClipSpec pulseStart = PlayerAnimatorPlan.decide(Stage.CHEST, 500L, 500L, 0, 20, ActivityMode.IDLE);
        session.update(true, pulseStart, sink);
        int countAtPulse = sink.played.size();
        for (ActivityMode mode : ActivityMode.values()) {
            session.update(true, PlayerAnimatorPlan.decide(Stage.CHEST, 503L, 500L, 0, 19, mode), sink);
        }
        checkEqual(sink.played.size(), countAtPulse, "mid-pulse ActivityMode changes never restart active struggle");

        ClipSpec postPulseSprint = PlayerAnimatorPlan.decide(Stage.CHEST, 520L, 500L, 0, 19, ActivityMode.SPRINTING);
        session.update(true, postPulseSprint, sink);
        checkEqual(sink.played.size(), countAtPulse + 1, "pulse expiry into SPRINTING crossfades cleanly");
        checkEqual(sink.lastPlayed().mode(), ActivityMode.SPRINTING, "post-pulse mode is SPRINTING");
        checkEqual(sink.lastPlayed().fadeTicks(), 3, "post-pulse SPRINTING uses fadeTicks == 3");
        checkEqual(sink.stops.size(), 0, "continuous multi-mode transitions never call stop");
    }

    private static void testAllEighteenStruggleStylesTempoFadeAndParity() {
        checkEqual(Style.values().length, 18, "StrugglePose.Style defines exact 18 styles");

        Style[] orderedStyles = {
                Style.EXHAUSTED_SLUMP_PULL,
                Style.BACK_ARCH_THRUST,
                Style.BREASTSTROKE_SWEEP,
                Style.HEEL_DRAG_PULL,
                Style.SHOULDER_SHOVE_ROLL,
                Style.BOTH_ARMS_HEAVE,
                Style.CROUCH_SPRING_SURGE,
                Style.LATERAL_PRY,
                Style.CROSS_REACH_LUNGE,
                Style.KNEE_YANK,
                Style.TORSO_WRENCH,
                Style.SURFACE_CLAW,
                Style.HIGH_FLAIL_REACH,
                Style.SILK_RIP_SHRED,
                Style.DOUBLE_JERK,
                Style.DESPERATE_CLIMB_SCRAMBLE,
                Style.FRANTIC_THRASH,
                Style.TRIPLE_STUTTER_TUG
        };
        float[] expectedMultipliers = {
                0.78F, 0.88F, 0.90F, 0.92F, 0.92F, 0.94F, 0.94F, 0.96F, 0.96F,
                1.00F, 1.10F, 1.14F, 1.18F, 1.20F, 1.24F, 1.28F, 1.32F, 1.32F
        };
        int[] expectedFades = {
                4, 4, 4, 3, 3, 3, 3, 3, 3,
                3, 3, 3, 2, 2, 2, 2, 2, 2
        };

        Set<Style> covered = new HashSet<>();
        int nonBaselineMultipliers = 0;
        for (int i = 0; i < orderedStyles.length; i++) {
            Style style = orderedStyles[i];
            check(covered.add(style), "orderedStyles unique: " + style);
            float mult = PlayerAnimatorPlan.styleSpeedMultiplier(style);
            int fade = PlayerAnimatorPlan.styleFadeTicks(style);
            check(Float.isFinite(mult) && mult >= 0.75F && mult <= 1.40F,
                    style + " multiplier finite and in [0.75, 1.40]: " + mult);
            check(fade >= 2 && fade <= 5, style + " fadeTicks in [2, 5]: " + fade);
            checkNear(mult, expectedMultipliers[i], 1.0e-6, style + " multiplier matches spec");
            checkEqual(fade, expectedFades[i], style + " fadeTicks matches spec");
            if (Math.abs(mult - 1.00F) > 1.0e-6F) {
                nonBaselineMultipliers++;
            }
            // Null/NONE stage always returns ClipSpec.NONE regardless of style.
            checkEqual(PlayerAnimatorPlan.decide(null, 102L, 100L, 0, 20, ActivityMode.IDLE, style),
                    ClipSpec.NONE, "null stage with " + style + " returns NONE");
            checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 102L, 100L, 0, 20, ActivityMode.IDLE, style),
                    ClipSpec.NONE, "NONE stage with " + style + " returns NONE");
        }
        checkEqual(covered.size(), Style.values().length, "orderedStyles covers all 18 StrugglePose.Style values");
        check(covered.containsAll(List.of(Style.values())), "orderedStyles contains every StrugglePose.Style enum constant");
        checkEqual(nonBaselineMultipliers, 17, "17 of 18 styles carry explicit non-1.00F speed calibrations");
        checkNear(PlayerAnimatorPlan.styleSpeedMultiplier(null), 1.00F, 1.0e-6, "null style multiplier defaults to KNEE_YANK");
        checkEqual(PlayerAnimatorPlan.styleFadeTicks(null), PlayerAnimatorPlan.STRUGGLE_FADE_TICKS,
                "null style fadeTicks defaults to STRUGGLE_FADE_TICKS");
        checkEqual(PlayerAnimatorPlan.decide(null, 102L, 100L, 0, 20, ActivityMode.IDLE, null),
                ClipSpec.NONE, "null stage with null style returns NONE");
        checkEqual(PlayerAnimatorPlan.decide(Stage.NONE, 102L, 100L, 0, 20, ActivityMode.IDLE, null),
                ClipSpec.NONE, "NONE stage with null style returns NONE");

        // Explicit tempo hierarchy: urgent/frantic styles faster than KNEE_YANK; heavy/sweeping styles slower than KNEE_YANK.
        float kneeMult = PlayerAnimatorPlan.styleSpeedMultiplier(Style.KNEE_YANK);
        int kneeFade = PlayerAnimatorPlan.styleFadeTicks(Style.KNEE_YANK);
        Style[] fasterThanKnee = {
                Style.TRIPLE_STUTTER_TUG,
                Style.DESPERATE_CLIMB_SCRAMBLE,
                Style.FRANTIC_THRASH,
                Style.HIGH_FLAIL_REACH,
                Style.DOUBLE_JERK,
                Style.SILK_RIP_SHRED,
                Style.SURFACE_CLAW,
                Style.TORSO_WRENCH
        };
        Style[] slowerThanKnee = {
                Style.EXHAUSTED_SLUMP_PULL,
                Style.BACK_ARCH_THRUST,
                Style.BREASTSTROKE_SWEEP,
                Style.HEEL_DRAG_PULL,
                Style.SHOULDER_SHOVE_ROLL,
                Style.BOTH_ARMS_HEAVE,
                Style.CROUCH_SPRING_SURGE,
                Style.LATERAL_PRY,
                Style.CROSS_REACH_LUNGE
        };
        for (Style style : fasterThanKnee) {
            check(PlayerAnimatorPlan.styleSpeedMultiplier(style) > kneeMult,
                    style + " multiplier strictly faster than KNEE_YANK");
        }
        for (Style style : slowerThanKnee) {
            check(PlayerAnimatorPlan.styleSpeedMultiplier(style) < kneeMult,
                    style + " multiplier strictly heavier/slower than KNEE_YANK");
        }
        check(PlayerAnimatorPlan.styleSpeedMultiplier(Style.EXHAUSTED_SLUMP_PULL)
                        < PlayerAnimatorPlan.styleSpeedMultiplier(Style.BACK_ARCH_THRUST)
                        && PlayerAnimatorPlan.styleSpeedMultiplier(Style.BACK_ARCH_THRUST)
                        < PlayerAnimatorPlan.styleSpeedMultiplier(Style.BREASTSTROKE_SWEEP)
                        && PlayerAnimatorPlan.styleSpeedMultiplier(Style.BREASTSTROKE_SWEEP) < kneeMult
                        && kneeMult < PlayerAnimatorPlan.styleSpeedMultiplier(Style.HIGH_FLAIL_REACH)
                        && PlayerAnimatorPlan.styleSpeedMultiplier(Style.HIGH_FLAIL_REACH)
                        < PlayerAnimatorPlan.styleSpeedMultiplier(Style.DESPERATE_CLIMB_SCRAMBLE)
                        && PlayerAnimatorPlan.styleSpeedMultiplier(Style.DESPERATE_CLIMB_SCRAMBLE)
                        < PlayerAnimatorPlan.styleSpeedMultiplier(Style.TRIPLE_STUTTER_TUG),
                "calibrated speed spine EXHAUSTED_SLUMP_PULL < BACK_ARCH_THRUST < BREASTSTROKE_SWEEP < KNEE_YANK < HIGH_FLAIL_REACH < DESPERATE_CLIMB_SCRAMBLE < TRIPLE_STUTTER_TUG");

        // Explicit fade hierarchy: snappy 2-tick fades for frantic/staccato, 4-tick smooth fades for heavy/sweeping.
        Style[] snappyFadeStyles = {
                Style.FRANTIC_THRASH,
                Style.TRIPLE_STUTTER_TUG,
                Style.DESPERATE_CLIMB_SCRAMBLE,
                Style.DOUBLE_JERK,
                Style.SILK_RIP_SHRED,
                Style.HIGH_FLAIL_REACH
        };
        Style[] smoothFadeStyles = {
                Style.EXHAUSTED_SLUMP_PULL,
                Style.BACK_ARCH_THRUST,
                Style.BREASTSTROKE_SWEEP
        };
        Style[] standardFadeStyles = {
                Style.KNEE_YANK,
                Style.SURFACE_CLAW,
                Style.TORSO_WRENCH,
                Style.LATERAL_PRY,
                Style.CROSS_REACH_LUNGE,
                Style.BOTH_ARMS_HEAVE,
                Style.CROUCH_SPRING_SURGE,
                Style.HEEL_DRAG_PULL,
                Style.SHOULDER_SHOVE_ROLL
        };
        for (Style style : snappyFadeStyles) {
            check(PlayerAnimatorPlan.styleFadeTicks(style) < kneeFade,
                    style + " uses snappier fadeTicks than KNEE_YANK");
            checkEqual(PlayerAnimatorPlan.styleFadeTicks(style), 2, style + " fadeTicks == 2");
        }
        for (Style style : smoothFadeStyles) {
            check(PlayerAnimatorPlan.styleFadeTicks(style) > kneeFade,
                    style + " uses smoother fadeTicks than KNEE_YANK");
            checkEqual(PlayerAnimatorPlan.styleFadeTicks(style), 4, style + " fadeTicks == 4");
        }
        for (Style style : standardFadeStyles) {
            checkEqual(PlayerAnimatorPlan.styleFadeTicks(style), PlayerAnimatorPlan.STRUGGLE_FADE_TICKS,
                    style + " uses standard STRUGGLE_FADE_TICKS == 3");
        }

        for (Stage stage : ACTIVE_STAGES) {
            for (int food = 0; food <= 20; food++) {
                ClipSpec base5 = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food);
                ClipSpec base6Bool = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, true);
                ClipSpec base6Mode = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, ActivityMode.WALKING);
                ClipSpec knee7 = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, ActivityMode.WALKING, Style.KNEE_YANK);
                ClipSpec null7 = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, ActivityMode.WALKING, null);

                // Exact baseline parity with 5-arg, 6-arg boolean, and 6-arg ActivityMode decide, plus null -> KNEE_YANK.
                checkEqual(knee7, base6Mode, stage + " food=" + food + " KNEE_YANK matches 6-arg ActivityMode decide");
                checkEqual(knee7, base6Bool, stage + " food=" + food + " KNEE_YANK matches 6-arg boolean decide");
                checkEqual(knee7, base5, stage + " food=" + food + " KNEE_YANK matches 5-arg decide");
                checkEqual(null7, knee7, stage + " food=" + food + " null style defaults cleanly to KNEE_YANK");

                double stamina = StrugglePose.staminaFactor(food);
                double duration = StrugglePose.struggleDuration(stamina);
                double baseSpeed = CompatMath.clamp(PlayerAnimatorPlan.clipTicks(base6Mode.clipId()) / duration, 0.55, 1.45);

                float prevSpeed = -1.0F;
                ClipSpec prevSpec = null;
                for (int i = 0; i < orderedStyles.length; i++) {
                    Style style = orderedStyles[i];
                    ClipSpec styled = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, food, ActivityMode.SPRINTING, style);
                    check(styled.pulsing(), stage + " food=" + food + " " + style + " is pulsing");
                    checkEqual(styled.clipId(), base6Mode.clipId(), stage + " food=" + food + " " + style + " clipId preserved");
                    checkEqual(styled.struggleTick(), 100L, stage + " food=" + food + " " + style + " struggleTick preserved");
                    check(styled.mirrored(), stage + " food=" + food + " " + style + " mirrored preserved");
                    check(!styled.moving(), stage + " food=" + food + " " + style + " pulsing moving == false");
                    checkEqual(styled.mode(), ActivityMode.IDLE, stage + " food=" + food + " " + style + " pulsing mode == IDLE");
                    check(Float.isFinite(styled.speed()), stage + " food=" + food + " " + style + " speed finite");
                    check(styled.speed() >= 0.55F && styled.speed() <= 1.85F,
                            stage + " food=" + food + " " + style + " speed in [0.55, 1.85]: " + styled.speed());
                    float expectedSpeed = CompatMath.clamp((float) (baseSpeed * expectedMultipliers[i]), 0.55F, 1.85F);
                    checkNear(styled.speed(), expectedSpeed, 1.0e-5,
                            stage + " food=" + food + " " + style + " exact modulated speed");
                    checkEqual(styled.fadeTicks(), expectedFades[i],
                            stage + " food=" + food + " " + style + " fadeTicks == " + expectedFades[i]);
                    // samePlayback stays stable on same struggleTick/mirrored regardless of style or ActivityMode.
                    check(styled.samePlayback(knee7),
                            stage + " food=" + food + " " + style + " samePlayback matches KNEE_YANK on same impulse");
                    if (i > 0) {
                        check(styled.samePlayback(prevSpec),
                                stage + " food=" + food + " " + style + " samePlayback matches prior style on same impulse");
                        if (expectedMultipliers[i] > expectedMultipliers[i - 1]) {
                            check(styled.speed() > prevSpeed,
                                    stage + " food=" + food + " strict speed ordering " + orderedStyles[i - 1] + " < " + style);
                        } else {
                            checkNear(styled.speed(), prevSpeed, 1.0e-6,
                                    stage + " food=" + food + " tied multiplier speed parity " + orderedStyles[i - 1] + " == " + style);
                        }
                    }
                    prevSpeed = styled.speed();
                    prevSpec = styled;
                }
            }

            // Stamina extremes & out-of-range food values remain finite, monotonic, and clamped cleanly in [0.55F, 1.85F] across all 18 styles.
            for (Style style : Style.values()) {
                ClipSpec minInt = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, Integer.MIN_VALUE, ActivityMode.IDLE, style);
                ClipSpec negFood = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, -10, ActivityMode.IDLE, style);
                ClipSpec zero = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, 0, ActivityMode.IDLE, style);
                ClipSpec full = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, 20, ActivityMode.IDLE, style);
                ClipSpec overFood = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, 50, ActivityMode.IDLE, style);
                ClipSpec maxInt = PlayerAnimatorPlan.decide(stage, 102L, 100L, 0, Integer.MAX_VALUE, ActivityMode.IDLE, style);
                check(Float.isFinite(zero.speed()) && zero.speed() >= 0.55F && zero.speed() <= 1.85F,
                        stage + " " + style + " stamina=0.45 speed finite & bounded");
                check(Float.isFinite(full.speed()) && full.speed() >= 0.55F && full.speed() <= 1.85F,
                        stage + " " + style + " stamina=1.00 speed finite & bounded");
                check(full.speed() > zero.speed() + 0.15F,
                        stage + " " + style + " fresh stamina=1.0 noticeably faster than exhausted stamina=0.45");
                checkEqual(minInt, zero, stage + " " + style + " MIN_VALUE food clamps to 0");
                checkEqual(negFood, zero, stage + " " + style + " negative food clamps to 0");
                checkEqual(overFood, full, stage + " " + style + " >20 food clamps to 20");
                checkEqual(maxInt, full, stage + " " + style + " MAX_VALUE food clamps to 20");

                // samePlayback stability across stamina extremes vs distinct impulse tick / mirrored side.
                check(zero.samePlayback(full), stage + " " + style + " samePlayback steady across stamina extremes");
                ClipSpec nextTick = PlayerAnimatorPlan.decide(stage, 103L, 101L, 0, 20, ActivityMode.IDLE, style);
                ClipSpec otherSide = PlayerAnimatorPlan.decide(stage, 102L, 100L, 1, 20, ActivityMode.IDLE, style);
                check(!full.samePlayback(nextTick), stage + " " + style + " samePlayback distinguishes struggleTick");
                check(!full.samePlayback(otherSide), stage + " " + style + " samePlayback distinguishes mirrored side");
            }
        }

        // Session check: consecutive struggle impulses across legacy and new styles apply distinct speeds & fades without mid-pulse restarts.
        MockSink sink = new MockSink();
        Session session = new Session();
        ClipSpec slump = PlayerAnimatorPlan.decide(Stage.WAIST, 100L, 100L, 0, 8, ActivityMode.IDLE, Style.EXHAUSTED_SLUMP_PULL);
        session.update(true, slump, sink);
        checkEqual(sink.played.size(), 1, "styled session: EXHAUSTED_SLUMP_PULL plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 4, "styled session: EXHAUSTED_SLUMP_PULL uses fadeTicks == 4");

        // Mid-pulse tick on the same struggleTick does not restart playback even if style or ActivityMode shifts.
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 104L, 100L, 0, 8, ActivityMode.WALKING, Style.EXHAUSTED_SLUMP_PULL), sink);
        session.update(true, PlayerAnimatorPlan.decide(Stage.WAIST, 105L, 100L, 0, 8, ActivityMode.SPRINTING, Style.TRIPLE_STUTTER_TUG), sink);
        checkEqual(sink.played.size(), 1, "styled session: mid-pulse ticks do not restart regardless of style/mode jitter");

        ClipSpec backArch = PlayerAnimatorPlan.decide(Stage.WAIST, 120L, 120L, 1, 14, ActivityMode.IDLE, Style.BACK_ARCH_THRUST);
        session.update(true, backArch, sink);
        checkEqual(sink.played.size(), 2, "styled session: BACK_ARCH_THRUST plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 4, "styled session: BACK_ARCH_THRUST uses fadeTicks == 4");

        ClipSpec sweep = PlayerAnimatorPlan.decide(Stage.WAIST, 140L, 140L, 0, 16, ActivityMode.WALKING, Style.BREASTSTROKE_SWEEP);
        session.update(true, sweep, sink);
        checkEqual(sink.played.size(), 3, "styled session: BREASTSTROKE_SWEEP plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 4, "styled session: BREASTSTROKE_SWEEP uses fadeTicks == 4");

        ClipSpec shove = PlayerAnimatorPlan.decide(Stage.WAIST, 160L, 160L, 1, 16, ActivityMode.WALKING, Style.SHOULDER_SHOVE_ROLL);
        session.update(true, shove, sink);
        checkEqual(sink.played.size(), 4, "styled session: SHOULDER_SHOVE_ROLL plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 3, "styled session: SHOULDER_SHOVE_ROLL uses fadeTicks == 3");

        ClipSpec flail = PlayerAnimatorPlan.decide(Stage.WAIST, 180L, 180L, 0, 20, ActivityMode.SPRINTING, Style.HIGH_FLAIL_REACH);
        session.update(true, flail, sink);
        checkEqual(sink.played.size(), 5, "styled session: HIGH_FLAIL_REACH plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 2, "styled session: HIGH_FLAIL_REACH uses fadeTicks == 2");

        ClipSpec scramble = PlayerAnimatorPlan.decide(Stage.WAIST, 200L, 200L, 1, 20, ActivityMode.SPRINTING, Style.DESPERATE_CLIMB_SCRAMBLE);
        session.update(true, scramble, sink);
        checkEqual(sink.played.size(), 6, "styled session: DESPERATE_CLIMB_SCRAMBLE plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 2, "styled session: DESPERATE_CLIMB_SCRAMBLE uses fadeTicks == 2");

        ClipSpec stutter = PlayerAnimatorPlan.decide(Stage.WAIST, 220L, 220L, 0, 20, ActivityMode.SPRINTING, Style.TRIPLE_STUTTER_TUG);
        session.update(true, stutter, sink);
        checkEqual(sink.played.size(), 7, "styled session: TRIPLE_STUTTER_TUG plays");
        checkEqual(sink.lastPlayed().fadeTicks(), 2, "styled session: TRIPLE_STUTTER_TUG uses fadeTicks == 2");
        check(stutter.speed() > scramble.speed() && scramble.speed() > flail.speed()
                        && flail.speed() > shove.speed() && shove.speed() > sweep.speed()
                        && sweep.speed() > backArch.speed() && backArch.speed() > slump.speed(),
                "styled session: consecutive new/legacy styles follow expected speed hierarchy");
        check(stutter.speed() > slump.speed() + 0.5F,
                "styled session: TRIPLE_STUTTER_TUG markedly faster than EXHAUSTED_SLUMP_PULL");
        checkEqual(sink.stops.size(), 0, "styled session: continuous struggle style transitions never call stop");
    }

    private static void testZeroStyleInterferenceWhenNonPulsingAcrossAllActivityModes() {
        ActivityMode[] modes = {
                ActivityMode.IDLE,
                ActivityMode.WALKING,
                ActivityMode.SPRINTING,
                ActivityMode.CROUCHING,
                ActivityMode.RESCUE,
                null
        };
        int[] foods = {0, 6, 13, 20};
        for (Stage stage : ACTIVE_STAGES) {
            for (ActivityMode mode : modes) {
                for (int food : foods) {
                    ClipSpec baseFresh = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, mode);
                    ClipSpec basePostPulse = PlayerAnimatorPlan.decide(stage, 500L, 100L, 1, food, mode);
                    check(!baseFresh.pulsing(), stage + " " + mode + " food=" + food + " fresh idle not pulsing");
                    checkEqual(basePostPulse, baseFresh, stage + " " + mode + " food=" + food + " post-pulse idle equals fresh idle");

                    // null style produces zero change.
                    checkEqual(PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, mode, null),
                            baseFresh, stage + " " + mode + " food=" + food + " null style has zero effect when non-pulsing");
                    checkEqual(PlayerAnimatorPlan.decide(stage, 500L, 100L, 1, food, mode, null),
                            basePostPulse, stage + " " + mode + " food=" + food + " null style post-pulse zero effect");

                    // Every one of the 18 styles produces zero change to speed, fadeTicks, clipId, mode, or moving.
                    for (Style style : Style.values()) {
                        ClipSpec styledFresh = PlayerAnimatorPlan.decide(stage, 500L, Long.MIN_VALUE, 1, food, mode, style);
                        ClipSpec styledPost = PlayerAnimatorPlan.decide(stage, 500L, 100L, 1, food, mode, style);
                        checkEqual(styledFresh, baseFresh,
                                stage + " " + mode + " food=" + food + " " + style + " has zero effect on fresh non-pulsing clip");
                        checkEqual(styledPost, basePostPulse,
                                stage + " " + mode + " food=" + food + " " + style + " has zero effect on post-pulse non-pulsing clip");
                    }
                }
            }
        }
    }

    private static void assertIdle(ClipSpec spec, String expectedClip, String context) {
        check(!spec.pulsing(), context + ": pulsing must be false");
        checkEqual(spec.clipId(), expectedClip, context + ": clipId");
        checkEqual(spec.struggleTick(), Long.MIN_VALUE, context + ": struggleTick == Long.MIN_VALUE");
        check(!spec.mirrored(), context + ": mirrored == false");
        check(!spec.moving(), context + ": moving == false");
        checkEqual(spec.fadeTicks(), 6, context + ": fadeTicks == 6");
    }

    private static final class MockSink implements PlaybackSink {
        final List<ClipSpec> played = new ArrayList<>();
        final List<Integer> stops = new ArrayList<>();
        final Set<String> failPlayFor = new HashSet<>();
        boolean layerActive;
        int remainingFadeTicks;

        @Override
        public boolean play(ClipSpec spec) {
            if (failPlayFor.contains(spec.clipId())) {
                return false;
            }
            played.add(spec);
            layerActive = true;
            remainingFadeTicks = 0;
            return true;
        }

        @Override
        public void stop(int fadeTicks) {
            stops.add(fadeTicks);
            if (fadeTicks <= 0) {
                layerActive = false;
                remainingFadeTicks = 0;
            } else if (layerActive) {
                remainingFadeTicks = fadeTicks;
            }
        }

        @Override
        public boolean isLayerActive() {
            return layerActive;
        }

        void advanceFade(int ticks) {
            if (remainingFadeTicks > 0) {
                remainingFadeTicks -= ticks;
                if (remainingFadeTicks <= 0) {
                    remainingFadeTicks = 0;
                    layerActive = false;
                }
            }
        }

        ClipSpec lastPlayed() {
            return played.get(played.size() - 1);
        }
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Check failed: " + message);
        }
    }

    private static void checkEqual(Object actual, Object expected, String message) {
        checks++;
        if (!java.util.Objects.equals(actual, expected)) {
            throw new AssertionError(message + " (expected=" + expected + ", actual=" + actual + ")");
        }
    }

    private static void checkNear(double actual, double expected, double tol, String message) {
        checks++;
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > tol) {
            throw new AssertionError(message + " (expected=" + expected + " +/- " + tol + ", actual=" + actual + ")");
        }
    }
}
