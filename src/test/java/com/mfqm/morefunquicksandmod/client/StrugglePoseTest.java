package com.mfqm.morefunquicksandmod.client;

public final class StrugglePoseTest {
    private static int checks;

    private record Vec3(double x, double y, double z) {}

    private static void require(boolean condition, String reason) {
        checks++;
        if (!condition) throw new AssertionError(reason);
    }

    /**
     * Exact Minecraft {@code ModelPart.translateAndRotate} forward kinematics:
     * {@code R_z(zRot) * R_y(yRot) * R_x(xRot) * (0, +length, 0)} translated by shoulder/hip pivot X.
     */
    private static Vec3 limbTip(double pivotX, double length, double xRot, double yRot, double zRot) {
        double cx = Math.cos(xRot), sx = Math.sin(xRot);
        double cy = Math.cos(yRot), sy = Math.sin(yRot);
        double cz = Math.cos(zRot), sz = Math.sin(zRot);

        // v1 = R_x(xRot) * (0, L, 0)
        double y1 = length * cx;
        double z1 = length * sx;

        // v2 = R_y(yRot) * v1
        double x2 = z1 * sy;
        double y2 = y1;
        double z2 = z1 * cy;

        // v3 = R_z(zRot) * v2
        double x3 = x2 * cz - y2 * sz;
        double y3 = x2 * sz + y2 * cz;
        double z3 = z2;

        return new Vec3(pivotX + x3, y3, z3);
    }

    private static void requireFinitePose(StrugglePose.BodyPose pose, String context) {
        require(pose != null && pose.stage() != null, context + ": non-null pose/stage");
        double[] values = {
                pose.weight(), pose.pulse(),
                pose.headPitch(), pose.headYaw(), pose.headRoll(),
                pose.bodyPitch(), pose.bodyYaw(), pose.bodyRoll(), pose.bodyBobY(),
                pose.rightArmPitch(), pose.rightArmYaw(), pose.rightArmRoll(),
                pose.leftArmPitch(), pose.leftArmYaw(), pose.leftArmRoll(),
                pose.rightLegPitch(), pose.rightLegRoll(),
                pose.leftLegPitch(), pose.leftLegRoll(),
                pose.rightLegLift(), pose.leftLegLift(),
                pose.cameraPitch(), pose.cameraRoll()
        };
        for (int i = 0; i < values.length; i++) {
            require(Double.isFinite(values[i]), context + ": field[" + i + "] not finite (" + values[i] + ")");
        }
    }

    private static double maxPoseDelta(StrugglePose.BodyPose a, StrugglePose.BodyPose b) {
        double[] da = {
                a.headPitch(), a.headYaw(), a.headRoll(),
                a.bodyPitch(), a.bodyYaw(), a.bodyRoll(), a.bodyBobY(),
                a.rightArmPitch(), a.rightArmYaw(), a.rightArmRoll(),
                a.leftArmPitch(), a.leftArmYaw(), a.leftArmRoll(),
                a.rightLegPitch(), a.rightLegRoll(),
                a.leftLegPitch(), a.leftLegRoll(),
                a.rightLegLift(), a.leftLegLift(),
                a.cameraPitch(), a.cameraRoll()
        };
        double[] db = {
                b.headPitch(), b.headYaw(), b.headRoll(),
                b.bodyPitch(), b.bodyYaw(), b.bodyRoll(), b.bodyBobY(),
                b.rightArmPitch(), b.rightArmYaw(), b.rightArmRoll(),
                b.leftArmPitch(), b.leftArmYaw(), b.leftArmRoll(),
                b.rightLegPitch(), b.rightLegRoll(),
                b.leftLegPitch(), b.leftLegRoll(),
                b.rightLegLift(), b.leftLegLift(),
                b.cameraPitch(), b.cameraRoll()
        };
        double max = 0.0;
        for (int i = 0; i < da.length; i++) {
            max = Math.max(max, Math.abs(da[i] - db[i]));
        }
        return max;
    }

    public static void main(String[] args) {
        // Legacy sample / walking / foot / width checks (preserved intact)
        require(StrugglePose.sample(-1, .1, 0).amplitude() == 0, "negative time is inactive");
        require(StrugglePose.sample(12, .1, 0).amplitude() == 0, "completed action is inactive");
        require(StrugglePose.sample(Double.NaN, 1, 0).amplitude() == 0, "invalid time is inactive");
        var shallow = StrugglePose.sample(6, .1, 0);
        require(shallow.rightLeg() < -.8 && shallow.leftLeg() == 0, "shallow action pulls one foot up");
        var other = StrugglePose.sample(6, .1, 1);
        require(other.leftLeg() == shallow.rightLeg() && other.rightLeg() == 0, "alternating foot mirrors action");
        var deep = StrugglePose.sample(6, 1.5, 0);
        require(Math.abs(deep.bodyYaw()) > .2 && deep.armPitch() < -.8, "deep action twists and braces");
        require(Math.abs(deep.rightLeg()) < Math.abs(shallow.rightLeg()), "deep action reduces foot lift");
        for (int i = 0; i <= 120; i++) {
            var pose = StrugglePose.sample(i / 10., .5, 0);
            require(Double.isFinite(pose.cameraPitch()) && Math.abs(pose.cameraPitch()) <= .45, "camera remains subtle and finite");
            var right = StrugglePose.foot(pose, 0, 0, .6);
            var left = StrugglePose.foot(pose, 1, 0, .6);
            require(right.y() >= .05 && right.y() < .45 && left.y() >= .05, "foot endpoints stay below shins");
            var rotated = StrugglePose.foot(pose, 0, 90, .6);
            require(Math.abs(Math.hypot(right.x(), right.z()) - Math.hypot(rotated.x(), rotated.z())) < 1e-9, "yaw preserves endpoint radius");
        }
        var idle = StrugglePose.sample(0, 0, 0);
        require(idle.amplitude() == 0, "initial action has no sudden jump");
        require(StrugglePose.foot(idle, 0, 0, .6).x() < 0, "yaw zero right foot matches vanilla model coordinates");
        require(StrugglePose.sample(11.99, 1, 1).amplitude() < .01, "end smoothly fades");
        require(StrugglePose.width("mud", 2) > StrugglePose.width("glue", 2), "mud strings are thicker");
        require(StrugglePose.width("glue", 2) < StrugglePose.width("glue", .2), "stretched strings narrow");
        var walk = StrugglePose.walking(0, .2);
        require(walk.rightLeg() > 0 && walk.leftLeg() < 0, "vanilla walking foot alternation");
        require(StrugglePose.foot(walk, 0, 0, .6).z() < 0 && StrugglePose.foot(walk, 1, 0, .6).z() > 0, "strings follow walking foot movement");
        require(StrugglePose.walking(Double.NaN, 1).rightLeg() == 0, "invalid walking input is inert");

        // Multi-stage trapped idle & active struggle checks
        require(StrugglePose.classify("", 0, false) == StrugglePose.Stage.NONE, "free player is NONE");
        require(StrugglePose.classify("sticky_board", 0.08, true) == StrugglePose.Stage.STICKY_BOARD, "sticky board classified");
        require(StrugglePose.classify("dense_web", 0.5, true) == StrugglePose.Stage.WEB, "dense web classified");
        require(StrugglePose.classify("quicksand", 0.2, false) == StrugglePose.Stage.SHALLOW, "shallow depth classified");
        require(StrugglePose.classify("quicksand", 0.5, false) == StrugglePose.Stage.WAIST, "waist depth classified");
        require(StrugglePose.classify("quicksand", 1.0, false) == StrugglePose.Stage.CHEST, "chest depth classified");
        require(StrugglePose.classify("quicksand", 1.5, false) == StrugglePose.Stage.SUBMERGED, "submerged depth classified");
        require(StrugglePose.classify("", 0.0, true) == StrugglePose.Stage.SHALLOW, "off-pool tether classified as SHALLOW");

        double b = 0;
        for (int i = 0; i < 6; i++) b = StrugglePose.nextBlend(b, true, 1.0);
        require(b > 0.6 && b <= 1.0, "smooth blend ramps up over ~6 ticks: " + b);
        double fade = StrugglePose.nextBlend(1.0, false, 1.0);
        require(fade < 1.0 && fade > 0.8, "smooth blend eases out gently: " + fade);
        require(StrugglePose.staminaFactor(20) == 1.0 && StrugglePose.staminaFactor(0) < 0.5, "stamina scales with food");
        require(StrugglePose.struggleDuration(0.45) > StrugglePose.struggleDuration(1.0), "fatigue lengthens struggle cycle");

        var boardIdle = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, 10, -1, 0, 0.08, 1.0, 0.0, 1.0);
        var boardLean = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, 10, -1, 0, 0.08, 1.0, 1.0, 1.0);
        require(boardLean.bodyPitch() > boardIdle.bodyPitch() + 0.15, "moving while stuck leans torso forward");
        var boardYank = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, 10, 4.2, 0, 0.08, 1.0, 0.0, 1.0);
        require(boardYank.rightLegLift() > 0.85 && boardYank.leftLegLift() == 0.0,
                "sticky board struggle pulls active foot straight up while bracing foot stays planted: rLift="
                        + boardYank.rightLegLift() + ", lLift=" + boardYank.leftLegLift());
        require(boardYank.rightLegPitch() < -0.25 && boardYank.rightLegPitch() >= -0.52 && boardYank.leftLegPitch() > 0.0,
                "sticky board struggle uses compact upward knee-lift angle instead of straight-leg forward kick: rX="
                        + boardYank.rightLegPitch() + ", lX=" + boardYank.leftLegPitch());
        // Expressive trapped-idle motion sweep: torso, arms, and tentative leg lift are unmistakably alive.
        double idleMaxBodyYaw = 0.0, idleMaxArmSwing = 0.0, idleMaxLegLift = 0.0;
        for (int tick = 0; tick < 80; tick++) {
            var p = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    tick, -1.0, 0, 0.08, 1.0, 0.0, 1.0, 1.0);
            idleMaxBodyYaw = Math.max(idleMaxBodyYaw, Math.abs(p.bodyYaw()));
            idleMaxArmSwing = Math.max(idleMaxArmSwing, Math.abs(p.rightArmPitch() - p.leftArmPitch()));
            idleMaxLegLift = Math.max(idleMaxLegLift, Math.max(p.rightLegLift(), p.leftLegLift()));
        }
        require(idleMaxBodyYaw > 0.11, "trapped idle has clearly readable torso sway: " + idleMaxBodyYaw);
        require(idleMaxArmSwing > 0.24, "trapped idle has clearly readable alternating arm balance: " + idleMaxArmSwing);
        require(idleMaxLegLift > 0.20, "trapped idle has gentle tentative upward leg tug: " + idleMaxLegLift);

        var waistIdle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, 10, -1, 0, 0.5, 1.0, 0.0, 1.0);
        var chestIdle = StrugglePose.evaluate(StrugglePose.Stage.CHEST, 10, -1, 0, 1.0, 1.0, 0.0, 1.0);
        var subIdle = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, 10, -1, 0, 1.5, 1.0, 0.0, 1.0);
        require(subIdle.rightArmPitch() < chestIdle.rightArmPitch() && chestIdle.rightArmPitch() < waistIdle.rightArmPitch(),
                "trapped idle lifts arms progressively with sinking depth");

        var deepStruggle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, 10, 6, 0, 0.5, 1.0, 0.0, 1.0);
        require(deepStruggle.rightArmPitch() < deepStruggle.leftArmPitch() - 0.5,
                "deep struggle uses alternating asymmetric arm strokes");
        var tiredStruggle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, 10, 6, 0, 0.5, 0.45, 0.0, 1.0);
        require(tiredStruggle.pulse() < deepStruggle.pulse(), "fatigue reduces struggle pulse vigor");

        // Vanilla HumanoidModel crossbow/bow inward yaw convention: rightArm.yRot < 0 pulls inward, leftArm.yRot > 0 pulls inward.
        var webIdle = StrugglePose.evaluate(StrugglePose.Stage.WEB, 10, -1, 0, 0.4, 1.0, 0.0, 1.0);
        require(webIdle.rightArmYaw() < -0.2 && webIdle.leftArmYaw() > 0.2,
                "dense web binds arms inward in front of chest (vanilla crossbow/bow yaw sign)");

        require(StrugglePose.evaluate(StrugglePose.Stage.NONE, 10, 5, 0, 0, 1, 0, 1).weight() == 0, "NONE stage is zero");
        require(StrugglePose.evaluate(StrugglePose.Stage.WAIST, 10, 5, 0, 0.5, 1, 0, 0).weight() == 0, "zero blend is zero");

        // 1. Exact 3D ModelPart forward-kinematics non-clipping sweep across ALL 6 stages, ALL 6 feels, BOTH sides
        testForwardKinematicsAndNonClipping();

        // 2. Continuous depth progression across stage boundaries (0.34/0.36, 0.84/0.86, 1.34/1.36)
        testContinuousDepthProgression();

        // 3. Asymmetric 3-phase exertion curve checks
        testAsymmetricExertionCurve();

        // 4. MaterialFeel classification & pose differentiation
        testMaterialFeelClassificationAndDynamics();

        // 5. Height-normalized & eyes-covered entity stage classification
        testClassifyForEntity();

        // 6. Low-air desperation checks
        testLowAirDesperation();

        // 7. Non-finite / extreme input safety and exact linear blend scaling
        testNonFiniteAndBlendScaling();

        // 8. Idle side-independence & zero snap when struggle starts (elapsed == 0)
        testIdleSideIndependenceAndZeroStartSnap();

        // 9. Signature sticky-trudge walking gait while trapped (moveLean > 0)
        testStickyTrudgeWalkingGait();

        // 10. Full 8-directional & multi-action ActionContext choreography + FK non-clipping sweep
        testDirectionalAndMultiActionContext();
        testDistinctiveStruggleStylesAndIdleVignettes();

        System.out.println("STRUGGLE_POSE_TESTS_PASSED checks=" + checks);
    }

    private static void testForwardKinematicsAndNonClipping() {
        StrugglePose.Stage[] activeStages = {
                StrugglePose.Stage.STICKY_BOARD,
                StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED,
                StrugglePose.Stage.WEB
        };
        double[][] stageDepths = {
                {0.08},
                {0.05, 0.20, 0.34},
                {0.36, 0.55, 0.84},
                {0.86, 1.05, 1.34},
                {1.35, 1.55, 1.80},
                {0.10, 0.55, 1.25}
        };
        double[] ages = {0.0, 11.5, 37.2};
        double[] staminas = {0.45, 1.0};
        double[] airRatios = {0.08, 1.0};

        for (int si = 0; si < activeStages.length; si++) {
            StrugglePose.Stage stage = activeStages[si];
            for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                for (double depth : stageDepths[si]) {
                    for (int side = 0; side <= 1; side++) {
                        for (double age : ages) {
                            for (double stamina : staminas) {
                                double dur = StrugglePose.struggleDuration(stamina);
                                for (double air : airRatios) {
                                    // Idle (-1) plus full struggle sweep from phase 0.0 to 1.0
                                    for (int step = -1; step <= 12; step++) {
                                        double elapsed = step < 0 ? -1.0 : (dur * step / 12.0);
                                        double lean = (step & 1) == 0 ? 0.0 : 1.0;
                                        var p = StrugglePose.evaluate(stage, feel, age, elapsed, side, depth, stamina, lean, air, 1.0);
                                        String ctx = stage + "/" + feel + "/d=" + depth + "/side=" + side + "/step=" + step;
                                        requireFinitePose(p, ctx);

                                        for (double armLen : new double[]{10.0, 12.0}) {
                                            Vec3 rArm = limbTip(-5.0, armLen, p.rightArmPitch(), p.rightArmYaw(), p.rightArmRoll());
                                            Vec3 lArm = limbTip(5.0, armLen, p.leftArmPitch(), p.leftArmYaw(), p.leftArmRoll());
                                            if (stage == StrugglePose.Stage.WEB) {
                                                require(p.rightArmYaw() < -0.20 && p.leftArmYaw() > 0.20,
                                                        ctx + ": WEB must pull arms inward across chest");
                                                require(rArm.z() < -2.2 && lArm.z() < -2.2,
                                                        ctx + ": WEB hands must stay well in front of torso (z<-2.2), got rZ="
                                                                + rArm.z() + ", lZ=" + lArm.z());
                                                require(rArm.x() < lArm.x(),
                                                        ctx + ": WEB arms must never cross past center, got rX="
                                                                + rArm.x() + ", lX=" + lArm.x());
                                            } else {
                                                require(rArm.x() <= -4.0,
                                                        ctx + " L=" + armLen + ": right arm pierced torso wall (-4.0), got x=" + rArm.x());
                                                require(lArm.x() >= 4.0,
                                                        ctx + " L=" + armLen + ": left arm pierced torso wall (+4.0), got x=" + lArm.x());
                                            }
                                        }

                                        if (stage == StrugglePose.Stage.SUBMERGED) {
                                            require(p.rightArmPitch() < -Math.PI / 2.0 && p.leftArmPitch() < -Math.PI / 2.0,
                                                    ctx + ": SUBMERGED arms must stay overhead (<-PI/2), got r="
                                                            + p.rightArmPitch() + ", l=" + p.leftArmPitch());
                                            require(p.rightArmRoll() < 0.0 && p.leftArmRoll() > 0.0,
                                                    ctx + ": SUBMERGED overhead arms must splay outward (rZ<0, lZ>0), got rZ="
                                                            + p.rightArmRoll() + ", lZ=" + p.leftArmRoll());
                                        }

                                        // Legs must always splay outward and never cross
                                        require(p.rightLegRoll() >= 0.0 && p.leftLegRoll() <= 0.0,
                                                ctx + ": legs must splay outward (rLegZ>=0, lLegZ<=0), got rZ="
                                                        + p.rightLegRoll() + ", lZ=" + p.leftLegRoll());
                                        Vec3 rLeg = limbTip(-1.9, 12.0, p.rightLegPitch(), 0.0, p.rightLegRoll());
                                        Vec3 lLeg = limbTip(1.9, 12.0, p.leftLegPitch(), 0.0, p.leftLegRoll());
                                        require(lLeg.x() - rLeg.x() >= 3.0,
                                                ctx + ": legs too close or crossing, gap=" + (lLeg.x() - rLeg.x()));
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void testContinuousDepthProgression() {
        // Boundary continuity for idle, sticky-trudge walking (lean=1.0), and active struggle across all 3 depth thresholds
        double[] elapsedSamples = {-1.0, 4.2, 6.0, 8.5};
        for (StrugglePose.MaterialFeel feel : new StrugglePose.MaterialFeel[]{
                StrugglePose.MaterialFeel.GRANULAR, StrugglePose.MaterialFeel.MUD,
                StrugglePose.MaterialFeel.VISCOUS, StrugglePose.MaterialFeel.LIQUID}) {
            for (double lean : new double[]{0.3, 1.0}) {
                for (double elapsed : elapsedSamples) {
                    var s34 = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, feel, 12.0, elapsed, 0, 0.34, 1.0, lean, 1.0, 1.0);
                    var w36 = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 12.0, elapsed, 0, 0.36, 1.0, lean, 1.0, 1.0);
                    double d1 = maxPoseDelta(s34, w36);
                    require(d1 < 0.16, "SHALLOW(0.34)->WAIST(0.36) jump too large for " + feel + " lean=" + lean + " elapsed=" + elapsed + ": " + d1);

                    var w84 = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 12.0, elapsed, 0, 0.84, 1.0, lean, 1.0, 1.0);
                    var c86 = StrugglePose.evaluate(StrugglePose.Stage.CHEST, feel, 12.0, elapsed, 0, 0.86, 1.0, lean, 1.0, 1.0);
                    double d2 = maxPoseDelta(w84, c86);
                    require(d2 < 0.16, "WAIST(0.84)->CHEST(0.86) jump too large for " + feel + " lean=" + lean + " elapsed=" + elapsed + ": " + d2);

                    var c134 = StrugglePose.evaluate(StrugglePose.Stage.CHEST, feel, 12.0, elapsed, 0, 1.34, 1.0, lean, 1.0, 1.0);
                    var u136 = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, feel, 12.0, elapsed, 0, 1.36, 1.0, lean, 1.0, 1.0);
                    double d3 = maxPoseDelta(c134, u136);
                    require(d3 < 0.16, "CHEST(1.34)->SUBMERGED(1.36) jump too large for " + feel + " lean=" + lean + " elapsed=" + elapsed + ": " + d3);
                }
            }
        }

        // Smooth monotonic arm lift across full depth sweep (0.05 -> 1.65)
        double prevArm = Double.POSITIVE_INFINITY;
        for (int i = 5; i <= 165; i += 5) {
            double depth = i / 100.0;
            StrugglePose.Stage st = StrugglePose.classify("quicksand", depth, false);
            var pose = StrugglePose.evaluate(st, StrugglePose.MaterialFeel.GRANULAR, 0.0, -1.0, 0, depth, 1.0, 0.0, 1.0, 1.0);
            require(pose.rightArmPitch() < prevArm,
                    "idle arm lift should increase monotonically at depth=" + depth
                            + " (prev=" + prevArm + ", curr=" + pose.rightArmPitch() + ")");
            prevArm = pose.rightArmPitch();
        }
    }

    private static void testAsymmetricExertionCurve() {
        double duration = StrugglePose.struggleDuration(1.0);
        for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
            var atZero = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, 0.0, 0, 0.55, 1.0, 0.0, 1.0, 1.0);
            var atEnd = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0);
            var pastEnd = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, duration + 2.0, 0, 0.55, 1.0, 0.0, 1.0, 1.0);
            require(atZero.pulse() == 0.0, feel + ": elapsed=0 must have pulse==0");
            require(atEnd.pulse() == 0.0, feel + ": elapsed==duration must have pulse==0");
            require(pastEnd.pulse() == 0.0, feel + ": elapsed>duration must have pulse==0");

            double maxPulse = -1.0;
            double peakPhase = 0.0;
            for (int i = 1; i < 200; i++) {
                double phase = i / 200.0;
                double p = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, phase * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
                require(p >= 0.0 && p <= 1.0, feel + ": pulse out of [0,1] at phase=" + phase + ": " + p);
                if (p > maxPulse) {
                    maxPulse = p;
                    peakPhase = phase;
                }
            }
            require(maxPulse > 0.95, feel + ": peak pulse should reach near 1.0, got " + maxPulse);
            require(peakPhase < 0.45, feel + ": exertion peak must occur before midpoint 0.5, got phase=" + peakPhase);

            double earlyAttack = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, 0.15 * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
            double lateRecovery = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, 10.0, 0.85 * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
            require(earlyAttack > lateRecovery + 0.35,
                    feel + ": explosive attack at 0.15 (" + earlyAttack + ") must outpace recovery tail at 0.85 (" + lateRecovery + ")");
        }

        // Viscous & Board linger heavier in recovery than Liquid
        double viscousLate = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, 10.0, 0.72 * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
        double boardLate = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.BOARD, 10.0, 0.72 * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
        double liquidLate = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.LIQUID, 10.0, 0.72 * duration, 0, 0.55, 1.0, 0.0, 1.0, 1.0).pulse();
        require(viscousLate > liquidLate + 0.10, "VISCOUS lingers heavier in recovery than LIQUID");
        require(boardLate > liquidLate + 0.05, "BOARD lingers heavier in recovery than LIQUID");
    }

    private static void testMaterialFeelClassificationAndDynamics() {
        require(StrugglePose.feelOf("sticky_board") == StrugglePose.MaterialFeel.BOARD, "sticky_board -> BOARD");
        for (String v : new String[]{"glue", "red_glue", "blue_glue", "tar", "honey", "wax", "sinking_slime", "mucus"}) {
            require(StrugglePose.feelOf(v) == StrugglePose.MaterialFeel.VISCOUS, v + " -> VISCOUS");
        }
        require(StrugglePose.feelOf("dense_web") == StrugglePose.MaterialFeel.WEB, "dense_web -> WEB");
        for (String m : new String[]{"mud", "deep_mud", "bog", "morass", "mire", "moor", "wet_peat", "peat",
                "brown_clay", "mineral_clay", "sinking_clay", "hardened_clay", "clay", "slurry",
                "moss", "tangleroot_moss", "chocolate", "hot_chocolate", "liquid_chocolate"}) {
            require(StrugglePose.feelOf(m) == StrugglePose.MaterialFeel.MUD, m + " -> MUD");
        }
        for (String l : new String[]{"liquid_mire", "stable_liquid_mire", "sinky_liquid", "acid", "larvae",
                "swallowing_flesh", "meat", "vore_hole", "meat_hole"}) {
            require(StrugglePose.feelOf(l) == StrugglePose.MaterialFeel.LIQUID, l + " -> LIQUID");
        }
        for (String g : new String[]{"quicksand", "dry_quicksand", "soft_quicksand", "soft_snow", "soft_gravel", "sinking_rug", "", null}) {
            require(StrugglePose.feelOf(g) == StrugglePose.MaterialFeel.GRANULAR, g + " -> GRANULAR");
        }

        // Verify 8-arg overload delegates identically to GRANULAR + airRatio=1.0, and null feel defaults to GRANULAR
        var eightArg = StrugglePose.evaluate(StrugglePose.Stage.WAIST, 15.0, 4.5, 0, 0.6, 0.85, 0.4, 0.9);
        var tenArg = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR, 15.0, 4.5, 0, 0.6, 0.85, 0.4, 1.0, 0.9);
        var nullFeel = StrugglePose.evaluate(StrugglePose.Stage.WAIST, null, 15.0, 4.5, 0, 0.6, 0.85, 0.4, 1.0, 0.9);
        require(eightArg.equals(tenArg), "8-arg evaluate must delegate identically to GRANULAR + airRatio=1.0");
        require(nullFeel.equals(tenArg), "null MaterialFeel must default to GRANULAR");

        // Pose differentiation across MaterialFeels
        var gran = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR, 10.0, 4.5, 0, 0.6, 1.0, 0.0, 1.0, 1.0);
        var visc = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, 10.0, 4.5, 0, 0.6, 1.0, 0.0, 1.0, 1.0);
        var board = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.BOARD, 10.0, 4.5, 0, 0.6, 1.0, 0.0, 1.0, 1.0);
        var web = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.WEB, 10.0, 4.5, 0, 0.6, 1.0, 0.0, 1.0, 1.0);
        var liqIdle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.LIQUID, 6.0, -1.0, 0, 0.6, 1.0, 0.0, 1.0, 1.0);
        var granIdle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR, 6.0, -1.0, 0, 0.6, 1.0, 0.0, 1.0, 1.0);

        require(Math.abs(visc.bodyRoll()) > Math.abs(gran.bodyRoll()) + 0.02,
                "VISCOUS pulls stronger torso counter-roll than GRANULAR");
        require(Math.abs(board.bodyRoll()) > Math.abs(gran.bodyRoll()) + 0.015,
                "BOARD pulls stronger torso counter-roll than GRANULAR");
        require(Math.abs(liqIdle.rightLegPitch() - liqIdle.leftLegPitch())
                        > Math.abs(granIdle.rightLegPitch() - granIdle.leftLegPitch()) + 0.15,
                "LIQUID adds buoyant rhythmic leg treading well beyond GRANULAR idle");
        require(maxPoseDelta(web, gran) > 0.03, "WEB feel differentiates struggle response from GRANULAR");
    }

    private static void testClassifyForEntity() {
        // Short/baby entity promotes earlier than 1.8-block humanoid
        require(StrugglePose.classifyForEntity("quicksand", 0.5, false, 1.8, false) == StrugglePose.Stage.WAIST,
                "standard 1.8m entity at 0.5 depth is WAIST");
        require(StrugglePose.classifyForEntity("quicksand", 0.5, false, 0.9, false) == StrugglePose.Stage.CHEST,
                "0.9m baby entity at 0.5 depth promotes to CHEST");
        require(StrugglePose.classifyForEntity("quicksand", 0.7, false, 0.9, false) == StrugglePose.Stage.SUBMERGED,
                "0.9m baby entity at 0.7 depth promotes to SUBMERGED");

        // Tall entity demotes relative to 1.8-block humanoid
        require(StrugglePose.classifyForEntity("quicksand", 0.9, false, 2.9, false) == StrugglePose.Stage.WAIST,
                "2.9m tall entity at 0.9 depth stays WAIST");
        require(StrugglePose.classifyForEntity("quicksand", 1.5, false, 2.9, false) == StrugglePose.Stage.CHEST,
                "2.9m tall entity at 1.5 depth stays CHEST");

        // eyesCovered immediately promotes immersed non-board/non-web to SUBMERGED
        require(StrugglePose.classifyForEntity("quicksand", 0.15, false, 1.8, true) == StrugglePose.Stage.SUBMERGED,
                "immersed entity with covered eyes promotes immediately to SUBMERGED");
        require(StrugglePose.classifyForEntity("sticky_board", 0.08, true, 0.9, true) == StrugglePose.Stage.STICKY_BOARD,
                "sticky_board preserves STICKY_BOARD even when eyesCovered=true");
        require(StrugglePose.classifyForEntity("dense_web", 0.5, true, 0.9, true) == StrugglePose.Stage.WEB,
                "dense_web preserves WEB even when eyesCovered=true");
        require(StrugglePose.classifyForEntity("", 0.0, true, 0.9, true) == StrugglePose.Stage.SHALLOW,
                "dry tether preserves SHALLOW even when eyesCovered=true");
        require(StrugglePose.classifyForEntity(null, 0.5, false, 0.9, true) == StrugglePose.Stage.NONE,
                "null material without tether is NONE");

        // Safe handling of non-finite or extreme heights
        require(StrugglePose.classifyForEntity("quicksand", 0.5, false, Double.NaN, false) == StrugglePose.Stage.WAIST,
                "NaN entityHeight defaults to 1.8");
        require(StrugglePose.classifyForEntity("quicksand", 0.5, false, Double.POSITIVE_INFINITY, false) == StrugglePose.Stage.WAIST,
                "Infinity entityHeight defaults to 1.8");
        require(StrugglePose.classifyForEntity("quicksand", 0.4, false, 0.1, false) == StrugglePose.Stage.SUBMERGED,
                "tiny entityHeight clamps safely to 0.5");
        require(StrugglePose.classifyForEntity("quicksand", Double.NaN, false, 1.8, true) == StrugglePose.Stage.NONE,
                "NaN depth without tether is NONE");
    }

    private static void testLowAirDesperation() {
        for (StrugglePose.Stage stage : new StrugglePose.Stage[]{StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED}) {
            double depth = stage == StrugglePose.Stage.CHEST ? 1.15 : 1.55;
            double sumArmFull = 0.0, sumArmLow = 0.0;
            double sumHeadFull = 0.0, sumHeadLow = 0.0;
            double tremorFull = 0.0, tremorLow = 0.0;
            StrugglePose.BodyPose prevFull = null, prevLow = null;

            for (int tick = 0; tick < 60; tick++) {
                var full = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.MUD, tick, -1.0, 0, depth, 1.0, 0.0, 1.0, 1.0);
                var low = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.MUD, tick, -1.0, 0, depth, 1.0, 0.0, 0.1, 1.0);
                sumArmFull += 0.5 * (full.rightArmPitch() + full.leftArmPitch());
                sumArmLow += 0.5 * (low.rightArmPitch() + low.leftArmPitch());
                sumHeadFull += full.headPitch();
                sumHeadLow += low.headPitch();
                if (prevFull != null) {
                    tremorFull += Math.abs(full.headYaw() - prevFull.headYaw()) + Math.abs(full.bodyRoll() - prevFull.bodyRoll());
                    tremorLow += Math.abs(low.headYaw() - prevLow.headYaw()) + Math.abs(low.bodyRoll() - prevLow.bodyRoll());
                }
                prevFull = full;
                prevLow = low;
            }
            require(sumArmLow / 60.0 < sumArmFull / 60.0 - 0.10,
                    stage + ": low air (0.1) must increase upward panic reach over air=1.0");
            require(sumHeadLow / 60.0 < sumHeadFull / 60.0 - 0.06,
                    stage + ": low air (0.1) must tilt head further back for air");
            require(tremorLow > tremorFull * 1.4,
                    stage + ": low air (0.1) must amplify desperate high-frequency tremor");
        }
    }

    private static void testNonFiniteAndBlendScaling() {
        double[] badVals = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -50.0, Double.MAX_VALUE};
        for (double bad : badVals) {
            var p1 = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS,
                    bad, bad, -3, bad, bad, bad, bad, 1.0);
            requireFinitePose(p1, "bad numeric inputs (" + bad + ")");
            var p2 = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, null,
                    10.0, 5.0, 1, 1.5, 1.0, 0.0, 0.2, bad);
            requireFinitePose(p2, "bad blend (" + bad + ")");
        }
        require(StrugglePose.evaluate(null, StrugglePose.MaterialFeel.GRANULAR, 10, 5, 0, 0.5, 1, 0, 1, 1).weight() == 0.0,
                "null stage returns ZERO");

        // Exact linear scaling of all 21 pose/camera channels by blend
        var full = StrugglePose.evaluate(StrugglePose.Stage.CHEST, StrugglePose.MaterialFeel.VISCOUS, 18.0, 4.0, 1, 1.05, 0.8, 0.5, 0.25, 1.0);
        var half = StrugglePose.evaluate(StrugglePose.Stage.CHEST, StrugglePose.MaterialFeel.VISCOUS, 18.0, 4.0, 1, 1.05, 0.8, 0.5, 0.25, 0.5);
        require(Math.abs(half.weight() - 0.5) < 1e-12, "blend=0.5 weight");
        require(Math.abs(half.pulse() - full.pulse()) < 1e-12, "pulse is unscaled by blend");
        double[] fullCh = {
                full.headPitch(), full.headYaw(), full.headRoll(),
                full.bodyPitch(), full.bodyYaw(), full.bodyRoll(), full.bodyBobY(),
                full.rightArmPitch(), full.rightArmYaw(), full.rightArmRoll(),
                full.leftArmPitch(), full.leftArmYaw(), full.leftArmRoll(),
                full.rightLegPitch(), full.rightLegRoll(),
                full.leftLegPitch(), full.leftLegRoll(),
                full.rightLegLift(), full.leftLegLift(),
                full.cameraPitch(), full.cameraRoll()
        };
        double[] halfCh = {
                half.headPitch(), half.headYaw(), half.headRoll(),
                half.bodyPitch(), half.bodyYaw(), half.bodyRoll(), half.bodyBobY(),
                half.rightArmPitch(), half.rightArmYaw(), half.rightArmRoll(),
                half.leftArmPitch(), half.leftArmYaw(), half.leftArmRoll(),
                half.rightLegPitch(), half.rightLegRoll(),
                half.leftLegPitch(), half.leftLegRoll(),
                half.rightLegLift(), half.leftLegLift(),
                half.cameraPitch(), half.cameraRoll()
        };
        for (int i = 0; i < fullCh.length; i++) {
            require(Math.abs(halfCh[i] - fullCh[i] * 0.5) < 1e-12,
                    "channel[" + i + "] must scale linearly with blend");
        }
    }

    private static void testIdleSideIndependenceAndZeroStartSnap() {
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD,
                StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED,
                StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        double[] ages = {0.0, 12.5, 42.0};
        for (int i = 0; i < stages.length; i++) {
            for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                for (double age : ages) {
                    for (double lean : new double[]{0.0, 1.0}) {
                        var idle0 = StrugglePose.evaluate(stages[i], feel, age, -1.0, 0, depths[i], 1.0, lean, 1.0, 1.0);
                        var idle1 = StrugglePose.evaluate(stages[i], feel, age, -1.0, 1, depths[i], 1.0, lean, 1.0, 1.0);
                        var start0 = StrugglePose.evaluate(stages[i], feel, age, 0.0, 0, depths[i], 1.0, lean, 1.0, 1.0);
                        var start1 = StrugglePose.evaluate(stages[i], feel, age, 0.0, 1, depths[i], 1.0, lean, 1.0, 1.0);
                        String ctx = stages[i] + "/" + feel + "/age=" + age + "/lean=" + lean;
                        require(maxPoseDelta(idle0, idle1) < 1e-12, ctx + ": idle pose must be independent of stale side");
                        require(maxPoseDelta(idle0, start0) < 1e-12, ctx + ": elapsed=0 side=0 must not snap from idle");
                        require(maxPoseDelta(idle0, start1) < 1e-12, ctx + ": elapsed=0 side=1 must not snap from idle");
                    }
                }
            }
        }
    }

    private static void testStickyTrudgeWalkingGait() {
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD,
                StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED,
                StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.20, 0.55, 1.05, 1.55, 0.50};
        for (int i = 0; i < stages.length; i++) {
            double idleMaxLift = 0.0, walkMaxLift = 0.0;
            double idleMaxArmDiff = 0.0, walkMaxArmDiff = 0.0;
            double idleMaxRoll = 0.0, walkMaxRoll = 0.0;
            boolean sawRightLead = false, sawLeftLead = false;
            for (int tick = 0; tick < 80; tick++) {
                var idle = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.VISCOUS,
                        tick, -1.0, 0, depths[i], 1.0, 0.0, 1.0, 1.0);
                var walk = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.VISCOUS,
                        tick, -1.0, 0, depths[i], 1.0, 1.0, 1.0, 1.0);
                idleMaxLift = Math.max(idleMaxLift, Math.max(idle.rightLegLift(), idle.leftLegLift()));
                walkMaxLift = Math.max(walkMaxLift, Math.max(walk.rightLegLift(), walk.leftLegLift()));
                idleMaxArmDiff = Math.max(idleMaxArmDiff, Math.abs(idle.rightArmPitch() - idle.leftArmPitch()));
                walkMaxArmDiff = Math.max(walkMaxArmDiff, Math.abs(walk.rightArmPitch() - walk.leftArmPitch()));
                idleMaxRoll = Math.max(idleMaxRoll, Math.abs(idle.bodyRoll()));
                walkMaxRoll = Math.max(walkMaxRoll, Math.abs(walk.bodyRoll()));
                require(Math.min(walk.rightLegLift(), walk.leftLegLift()) <= 1e-12,
                        stages[i] + " tick=" + tick + ": sticky-trudge walking must keep one foot planted (rLift="
                                + walk.rightLegLift() + ", lLift=" + walk.leftLegLift() + ")");
                if (walk.rightLegLift() > walk.leftLegLift() + 0.25) sawRightLead = true;
                if (walk.leftLegLift() > walk.rightLegLift() + 0.25) sawLeftLead = true;
            }
            require(walkMaxLift > idleMaxLift + 0.14,
                    stages[i] + ": trapped walking amplifies vertical leg lift over idle: walk=" + walkMaxLift + ", idle=" + idleMaxLift);
            require(walkMaxArmDiff > idleMaxArmDiff + 0.14,
                    stages[i] + ": trapped walking amplifies alternating arm pump over idle: walk=" + walkMaxArmDiff + ", idle=" + idleMaxArmDiff);
            require(walkMaxRoll > idleMaxRoll + 0.08,
                    stages[i] + ": trapped walking amplifies shoulder weight-shift roll over idle: walk=" + walkMaxRoll + ", idle=" + idleMaxRoll);
            require(sawRightLead && sawLeftLead,
                    stages[i] + ": trapped walking alternates cleanly between right and left vertical leg pulls");
        }
    }

    private static void testDirectionalAndMultiActionContext() {
        // 1. 8-directional movement differentiation (W vs S vs A vs D + diagonals)
        var idle = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0);
        var forward = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var backward = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(-1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var strafeLeft = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var strafeRight = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);

        require(forward.bodyPitch() > idle.bodyPitch() + 0.18, "W forward leans torso forward");
        require(backward.bodyPitch() < idle.bodyPitch() - 0.20, "S backward pulls torso backward: back="
                + backward.bodyPitch() + ", idle=" + idle.bodyPitch());
        require(backward.headPitch() > forward.headPitch() + 0.06, "S backward tucks head toward feet");
        require(strafeLeft.bodyRoll() > idle.bodyRoll() + 0.18 && strafeRight.bodyRoll() < idle.bodyRoll() - 0.18,
                "A/D strafe leans torso strongly left/right: L=" + strafeLeft.bodyRoll() + ", R=" + strafeRight.bodyRoll());
        require(strafeRight.bodyYaw() > strafeLeft.bodyYaw() + 0.40,
                "A/D strafe twists torso toward movement side");
        require(strafeRight.rightLegRoll() > strafeLeft.rightLegRoll() + 0.08
                        && Math.abs(strafeLeft.leftLegRoll()) > Math.abs(strafeRight.leftLegRoll()) + 0.08,
                "A/D strafe widens outer lead-leg hip splay");

        // 2. Sprint amplifies forward lunge & trudge heave over normal forward walk
        var sprintFwd = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                5.6, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(1.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var walkFwd = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                5.6, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        require(sprintFwd.rightLegLift() > walkFwd.rightLegLift() + 0.08, "sprint amplifies vertical leg pull");
        require(sprintFwd.bodyBobY() > walkFwd.bodyBobY() + 0.005, "sprint amplifies torso vertical heave");
        require(StrugglePose.gaitStepRate(1.0, 1.0, 0.0) > StrugglePose.gaitStepRate(1.0, 0.0, 0.0) * 1.30,
                "sprint accelerates gait step rate");
        require(StrugglePose.gaitStepRate(1.0, 0.0, 1.0) < StrugglePose.gaitStepRate(1.0, 0.0, 0.0) * 0.85,
                "crouch steadies/slows gait step rate");

        // 3. Jump-strain stretches tall & heaves arms upward; crouch hunches low & drops bodyBobY
        var jump = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var crouch = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        require(jump.bodyBobY() > idle.bodyBobY() + 0.03 && jump.rightArmPitch() < idle.rightArmPitch() - 0.30,
                "jump-strain heaves torso and arms upward");
        require(crouch.bodyPitch() > idle.bodyPitch() + 0.20 && crouch.bodyBobY() < idle.bodyBobY() - 0.03,
                "crouch hunches torso forward and drops center of gravity");

        // 4. Rescue reaches high overhead, looks up, and dangles legs limp
        var rescue = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                10.0, -1.0, 0, 0.55, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        require(rescue.rightArmPitch() < -2.0 && rescue.leftArmPitch() < -2.0,
                "rescue reaches both arms high overhead: r=" + rescue.rightArmPitch() + ", l=" + rescue.leftArmPitch());
        require(rescue.rightLegLift() < 0.05 && rescue.leftLegLift() < 0.05 && rescue.rightLegPitch() > 0.10,
                "rescue drops legs limp and trailing downward");

        // 5. Hurt flinch recoils head/torso; one-handed swing twists torso cleanly
        var flinch = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                10.0, -1.0, 0, 0.55, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, Double.NaN), 1.0, 1.0);
        var waistIdle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                10.0, -1.0, 0, 0.55, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0);
        require(flinch.headPitch() < waistIdle.headPitch() - 0.18 && flinch.bodyRoll() > waistIdle.bodyRoll() + 0.08,
                "hurt flinch recoils head and torso");
        var swingR = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, Double.NaN), 1.0, 1.0);
        var swingL = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0,
                new StrugglePose.ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, Double.NaN), 1.0, 1.0);
        // Vanilla ModelPart: body.yRot < 0 drives right shoulder (-X) forward (-Z) into a right-hand strike.
        require(swingR.bodyYaw() < idle.bodyYaw() - 0.15 && swingL.bodyYaw() > idle.bodyYaw() + 0.15,
                "one-handed swing twists torso symmetrically into strike direction");

        // 6. Exhaustive 3D FK non-clipping, SUBMERGED overhead, unconditional single-foot planting, and side-independence!
        StrugglePose.ActionContext[] contexts = {
                new StrugglePose.ActionContext(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN),
                new StrugglePose.ActionContext(-1, 0, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN),
                new StrugglePose.ActionContext(0, -1, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN),
                new StrugglePose.ActionContext(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN),
                new StrugglePose.ActionContext(0.25, 0, 1, 1, 0, 0, 0, 0, 0, 0, -Math.PI / 2.0),
                new StrugglePose.ActionContext(1, 1, 1, 0, 0, 0, 0, 0.5, 0, 0, 1.2),
                new StrugglePose.ActionContext(-1, -1, 0, 1, 0, 0, 0, -0.5, 0, 0, 4.4),
                new StrugglePose.ActionContext(0, 0, 0, 0, 1, 0, 0, 1.0, 1, 0, Double.NaN),
                new StrugglePose.ActionContext(0, 0, 0, 0, 0, 1, 0, -1.0, 0, 0, Double.NaN),
                new StrugglePose.ActionContext(1, -1, 1, 1, 1, 1, 1, 1.0, 1, 1, Double.NaN),
                new StrugglePose.ActionContext(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                        Double.NaN, Double.MAX_VALUE, -5.0, Double.NaN, 10.0, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN)
        };
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        for (int si = 0; si < stages.length; si++) {
            for (StrugglePose.ActionContext ac : contexts) {
                for (double elapsed : new double[]{-1.0, 0.0, 0.35, 4.2, 6.8, 8.6}) {
                    var p0 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                            15.0, elapsed, 0, depths[si], 1.0, ac, 0.2, 1.0);
                    var p1 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                            15.0, elapsed, 1, depths[si], 1.0, ac, 0.2, 1.0);
                    String ctx = stages[si] + " elapsed=" + elapsed + " ac=" + ac;
                    requireFinitePose(p0, ctx);
                    requireFinitePose(p1, ctx);
                    // Unconditional single-foot planting invariant across ALL elapsed, partial moveMag, and pulse phases!
                    require(Math.min(p0.rightLegLift(), p0.leftLegLift()) <= 1e-12
                                    && Math.min(p1.rightLegLift(), p1.leftLegLift()) <= 1e-12,
                            ctx + ": single-foot planting violated: p0=(" + p0.rightLegLift() + "," + p0.leftLegLift()
                                    + ") p1=(" + p1.rightLegLift() + "," + p1.leftLegLift() + ")");
                    if (elapsed <= 0.0) {
                        require(maxPoseDelta(p0, p1) < 1e-12, ctx + ": action context stays side-independent at pulse==0");
                    }
                    Vec3 rArm = limbTip(-5.0, 12.0, p0.rightArmPitch(), p0.rightArmYaw(), p0.rightArmRoll());
                    Vec3 lArm = limbTip(5.0, 12.0, p0.leftArmPitch(), p0.leftArmYaw(), p0.leftArmRoll());
                    if (stages[si] == StrugglePose.Stage.WEB) {
                        require(rArm.z() < -2.2 && lArm.z() < -2.2 && rArm.x() < lArm.x(),
                                ctx + ": WEB arms stay bound in front without crossing");
                    } else {
                        require(rArm.x() <= -4.0 && lArm.x() >= 4.0,
                                ctx + ": arms never clip torso wall: rX=" + rArm.x() + ", lX=" + lArm.x());
                    }
                    if (stages[si] == StrugglePose.Stage.SUBMERGED) {
                        require(p0.rightArmPitch() < -Math.PI / 2.0 && p0.leftArmPitch() < -Math.PI / 2.0,
                                ctx + ": SUBMERGED arms stay overhead even under combined actions");
                        require(p0.rightArmRoll() < 0.0 && p0.leftArmRoll() > 0.0,
                                ctx + ": SUBMERGED arms stay splayed outward overhead");
                    }
                    Vec3 rLeg = limbTip(-1.9, 12.0, p0.rightLegPitch(), 0.0, p0.rightLegRoll());
                    Vec3 lLeg = limbTip(1.9, 12.0, p0.leftLegPitch(), 0.0, p0.leftLegRoll());
                    require(lLeg.x() - rLeg.x() >= 3.0, ctx + ": legs stay separated under all actions");
                }
            }
        }
    }

    private static void testDistinctiveStruggleStylesAndIdleVignettes() {
        StrugglePose.Style[] allStyles = StrugglePose.Style.values();
        require(allStyles.length == 18, "expected 18 distinctive struggle styles, found " + allStyles.length);
        StrugglePose.IdleAct[] allIdleActs = StrugglePose.IdleAct.values();
        require(allIdleActs.length == 10, "expected 10 living trapped-idle vignettes, found " + allIdleActs.length);

        // 1. Contextual selector covers every single style naturally and deterministically.
        require(StrugglePose.selectStyle(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                StrugglePose.ActionContext.NEUTRAL, 1.0, 0.25, 0) == StrugglePose.Style.FRANTIC_THRASH,
                "low air selects FRANTIC_THRASH");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                StrugglePose.ActionContext.NEUTRAL, 0.50, 1.0, 1) == StrugglePose.Style.EXHAUSTED_SLUMP_PULL,
                "low stamina selects EXHAUSTED_SLUMP_PULL on odd cycles");
        require(StrugglePose.selectStyle(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, 0) == StrugglePose.Style.SILK_RIP_SHRED,
                "WEB selects SILK_RIP_SHRED");
        require(StrugglePose.selectStyle(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                new StrugglePose.ActionContext(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.SURFACE_CLAW, "forward+WAIST selects SURFACE_CLAW");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(-1, 0, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.HEEL_DRAG_PULL, "backward selects HEEL_DRAG_PULL");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.LATERAL_PRY, "strafe selects LATERAL_PRY");
        require(StrugglePose.selectStyle(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.VISCOUS,
                new StrugglePose.ActionContext(0, 0, 0, 1, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.BOTH_ARMS_HEAVE, "jumpStrain selects BOTH_ARMS_HEAVE");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(1, 1, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.CROSS_REACH_LUNGE, "forward-diagonal selects CROSS_REACH_LUNGE");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(-1, 1, 0, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.BACK_ARCH_THRUST, "rear-diagonal selects BACK_ARCH_THRUST");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(0, 0, 0, 1, 1, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.CROUCH_SPRING_SURGE, "crouch+jumpStrain selects CROUCH_SPRING_SURGE");
        require(StrugglePose.selectStyle(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                new StrugglePose.ActionContext(0, 0, 0, 0, 0, 0, 0, -0.7, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.HIGH_FLAIL_REACH, "looking up selects HIGH_FLAIL_REACH");
        require(StrugglePose.selectStyle(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.LIQUID,
                StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, 0) == StrugglePose.Style.BREASTSTROKE_SWEEP,
                "LIQUID deep neutral selects BREASTSTROKE_SWEEP");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(0, 0, 1, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.FRANTIC_THRASH, "neutral synthetic sprint selects FRANTIC_THRASH");
        require(StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                new StrugglePose.ActionContext(1, 0, 1, 0, 0, 0, 0, 0, 0, 0, Double.NaN), 1.0, 1.0, 0)
                == StrugglePose.Style.KNEE_YANK, "STICKY_BOARD W+Sprint preserves directional KNEE_YANK");

        // Consecutive neutral F presses on STICKY_BOARD cycle through 10 distinct styles without repeating immediately.
        var seenBoard = new java.util.HashSet<StrugglePose.Style>();
        StrugglePose.Style prevBoardStyle = null;
        for (int seq = 0; seq < 10; seq++) {
            var st = StrugglePose.selectStyle(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, seq);
            seenBoard.add(st);
            require(st != prevBoardStyle, "neutral board cycle never repeats back-to-back at seq=" + seq);
            prevBoardStyle = st;
        }
        require(seenBoard.size() == 10, "neutral STICKY_BOARD cycles through 10 distinct styles: " + seenBoard.size());

        // 2. Every pair of all 18 styles (153 pairs) produces visibly distinct poses across active struggle phases.
        StrugglePose.BodyPose[] samplesA = new StrugglePose.BodyPose[allStyles.length];
        StrugglePose.BodyPose[] samplesB = new StrugglePose.BodyPose[allStyles.length];
        StrugglePose.BodyPose[] samplesC = new StrugglePose.BodyPose[allStyles.length];
        for (int i = 0; i < allStyles.length; i++) {
            samplesA[i] = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    12.0, 2.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, allStyles[i]);
            samplesB[i] = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    12.0, 3.6, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, allStyles[i]);
            samplesC[i] = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    12.0, 5.8, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, allStyles[i]);
        }
        for (int i = 0; i < allStyles.length; i++) {
            for (int j = i + 1; j < allStyles.length; j++) {
                double diff = Math.max(maxPoseDelta(samplesA[i], samplesA[j]),
                        Math.max(maxPoseDelta(samplesB[i], samplesB[j]), maxPoseDelta(samplesC[i], samplesC[j])));
                require(diff > 0.14, "styles " + allStyles[i] + " vs " + allStyles[j] + " must look distinct: diff=" + diff);
            }
        }

        // 3. Exhaustive 3D FK non-clipping, SUBMERGED overhead, WEB front-chest, single-foot planting,
        //    SHALLOW->WAIST continuity, and pulse==0 side-independence across ALL 18 styles!
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        for (StrugglePose.Style st : allStyles) {
            var shNear = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.MUD,
                    10.0, 4.0, 0, 0.3499, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            var waNear = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                    10.0, 4.0, 0, 0.3501, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            double exactSeam = maxPoseDelta(shNear, waNear);
            require(exactSeam < 0.005, "SHALLOW->WAIST exact seam continuous for style " + st + ": seam=" + exactSeam);
            var sh = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.MUD,
                    10.0, 4.0, 0, 0.34, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            var wa = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                    10.0, 4.0, 0, 0.36, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            double seam = maxPoseDelta(sh, wa);
            require(seam < 0.25, "SHALLOW->WAIST bounded slope for style " + st + ": seam=" + seam);

            for (int si = 0; si < stages.length; si++) {
                for (double elapsed : new double[]{-1.0, 0.0, 0.4, 2.8, 5.2, 8.6}) {
                    var p0 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                            18.0, elapsed, 0, depths[si], 1.0, StrugglePose.ActionContext.NEUTRAL, 0.3, 1.0, st);
                    var p1 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                            18.0, elapsed, 1, depths[si], 1.0, StrugglePose.ActionContext.NEUTRAL, 0.3, 1.0, st);
                    String ctx = st + "/" + stages[si] + " elapsed=" + elapsed;
                    requireFinitePose(p0, ctx);
                    requireFinitePose(p1, ctx);
                    require(Math.min(p0.rightLegLift(), p0.leftLegLift()) <= 1e-12
                                    && Math.min(p1.rightLegLift(), p1.leftLegLift()) <= 1e-12,
                            ctx + ": unconditional single-foot planting");
                    if (elapsed <= 0.0) {
                        require(maxPoseDelta(p0, p1) < 1e-12, ctx + ": side-independent at pulse==0");
                    }
                    Vec3 rArm = limbTip(-5.0, 12.0, p0.rightArmPitch(), p0.rightArmYaw(), p0.rightArmRoll());
                    Vec3 lArm = limbTip(5.0, 12.0, p0.leftArmPitch(), p0.leftArmYaw(), p0.leftArmRoll());
                    if (stages[si] == StrugglePose.Stage.WEB) {
                        require(rArm.z() < -2.2 && lArm.z() < -2.2 && rArm.x() < lArm.x(),
                                ctx + ": WEB arms bound in front without crossing");
                    } else {
                        require(rArm.x() <= -4.0 && lArm.x() >= 4.0,
                                ctx + ": arms never clip torso wall: rX=" + rArm.x() + ", lX=" + lArm.x());
                    }
                    if (stages[si] == StrugglePose.Stage.SUBMERGED) {
                        require(p0.rightArmPitch() < -Math.PI / 2.0 && p0.leftArmPitch() < -Math.PI / 2.0,
                                ctx + ": SUBMERGED arms stay overhead");
                        require(p0.rightArmRoll() < 0.0 && p0.leftArmRoll() > 0.0,
                                ctx + ": SUBMERGED arms splayed outward overhead");
                    }
                    Vec3 rLeg = limbTip(-1.9, 12.0, p0.rightLegPitch(), 0.0, p0.rightLegRoll());
                    Vec3 lLeg = limbTip(1.9, 12.0, p0.leftLegPitch(), 0.0, p0.leftLegRoll());
                    require(lLeg.x() - rLeg.x() >= 3.0, ctx + ": legs stay separated");
                }
            }
        }

        // 4. Living-character idle look-around glance creates real head-yaw variety over long idle time while staying side-independent.
        double minIdleHeadYaw = Double.POSITIVE_INFINITY;
        double maxIdleHeadYaw = Double.NEGATIVE_INFINITY;
        for (int tick = 0; tick < 300; tick += 5) {
            var p0 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    tick, -1.0, 0, 0.08, 0.65, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            var p1 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    tick, -1.0, 1, 0.08, 0.65, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            require(maxPoseDelta(p0, p1) < 1e-12, "idle glance remains side-independent at tick=" + tick);
            minIdleHeadYaw = Math.min(minIdleHeadYaw, p0.headYaw());
            maxIdleHeadYaw = Math.max(maxIdleHeadYaw, p0.headYaw());
        }
        require(maxIdleHeadYaw - minIdleHeadYaw > 0.45,
                "living idle look-around glance creates natural head-yaw range: " + (maxIdleHeadYaw - minIdleHeadYaw));

        // 5. Realistic W + Sprint in deep stages selects FRANTIC_THRASH (seq=0) / DOUBLE_JERK (seq=1).
        var sprintForward = new StrugglePose.ActionContext(1, 0, 1, 0, 0, 0, 0, 0, 0, 0, Double.NaN);
        for (StrugglePose.Stage deepStage : new StrugglePose.Stage[]{
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED}) {
            require(StrugglePose.selectStyle(deepStage, StrugglePose.MaterialFeel.MUD, sprintForward, 1.0, 1.0, 0)
                    == StrugglePose.Style.FRANTIC_THRASH, deepStage + " W+Sprint seq=0 selects FRANTIC_THRASH");
            require(StrugglePose.selectStyle(deepStage, StrugglePose.MaterialFeel.MUD, sprintForward, 1.0, 1.0, 1)
                    == StrugglePose.Style.DOUBLE_JERK, deepStage + " W+Sprint seq=1 selects DOUBLE_JERK");
            require(StrugglePose.selectStyle(deepStage, StrugglePose.MaterialFeel.MUD, sprintForward, 1.0, 1.0, 2)
                    == StrugglePose.Style.DESPERATE_CLIMB_SCRAMBLE, deepStage + " W+Sprint seq=2 selects DESPERATE_CLIMB_SCRAMBLE");
        }

        // 6. Exact left/right mirror symmetry of additive style deltas across ALL 18 styles (strictly unclamped STICKY_BOARD).
        var base0 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.GRANULAR,
                12.0, 3.6, 0, 0.08, 0.80, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
        var base1 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.GRANULAR,
                12.0, 3.6, 1, 0.08, 0.80, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
        for (StrugglePose.Style st : allStyles) {
            var s0 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.GRANULAR,
                    12.0, 3.6, 0, 0.08, 0.80, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            var s1 = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.GRANULAR,
                    12.0, 3.6, 1, 0.08, 0.80, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, st);
            require(s0.rightArmPitch() > -2.94 && s0.rightArmPitch() < 0.84
                            && s0.leftArmPitch() > -2.94 && s0.leftArmPitch() < 0.84
                            && s1.rightArmPitch() > -2.94 && s1.rightArmPitch() < 0.84
                            && s1.leftArmPitch() > -2.94 && s1.leftArmPitch() < 0.84,
                    st + ": mirror check sample stays strictly unclamped on all arms");
            double dR0 = s0.rightArmPitch() - base0.rightArmPitch();
            double dL0 = s0.leftArmPitch() - base0.leftArmPitch();
            double dR1 = s1.rightArmPitch() - base1.rightArmPitch();
            double dL1 = s1.leftArmPitch() - base1.leftArmPitch();
            require(Math.abs(dR0 - dL1) < 1e-12 && Math.abs(dL0 - dR1) < 1e-12,
                    st + ": exact mirror symmetry on arm pitch deltas (dR0=" + dR0 + ", dL1=" + dL1 + ")");
            require(Math.abs((s0.bodyYaw() - base0.bodyYaw()) + (s1.bodyYaw() - base1.bodyYaw())) < 1e-12,
                    st + ": exact mirror symmetry on bodyYaw delta");
            require(Math.abs((s0.bodyRoll() - base0.bodyRoll()) + (s1.bodyRoll() - base1.bodyRoll())) < 1e-12,
                    st + ": exact mirror symmetry on bodyRoll delta");
            require(Math.abs((s0.headYaw() - base0.headYaw()) + (s1.headYaw() - base1.headYaw())) < 1e-12,
                    st + ": exact mirror symmetry on headYaw delta");
            require(Math.abs((s0.headRoll() - base0.headRoll()) + (s1.headRoll() - base1.headRoll())) < 1e-12,
                    st + ": exact mirror symmetry on headRoll delta");
            require(Math.abs((s0.cameraRoll() - base0.cameraRoll()) + (s1.cameraRoll() - base1.cameraRoll())) < 1e-12,
                    st + ": exact mirror symmetry on cameraRoll delta");
        }

        // 7. BOTH_ARMS_HEAVE keeps both arms synchronized across ALL stages (including WAIST/CHEST/WEB/SUBMERGED).
        for (int si = 0; si < stages.length; si++) {
            var heave = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.GRANULAR,
                    12.0, 3.6, 0, depths[si], 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.BOTH_ARMS_HEAVE);
            var yank = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.GRANULAR,
                    12.0, 3.6, 0, depths[si], 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            double heaveSplit = Math.abs(heave.rightArmPitch() - heave.leftArmPitch());
            double yankSplit = Math.abs(yank.rightArmPitch() - yank.leftArmPitch());
            require(heaveSplit < 0.50,
                    "BOTH_ARMS_HEAVE keeps arms synchronized in " + stages[si] + ": split=" + heaveSplit);
            if (stages[si] == StrugglePose.Stage.WAIST || stages[si] == StrugglePose.Stage.CHEST) {
                require(heaveSplit < yankSplit * 0.45,
                        "BOTH_ARMS_HEAVE dramatically reduces arm split vs KNEE_YANK in " + stages[si]
                                + ": heave=" + heaveSplit + " yank=" + yankSplit);
            }
        }

        // 8. DOUBLE_JERK scales double-pump surge proportionally with stamina (exhausted < fresh).
        var djFresh = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                12.0, 3.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.DOUBLE_JERK);
        var djTired = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                12.0, 4.0, 0, 0.08, 0.45, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.DOUBLE_JERK);
        require(djTired.bodyBobY() < djFresh.bodyBobY(),
                "DOUBLE_JERK exhausted surge stays weaker than fresh surge: tired=" + djTired.bodyBobY() + " fresh=" + djFresh.bodyBobY());

        // 9. All 18 styles combined with non-neutral ActionContexts preserve FK non-clipping, single-foot planting,
        //    SUBMERGED overhead arms, and WEB front-chest bounds.
        StrugglePose.ActionContext[] activeActions = {
                new StrugglePose.ActionContext(1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1.2),
                new StrugglePose.ActionContext(-1, 0, 0, 0, 0, 0, 0, 0, 0, 0, 2.4),
                new StrugglePose.ActionContext(0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 3.6),
                sprintForward,
                new StrugglePose.ActionContext(0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0.0),
                new StrugglePose.ActionContext(0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0.0),
                new StrugglePose.ActionContext(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0.0),
                new StrugglePose.ActionContext(0, 0, 0, 0, 0, 0, 1, 0.5, 0.8, 0.0, 0.0)
        };
        for (StrugglePose.Style st : allStyles) {
            for (int si = 0; si < stages.length; si++) {
                for (var act : activeActions) {
                    var p = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                            18.0, 3.6, 0, depths[si], 0.85, act, 0.25, 1.0, st);
                    String ctx = st + "/" + stages[si] + "/action";
                    requireFinitePose(p, ctx);
                    require(Math.min(p.rightLegLift(), p.leftLegLift()) <= 1e-12, ctx + ": single-foot planting");
                    Vec3 rArm = limbTip(-5.0, 12.0, p.rightArmPitch(), p.rightArmYaw(), p.rightArmRoll());
                    Vec3 lArm = limbTip(5.0, 12.0, p.leftArmPitch(), p.leftArmYaw(), p.leftArmRoll());
                    if (stages[si] == StrugglePose.Stage.WEB) {
                        require(rArm.z() < -2.2 && lArm.z() < -2.2 && rArm.x() < lArm.x(), ctx + ": WEB arms in front");
                    } else {
                        require(rArm.x() <= -4.0 && lArm.x() >= 4.0, ctx + ": non-clipping arms");
                    }
                    if (stages[si] == StrugglePose.Stage.SUBMERGED) {
                        require(p.rightArmPitch() < -Math.PI / 2.0 && p.leftArmPitch() < -Math.PI / 2.0,
                                ctx + ": SUBMERGED arms stay overhead");
                    }
                    Vec3 rLeg = limbTip(-1.9, 12.0, p.rightLegPitch(), 0.0, p.rightLegRoll());
                    Vec3 lLeg = limbTip(1.9, 12.0, p.leftLegPitch(), 0.0, p.leftLegRoll());
                    require(lLeg.x() - rLeg.x() >= 3.0, ctx + ": separated legs");
                }
            }
        }

        // 10. All 10 living trapped-idle vignettes (IdleAct): boundary-zero C1 window, full reachability,
        //     side-independence, SHALLOW->WAIST seam continuity, FK safety, and distinct silhouettes.
        require(StrugglePose.idleActEnvelope(0.0) == 0.0, "idleActEnvelope strictly 0 at age=0");
        for (int slot = 0; slot < 12; slot++) {
            double boundary = slot * StrugglePose.IDLE_ACT_PERIOD_TICKS;
            require(StrugglePose.idleActEnvelope(boundary) == 0.0, "idleActEnvelope 0 at slot boundary " + slot);
            require(StrugglePose.idleActEnvelope(boundary + 42.0) > 0.99, "idleActEnvelope peaks near 1 at mid-slot " + slot);
        }
        var seenIdleActs = new java.util.HashSet<StrugglePose.IdleAct>();
        for (int slot = 0; slot < 9; slot++) {
            double midT = slot * StrugglePose.IDLE_ACT_PERIOD_TICKS + 42.0;
            seenIdleActs.add(StrugglePose.selectIdleAct(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD, midT, 1.0, 1.0));
            seenIdleActs.add(StrugglePose.selectIdleAct(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB, midT, 1.0, 1.0));

            // Depth seam SHALLOW -> WAIST stays continuous during active idle vignettes!
            var shIdle = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.MUD,
                    midT, -1.0, 0, 0.3499, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            var waIdle = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD,
                    midT, -1.0, 0, 0.3501, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            require(maxPoseDelta(shIdle, waIdle) < 0.005,
                    "idle vignette SHALLOW->WAIST exact seam continuous at slot=" + slot + ": " + maxPoseDelta(shIdle, waIdle));

            // Every stage passes FK safety, single-foot planting, SUBMERGED overhead, WEB front-chest, and side-independence.
            for (int si = 0; si < stages.length; si++) {
                var p0 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                        midT, -1.0, 0, depths[si], 0.85, StrugglePose.ActionContext.NEUTRAL, 0.35, 1.0, StrugglePose.Style.KNEE_YANK);
                var p1 = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.VISCOUS,
                        midT, -1.0, 1, depths[si], 0.85, StrugglePose.ActionContext.NEUTRAL, 0.35, 1.0, StrugglePose.Style.KNEE_YANK);
                String ictx = "idleSlot=" + slot + "/" + stages[si];
                requireFinitePose(p0, ictx);
                require(maxPoseDelta(p0, p1) < 1e-12, ictx + ": side-independent during active idle vignette");
                require(Math.min(p0.rightLegLift(), p0.leftLegLift()) <= 1e-12, ictx + ": single-foot planting in idle vignette");
                Vec3 rArm = limbTip(-5.0, 12.0, p0.rightArmPitch(), p0.rightArmYaw(), p0.rightArmRoll());
                Vec3 lArm = limbTip(5.0, 12.0, p0.leftArmPitch(), p0.leftArmYaw(), p0.leftArmRoll());
                if (stages[si] == StrugglePose.Stage.WEB) {
                    require(rArm.z() < -2.2 && lArm.z() < -2.2 && rArm.x() < lArm.x(), ictx + ": WEB idle arms stay in front");
                } else {
                    require(rArm.x() <= -4.0 && lArm.x() >= 4.0, ictx + ": idle arms never clip torso wall");
                }
                if (stages[si] == StrugglePose.Stage.SUBMERGED) {
                    require(p0.rightArmPitch() < -Math.PI / 2.0 && p0.leftArmPitch() < -Math.PI / 2.0,
                            ictx + ": SUBMERGED idle arms stay overhead");
                }
            }
        }
        require(seenIdleActs.size() == 10, "all 10 IdleAct vignettes are naturally reachable: " + seenIdleActs.size());

        // Verify all 9 non-web board idle vignettes produce genuinely distinct visual poses across their interior.
        StrugglePose.BodyPose[] idleA = new StrugglePose.BodyPose[9];
        StrugglePose.BodyPose[] idleB = new StrugglePose.BodyPose[9];
        for (int slot = 0; slot < 9; slot++) {
            double baseT = slot * StrugglePose.IDLE_ACT_PERIOD_TICKS;
            idleA[slot] = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    baseT + 28.0, -1.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            idleB[slot] = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    baseT + 56.0, -1.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
        }
        for (int i = 0; i < 9; i++) {
            for (int j = i + 1; j < 9; j++) {
                double diff = Math.max(maxPoseDelta(idleA[i], idleA[j]), maxPoseDelta(idleB[i], idleB[j]));
                require(diff > 0.14, "idle vignettes slot " + i + " vs " + j + " must look distinct: diff=" + diff);
            }
        }
    }
}
