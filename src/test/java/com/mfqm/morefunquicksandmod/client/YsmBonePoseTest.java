package com.mfqm.morefunquicksandmod.client;

public final class YsmBonePoseTest {
    private static int checks;

    public static void main(String[] args) {
        testInactiveAndNullGuards();
        testCoordinateSignsAndTorsoSplit();
        testAllStagesAndFeelsSweep();
        testStageChoreographyDetails();
        testVerticalLegLiftTrajectoryAcrossModelProportions();
        testMaterialFeelDifferentiation();
        testExactMirrorSymmetry();
        testLinearBlendZeroQuadraticSag();
        testWineFoxAndSaintBindPosePreservation();
        testBlendHelpersAndNonFiniteSafety();
        testActionContextCrouchSquat();
        testCrouchShallowToWaistKneeContinuity();
        testCrouchedStepMonotonicLiftNoFloorPlunge();
        testCrouchRescueCancellationAndAllBodyPosYCalibration();
        testBlendPosYReplacesNativeSneakLinearly();
        testActionContextRescueExtraction();
        testActionContextDirectionalAndMirrorSymmetry();
        testActionContextJumpSprintFlinchAndExtremeBounds();
        testActionContextLinearBlendZeroQuadraticSag();
        testStyleDelegationAndPulseZeroInvariance();
        testStyleChoreographyAndPairwiseDifferentiation();
        testAllStylesAnatomicalSafetyAndBindPoses();
        testAllStylesLinearBlendAndMirrorSymmetry();
        testAllTenIdleActsArticulationAndSafety();
        testDepthSeamContinuityAcrossAllStylesAndIdleActs();
        System.out.println("YSM_BONE_POSE_TESTS_PASSED checks=" + checks);
    }

    private static void testInactiveAndNullGuards() {
        check(YsmBonePose.Frame.ZERO.isZero(), "Frame.ZERO reports isZero");
        check(YsmBonePose.fromBodyPose(null, StrugglePose.MaterialFeel.GRANULAR).equals(YsmBonePose.Frame.ZERO),
                "null pose -> Frame.ZERO");
        check(YsmBonePose.fromBodyPose(StrugglePose.BodyPose.ZERO, StrugglePose.MaterialFeel.BOARD)
                .equals(YsmBonePose.Frame.ZERO), "BodyPose.ZERO -> Frame.ZERO");

        var noneStage = syntheticPose(StrugglePose.Stage.NONE, 1.0, 0.8, 0.1, 0.1, 0.1, 0.2, 0.2, 0.2, 0.03,
                -0.5, 0.2, 0.2, -0.5, -0.2, -0.2, -0.5, 0.1, 0.1, -0.1);
        check(YsmBonePose.fromBodyPose(noneStage, StrugglePose.MaterialFeel.VISCOUS).equals(YsmBonePose.Frame.ZERO),
                "NONE stage -> Frame.ZERO");

        var nullStage = syntheticPose(null, 1.0, 0.5, 0, 0, 0, 0.2, 0, 0, 0,
                -0.4, 0, 0.2, -0.4, 0, -0.2, -0.4, 0.1, 0, -0.1);
        check(YsmBonePose.fromBodyPose(nullStage, StrugglePose.MaterialFeel.MUD).equals(YsmBonePose.Frame.ZERO),
                "null stage -> Frame.ZERO");

        double[] badWeights = {0.0, -0.5, 1.0e-4, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (double badW : badWeights) {
            var p = syntheticPose(StrugglePose.Stage.WAIST, badW, 0.5, 0.1, 0.1, 0.1, 0.2, 0.2, 0.2, 0.02,
                    -0.8, 0.1, 0.2, -0.4, -0.1, -0.2, -0.5, 0.1, 0.1, -0.1);
            check(YsmBonePose.fromBodyPose(p, StrugglePose.MaterialFeel.GRANULAR).equals(YsmBonePose.Frame.ZERO),
                    "weight=" + badW + " -> Frame.ZERO");
        }

        var nanWeightFrame = new YsmBonePose.Frame(
                Double.NaN, 0.0,
                YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO,
                YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO,
                YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO,
                YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO,
                YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO, YsmBonePose.Vec3.ZERO
        );
        check(nanWeightFrame.isZero(), "Frame with NaN weight reports isZero");

        // Null MaterialFeel defaults identically to GRANULAR; 2-arg delegates identically to 3-arg NEUTRAL & null ActionContext.
        var pose = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR,
                14.0, 4.5, 0, 0.60, 0.9, 0.3, 1.0, 0.85);
        var fNull = YsmBonePose.fromBodyPose(pose, null);
        var fGran = YsmBonePose.fromBodyPose(pose, StrugglePose.MaterialFeel.GRANULAR);
        var fNeutral3 = YsmBonePose.fromBodyPose(pose, StrugglePose.MaterialFeel.GRANULAR, StrugglePose.ActionContext.NEUTRAL);
        var fNullAction3 = YsmBonePose.fromBodyPose(pose, StrugglePose.MaterialFeel.GRANULAR, null);
        check(fNull.equals(fGran), "null MaterialFeel defaults identically to GRANULAR");
        check(fGran.equals(fNeutral3), "2-arg fromBodyPose equals 3-arg with ActionContext.NEUTRAL");
        check(fGran.equals(fNullAction3), "null ActionContext defaults identically to ActionContext.NEUTRAL");
    }

    private static void testCoordinateSignsAndTorsoSplit() {
        // Explicit sign check: vanilla +pitch leans forward -> YSM -rotX leans forward;
        // vanilla +yaw -> YSM -rotY; vanilla +roll -> YSM +rotZ.
        var p = syntheticPose(StrugglePose.Stage.WAIST, 1.0, 0.5,
                0.20, 0.30, -0.10,   // headPitch, headYaw, headRoll
                0.25, 0.40, -0.15, 0.025, // bodyPitch, bodyYaw, bodyRoll, bodyBobY
                -1.80, 0.25, -0.30,  // rightArm (overhead forward, vanilla +Y outward, vanilla -Z outward)
                -0.60, -0.20, -0.25, // leftArm
                -0.95, 0.14,         // rightLeg (vanilla -X lifts thigh forward/up, +Z outward)
                0.18, -0.08          // leftLeg (vanilla +X swings leg back, -Z outward)
        );
        var f = YsmBonePose.fromBodyPose(p, StrugglePose.MaterialFeel.GRANULAR);
        check(!f.isZero(), "active frame is non-zero");

        // Torso 60/40 split and signs
        checkNear(f.upBody().x(), -0.25 * 0.60, 1.0e-12, "upBody.x = 60% of -bodyPitch");
        checkNear(f.upperBody().x(), -0.25 * 0.40, 1.0e-12, "upperBody.x = 40% of -bodyPitch");
        checkNear(f.upBody().y(), -0.40 * 0.60, 1.0e-12, "upBody.y = 60% of -bodyYaw");
        checkNear(f.upperBody().y(), -0.40 * 0.40, 1.0e-12, "upperBody.y = 40% of -bodyYaw");
        checkNear(f.upBody().z(), -0.15 * 0.60, 1.0e-12, "upBody.z = 60% of +bodyRoll");
        checkNear(f.upperBody().z(), -0.15 * 0.40, 1.0e-12, "upperBody.z = 40% of +bodyRoll");
        checkNear(f.allBodyPosY(), 0.025 * 18.0, 1.0e-12, "allBodyPosY = bodyBobY * 18.0");

        // Head additive signs & expressive scaling
        checkNear(f.headAdditive().x(), -0.20 * 0.82, 1.0e-12, "headAdditive.x = -headPitch * 0.82");
        checkNear(f.headAdditive().y(), -0.30 * 0.75, 1.0e-12, "headAdditive.y = -headYaw * 0.75");
        checkNear(f.headAdditive().z(), -0.10 * 0.90, 1.0e-12, "headAdditive.z = +headRoll * 0.90");

        // Shoulders & hips signs
        checkNear(f.rightArm().x(), 1.80, 1.0e-12, "rightArm.x = -vanillaArmPitch (+forward/up)");
        checkNear(f.rightArm().y(), -0.25, 1.0e-12, "rightArm.y = -vanillaArmYaw (outward)");
        checkNear(f.rightArm().z(), -0.30, 1.0e-12, "overhead rightArm.z keeps full 1.0x outward splay");
        checkNear(f.leftArm().x(), 0.60, 1.0e-12, "leftArm.x = -vanillaArmPitch");
        checkNear(f.leftArm().y(), 0.20, 1.0e-12, "leftArm.y = -vanillaArmYaw");
        check(Math.abs(f.leftArm().z()) < 0.25 && f.leftArm().z() < 0.0,
                "below-horizontal leftArm.z is moderately scaled outward: " + f.leftArm().z());

        checkNear(f.rightLeg().x(), 0.95, 1.0e-12, "rightLeg.x = -vanillaLegPitch (+lift thigh up)");
        checkNear(f.rightLeg().y(), 0.0, 1.0e-12, "rightLeg.y == 0 when lift==0");
        checkNear(f.rightLeg().z(), 0.14, 1.0e-12, "rightLeg.z = +vanillaLegRoll (+outward)");
        checkNear(f.leftLeg().x(), -0.18, 1.0e-12, "leftLeg.x = -vanillaLegPitch (-swing back)");
        checkNear(f.leftLeg().z(), -0.08, 1.0e-12, "leftLeg.z = +vanillaLegRoll (-outward)");
        checkNear(f.rightFoot().x(), -0.20 * 0.95, 1.0e-12, "lifted thigh drags right toe downward (-rotX)");
        checkNear(f.leftFoot().x(), 0.14 * 0.18, 1.0e-12, "swung-back thigh dorsiflexes left toe upward (+rotX)");

        // Saturation clamps on extreme torso & bodyBobY inputs
        var huge = syntheticPose(StrugglePose.Stage.CHEST, 1.0, 1.0,
                -5.0, 5.0, 5.0,
                -4.0, -4.0, 4.0, 1.0,
                -2.0, 0.0, 0.0, -2.0, 0.0, 0.0,
                -1.0, 0.0, 0.0, 0.0);
        var fHuge = YsmBonePose.fromBodyPose(huge, StrugglePose.MaterialFeel.GRANULAR);
        checkNear(fHuge.upBody().x() + fHuge.upperBody().x(), 0.68, 1.0e-12, "torso pitch clamped at +0.68");
        checkNear(fHuge.upBody().y() + fHuge.upperBody().y(), 0.80, 1.0e-12, "torso yaw clamped at +0.80");
        checkNear(fHuge.upBody().z() + fHuge.upperBody().z(), 0.48, 1.0e-12, "torso roll clamped at +0.48");
        checkNear(fHuge.allBodyPosY(), 1.40, 1.0e-12, "allBodyPosY clamped at +1.40");

        var hugeNeg = syntheticPose(StrugglePose.Stage.CHEST, 1.0, 1.0,
                5.0, -5.0, -5.0,
                4.0, 4.0, -4.0, -1.0,
                -2.0, 0.0, 0.0, -2.0, 0.0, 0.0,
                -1.0, 0.0, 0.0, 0.0);
        var fHugeNeg = YsmBonePose.fromBodyPose(hugeNeg, StrugglePose.MaterialFeel.GRANULAR);
        checkNear(fHugeNeg.upBody().x() + fHugeNeg.upperBody().x(), -0.68, 1.0e-12, "torso pitch clamped at -0.68");
        checkNear(fHugeNeg.upBody().y() + fHugeNeg.upperBody().y(), -0.80, 1.0e-12, "torso yaw clamped at -0.80");
        checkNear(fHugeNeg.upBody().z() + fHugeNeg.upperBody().z(), -0.48, 1.0e-12, "torso roll clamped at -0.48");
        checkNear(fHugeNeg.allBodyPosY(), -1.50, 1.0e-12, "allBodyPosY clamped at -1.50");
    }

    private static void testAllStagesAndFeelsSweep() {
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
                {0.15, 0.60, 1.25}
        };
        double[] ages = {0.0, 13.5, 42.7};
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
                                    for (int step = -1; step <= 8; step++) {
                                        double elapsed = step < 0 ? -1.0 : (dur * step / 8.0);
                                        double lean = (step & 1) == 0 ? 0.0 : 1.0;
                                        var pose = StrugglePose.evaluate(stage, feel, age, elapsed, side, depth, stamina, lean, air, 1.0);
                                        var f = YsmBonePose.fromBodyPose(pose, feel);
                                        String ctx = stage + "/" + feel + "/d=" + depth + "/side=" + side + "/step=" + step;
                                        requireFiniteFrame(f, ctx);

                                        // Hard anatomical joint limits across EVERY frame!
                                        check(f.rightForeArm().x() >= 0.0 && f.leftForeArm().x() >= 0.0,
                                                ctx + ": elbows must NEVER hyperextend backward (foreArm.x >= 0), got r="
                                                        + f.rightForeArm().x() + ", l=" + f.leftForeArm().x());
                                        check(f.rightLowerLeg().x() <= 0.0 && f.leftLowerLeg().x() <= 0.0,
                                                ctx + ": knees must NEVER bend forward (lowerLeg.x <= 0), got r="
                                                        + f.rightLowerLeg().x() + ", l=" + f.leftLowerLeg().x());
                                        check(f.rightHand().x() >= -0.26 - 1e-12 && f.rightHand().x() <= 0.36 + 1e-12
                                                        && f.leftHand().x() >= -0.26 - 1e-12 && f.leftHand().x() <= 0.36 + 1e-12,
                                                ctx + ": wrist pitch out of [-0.26, +0.36]");
                                        check(f.allBodyPosY() >= -1.50 - 1e-12 && f.allBodyPosY() <= 1.40 + 1e-12,
                                                ctx + ": allBodyPosY out of [-1.50, +1.40]: " + f.allBodyPosY());

                                        // Torso 60/40 invariant and caps
                                        double tx = f.upBody().x() + f.upperBody().x();
                                        double ty = f.upBody().y() + f.upperBody().y();
                                        double tz = f.upBody().z() + f.upperBody().z();
                                        check(Math.abs(tx) <= 0.68 + 1e-12 && Math.abs(ty) <= 0.80 + 1e-12
                                                        && Math.abs(tz) <= 0.48 + 1e-12,
                                                ctx + ": torso caps exceeded");
                                        checkNear(f.upBody().x(), tx * 0.60, 1e-12, ctx + ": upBody.x 60%");
                                        checkNear(f.upperBody().x(), tx * 0.40, 1e-12, ctx + ": upperBody.x 40%");

                                        // Stage-specific ankle & knee bounds (vertical knee-tuck inside YSM's official [-142 deg] range)
                                        if (stage == StrugglePose.Stage.STICKY_BOARD || stage == StrugglePose.Stage.SHALLOW) {
                                            check(f.rightLowerLeg().x() >= -2.44 - 1e-12 && f.rightLowerLeg().x() <= -0.10 + 1e-12,
                                                    ctx + ": shallow/board right knee bounds");
                                            check(f.leftLowerLeg().x() >= -2.44 - 1e-12 && f.leftLowerLeg().x() <= -0.10 + 1e-12,
                                                    ctx + ": shallow/board left knee bounds");
                                            check(f.rightFoot().x() >= -0.44 - 1e-12 && f.rightFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": shallow/board right ankle bounds");
                                            check(f.leftFoot().x() >= -0.44 - 1e-12 && f.leftFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": shallow/board left ankle bounds");
                                        } else if (stage == StrugglePose.Stage.WEB) {
                                            check(f.rightForeArm().x() >= 0.88 - 1e-12 && f.rightForeArm().x() <= 1.26 + 1e-12,
                                                    ctx + ": WEB right forearm bounds");
                                            check(f.leftForeArm().x() >= 0.88 - 1e-12 && f.leftForeArm().x() <= 1.26 + 1e-12,
                                                    ctx + ": WEB left forearm bounds");
                                            check(f.rightForeArm().y() >= 0.18 - 1e-12 && f.leftForeArm().y() <= -0.18 + 1e-12,
                                                    ctx + ": WEB forearm inward yaw");
                                            check(f.rightLowerLeg().x() >= -2.18 - 1e-12 && f.rightLowerLeg().x() <= -0.10 + 1e-12,
                                                    ctx + ": WEB knee bounds");
                                            check(f.rightFoot().x() >= -0.44 - 1e-12 && f.rightFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": WEB right ankle bounds");
                                            check(f.leftFoot().x() >= -0.44 - 1e-12 && f.leftFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": WEB left ankle bounds");
                                        } else {
                                            check(f.rightLowerLeg().x() >= -2.28 - 1e-12 && f.rightLowerLeg().x() <= -0.10 + 1e-12,
                                                    ctx + ": deep knee bounds");
                                            check(f.rightFoot().x() >= -0.44 - 1e-12 && f.rightFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": deep right ankle bounds");
                                            check(f.leftFoot().x() >= -0.44 - 1e-12 && f.leftFoot().x() <= 0.35 + 1e-12,
                                                    ctx + ": deep left ankle bounds");
                                            if (stage == StrugglePose.Stage.SUBMERGED) {
                                                check(f.rightArm().x() > Math.PI * 0.5 && f.leftArm().x() > Math.PI * 0.5,
                                                        ctx + ": SUBMERGED arms must be overhead (>PI/2)");
                                                check(f.rightArm().z() < 0.0 && f.leftArm().z() > 0.0,
                                                        ctx + ": SUBMERGED arms splay outward overhead");
                                                check(f.rightForeArm().x() >= 0.22 - 1e-12 && f.rightForeArm().x() <= 0.78 + 1e-12,
                                                        ctx + ": SUBMERGED forearm bounds");
                                                check(f.leftForeArm().x() >= 0.22 - 1e-12 && f.leftForeArm().x() <= 0.78 + 1e-12,
                                                        ctx + ": SUBMERGED left forearm bounds");
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static void testStageChoreographyDetails() {
        // 1. STICKY_BOARD idle: +0.32 rad elbows, grounded knees (-0.14), slightly dorsiflexed bracing feet (+0.06), head looks slightly down.
        var boardIdleSynthetic = syntheticPose(StrugglePose.Stage.STICKY_BOARD, 1.0, 0.0,
                0.16, 0.0, 0.0, -0.05, 0.0, 0.0, 0.0,
                -0.15, 0.02, 0.246, -0.15, -0.02, -0.246,
                0.0, 0.065, 0.0, -0.065);
        var fBoardIdle = YsmBonePose.fromBodyPose(boardIdleSynthetic, StrugglePose.MaterialFeel.BOARD);
        checkNear(fBoardIdle.rightForeArm().x(), 0.32, 1e-9, "STICKY_BOARD idle right elbow == +0.32");
        checkNear(fBoardIdle.leftForeArm().x(), 0.32, 1e-9, "STICKY_BOARD idle left elbow == +0.32");
        checkNear(fBoardIdle.rightLowerLeg().x(), -0.14, 1e-9, "STICKY_BOARD idle right knee == -0.14");
        checkNear(fBoardIdle.rightFoot().x(), 0.06, 1e-9, "STICKY_BOARD idle right foot == +0.06");
        check(fBoardIdle.headAdditive().x() < -0.05, "STICKY_BOARD idle looks slightly down at feet");

        // 2. STICKY_BOARD vertical high-knee lift (side=0 right leg pulls straight up; side=1 left leg pulls straight up)
        var boardYankRight = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, 4.2, 0, 0.08, 1.0, 0.0, 1.0, 1.0);
        var fYankR = YsmBonePose.fromBodyPose(boardYankRight, StrugglePose.MaterialFeel.BOARD);
        check(fYankR.rightLeg().x() > 1.20, "STICKY_BOARD high-knee lifts right thigh sharply: " + fYankR.rightLeg().x());
        check(fYankR.rightLowerLeg().x() < -2.10, "STICKY_BOARD high-knee folds right shin deeply underneath: " + fYankR.rightLowerLeg().x());
        check(fYankR.rightLeg().y() < -0.05, "STICKY_BOARD high-knee turns right knee slightly outward (-rotY): " + fYankR.rightLeg().y());
        check(fYankR.rightFoot().x() < -0.28, "STICKY_BOARD high-knee drags right toe downward (-rotX): " + fYankR.rightFoot().x());
        check(fYankR.leftLeg().x() > 0.05 && fYankR.leftLeg().x() < 0.25,
                "STICKY_BOARD keeps bracing left leg cushioned forward rather than kicking back: " + fYankR.leftLeg().x());
        check(fYankR.leftLowerLeg().x() > -0.55 && fYankR.leftLowerLeg().x() < -0.35,
                "STICKY_BOARD keeps bracing left knee grounded and cushioned: " + fYankR.leftLowerLeg().x());
        check(fYankR.leftFoot().x() > 0.18 && fYankR.leftFoot().x() <= 0.28,
                "STICKY_BOARD flattens bracing left sole (+rotX): " + fYankR.leftFoot().x());
        check(fYankR.rightForeArm().x() > 0.65 && fYankR.leftForeArm().x() < 0.30,
                "STICKY_BOARD yank flexes balancing right elbow and extends reaching left elbow: r="
                        + fYankR.rightForeArm().x() + ", l=" + fYankR.leftForeArm().x());

        // 3. WAIST / CHEST paddling & clawing choreography
        for (StrugglePose.Stage st : new StrugglePose.Stage[]{StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST}) {
            double depth = st == StrugglePose.Stage.WAIST ? 0.55 : 1.05;
            var stroke = StrugglePose.evaluate(st, StrugglePose.MaterialFeel.MUD, 10.0, 4.2, 0, depth, 1.0, 0.0, 1.0, 1.0);
            var fStroke = YsmBonePose.fromBodyPose(stroke, StrugglePose.MaterialFeel.MUD);
            check(fStroke.rightArm().x() > fStroke.leftArm().x() + 0.5, st + ": right arm reaches higher on side=0");
            check(fStroke.rightForeArm().x() >= 0.25 && fStroke.rightForeArm().x() <= 0.45,
                    st + ": higher reaching arm extends straighter (+0.25..+0.45), got " + fStroke.rightForeArm().x());
            check(fStroke.leftForeArm().x() >= 0.75 && fStroke.leftForeArm().x() <= 1.18,
                    st + ": lower pulling arm bends tightly (+0.75..+1.18), got " + fStroke.leftForeArm().x());
            check(fStroke.leftForeArm().y() <= -0.15,
                    st + ": pulling left forearm turns inward (-rotY), got " + fStroke.leftForeArm().y());
            check(fStroke.rightHand().x() < 0.0 && fStroke.leftHand().x() > 0.15,
                    st + ": reaching hand opens (-rotX) while pulling hand tenses (+rotX)");
        }

        // 4. SUBMERGED panicked overhead reach + tremor across ticks
        var subA = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, StrugglePose.MaterialFeel.VISCOUS,
                5.0, 4.2, 0, 1.55, 1.0, 0.0, 0.15, 1.0);
        var subB = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, StrugglePose.MaterialFeel.VISCOUS,
                7.0, 4.2, 0, 1.55, 1.0, 0.0, 0.15, 1.0);
        var fSubA = YsmBonePose.fromBodyPose(subA, StrugglePose.MaterialFeel.VISCOUS);
        var fSubB = YsmBonePose.fromBodyPose(subB, StrugglePose.MaterialFeel.VISCOUS);
        check(fSubA.headAdditive().x() > 0.25, "SUBMERGED tilts head upward gasping for air: " + fSubA.headAdditive().x());
        check(fSubA.rightForeArm().x() < fSubA.leftForeArm().x() - 0.15,
                "SUBMERGED reaching right arm extends straighter than trailing left arm");
        check(fSubA.rightHand().x() < -0.08, "SUBMERGED reaching fingers extend open/straight: " + fSubA.rightHand().x());
        check(Math.abs(fSubA.rightForeArm().x() - fSubB.rightForeArm().x()) > 1.0e-3,
                "SUBMERGED elbows exhibit subtle tremor variation across ticks");

        // 5. WEB tightly bound forearms across chest + clenched inward hands
        var web = StrugglePose.evaluate(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                12.0, 4.0, 0, 0.55, 1.0, 0.0, 1.0, 1.0);
        var fWeb = YsmBonePose.fromBodyPose(web, StrugglePose.MaterialFeel.WEB);
        check(fWeb.rightArm().y() > 0.20 && fWeb.leftArm().y() < -0.20, "WEB arms pull inward across chest");
        check(fWeb.rightForeArm().x() >= 0.88 && fWeb.leftForeArm().x() >= 0.88, "WEB forearms tightly bent");
        check(fWeb.rightForeArm().y() >= 0.20 && fWeb.leftForeArm().y() <= -0.20, "WEB forearms angle inward (+R / -L)");
        check(fWeb.rightHand().x() >= 0.18 && fWeb.leftHand().x() >= 0.18
                        && fWeb.rightHand().y() >= 0.14 && fWeb.leftHand().y() <= -0.14,
                "WEB hands clench inward against silk");
    }

    private static void testVerticalLegLiftTrajectoryAcrossModelProportions() {
        // Universal 2D sagittal forward kinematics across real YSM 2.6.5 leg proportions:
        // 1_alex/2_steve (6.0/5.0), default (9.45/9.20), wine_fox (7.70/8.70), 3_default_boy/hanfu (7.10/9.35).
        // Verifies that active struggle pulls the foot STRAIGHT UPWARD (large +dy) while staying tucked under the hip
        // (small |zFoot|, NEVER kicking the foot far forward like zFoot = -5.3 px).
        double[][] legLengths = {
                {6.00, 5.00},
                {9.45, 9.20},
                {7.70, 8.70},
                {7.10, 9.35}
        };
        var peakBoard = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, 4.0, 0, 0.08, 1.0, 0.0, 1.0, 1.0);
        var fPeak = YsmBonePose.fromBodyPose(peakBoard, StrugglePose.MaterialFeel.BOARD);
        double theta = fPeak.rightLeg().x();
        double shinWorld = theta + fPeak.rightLowerLeg().x();
        check(shinWorld < -0.75, "peak YSM struggle tucks shin cleanly behind vertical (shinWorld=" + shinWorld + ")");
        for (double[] ll : legLengths) {
            double l1 = ll[0];
            double l2 = ll[1];
            double zFoot = -l1 * Math.sin(theta) - l2 * Math.sin(shinWorld);
            double dyFoot = l1 * (1.0 - Math.cos(theta)) + l2 * (1.0 - Math.cos(shinWorld));
            check(dyFoot > 0.55 * (l1 + l2),
                    "YSM vertical lift raises foot >55% of full leg height for L=(" + l1 + "," + l2 + "): dy=" + dyFoot);
            check(zFoot > -0.28 * l1 && zFoot < 0.35 * l2,
                    "YSM foot stays vertically under hip with zero forward kick for L=(" + l1 + "," + l2 + "): zFoot=" + zFoot);
        }

        // Also verify trapped-walking ("sticky trudge", lean=1.0, elapsed=-1) produces an unmistakable
        // alternating vertical high-knee step without forward kicking AND keeps the opposite bracing foot planted
        // even when idleLegWave and trudgeWave have opposite signs (e.g. t=15.0).
        var trudgeRight = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                5.6, -1.0, 0, 0.08, 1.0, 1.0, 1.0, 1.0);
        var fTrudgeR = YsmBonePose.fromBodyPose(trudgeRight, StrugglePose.MaterialFeel.BOARD);
        double trudgeTh = fTrudgeR.rightLeg().x();
        double trudgeSh = trudgeTh + fTrudgeR.rightLowerLeg().x();
        double trudgeZ = -7.70 * Math.sin(trudgeTh) - 8.70 * Math.sin(trudgeSh);
        double trudgeDy = 7.70 * (1.0 - Math.cos(trudgeTh)) + 8.70 * (1.0 - Math.cos(trudgeSh));
        check(trudgeTh > 0.70 && fTrudgeR.rightLowerLeg().x() < -1.45,
                "YSM sticky-trudge right step drives clear high-knee lift: th=" + trudgeTh + ", knee=" + fTrudgeR.rightLowerLeg().x());
        check(trudgeDy > 4.5 && trudgeZ > -1.5 && trudgeZ < 2.2,
                "YSM sticky-trudge right step pulls foot vertically up without forward kick: dy=" + trudgeDy + ", z=" + trudgeZ);
        check(fTrudgeR.leftLowerLeg().x() > -0.45 && fTrudgeR.leftFoot().x() > 0.10,
                "YSM sticky-trudge right step keeps left bracing foot planted flat: knee="
                        + fTrudgeR.leftLowerLeg().x() + ", foot=" + fTrudgeR.leftFoot().x());

        var trudgeLeft = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                15.0, -1.0, 0, 0.08, 1.0, 1.0, 1.0, 1.0);
        var fTrudgeL = YsmBonePose.fromBodyPose(trudgeLeft, StrugglePose.MaterialFeel.BOARD);
        check(fTrudgeL.leftLeg().x() > 0.60 && fTrudgeL.leftLowerLeg().x() < -1.25,
                "YSM sticky-trudge left step at t=15.0 drives high-knee lift: th="
                        + fTrudgeL.leftLeg().x() + ", knee=" + fTrudgeL.leftLowerLeg().x());
        check(fTrudgeL.rightLowerLeg().x() > -0.45 && fTrudgeL.rightFoot().x() > 0.10,
                "YSM sticky-trudge left step at t=15.0 keeps right bracing foot planted flat (no double-foot levitation): knee="
                        + fTrudgeL.rightLowerLeg().x() + ", foot=" + fTrudgeL.rightFoot().x());
    }

    private static void testMaterialFeelDifferentiation() {
        // Hold BodyPose fixed while varying MaterialFeel to verify tactile joint differentiation.
        var yankPose = new StrugglePose.BodyPose(StrugglePose.Stage.SHALLOW, 1.0, 0.9,
                0.10, 0.10, -0.08, -0.10, 0.15, -0.10, 0.02,
                0.10, 0.10, 0.30, -0.55, -0.10, -0.28,
                -0.30, 0.12, 0.10, -0.07,
                0.70, 0.0,
                0.0, 0.0);
        var fBoard = YsmBonePose.fromBodyPose(yankPose, StrugglePose.MaterialFeel.BOARD);
        var fVisc = YsmBonePose.fromBodyPose(yankPose, StrugglePose.MaterialFeel.VISCOUS);
        var fMud = YsmBonePose.fromBodyPose(yankPose, StrugglePose.MaterialFeel.MUD);
        var fGran = YsmBonePose.fromBodyPose(yankPose, StrugglePose.MaterialFeel.GRANULAR);
        var fLiq = YsmBonePose.fromBodyPose(yankPose, StrugglePose.MaterialFeel.LIQUID);

        check(fBoard.rightFoot().x() < fGran.rightFoot().x() - 0.02
                        && fGran.rightFoot().x() < fLiq.rightFoot().x() - 0.02
                        && fLiq.rightFoot().x() < 0.0,
                "BOARD drags toe downward (-rotX) more strongly than GRANULAR, which drags more than LIQUID");
        check(fVisc.rightLowerLeg().x() < fGran.rightLowerLeg().x() - 0.03
                        && fGran.rightLowerLeg().x() < fLiq.rightLowerLeg().x() - 0.03,
                "VISCOUS pulls deeper knee drag than GRANULAR, which pulls deeper than LIQUID");
        check(fVisc.rightForeArm().x() > fMud.rightForeArm().x()
                        && fMud.rightForeArm().x() > fGran.rightForeArm().x()
                        && fGran.rightForeArm().x() > fLiq.rightForeArm().x(),
                "elbow flexion scales cleanly with material viscosity");
    }

    private static void testExactMirrorSymmetry() {
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD,
                StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED,
                StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};

        // 1. Exact algebraic mirror symmetry (1e-12) for mirrored BodyPoses across all 6 stages & all 6 feels.
        for (int i = 0; i < stages.length; i++) {
            for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                var p0 = StrugglePose.evaluate(stages[i], feel, 17.5, 4.2, 0, depths[i], 0.9, 0.4, 0.35, 0.85);
                var p1 = mirrorBodyPose(p0);
                var f0 = YsmBonePose.fromBodyPose(p0, feel);
                var f1 = YsmBonePose.fromBodyPose(p1, feel);
                String ctx = stages[i] + "/" + feel;

                checkNear(f1.weight(), f0.weight(), 1e-12, ctx + ": weight mirrored");
                checkNear(f1.allBodyPosY(), f0.allBodyPosY(), 1e-12, ctx + ": allBodyPosY mirrored");
                checkCenterMirror(f0.upBody(), f1.upBody(), ctx + ": upBody");
                checkCenterMirror(f0.upperBody(), f1.upperBody(), ctx + ": upperBody");
                checkCenterMirror(f0.headAdditive(), f1.headAdditive(), ctx + ": headAdditive");

                checkLimbMirror(f0.rightArm(), f1.leftArm(), ctx + ": rightArm <-> leftArm");
                checkLimbMirror(f0.leftArm(), f1.rightArm(), ctx + ": leftArm <-> rightArm");
                checkLimbMirror(f0.rightForeArm(), f1.leftForeArm(), ctx + ": rightForeArm <-> leftForeArm");
                checkLimbMirror(f0.leftForeArm(), f1.rightForeArm(), ctx + ": leftForeArm <-> rightForeArm");
                checkLimbMirror(f0.rightHand(), f1.leftHand(), ctx + ": rightHand <-> leftHand");
                checkLimbMirror(f0.leftHand(), f1.rightHand(), ctx + ": leftHand <-> rightHand");
                checkLimbMirror(f0.rightLeg(), f1.leftLeg(), ctx + ": rightLeg <-> leftLeg");
                checkLimbMirror(f0.leftLeg(), f1.rightLeg(), ctx + ": leftLeg <-> rightLeg");
                checkLimbMirror(f0.rightLowerLeg(), f1.leftLowerLeg(), ctx + ": rightLowerLeg <-> leftLowerLeg");
                checkLimbMirror(f0.leftLowerLeg(), f1.rightLowerLeg(), ctx + ": leftLowerLeg <-> rightLowerLeg");
                checkLimbMirror(f0.rightFoot(), f1.leftFoot(), ctx + ": rightFoot <-> leftFoot");
                checkLimbMirror(f0.leftFoot(), f1.rightFoot(), ctx + ": leftFoot <-> rightFoot");
            }
        }

        // 2. Real StrugglePose.evaluate side=0 vs side=1 swaps active limbs symmetrically across all 6 stages.
        // Sample at elapsed=3.0 (phase=0.25, near peak where non-sided webTwitch sin(4*PI*phase)==0)
        // and elapsed=4.2 (mid-hold) to verify both tight quantitative symmetry and directional swap.
        for (int i = 0; i < stages.length; i++) {
            var s0 = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.GRANULAR, 10.0, 3.0, 0, depths[i], 1.0, 0.0, 1.0, 1.0);
            var s1 = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.GRANULAR, 10.0, 3.0, 1, depths[i], 1.0, 0.0, 1.0, 1.0);
            var f0 = YsmBonePose.fromBodyPose(s0, StrugglePose.MaterialFeel.GRANULAR);
            var f1 = YsmBonePose.fromBodyPose(s1, StrugglePose.MaterialFeel.GRANULAR);
            String ctx = "live side=0/1 " + stages[i];

            // Torso yaw flips sign cleanly between side=0 and side=1.
            check(f0.upBody().y() < -0.05 && f1.upBody().y() > 0.05, ctx + ": torso yaw swaps sign");
            // Active yanking leg swaps cleanly from right (side=0) to left (side=1).
            check(f0.rightLeg().x() > f0.leftLeg().x() + 0.25 && f1.leftLeg().x() > f1.rightLeg().x() + 0.25,
                    ctx + ": active leg swaps right <-> left");
            check(f0.rightLowerLeg().x() < f0.leftLowerLeg().x() - 0.15
                            && f1.leftLowerLeg().x() < f1.rightLowerLeg().x() - 0.15,
                    ctx + ": active knee bend swaps right <-> left");
            // Arm struggle delta over idle swaps cleanly right <-> left even with lively ambient sway.
            var idleRef = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.GRANULAR, 10.0, -1.0, 0, depths[i], 1.0, 0.0, 1.0, 1.0);
            var fIdleRef = YsmBonePose.fromBodyPose(idleRef, StrugglePose.MaterialFeel.GRANULAR);
            double armDiff0 = (f0.rightArm().x() - f0.leftArm().x()) - (fIdleRef.rightArm().x() - fIdleRef.leftArm().x());
            double armDiff1 = (f1.leftArm().x() - f1.rightArm().x()) - (fIdleRef.leftArm().x() - fIdleRef.rightArm().x());
            check(armDiff0 * armDiff1 > 0.0 && Math.abs(armDiff0 - armDiff1) < 0.08,
                    ctx + ": arm struggle delta swaps cleanly right <-> left (d0=" + armDiff0 + ", d1=" + armDiff1 + ")");

            // Mid-hold (elapsed=4.2) directional swap also holds even with active webTwitch / harmonic terms.
            var m0 = YsmBonePose.fromBodyPose(
                    StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.GRANULAR, 10.0, 4.2, 0, depths[i], 1.0, 0.0, 1.0, 1.0),
                    StrugglePose.MaterialFeel.GRANULAR);
            var m1 = YsmBonePose.fromBodyPose(
                    StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.GRANULAR, 10.0, 4.2, 1, depths[i], 1.0, 0.0, 1.0, 1.0),
                    StrugglePose.MaterialFeel.GRANULAR);
            check((m0.rightArm().x() - m0.leftArm().x()) * (m1.leftArm().x() - m1.rightArm().x()) > 0.0,
                    ctx + " (mid-hold): arm stroke direction swaps right <-> left");
        }
    }

    private static void testLinearBlendZeroQuadraticSag() {
        var fullPose = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS,
                15.0, 4.2, 0, 0.60, 0.9, 0.3, 0.8, 1.0);
        var fullFrame = YsmBonePose.fromBodyPose(fullPose, StrugglePose.MaterialFeel.VISCOUS);

        double[] weights = {0.25, 0.50, 0.75, 1.0};
        for (double w : weights) {
            var partPose = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS,
                    15.0, 4.2, 0, 0.60, 0.9, 0.3, 0.8, w);
            var partFrame = YsmBonePose.fromBodyPose(partPose, StrugglePose.MaterialFeel.VISCOUS);
            checkNear(partFrame.weight(), w, 1e-12, "frame weight matches w=" + w);

            // All 15 unscaled Vec3s (14 torso/limb targets + headAdditive) MUST be invariant with respect to blend weight w!
            checkVecNear(partFrame.upBody(), fullFrame.upBody(), 1e-12, "upBody unscaled at w=" + w);
            checkVecNear(partFrame.upperBody(), fullFrame.upperBody(), 1e-12, "upperBody unscaled at w=" + w);
            checkVecNear(partFrame.headAdditive(), fullFrame.headAdditive(), 1e-12, "headAdditive unscaled at w=" + w);
            checkVecNear(partFrame.rightArm(), fullFrame.rightArm(), 1e-12, "rightArm unscaled at w=" + w);
            checkVecNear(partFrame.rightForeArm(), fullFrame.rightForeArm(), 1e-12, "rightForeArm unscaled at w=" + w);
            checkVecNear(partFrame.rightHand(), fullFrame.rightHand(), 1e-12, "rightHand unscaled at w=" + w);
            checkVecNear(partFrame.leftArm(), fullFrame.leftArm(), 1e-12, "leftArm unscaled at w=" + w);
            checkVecNear(partFrame.leftForeArm(), fullFrame.leftForeArm(), 1e-12, "leftForeArm unscaled at w=" + w);
            checkVecNear(partFrame.leftHand(), fullFrame.leftHand(), 1e-12, "leftHand unscaled at w=" + w);
            checkVecNear(partFrame.rightLeg(), fullFrame.rightLeg(), 1e-12, "rightLeg unscaled at w=" + w);
            checkVecNear(partFrame.rightLowerLeg(), fullFrame.rightLowerLeg(), 1e-12, "rightLowerLeg unscaled at w=" + w);
            checkVecNear(partFrame.rightFoot(), fullFrame.rightFoot(), 1e-12, "rightFoot unscaled at w=" + w);
            checkVecNear(partFrame.leftLeg(), fullFrame.leftLeg(), 1e-12, "leftLeg unscaled at w=" + w);
            checkVecNear(partFrame.leftLowerLeg(), fullFrame.leftLowerLeg(), 1e-12, "leftLowerLeg unscaled at w=" + w);
            checkVecNear(partFrame.leftFoot(), fullFrame.leftFoot(), 1e-12, "leftFoot unscaled at w=" + w);

            // Only unsaturated allBodyPosY remains pre-scaled linearly with w.
            if (Math.abs(fullFrame.allBodyPosY()) < 0.50) {
                checkNear(partFrame.allBodyPosY(), fullFrame.allBodyPosY() * w, 1e-12, "allBodyPosY scales by w");
            }

            // Applying blendToTarget produces EXACT linear interpolation (zero w^2 sag!).
            float curr = 0.25f;
            float bind = -0.10f;
            float blended = YsmBonePose.blendToTarget(curr, bind, partFrame.rightArm().x(), partFrame.weight());
            double expectedLinear = curr * (1.0 - w) + (bind + fullFrame.rightArm().x()) * w;
            checkNear(blended, expectedLinear, 1e-5, "blendToTarget is strictly linear with zero w^2 sag at w=" + w);

            // Applying blendAdditive on headAdditive produces EXACT linear cur + fullHead * w (zero w^2 sag!).
            float headCurX = 0.15f;
            float headCurY = -0.35f;
            float headCurZ = 0.05f;
            checkNear(YsmBonePose.blendAdditive(headCurX, partFrame.headAdditive().x(), partFrame.weight()),
                    headCurX + fullFrame.headAdditive().x() * w, 1e-5,
                    "blendAdditive head.x is strictly linear with zero w^2 sag at w=" + w);
            checkNear(YsmBonePose.blendAdditive(headCurY, partFrame.headAdditive().y(), partFrame.weight()),
                    headCurY + fullFrame.headAdditive().y() * w, 1e-5,
                    "blendAdditive head.y is strictly linear with zero w^2 sag at w=" + w);
            checkNear(YsmBonePose.blendAdditive(headCurZ, partFrame.headAdditive().z(), partFrame.weight()),
                    headCurZ + fullFrame.headAdditive().z() * w, 1e-5,
                    "blendAdditive head.z is strictly linear with zero w^2 sag at w=" + w);
        }

        // Explicitly confirm at w=0.5 there is NO w^2 sag (0.25 vs 0.50) for both blendToTarget and headAdditive.
        var halfPose = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS,
                15.0, 4.2, 0, 0.60, 0.9, 0.3, 0.8, 0.5);
        var halfFrame = YsmBonePose.fromBodyPose(halfPose, StrugglePose.MaterialFeel.VISCOUS);
        float atHalf = YsmBonePose.blendToTarget(0.0f, 0.0f, halfFrame.rightArm().x(), halfFrame.weight());
        double linearHalf = 0.5 * fullFrame.rightArm().x();
        double quadraticSag = 0.25 * fullFrame.rightArm().x();
        checkNear(atHalf, linearHalf, 1e-5, "w=0.5 hits exact 50% linear target");
        check(Math.abs(atHalf - quadraticSag) > 0.20, "w=0.5 clearly avoids w^2 sag");

        var fullHeadPose = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, StrugglePose.MaterialFeel.VISCOUS,
                5.0, 4.2, 0, 1.55, 1.0, 0.0, 0.15, 1.0);
        var halfHeadPose = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, StrugglePose.MaterialFeel.VISCOUS,
                5.0, 4.2, 0, 1.55, 1.0, 0.0, 0.15, 0.5);
        var fullHeadFrame = YsmBonePose.fromBodyPose(fullHeadPose, StrugglePose.MaterialFeel.VISCOUS);
        var halfHeadFrame = YsmBonePose.fromBodyPose(halfHeadPose, StrugglePose.MaterialFeel.VISCOUS);
        float headCur = 0.20f;
        float headAtHalf = YsmBonePose.blendAdditive(headCur, halfHeadFrame.headAdditive().x(), halfHeadFrame.weight());
        double headLinearHalf = headCur + 0.5 * fullHeadFrame.headAdditive().x();
        double headQuadraticSag = headCur + 0.25 * fullHeadFrame.headAdditive().x();
        checkNear(headAtHalf, headLinearHalf, 1e-5, "w=0.5 headAdditive hits exact 50% linear delta");
        check(Math.abs(headAtHalf - headQuadraticSag) > 0.05, "w=0.5 headAdditive clearly avoids w^2 sag");
    }

    private static void testWineFoxAndSaintBindPosePreservation() {
        float wineRightBindZ = (float) Math.toRadians(18.0);  // +18 deg downward shoulder splay
        float wineLeftBindZ = (float) Math.toRadians(-18.0);  // -18 deg downward shoulder splay
        float saintHeelBindX = (float) Math.toRadians(-22.5); // -22.5 deg YSM radian bind angle of Bedrock [+22.5, 0, 0] heels

        // 1. Wine Fox hanging idle (armRotX = 0): exact +-18 deg bind pose preserved when targetDeltaZ = 0.
        checkNear(YsmBonePose.blendShoulderZ(0.0f, wineRightBindZ, 0.0, 0.0, 1.0), wineRightBindZ, 1e-6,
                "Wine Fox right bindZ (+18 deg) exact at armRotX=0");
        checkNear(YsmBonePose.blendShoulderZ(0.0f, wineLeftBindZ, 0.0, 0.0, 1.0), wineLeftBindZ, 1e-6,
                "Wine Fox left bindZ (-18 deg) exact at armRotX=0");

        // 2. Wine Fox STICKY_BOARD idle: total shoulder angle stays natural (~27 deg, well below 45 deg T-pose),
        //    and widens cleanly during struggle!
        var boardIdle = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, -1.0, 0, 0.08, 1.0, 0.0, 1.0, 1.0);
        var boardStruggle = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                10.0, 4.2, 0, 0.08, 1.0, 0.0, 1.0, 1.0);
        var fIdle = YsmBonePose.fromBodyPose(boardIdle, StrugglePose.MaterialFeel.BOARD);
        var fStrug = YsmBonePose.fromBodyPose(boardStruggle, StrugglePose.MaterialFeel.BOARD);

        float wineIdleR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, fIdle.rightArm().x(), fIdle.rightArm().z(), 1.0);
        float wineIdleL = YsmBonePose.blendShoulderZ(wineLeftBindZ, wineLeftBindZ, fIdle.leftArm().x(), fIdle.leftArm().z(), 1.0);
        float wineStrugR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, fStrug.rightArm().x(), fStrug.rightArm().z(), 1.0);
        check(wineIdleR > wineRightBindZ && wineIdleR < Math.toRadians(40.0),
                "Wine Fox idle right shoulder stays natural (18..40 deg), got " + Math.toDegrees(wineIdleR) + " deg");
        check(wineIdleL < wineLeftBindZ && wineIdleL > -Math.toRadians(40.0),
                "Wine Fox idle left shoulder stays natural (-40..-18 deg), got " + Math.toDegrees(wineIdleL) + " deg");
        check(wineStrugR > wineIdleR + Math.toRadians(4.0),
                "Wine Fox shoulder widens noticeably during struggle: idle=" + Math.toDegrees(wineIdleR)
                        + " deg, struggle=" + Math.toDegrees(wineStrugR) + " deg");

        // 3. Intermediate arm raise (rotX = 1.0 rad): bindZ smoothly attenuated by cos(1.0).
        float midR = YsmBonePose.blendShoulderZ(0.0f, wineRightBindZ, 1.0, 0.12, 1.0);
        checkNear(midR, wineRightBindZ * Math.cos(1.0) + 0.12, 1e-6, "shoulder bindZ attenuates smoothly by cos(rotX)");

        // 4. Overhead (SUBMERGED, armRotX > PI/2): Wine Fox's +18 deg bindZ attenuates completely to 0
        //    so overhead arms splay cleanly OUTWARD (rightZ < 0, leftZ > 0) instead of angling inward!
        var sub = StrugglePose.evaluate(StrugglePose.Stage.SUBMERGED, StrugglePose.MaterialFeel.GRANULAR,
                10.0, 4.2, 0, 1.55, 1.0, 0.0, 0.5, 1.0);
        var fSub = YsmBonePose.fromBodyPose(sub, StrugglePose.MaterialFeel.GRANULAR);
        check(fSub.rightArm().x() > 2.0 && fSub.leftArm().x() > 2.0, "SUBMERGED arms well overhead");
        float wineOverR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, fSub.rightArm().x(), fSub.rightArm().z(), 1.0);
        float wineOverL = YsmBonePose.blendShoulderZ(wineLeftBindZ, wineLeftBindZ, fSub.leftArm().x(), fSub.leftArm().z(), 1.0);
        checkNear(wineOverR, fSub.rightArm().z(), 1e-6, "Wine Fox overhead right bindZ fully attenuated to 0");
        checkNear(wineOverL, fSub.leftArm().z(), 1e-6, "Wine Fox overhead left bindZ fully attenuated to 0");
        check(wineOverR < -0.15 && wineOverL > 0.15,
                "Wine Fox overhead arms splay strictly outward instead of angling inward: r=" + wineOverR + ", l=" + wineOverL);

        // Extreme overhead angle (> PI) still clamps bindZ attenuation to 0 (no cos wrap-around!).
        checkNear(YsmBonePose.blendShoulderZ(0.0f, wineRightBindZ, 5.5, -0.20, 1.0), -0.20, 1e-6,
                "extreme overhead armRotX does not wrap cos back to positive");

        // 5. 21_saint -22.5-degree high-heel bind-pose preservation (Bedrock [+22.5, 0, 0] -> YSM -22.5 deg)!
        checkNear(YsmBonePose.blendToTarget(0.0f, saintHeelBindX, 0.0, 1.0), saintHeelBindX, 1e-6,
                "21_saint -22.5 deg heel preserved exactly when foot delta == 0");
        check(fStrug.rightFoot().x() < -0.28,
                "yanking foot adhesive drag delta is strictly negative/downward: " + fStrug.rightFoot().x());
        float saintBrace = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fStrug.leftFoot().x(), 1.0);
        float saintYank = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fStrug.rightFoot().x(), 1.0);
        check(saintBrace > saintHeelBindX + 0.15 && saintBrace < 0.0f,
                "21_saint bracing foot preserves downward high-heel arch while flattening sole against cushioned knee: " + saintBrace);
        check(saintYank < saintHeelBindX - 0.28 && saintYank < saintBrace - 0.45,
                "21_saint yanking foot adds downward (-rotX) glue drag on top of -22.5 deg heel: yank="
                        + saintYank + ", brace=" + saintBrace);
        // At weight = 0, current animated value is untouched.
        checkNear(YsmBonePose.blendToTarget(0.55f, saintHeelBindX, -0.40, 0.0), 0.55f, 1e-6,
                "weight=0 leaves current bone rotation untouched");
    }

    private static void testBlendHelpersAndNonFiniteSafety() {
        // blendAdditive checks
        checkNear(YsmBonePose.blendAdditive(0.40f, 0.30, 0.0), 0.40f, 1e-6, "blendAdditive w=0 preserves current");
        checkNear(YsmBonePose.blendAdditive(0.40f, 0.30, 0.5), 0.55f, 1e-6, "blendAdditive w=0.5 adds half delta");
        checkNear(YsmBonePose.blendAdditive(0.40f, 0.30, 1.0), 0.70f, 1e-6, "blendAdditive w=1.0 adds full delta");
        checkNear(YsmBonePose.blendAdditive(0.40f, 0.30, -2.0), 0.40f, 1e-6, "blendAdditive negative weight clamps to 0");
        checkNear(YsmBonePose.blendAdditive(0.40f, 0.30, 5.0), 0.70f, 1e-6, "blendAdditive weight>1 clamps to 1");

        // Non-finite & overflow inputs to all 4 blend helpers MUST always yield finite floats.
        float[] badFloats = {Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, 0.3f};
        double[] badDoubles = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, 1.0e300, -1.0e300, 0.5};
        for (float bf : badFloats) {
            for (double bd : badDoubles) {
                for (double bw : new double[]{Double.NaN, Double.POSITIVE_INFINITY, -1.0, 0.0, 0.5, 1.0, 2.0}) {
                    check(Float.isFinite(YsmBonePose.blendToTarget(bf, bf, bd, bw)),
                            "blendToTarget always finite");
                    check(Float.isFinite(YsmBonePose.blendShoulderZ(bf, bf, bd, bd, bw)),
                            "blendShoulderZ always finite");
                    check(Float.isFinite(YsmBonePose.blendAdditive(bf, bd, bw)),
                            "blendAdditive always finite");
                    check(Float.isFinite(YsmBonePose.blendPosY(bf, bd, bw)),
                            "blendPosY always finite");
                }
            }
        }

        // Non-finite & extreme BodyPose fields at normal and tiny weights MUST yield finite anatomically valid Frame.
        double[] extremeVals = {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double bad : extremeVals) {
            for (double w : new double[]{1.0, 2.0e-4}) {
                for (StrugglePose.Stage stage : new StrugglePose.Stage[]{
                        StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.WAIST,
                        StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB}) {
                    var p = new StrugglePose.BodyPose(stage, w, bad,
                            bad, bad, bad,
                            bad, bad, bad, bad,
                            bad, bad, bad, bad, bad, bad,
                            bad, bad, bad, bad,
                            bad, bad,
                            bad, bad);
                    var f = YsmBonePose.fromBodyPose(p, StrugglePose.MaterialFeel.VISCOUS);
                    String ctx = "extreme(" + bad + ", w=" + w + ", " + stage + ")";
                    requireFiniteFrame(f, ctx);
                    check(f.rightForeArm().x() >= 0.0 && f.leftForeArm().x() >= 0.0, ctx + ": elbow >= 0");
                    check(f.rightLowerLeg().x() <= 0.0 && f.leftLowerLeg().x() <= 0.0, ctx + ": knee <= 0");
                }
            }
        }
    }

    private static void testActionContextCrouchSquat() {
        var crouchAction = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0, 0, 0, 0, 0, 0.0);
        var neutralAction = StrugglePose.ActionContext.NEUTRAL;

        // 1. Exact analytical crouch squat on synthetic grounded STICKY_BOARD pose.
        var grounded = syntheticPose(StrugglePose.Stage.STICKY_BOARD, 1.0, 0.0,
                0.10, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.18, 0.0, 0.25, -0.18, 0.0, -0.25,
                0.0, 0.06, 0.0, -0.06);
        var fNeut = YsmBonePose.fromBodyPose(grounded, StrugglePose.MaterialFeel.BOARD, neutralAction);
        var fCrouch = YsmBonePose.fromBodyPose(grounded, StrugglePose.MaterialFeel.BOARD, crouchAction);
        checkNear(fCrouch.allBodyPosY(), -0.25, 1e-12,
                "crouch refinement lowers synthetic zero-bob allBodyPosY by -0.25 * crouch * (1 - rescue) * w");
        checkNear(fCrouch.rightLeg().x(), fNeut.rightLeg().x() + 0.30, 1e-12, "crouch forward thigh squat +0.30");
        checkNear(fCrouch.leftLeg().x(), fNeut.leftLeg().x() + 0.30, 1e-12, "crouch left forward thigh squat +0.30");
        checkNear(fCrouch.rightLowerLeg().x(), fNeut.rightLowerLeg().x() - 0.55, 1e-12, "crouch squat knee bend -0.55");
        checkNear(fCrouch.leftLowerLeg().x(), fNeut.leftLowerLeg().x() - 0.55, 1e-12, "crouch left squat knee bend -0.55");
        checkNear(fCrouch.rightFoot().x(), fNeut.rightFoot().x() + 0.25, 1e-12, "crouch flat-sole ankle dorsiflexion +0.25");
        checkNear(fCrouch.leftFoot().x(), fNeut.leftFoot().x() + 0.25, 1e-12, "crouch left flat-sole ankle dorsiflexion +0.25");
        checkNear(fCrouch.rightForeArm().x(), fNeut.rightForeArm().x() + 0.24, 1e-12, "crouch tight low-brace elbow +0.24");
        checkNear(fCrouch.leftForeArm().x(), fNeut.leftForeArm().x() + 0.24, 1e-12, "crouch left tight low-brace elbow +0.24");
        double shinWorld = fCrouch.rightLeg().x() + fCrouch.rightLowerLeg().x();
        double footWorld = shinWorld + fCrouch.rightFoot().x();
        check(Math.abs(footWorld) < 0.12, "crouch squat keeps sole nearly dead-flat on ground (footWorld=" + footWorld + ")");

        // 2. Real StrugglePose.evaluate with full crouch across STICKY_BOARD, SHALLOW, WAIST, CHEST.
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST
        };
        double[] depths = {0.08, 0.20, 0.55, 1.05};
        for (int i = 0; i < stages.length; i++) {
            var pN = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.MUD, 0.0, -1.0, 0, depths[i], 1.0, neutralAction, 1.0, 1.0);
            var pC = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.MUD, 0.0, -1.0, 0, depths[i], 1.0, crouchAction, 1.0, 1.0);
            var yN = YsmBonePose.fromBodyPose(pN, StrugglePose.MaterialFeel.MUD, neutralAction);
            var yC = YsmBonePose.fromBodyPose(pC, StrugglePose.MaterialFeel.MUD, crouchAction);
            String ctx = "crouch/" + stages[i];
            check(yC.allBodyPosY() >= -1.15 && yC.allBodyPosY() <= -0.55,
                    ctx + ": pure crouch keeps calibrated AllBody drop within [-1.15, -0.55] (got " + yC.allBodyPosY() + ")");
            check(yC.rightLowerLeg().x() < yN.rightLowerLeg().x() - 0.45 && yC.rightLowerLeg().x() >= -1.35 - 1e-12,
                    ctx + ": crouch deep squat knee bend capped within [-1.35, -0.10] (got " + yC.rightLowerLeg().x() + ")");
            check(yC.rightFoot().x() > yN.rightFoot().x() + 0.15,
                    ctx + ": crouch adds flat-sole ankle dorsiflexion (c=" + yC.rightFoot().x() + ", n=" + yN.rightFoot().x() + ")");
            check(yC.rightForeArm().x() > yN.rightForeArm().x() + 0.10,
                    ctx + ": crouch bends elbows tighter in low brace (c="
                            + yC.rightForeArm().x() + ", n=" + yN.rightForeArm().x() + ")");
        }
    }

    private static void testCrouchShallowToWaistKneeContinuity() {
        var crouchAction = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0, 0, 0, 0, 0, 0.0);
        double[][] samples = {
                {0.0, -1.0},   // idle at rest
                {10.0, -1.0},  // idle alternating leg tug
                {10.0, 4.0}    // active struggle
        };
        for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
            for (double[] s : samples) {
                double age = s[0];
                double elapsed = s[1];
                var pShallow = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, feel, age, elapsed, 0, 0.34, 1.0, crouchAction, 1.0, 1.0);
                var pWaist = StrugglePose.evaluate(StrugglePose.Stage.WAIST, feel, age, elapsed, 0, 0.36, 1.0, crouchAction, 1.0, 1.0);
                var yShallow = YsmBonePose.fromBodyPose(pShallow, feel, crouchAction);
                var yWaist = YsmBonePose.fromBodyPose(pWaist, feel, crouchAction);
                String ctx = "crouchContinuity/" + feel + "/age=" + age + "/el=" + elapsed;
                double rDelta = Math.abs(yShallow.rightLowerLeg().x() - yWaist.rightLowerLeg().x());
                double lDelta = Math.abs(yShallow.leftLowerLeg().x() - yWaist.leftLowerLeg().x());
                check(rDelta < 0.20,
                        ctx + ": SHALLOW(0.34) -> WAIST(0.36) right knee transition smooth (<0.20 rad), got delta="
                                + rDelta + " (shallow=" + yShallow.rightLowerLeg().x() + ", waist=" + yWaist.rightLowerLeg().x() + ")");
                check(lDelta < 0.20,
                        ctx + ": SHALLOW(0.34) -> WAIST(0.36) left knee transition smooth (<0.20 rad), got delta="
                                + lDelta + " (shallow=" + yShallow.leftLowerLeg().x() + ", waist=" + yWaist.leftLowerLeg().x() + ")");
                check(Math.abs(yShallow.allBodyPosY() - yWaist.allBodyPosY()) < 0.05,
                        ctx + ": SHALLOW(0.34) -> WAIST(0.36) allBodyPosY smooth (shallow="
                                + yShallow.allBodyPosY() + ", waist=" + yWaist.allBodyPosY() + ")");
            }
        }
    }

    private static void testCrouchedStepMonotonicLiftNoFloorPlunge() {
        var crouchOnly = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0, 0, 0, 0, 0, 0.0);
        var crouchJump = new StrugglePose.ActionContext(0, 0, 0, 1.0, 1.0, 0, 0, 0, 0, 0, 0.0);
        StrugglePose.ActionContext[] contexts = {crouchOnly, crouchJump};
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] lifts = {0.0, 0.04, 0.08, 0.15, 0.23, 0.25, 0.40, 0.60};
        double[][] legLengths = {
                {6.00, 5.00},
                {9.45, 9.20},
                {7.70, 8.70},
                {7.10, 9.35}
        };

        for (int ci = 0; ci < contexts.length; ci++) {
            var act = contexts[ci];
            for (StrugglePose.Stage stage : stages) {
                for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                    double baseThigh = Double.NaN;
                    double baseKnee = Double.NaN;
                    double prevThigh = Double.NEGATIVE_INFINITY;
                    double prevKnee = Double.POSITIVE_INFINITY;
                    double[] baseDy = new double[legLengths.length];

                    for (int li = 0; li < lifts.length; li++) {
                        double lift = lifts[li];
                        var pose = new StrugglePose.BodyPose(
                                stage, 1.0, 0.0,
                                0.0, 0.0, 0.0,
                                0.0, 0.0, 0.0, -0.045,
                                -0.20, 0.0, 0.25,
                                -0.20, 0.0, -0.25,
                                -0.38 * lift, 0.07,
                                0.0, -0.07,
                                lift, 0.0,
                                0.0, 0.0
                        );
                        var f = YsmBonePose.fromBodyPose(pose, feel, act);
                        double thigh = f.rightLeg().x();
                        double knee = f.rightLowerLeg().x();
                        String ctx = "crouchStep[c=" + ci + "]/" + stage + "/" + feel + "/lift=" + lift;

                        if (li == 0) {
                            baseThigh = thigh;
                            baseKnee = knee;
                            check(baseThigh >= 0.30 - 1e-12, ctx + ": crouched planted thigh >= +0.30 (got " + baseThigh + ")");
                            for (int pi = 0; pi < legLengths.length; pi++) {
                                double l1 = legLengths[pi][0];
                                double l2 = legLengths[pi][1];
                                baseDy[pi] = l1 * (1.0 - Math.cos(thigh)) + l2 * (1.0 - Math.cos(thigh + knee));
                            }
                        } else {
                            check(thigh >= baseThigh - 1e-12,
                                    ctx + ": thigh never drops below crouched planted baseline (" + thigh + " < " + baseThigh + ")");
                            check(thigh >= prevThigh - 1e-12,
                                    ctx + ": thigh rises monotonically (" + thigh + " < " + prevThigh + ")");
                            check(knee <= baseKnee + 1e-12,
                                    ctx + ": knee never straightens above crouched planted bend (" + knee + " > " + baseKnee + ")");
                            check(knee <= prevKnee + 1e-12,
                                    ctx + ": knee tucks monotonically deeper (" + knee + " > " + prevKnee + ")");
                            for (int pi = 0; pi < legLengths.length; pi++) {
                                double l1 = legLengths[pi][0];
                                double l2 = legLengths[pi][1];
                                double dy = l1 * (1.0 - Math.cos(thigh)) + l2 * (1.0 - Math.cos(thigh + knee));
                                check(dy >= baseDy[pi] - 1e-12,
                                        ctx + "/prop[" + pi + "]: FK foot Y stays >= planted crouched foot Y (zero floor plunge: dy="
                                                + dy + " < base=" + baseDy[pi] + ")");
                                if (li == lifts.length - 1) {
                                    check(dy > baseDy[pi] + 2.0,
                                            ctx + "/prop[" + pi + "]: high crouched step raises foot clearly above floor (dy="
                                                    + dy + ", base=" + baseDy[pi] + ")");
                                }
                            }
                        }
                        prevThigh = thigh;
                        prevKnee = knee;
                    }
                }
            }
        }
    }

    private static void testCrouchRescueCancellationAndAllBodyPosYCalibration() {
        var crouchOnly = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0.0, 0, 0, 0, 0, 0.0);
        var rescueOnly = new StrugglePose.ActionContext(0, 0, 0, 0, 0.0, 1.0, 0, 0, 0, 0, 0.0);
        var crouchRescue = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 1.0, 0, 0, 0, 0, 0.0);

        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.20, 0.55, 1.05, 1.55, 0.55};

        double[] crouchAges = {0.0, 1.0, 27.2, 36.0, 42.0, 126.0, 210.0, 378.0, 546.0, 630.0, 815.0, 966.0};
        StrugglePose.MaterialFeel[] crouchFeels = {
                StrugglePose.MaterialFeel.GRANULAR, StrugglePose.MaterialFeel.VISCOUS, StrugglePose.MaterialFeel.LIQUID
        };
        for (int i = 0; i < stages.length; i++) {
            // 1. Pure crouch=1, rescue=0 keeps calibrated allBodyPosY within [-1.15, -0.55] across ALL ageTicks & feels!
            for (var feel : crouchFeels) {
                for (double age : crouchAges) {
                    var pC = StrugglePose.evaluate(stages[i], feel,
                            age, -1.0, 0, depths[i], 1.0, crouchOnly, 1.0, 1.0);
                    var idleAct = StrugglePose.selectIdleAct(stages[i], feel, age, 1.0, 1.0);
                    var yC = YsmBonePose.fromBodyPose(pC, feel, crouchOnly, StrugglePose.Style.KNEE_YANK,
                            idleAct, StrugglePose.idleActEnvelope(age));
                    check(yC.allBodyPosY() >= -1.15 && yC.allBodyPosY() <= -0.55,
                            "pureCrouch/" + stages[i] + "/" + feel + "/age=" + age
                                    + ": allBodyPosY within [-1.15, -0.55] (got " + yC.allBodyPosY() + ")");
                    if (stages[i] == StrugglePose.Stage.STICKY_BOARD || stages[i] == StrugglePose.Stage.SHALLOW) {
                        check(yC.allBodyPosY() >= -1.05 && yC.allBodyPosY() <= -0.80,
                                "pureCrouch/" + stages[i] + "/" + feel + "/age=" + age
                                        + ": grounded squat drop matches leg shortening (~-0.97 px, got " + yC.allBodyPosY() + ")");
                    }
                }
            }

            // 2. Combined crouch=1, rescue=1 always lifts upward (allBodyPosY > 0.30), even at negative-breathing trough in LIQUID!
            for (var feel : crouchFeels) {
                for (double age : new double[]{0.0, 10.0, 27.2, 33.6, 126.0, 815.0}) {
                    var pCR = StrugglePose.evaluate(stages[i], feel,
                            age, -1.0, 0, depths[i], 1.0, crouchRescue, 1.0, 1.0);
                    var yCR = YsmBonePose.fromBodyPose(pCR, feel, crouchRescue);
                    check(yCR.allBodyPosY() > 0.30 && yCR.allBodyPosY() <= 1.40 + 1e-12,
                            "crouchRescue/" + stages[i] + "/" + feel + "/age=" + age
                                    + ": rescue cancels crouch drop and lifts upward (got " + yCR.allBodyPosY() + ")");
                }
            }
        }

        // 3. On a fixed BodyPose, rescue=1 completely cancels crouch leg squat and allBodyPosY refinement.
        var fixed = syntheticPose(StrugglePose.Stage.SHALLOW, 1.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.055,
                -2.50, 0.0, -0.30, -2.50, 0.0, 0.30,
                0.16, 0.07, 0.16, -0.07);
        var fR = YsmBonePose.fromBodyPose(fixed, StrugglePose.MaterialFeel.BOARD, rescueOnly);
        var fCR = YsmBonePose.fromBodyPose(fixed, StrugglePose.MaterialFeel.BOARD, crouchRescue);
        checkNear(fCR.allBodyPosY(), fR.allBodyPosY(), 1e-12, "rescue=1 cancels crouch allBodyPosY offset exactly");
        checkNear(fCR.rightLeg().x(), fR.rightLeg().x(), 1e-12, "rescue=1 cancels crouch thigh squat exactly");
        checkNear(fCR.rightLowerLeg().x(), fR.rightLowerLeg().x(), 1e-12, "rescue=1 cancels crouch knee bend exactly");
    }

    private static void testBlendPosYReplacesNativeSneakLinearly() {
        var crouchOnly = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0.0, 0, 0, 0, 0, 0.0);
        var pFull = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, crouchOnly, 1.0, 1.0);
        var fFull = YsmBonePose.fromBodyPose(pFull, StrugglePose.MaterialFeel.BOARD, crouchOnly);
        float ysmNativeSneak = -2.5f;

        // At weight = 0: preserves YSM's native sneak offset unchanged.
        checkNear(YsmBonePose.blendPosY(ysmNativeSneak, 0.0, 0.0), ysmNativeSneak, 1e-6,
                "blendPosY w=0 preserves native YSM sneak posY");

        // At weight = 1: replaces YSM's -2.5 px sneak offset with our calibrated squat (~-0.96 px), NEVER summing to -3.46 px!
        float atFull = YsmBonePose.blendPosY(ysmNativeSneak, fFull.allBodyPosY(), 1.0);
        checkNear(atFull, fFull.allBodyPosY(), 1e-5, "blendPosY w=1 replaces native sneak with exact target posY");
        check(atFull > -1.15f && atFull < -0.55f,
                "blendPosY w=1 does not double-stack native sneak underground (got " + atFull + ")");

        // Across fractional weights: exact linear lerp(ysmNativeSneak, fFull.allBodyPosY(), w) with zero w^2 sag!
        for (double w : new double[]{0.25, 0.50, 0.75}) {
            var pPart = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    0.0, -1.0, 0, 0.08, 1.0, crouchOnly, 1.0, w);
            var fPart = YsmBonePose.fromBodyPose(pPart, StrugglePose.MaterialFeel.BOARD, crouchOnly);
            float blended = YsmBonePose.blendPosY(ysmNativeSneak, fPart.allBodyPosY(), fPart.weight());
            double expected = ysmNativeSneak * (1.0 - w) + fFull.allBodyPosY() * w;
            checkNear(blended, expected, 1e-5, "blendPosY is exact linear lerp without w^2 sag at w=" + w);
        }

        // Even when trapped allBodyPosY crosses 0, weight=1 cleanly clears YSM's residual -2.5 px sneak drop to 0.
        checkNear(YsmBonePose.blendPosY(ysmNativeSneak, 0.0, 1.0), 0.0, 1e-6,
                "blendPosY smoothly replaces native sneak even when trapped posY crosses 0");
    }

    private static void testActionContextRescueExtraction() {
        var rescueAction = new StrugglePose.ActionContext(0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0, 0.0);
        var neutralAction = StrugglePose.ActionContext.NEUTRAL;

        // Non-WEB stages: overhead arm reach, straighter extended elbows, clenched gripping hands,
        // softly trailing knees, steeply downward-pointing toes, elevated AllBody.
        StrugglePose.Stage[] nonWeb = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55};
        for (int i = 0; i < nonWeb.length; i++) {
            var pN = StrugglePose.evaluate(nonWeb[i], StrugglePose.MaterialFeel.VISCOUS, 0.0, 4.0, 0, depths[i], 1.0, neutralAction, 1.0, 1.0);
            var pR = StrugglePose.evaluate(nonWeb[i], StrugglePose.MaterialFeel.VISCOUS, 0.0, 4.0, 0, depths[i], 1.0, rescueAction, 1.0, 1.0);
            var yN = YsmBonePose.fromBodyPose(pN, StrugglePose.MaterialFeel.VISCOUS, neutralAction);
            var yR = YsmBonePose.fromBodyPose(pR, StrugglePose.MaterialFeel.VISCOUS, rescueAction);
            String ctx = "rescue/" + nonWeb[i];

            check(yR.allBodyPosY() > 0.80 && yR.allBodyPosY() <= 1.40 + 1e-12,
                    ctx + ": rescue lifts AllBody sharply upward (got " + yR.allBodyPosY() + ")");
            check(yR.rightArm().x() > 1.80 && yR.leftArm().x() > 1.80,
                    ctx + ": rescue reaches both arms high overhead (r=" + yR.rightArm().x() + ", l=" + yR.leftArm().x() + ")");
            check(yR.rightForeArm().x() >= 0.18 && yR.rightForeArm().x() <= 0.48
                            && yR.leftForeArm().x() >= 0.18 && yR.leftForeArm().x() <= 0.48,
                    ctx + ": rescue extends elbows straighter overhead (r=" + yR.rightForeArm().x() + ", l=" + yR.leftForeArm().x() + ")");
            check(yR.rightHand().x() > 0.16 && yR.leftHand().x() > 0.16,
                    ctx + ": rescue clenches hands firmly gripping rope/rescuer (r=" + yR.rightHand().x() + ", l=" + yR.leftHand().x() + ")");
            check(yR.rightLowerLeg().x() > -0.85 && yR.rightLowerLeg().x() <= -0.10
                            && yR.leftLowerLeg().x() > -0.85 && yR.leftLowerLeg().x() <= -0.10,
                    ctx + ": rescue releases deep tuck into softly trailing knees");
            check(yR.rightFoot().x() < -0.25 && yR.leftFoot().x() < -0.25,
                    ctx + ": rescue points dangling toes steeply downward under suction drag (r=" + yR.rightFoot().x() + ", l=" + yR.leftFoot().x() + ")");

            // Wine Fox overhead rescue arms still splay strictly outward!
            float wineRightBindZ = (float) Math.toRadians(18.0);
            float wineLeftBindZ = (float) Math.toRadians(-18.0);
            float wineR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, yR.rightArm().x(), yR.rightArm().z(), 1.0);
            float wineL = YsmBonePose.blendShoulderZ(wineLeftBindZ, wineLeftBindZ, yR.leftArm().x(), yR.leftArm().z(), 1.0);
            check(wineR < -0.10 && wineL > 0.10, ctx + ": Wine Fox overhead rescue arms splay cleanly outward");
        }

        // Idle rescue knees settle softly near -0.26 and toes steep near -0.30.
        var pBoardRescueIdle = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, rescueAction, 1.0, 1.0);
        var yBoardRescueIdle = YsmBonePose.fromBodyPose(pBoardRescueIdle, StrugglePose.MaterialFeel.BOARD, rescueAction);
        check(yBoardRescueIdle.rightLowerLeg().x() < -0.20 && yBoardRescueIdle.rightLowerLeg().x() > -0.32,
                "idle rescue knees trail softly near -0.26: " + yBoardRescueIdle.rightLowerLeg().x());
        check(yBoardRescueIdle.rightFoot().x() < -0.26 && yBoardRescueIdle.leftFoot().x() < -0.26,
                "idle rescue ankles point steeply downward: " + yBoardRescueIdle.rightFoot().x());

        // WEB stage keeps elbows silk-bound even during rescue while still dangling toes downward.
        var pWebRescue = StrugglePose.evaluate(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                0.0, -1.0, 0, 0.55, 1.0, rescueAction, 1.0, 1.0);
        var yWebRescue = YsmBonePose.fromBodyPose(pWebRescue, StrugglePose.MaterialFeel.WEB, rescueAction);
        check(yWebRescue.rightForeArm().x() >= 0.85 && yWebRescue.leftForeArm().x() >= 0.85,
                "WEB elbows remain silk-bound during rescue (got " + yWebRescue.rightForeArm().x() + ")");
        check(yWebRescue.rightFoot().x() < -0.25 && yWebRescue.leftFoot().x() < -0.25,
                "WEB rescue still drags dangling toes downward");
    }

    private static void testActionContextDirectionalAndMirrorSymmetry() {
        var fwdAction = new StrugglePose.ActionContext(1.0, 0.0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0);
        var backAction = new StrugglePose.ActionContext(-1.0, 0.0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0);
        var leftAction = new StrugglePose.ActionContext(0.0, -1.0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0);
        var rightAction = new StrugglePose.ActionContext(0.0, 1.0, 0, 0, 0, 0, 0, 0, 0, 0, 0.0);

        // 1. Backward (S) vs Forward (W) clear differentiation on torso, elbows, and wrists.
        var pW = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, fwdAction, 1.0, 1.0);
        var pS = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, backAction, 1.0, 1.0);
        var yW = YsmBonePose.fromBodyPose(pW, StrugglePose.MaterialFeel.BOARD, fwdAction);
        var yS = YsmBonePose.fromBodyPose(pS, StrugglePose.MaterialFeel.BOARD, backAction);
        check(yW.upBody().x() < -0.10 && yS.upBody().x() > 0.10,
                "W leans torso forward (-rotX) while S pulls torso backward (+rotX): W=" + yW.upBody().x() + ", S=" + yS.upBody().x());
        check(yS.rightForeArm().x() > yW.rightForeArm().x() + 0.18 && yS.leftForeArm().x() > yW.leftForeArm().x() + 0.18,
                "S bends elbows higher forward than W for backward counterbalance: S=" + yS.rightForeArm().x() + ", W=" + yW.rightForeArm().x());
        check(yS.rightHand().x() > yW.rightHand().x() + 0.08 && yS.leftHand().x() > yW.leftHand().x() + 0.08,
                "S flexes wrists higher than W: S=" + yS.rightHand().x() + ", W=" + yW.rightHand().x());

        // 2. Left (A) vs Right (D) directional articulation + exact 1e-12 mirror symmetry.
        var pA = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, leftAction, 1.0, 1.0);
        var pD = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, rightAction, 1.0, 1.0);
        var yA = YsmBonePose.fromBodyPose(pA, StrugglePose.MaterialFeel.BOARD, leftAction);
        var yD = YsmBonePose.fromBodyPose(pD, StrugglePose.MaterialFeel.BOARD, rightAction);
        check(yA.upBody().y() > 0.10 && yD.upBody().y() < -0.10,
                "A vs D strafe flips torso yaw sign: A=" + yA.upBody().y() + ", D=" + yD.upBody().y());
        check(yA.upBody().z() > 0.10 && yD.upBody().z() < -0.10,
                "A vs D strafe flips torso roll sign: A=" + yA.upBody().z() + ", D=" + yD.upBody().z());
        check(yD.rightForeArm().x() < yD.leftForeArm().x() - 0.30,
                "D strafe extends leading right arm straighter and tucks trailing left elbow tighter: r="
                        + yD.rightForeArm().x() + ", l=" + yD.leftForeArm().x());
        check(yA.leftForeArm().x() < yA.rightForeArm().x() - 0.30,
                "A strafe extends leading left arm straighter and tucks trailing right elbow tighter: l="
                        + yA.leftForeArm().x() + ", r=" + yA.rightForeArm().x());
        check(yD.rightLeg().y() < -0.08 && Math.abs(yD.leftLeg().y()) < 1e-9,
                "D strafe adds outward right knee turnout (-rotY): r=" + yD.rightLeg().y() + ", l=" + yD.leftLeg().y());
        check(yA.leftLeg().y() > 0.08 && Math.abs(yA.rightLeg().y()) < 1e-9,
                "A strafe adds outward left knee turnout (+rotY): l=" + yA.leftLeg().y() + ", r=" + yA.rightLeg().y());
        checkNear(yA.leftLeg().y(), -yD.rightLeg().y(), 1e-12, "live A vs D outward knee turnout exact mirror");
        checkFrameMirror(yD, YsmBonePose.fromBodyPose(mirrorBodyPose(pD), StrugglePose.MaterialFeel.BOARD, leftAction),
                "algebraic A <-> D strafe mirror");

        // Also check active-step strafe with mirrored gaitPhase (+1.0 vs -1.0).
        var aStep = new StrugglePose.ActionContext(0.0, -1.0, 0.6, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, -1.0);
        var dStep = new StrugglePose.ActionContext(0.0, 1.0, 0.6, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0);
        var pAStep = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.VISCOUS, 0.0, -1.0, 0, 0.22, 0.9, aStep, 1.0, 0.85);
        var pDStep = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.VISCOUS, 0.0, -1.0, 0, 0.22, 0.9, dStep, 1.0, 0.85);
        var yAStep = YsmBonePose.fromBodyPose(pAStep, StrugglePose.MaterialFeel.VISCOUS, aStep);
        var yDStep = YsmBonePose.fromBodyPose(pDStep, StrugglePose.MaterialFeel.VISCOUS, dStep);
        check(yDStep.rightLeg().y() < -0.14 && yAStep.leftLeg().y() > 0.14,
                "lifting strafe leg combines lift turnout and strafe turnout");
        checkNear(yAStep.leftLeg().y(), -yDStep.rightLeg().y(), 1e-12, "live A vs D lifting strafe leg turnout exact mirror");
        checkFrameMirror(yDStep, YsmBonePose.fromBodyPose(mirrorBodyPose(pDStep), StrugglePose.MaterialFeel.VISCOUS, aStep),
                "algebraic A <-> D lifting strafe step mirror");

        // 3. Exact 1e-12 algebraic mirror symmetry across ALL 6 stages & ALL 6 feels with full multi-action ActionContext.
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        var richAction = new StrugglePose.ActionContext(-0.6, 0.8, 0.7, 0.5, 0.4, 0.3, 0.6, -0.2, 0.75, 0.15, 2.3);
        var mirroredAction = mirrorActionContext(richAction);
        for (int i = 0; i < stages.length; i++) {
            for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                var p0 = StrugglePose.evaluate(stages[i], feel, 17.5, 4.2, 0, depths[i], 0.9, richAction, 0.35, 0.85);
                var p1 = mirrorBodyPose(p0);
                var f0 = YsmBonePose.fromBodyPose(p0, feel, richAction);
                var f1 = YsmBonePose.fromBodyPose(p1, feel, mirroredAction);
                checkFrameMirror(f0, f1, "richAction " + stages[i] + "/" + feel);
            }
        }
    }

    private static void testActionContextJumpSprintFlinchAndExtremeBounds() {
        var neutral = StrugglePose.ActionContext.NEUTRAL;
        var jump = new StrugglePose.ActionContext(0, 0, 0, 1.0, 0, 0, 0, 0, 0, 0, 0.0);
        var flinch = new StrugglePose.ActionContext(0, 0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0.0);
        var sprint = new StrugglePose.ActionContext(0, 0, 1.0, 0, 0, 0, 0, 0, 0, 0, 0.0);

        var basePose = syntheticPose(StrugglePose.Stage.SHALLOW, 1.0, 0.2,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.30, 0.0, 0.25, -0.30, 0.0, -0.25,
                0.0, 0.06, 0.0, -0.06);
        var yNeut = YsmBonePose.fromBodyPose(basePose, StrugglePose.MaterialFeel.GRANULAR, neutral);
        var yJump = YsmBonePose.fromBodyPose(basePose, StrugglePose.MaterialFeel.GRANULAR, jump);
        var yFlinch = YsmBonePose.fromBodyPose(basePose, StrugglePose.MaterialFeel.GRANULAR, flinch);
        var ySprint = YsmBonePose.fromBodyPose(basePose, StrugglePose.MaterialFeel.GRANULAR, sprint);

        checkNear(yJump.rightForeArm().x(), yNeut.rightForeArm().x() + 0.22, 1e-12, "jumpStrain elbow pump +0.22");
        checkNear(yJump.rightHand().x(), yNeut.rightHand().x() + 0.12, 1e-12, "jumpStrain taut wrist +0.12");
        checkNear(yFlinch.rightForeArm().x(), yNeut.rightForeArm().x() + 0.32, 1e-12, "hurtFlinch involuntary elbow tuck +0.32");
        checkNear(yFlinch.rightHand().x(), yNeut.rightHand().x() + 0.14, 1e-12, "hurtFlinch wrist tense +0.14");
        check(ySprint.rightForeArm().x() > yNeut.rightForeArm().x() + 0.05 && ySprint.rightHand().x() > yNeut.rightHand().x() + 0.03,
                "sprint adds noticeable elbow/wrist drive");

        // Live StrugglePose.evaluate jumpStrain lifts AllBody upward.
        var pJumpLive = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                0.0, -1.0, 0, 0.08, 1.0, jump, 1.0, 1.0);
        var yJumpLive = YsmBonePose.fromBodyPose(pJumpLive, StrugglePose.MaterialFeel.BOARD, jump);
        check(yJumpLive.allBodyPosY() > 0.60 && yJumpLive.allBodyPosY() <= 1.40 + 1e-12,
                "jumpStrain heaves AllBody visibly upward: " + yJumpLive.allBodyPosY());

        // Extreme, adversarial, and non-finite ActionContext sweep across all active stages and feels.
        StrugglePose.ActionContext[] extremeActions = {
                new StrugglePose.ActionContext(Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                        Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN),
                new StrugglePose.ActionContext(Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                        Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY,
                        Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY,
                        Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY),
                new StrugglePose.ActionContext(-1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, 1.0e9, -1.0e9),
                new StrugglePose.ActionContext(1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, -1.0e9, 1.0e9),
                new StrugglePose.ActionContext(-1.0, 1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, 1.0, 1.0, 5.0),
                new StrugglePose.ActionContext(-1.0, -1.0, 1.0, 1.0, 1.0, 1.0, 1.0, -1.0, 1.0, 1.0, 5.0)
        };
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        for (int i = 0; i < stages.length; i++) {
            for (StrugglePose.MaterialFeel feel : StrugglePose.MaterialFeel.values()) {
                for (int ai = 0; ai < extremeActions.length; ai++) {
                    var act = extremeActions[ai];
                    for (double w : new double[]{1.0, 2.0e-4}) {
                        var p = StrugglePose.evaluate(stages[i], feel, 12.0, 4.0, 0, depths[i], 0.85, act, 0.2, w);
                        var f = YsmBonePose.fromBodyPose(p, feel, act);
                        String ctx = "extremeAction[" + ai + "]/" + stages[i] + "/" + feel + "/w=" + w;
                        requireFiniteFrame(f, ctx);
                        check(f.rightForeArm().x() >= 0.0 && f.leftForeArm().x() >= 0.0,
                                ctx + ": elbows strictly >= 0 (r=" + f.rightForeArm().x() + ", l=" + f.leftForeArm().x() + ")");
                        check(f.rightLowerLeg().x() <= 0.0 && f.leftLowerLeg().x() <= 0.0,
                                ctx + ": knees strictly <= 0 (r=" + f.rightLowerLeg().x() + ", l=" + f.leftLowerLeg().x() + ")");
                        check(f.rightHand().x() >= -0.26 - 1e-12 && f.rightHand().x() <= 0.36 + 1e-12
                                        && f.leftHand().x() >= -0.26 - 1e-12 && f.leftHand().x() <= 0.36 + 1e-12,
                                ctx + ": wrists strictly within [-0.26, +0.36]");
                        check(f.rightFoot().x() >= -0.44 - 1e-12 && f.rightFoot().x() <= 0.35 + 1e-12
                                        && f.leftFoot().x() >= -0.44 - 1e-12 && f.leftFoot().x() <= 0.35 + 1e-12,
                                ctx + ": ankles strictly within [-0.44, +0.35]");
                        check(f.allBodyPosY() >= -1.50 - 1e-12 && f.allBodyPosY() <= 1.40 + 1e-12,
                                ctx + ": allBodyPosY strictly within [-1.50, +1.40]");
                    }
                }
            }
        }
    }

    private static void testActionContextLinearBlendZeroQuadraticSag() {
        StrugglePose.ActionContext[] activeContexts = {
                new StrugglePose.ActionContext(-0.5, 0.7, 0.6, 0.4, 0.5, 0.0, 0.5, 0.2, 0.0, 0.0, 1.4),
                new StrugglePose.ActionContext(0.0, -0.6, 0.0, 0.0, 0.0, 0.7, 0.2, -0.3, 0.0, 0.0, 0.8)
        };
        for (int ci = 0; ci < activeContexts.length; ci++) {
            var act = activeContexts[ci];
            var fullPose = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.VISCOUS,
                    11.0, 4.0, 0, 0.22, 0.9, act, 0.7, 1.0);
            var fullFrame = YsmBonePose.fromBodyPose(fullPose, StrugglePose.MaterialFeel.VISCOUS, act);

            for (double w : new double[]{0.25, 0.50, 0.75, 1.0}) {
                var partPose = StrugglePose.evaluate(StrugglePose.Stage.SHALLOW, StrugglePose.MaterialFeel.VISCOUS,
                        11.0, 4.0, 0, 0.22, 0.9, act, 0.7, w);
                var partFrame = YsmBonePose.fromBodyPose(partPose, StrugglePose.MaterialFeel.VISCOUS, act);
                String ctx = "actionLinear[" + ci + "]/w=" + w;

                checkNear(partFrame.weight(), w, 1e-12, ctx + ": weight");
                checkVecNear(partFrame.upBody(), fullFrame.upBody(), 1e-12, ctx + ": upBody");
                checkVecNear(partFrame.upperBody(), fullFrame.upperBody(), 1e-12, ctx + ": upperBody");
                checkVecNear(partFrame.headAdditive(), fullFrame.headAdditive(), 1e-12, ctx + ": headAdditive");
                checkVecNear(partFrame.rightArm(), fullFrame.rightArm(), 1e-12, ctx + ": rightArm");
                checkVecNear(partFrame.rightForeArm(), fullFrame.rightForeArm(), 1e-12, ctx + ": rightForeArm");
                checkVecNear(partFrame.rightHand(), fullFrame.rightHand(), 1e-12, ctx + ": rightHand");
                checkVecNear(partFrame.leftArm(), fullFrame.leftArm(), 1e-12, ctx + ": leftArm");
                checkVecNear(partFrame.leftForeArm(), fullFrame.leftForeArm(), 1e-12, ctx + ": leftForeArm");
                checkVecNear(partFrame.leftHand(), fullFrame.leftHand(), 1e-12, ctx + ": leftHand");
                checkVecNear(partFrame.rightLeg(), fullFrame.rightLeg(), 1e-12, ctx + ": rightLeg");
                checkVecNear(partFrame.rightLowerLeg(), fullFrame.rightLowerLeg(), 1e-12, ctx + ": rightLowerLeg");
                checkVecNear(partFrame.rightFoot(), fullFrame.rightFoot(), 1e-12, ctx + ": rightFoot");
                checkVecNear(partFrame.leftLeg(), fullFrame.leftLeg(), 1e-12, ctx + ": leftLeg");
                checkVecNear(partFrame.leftLowerLeg(), fullFrame.leftLowerLeg(), 1e-12, ctx + ": leftLowerLeg");
                checkVecNear(partFrame.leftFoot(), fullFrame.leftFoot(), 1e-12, ctx + ": leftFoot");

                if (fullFrame.allBodyPosY() > -1.49 && fullFrame.allBodyPosY() < 1.39) {
                    checkNear(partFrame.allBodyPosY(), fullFrame.allBodyPosY() * w, 1e-12,
                            ctx + ": unsaturated allBodyPosY scales strictly linearly with w");
                }

                float curr = 0.15f;
                float bind = -0.08f;
                float blended = YsmBonePose.blendToTarget(curr, bind, partFrame.leftForeArm().x(), partFrame.weight());
                double expected = curr * (1.0 - w) + (bind + fullFrame.leftForeArm().x()) * w;
                checkNear(blended, expected, 1e-5, ctx + ": blendToTarget exact linear (zero w^2 sag)");
            }
        }
    }

    private static void testStyleDelegationAndPulseZeroInvariance() {
        StrugglePose.Style[] allStyles = StrugglePose.Style.values();
        check(allStyles.length == 18, "StrugglePose.Style defines exactly 18 choreographies");

        // 1. 2-arg / 3-arg / 4-arg / null-style / inactive-idle delegation parity with 6-arg overload.
        var richAction = new StrugglePose.ActionContext(-0.4, 0.6, 0.5, 0.3, 0.2, 0.0, 0.4, -0.2, 0.0, 0.0, 1.2);
        var activePose = StrugglePose.evaluate(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS,
                14.0, 4.2, 0, 0.60, 0.9, richAction, 0.8, 0.85, StrugglePose.Style.KNEE_YANK);
        var f2 = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS);
        var f4Neutral = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        var f3 = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS, richAction);
        var f4Knee = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS,
                richAction, StrugglePose.Style.KNEE_YANK);
        var f4Null = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS, richAction, null);
        var f6NullIdle = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS,
                richAction, StrugglePose.Style.KNEE_YANK, null, 0.0);
        var f6ZeroIdle = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS,
                richAction, StrugglePose.Style.KNEE_YANK, StrugglePose.IdleAct.SCAN_FOR_HELP, 0.0);
        var f6NanIdle = YsmBonePose.fromBodyPose(activePose, StrugglePose.MaterialFeel.VISCOUS,
                richAction, StrugglePose.Style.KNEE_YANK, StrugglePose.IdleAct.DESPERATE_WAVE_UP, Double.NaN);
        check(f2.equals(f4Neutral), "2-arg fromBodyPose equals 4-arg with NEUTRAL + KNEE_YANK");
        check(f3.equals(f4Knee), "3-arg fromBodyPose equals 4-arg with KNEE_YANK");
        check(f4Null.equals(f4Knee), "4-arg null style sanitizes identically to KNEE_YANK");
        check(f6NullIdle.equals(f4Knee), "6-arg null idleAct delegates identically to 4-arg");
        check(f6ZeroIdle.equals(f4Knee), "6-arg idleActStrength==0 delegates identically to 4-arg");
        check(f6NanIdle.equals(f4Knee), "6-arg NaN idleActStrength delegates identically to 4-arg");

        // Inactive / null guards across every style + null.
        for (StrugglePose.Style style : allStyles) {
            check(YsmBonePose.fromBodyPose(null, StrugglePose.MaterialFeel.GRANULAR, richAction, style)
                    .equals(YsmBonePose.Frame.ZERO), style + ": null pose -> Frame.ZERO");
            check(YsmBonePose.fromBodyPose(StrugglePose.BodyPose.ZERO, StrugglePose.MaterialFeel.BOARD, richAction, style)
                    .equals(YsmBonePose.Frame.ZERO), style + ": BodyPose.ZERO -> Frame.ZERO");
            check(YsmBonePose.fromBodyPose(null, StrugglePose.MaterialFeel.GRANULAR, richAction, style,
                    StrugglePose.IdleAct.SCAN_FOR_HELP, 1.0).equals(YsmBonePose.Frame.ZERO),
                    style + ": 6-arg null pose -> Frame.ZERO");
        }
        check(YsmBonePose.fromBodyPose(null, null, null, null).equals(YsmBonePose.Frame.ZERO),
                "all-null 4-arg -> Frame.ZERO");
        check(YsmBonePose.fromBodyPose(null, null, null, null, null, Double.NaN).equals(YsmBonePose.Frame.ZERO),
                "all-null 6-arg -> Frame.ZERO");

        // 2. pulse == 0 style invariance (zero start snap & side-independent across ALL 18 styles and ALL 6 stages!).
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        StrugglePose.ActionContext[] idleActions = {
                StrugglePose.ActionContext.NEUTRAL,
                new StrugglePose.ActionContext(0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0),
                new StrugglePose.ActionContext(-0.5, -0.5, 0.0, 0.0, 0.8, 0.0, 0.0, 0.2, 0.0, 0.0, 2.0)
        };
        double[] zeroPulseElapsed = {-1.0, 0.0, 25.0};
        for (int si = 0; si < stages.length; si++) {
            for (StrugglePose.ActionContext act : idleActions) {
                for (double el : zeroPulseElapsed) {
                    var basePose = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.MUD,
                            12.5, el, 0, depths[si], 0.9, act, 0.8, 1.0, StrugglePose.Style.KNEE_YANK);
                    var baseFrame = YsmBonePose.fromBodyPose(basePose, StrugglePose.MaterialFeel.MUD,
                            act, StrugglePose.Style.KNEE_YANK);
                    for (StrugglePose.Style style : allStyles) {
                        // Even with opposite side=1, pulse==0 must stay 100% identical to baseline!
                        var pSame = StrugglePose.evaluate(stages[si], StrugglePose.MaterialFeel.MUD,
                                12.5, el, 1, depths[si], 0.9, act, 0.8, 1.0, style);
                        var fSame = YsmBonePose.fromBodyPose(pSame, StrugglePose.MaterialFeel.MUD, act, style);
                        check(fSame.equals(baseFrame),
                                "pulse==0 invariance failed for " + style + " on " + stages[si] + " el=" + el);
                    }
                }
            }
        }

        // Smooth onset continuity at tiny pulse=1e-4 (zero start pop across all 18 styles).
        var pZero = syntheticPose(StrugglePose.Stage.SHALLOW, 1.0, 0.0,
                0.10, 0.12, -0.06, -0.18, 0.25, -0.14, 0.02,
                -0.95, 0.15, 0.25, -0.25, -0.10, -0.25,
                -0.30, 0.10, 0.08, -0.07);
        var pTiny = syntheticPose(StrugglePose.Stage.SHALLOW, 1.0, 1.0e-4,
                0.10, 0.12, -0.06, -0.18, 0.25, -0.14, 0.02,
                -0.95, 0.15, 0.25, -0.25, -0.10, -0.25,
                -0.30, 0.10, 0.08, -0.07);
        var fZero = YsmBonePose.fromBodyPose(pZero, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        for (StrugglePose.Style style : allStyles) {
            var fTiny = YsmBonePose.fromBodyPose(pTiny, StrugglePose.MaterialFeel.GRANULAR,
                    StrugglePose.ActionContext.NEUTRAL, style);
            double diff = maxFrameDelta(fZero, fTiny);
            check(diff < 1.0e-3, style + ": smooth onset at pulse=1e-4 without snap (diff=" + diff + ")");
        }
    }

    private static void testStyleChoreographyAndPairwiseDifferentiation() {
        StrugglePose.Style[] allStyles = StrugglePose.Style.values();

        // 1. Fixed-BodyPose verification: isolate exact 14-joint style offsets for all 10 choreographies.
        double pulse = 0.90;
        var fixedPose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, pulse,
                0.12, 0.15, -0.08,
                -0.25, 0.35, -0.18, 0.02,
                -1.05, 0.12, 0.28,  // rightArm higher/reaching (YSM +1.05)
                -0.25, -0.10, -0.24, // leftArm lower/trailing (YSM +0.25)
                -0.28, 0.12, 0.06, -0.07,
                0.75, 0.0,           // right leg lifting, left leg bracing
                0.0, 0.0
        );
        YsmBonePose.Frame[] fixedFrames = new YsmBonePose.Frame[allStyles.length];
        for (int i = 0; i < allStyles.length; i++) {
            fixedFrames[i] = YsmBonePose.fromBodyPose(fixedPose, StrugglePose.MaterialFeel.GRANULAR,
                    StrugglePose.ActionContext.NEUTRAL, allStyles[i]);
        }
        var fKnee = fixedFrames[StrugglePose.Style.KNEE_YANK.ordinal()];
        var fHeave = fixedFrames[StrugglePose.Style.BOTH_ARMS_HEAVE.ordinal()];
        var fWrench = fixedFrames[StrugglePose.Style.TORSO_WRENCH.ordinal()];
        var fDouble = fixedFrames[StrugglePose.Style.DOUBLE_JERK.ordinal()];
        var fClaw = fixedFrames[StrugglePose.Style.SURFACE_CLAW.ordinal()];
        var fHeel = fixedFrames[StrugglePose.Style.HEEL_DRAG_PULL.ordinal()];
        var fPry = fixedFrames[StrugglePose.Style.LATERAL_PRY.ordinal()];
        var fThrash = fixedFrames[StrugglePose.Style.FRANTIC_THRASH.ordinal()];
        var fSlump = fixedFrames[StrugglePose.Style.EXHAUSTED_SLUMP_PULL.ordinal()];
        var fSilk = fixedFrames[StrugglePose.Style.SILK_RIP_SHRED.ordinal()];
        var fBreast = fixedFrames[StrugglePose.Style.BREASTSTROKE_SWEEP.ordinal()];
        var fLunge = fixedFrames[StrugglePose.Style.CROSS_REACH_LUNGE.ordinal()];
        var fFlail = fixedFrames[StrugglePose.Style.HIGH_FLAIL_REACH.ordinal()];
        var fSpring = fixedFrames[StrugglePose.Style.CROUCH_SPRING_SURGE.ordinal()];
        var fArch = fixedFrames[StrugglePose.Style.BACK_ARCH_THRUST.ordinal()];
        var fTriple = fixedFrames[StrugglePose.Style.TRIPLE_STUTTER_TUG.ordinal()];
        var fShove = fixedFrames[StrugglePose.Style.SHOULDER_SHOVE_ROLL.ordinal()];
        var fClimb = fixedFrames[StrugglePose.Style.DESPERATE_CLIMB_SCRAMBLE.ordinal()];

        // BOTH_ARMS_HEAVE: 45%/55% pitch split at pulse=1, +0.26*pulse elbows, -0.18*pulse wrists, +0.22*pulse posY.
        var fullPulsePose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 1.0,
                0.12, 0.15, -0.08,
                -0.25, 0.35, -0.18, 0.02,
                -1.05, 0.12, 0.28,
                -0.25, -0.10, -0.24,
                -0.28, 0.12, 0.06, -0.07,
                0.75, 0.0,
                0.0, 0.0
        );
        var fHeaveFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.BOTH_ARMS_HEAVE);
        checkNear(fHeaveFull.upBody().x(), 0.25 * 0.45, 1e-12, "BOTH_ARMS_HEAVE upBody.x == 45% tx at pulse=1");
        checkNear(fHeaveFull.upperBody().x(), 0.25 * 0.55, 1e-12, "BOTH_ARMS_HEAVE upperBody.x == 55% tx at pulse=1");
        checkNear(fHeave.rightForeArm().x(), fKnee.rightForeArm().x() + 0.26 * pulse, 1e-12,
                "BOTH_ARMS_HEAVE power-brace right elbow +0.26*pulse");
        checkNear(fHeave.leftForeArm().x(), fKnee.leftForeArm().x() + 0.26 * pulse, 1e-12,
                "BOTH_ARMS_HEAVE power-brace left elbow +0.26*pulse");
        checkNear(fHeave.rightHand().x(), fKnee.rightHand().x() - 0.18 * pulse, 1e-12,
                "BOTH_ARMS_HEAVE downward push-off right wrist -0.18*pulse");
        checkNear(fHeave.leftHand().x(), fKnee.leftHand().x() - 0.18 * pulse, 1e-12,
                "BOTH_ARMS_HEAVE downward push-off left wrist -0.18*pulse");
        checkNear(fHeave.allBodyPosY(), fKnee.allBodyPosY() + 0.22 * pulse, 1e-12,
                "BOTH_ARMS_HEAVE extra upward allBodyPosY +0.22*pulse");

        // TORSO_WRENCH: 42%/58% yaw split at pulse=1 + opposing roll shear, outward hip turnout -sideSign*0.14*pulse, asymmetric elbows & flexed wrists.
        var fWrenchFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.TORSO_WRENCH);
        checkNear(fWrenchFull.upBody().y(), -0.35 * 0.42, 1e-12, "TORSO_WRENCH upBody.y == 42% ty at pulse=1");
        checkNear(fWrenchFull.upperBody().y(), -0.35 * 0.58, 1e-12, "TORSO_WRENCH upperBody.y == 58% ty at pulse=1");
        checkNear(fWrenchFull.upBody().z() + fWrenchFull.upperBody().z(), -0.18, 1e-12,
                "TORSO_WRENCH opposing roll shear conserves net torso roll");
        check(Math.abs(fWrenchFull.upBody().z() - (-0.18 * 0.60)) > 0.04,
                "TORSO_WRENCH applies unmistakable opposing roll shear between UpBody and UpperBody");
        checkNear(fWrench.rightLeg().y(), fKnee.rightLeg().y() - 0.14 * pulse, 1e-12,
                "TORSO_WRENCH right hip outward turnout -0.14*pulse");
        checkNear(fWrench.leftLeg().y(), fKnee.leftLeg().y() + 0.14 * pulse, 1e-12,
                "TORSO_WRENCH left hip outward turnout +0.14*pulse");
        check(fWrench.rightForeArm().x() > fKnee.rightForeArm().x() + 0.15
                        && (fWrench.rightForeArm().x() - fKnee.rightForeArm().x())
                        > (fWrench.leftForeArm().x() - fKnee.leftForeArm().x()) + 0.15,
                "TORSO_WRENCH snaps pulling elbow asymmetrically tighter than opposite elbow");
        check(fWrench.rightHand().x() > fKnee.rightHand().x() + 0.12,
                "TORSO_WRENCH flexes wrists under wrench tension");

        // DOUBLE_JERK: +0.28*pulse power-tuck elbows, +0.16*pulse clenched wrists, -0.08*pulse lifting ankle drag.
        checkNear(fDouble.rightForeArm().x(), fKnee.rightForeArm().x() + 0.28 * pulse, 1e-12,
                "DOUBLE_JERK crisp right power-tuck elbow +0.28*pulse");
        checkNear(fDouble.leftForeArm().x(), fKnee.leftForeArm().x() + 0.28 * pulse, 1e-12,
                "DOUBLE_JERK crisp left power-tuck elbow +0.28*pulse");
        checkNear(fDouble.rightHand().x(), fKnee.rightHand().x() + 0.16 * pulse, 1e-12,
                "DOUBLE_JERK clenched right wrist +0.16*pulse");
        checkNear(fDouble.rightFoot().x(), fKnee.rightFoot().x() - 0.08 * pulse, 1e-12,
                "DOUBLE_JERK snappier lifting ankle drag -0.08*pulse");
        checkNear(fDouble.leftFoot().x(), fKnee.leftFoot().x(), 1e-12,
                "DOUBLE_JERK leaves planted bracing ankle unaffected");

        // SURFACE_CLAW: lead elbow relaxes -0.24*pulse (clamped >= 0.08), trail elbow pulls +0.22*pulse, lead hand curls +0.20*pulse.
        check(fClaw.rightForeArm().x() < fKnee.rightForeArm().x() - 0.12 && fClaw.rightForeArm().x() >= 0.08 - 1e-12,
                "SURFACE_CLAW lead arm extends straighter forward (clamped >= 0.08): " + fClaw.rightForeArm().x());
        checkNear(fClaw.leftForeArm().x(), fKnee.leftForeArm().x() + 0.22 * pulse, 1e-12,
                "SURFACE_CLAW trailing arm pulls tighter +0.22*pulse");
        checkNear(fClaw.rightHand().x(), fKnee.rightHand().x() + 0.20 * pulse, 1e-12,
                "SURFACE_CLAW lead hand curls inward like clawing fingers +0.20*pulse");
        // Verify exact >= 0.08 floor clamp under low-bend reaching arm + same-side strafe.
        var strafeR = new StrugglePose.ActionContext(0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0);
        var fClawFloor = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.LIQUID,
                strafeR, StrugglePose.Style.SURFACE_CLAW);
        checkNear(fClawFloor.rightForeArm().x(), 0.08, 1e-12, "SURFACE_CLAW reaching elbow clamps cleanly at >= 0.08");

        // HEEL_DRAG_PULL: 70%/30% pitch split at pulse=1, +0.14*pulse balance elbows, +0.22*pulse wrists, deeper lifted knee tuck.
        var fHeelFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.HEEL_DRAG_PULL);
        checkNear(fHeelFull.upBody().x(), 0.25 * 0.70, 1e-12, "HEEL_DRAG_PULL upBody.x == 70% tx at pulse=1");
        checkNear(fHeelFull.upperBody().x(), 0.25 * 0.30, 1e-12, "HEEL_DRAG_PULL upperBody.x == 30% tx at pulse=1");
        checkNear(fHeel.rightForeArm().x(), fKnee.rightForeArm().x() + 0.14 * pulse, 1e-12,
                "HEEL_DRAG_PULL forward-flung balance right elbow +0.14*pulse");
        checkNear(fHeel.rightHand().x(), fKnee.rightHand().x() + 0.22 * pulse, 1e-12,
                "HEEL_DRAG_PULL upward-cocked balancing right wrist +0.22*pulse");
        check(fHeel.rightLowerLeg().x() < fKnee.rightLowerLeg().x() - 0.18,
                "HEEL_DRAG_PULL tucks lifted knee deeper than KNEE_YANK: heel="
                        + fHeel.rightLowerLeg().x() + ", knee=" + fKnee.rightLowerLeg().x());
        checkNear(fHeel.leftLowerLeg().x(), fKnee.leftLowerLeg().x(), 1e-12,
                "HEEL_DRAG_PULL keeps planted knee unchanged");

        // LATERAL_PRY: high arm bends +0.26*pulse, low prying arm extends -0.18*pulse, lifting leg hip turnout -sideSign*0.18*pulse.
        checkNear(fPry.rightForeArm().x(), fKnee.rightForeArm().x() + 0.26 * pulse, 1e-12,
                "LATERAL_PRY high counterbalance arm bends deeper +0.26*pulse");
        checkNear(fPry.leftForeArm().x(), fKnee.leftForeArm().x() - 0.18 * pulse, 1e-12,
                "LATERAL_PRY low prying arm extends straighter -0.18*pulse");
        checkNear(fPry.rightLeg().y(), fKnee.rightLeg().y() - 0.18 * pulse, 1e-12,
                "LATERAL_PRY pronounced outward hip turnout -0.18*pulse on lifting right leg");
        checkNear(fPry.leftLeg().y(), fKnee.leftLeg().y(), 1e-12,
                "LATERAL_PRY leaves planted bracing left leg hip yaw unchanged");

        // FRANTIC_THRASH: +0.24*pulse elbows, +0.18*pulse wrists + roll flick, +0.18*pulse posY bounce.
        checkNear(fThrash.rightForeArm().x(), fKnee.rightForeArm().x() + 0.24 * pulse, 1e-12,
                "FRANTIC_THRASH energetic right elbow pumping +0.24*pulse");
        checkNear(fThrash.rightHand().x(), fKnee.rightHand().x() + 0.18 * pulse, 1e-12,
                "FRANTIC_THRASH wide frantic right wrist flick +0.18*pulse");
        check(Math.abs(fThrash.rightHand().z()) > Math.abs(fKnee.rightHand().z()) + 0.05,
                "FRANTIC_THRASH adds wide wrist roll flick");
        checkNear(fThrash.allBodyPosY(), fKnee.allBodyPosY() + 0.18 * pulse, 1e-12,
                "FRANTIC_THRASH higher panic allBodyPosY bounce +0.18*pulse");

        // EXHAUSTED_SLUMP_PULL: upperBody.x shifts -0.14*pulse forward-down, elbows -0.18*pulse (>= 0.06), wrists -0.20*pulse, posY -0.24*pulse.
        checkNear(fSlump.upperBody().x(), fKnee.upperBody().x() - 0.14 * pulse, 1e-12,
                "EXHAUSTED_SLUMP_PULL hunched upperBody.x -0.14*pulse forward-down");
        check(fSlump.rightForeArm().x() < fKnee.rightForeArm().x() - 0.12 && fSlump.rightForeArm().x() >= 0.06 - 1e-12,
                "EXHAUSTED_SLUMP_PULL sagging relaxed right elbow: " + fSlump.rightForeArm().x());
        checkNear(fSlump.leftForeArm().x(), fKnee.leftForeArm().x() - 0.18 * pulse, 1e-12,
                "EXHAUSTED_SLUMP_PULL sagging relaxed left elbow -0.18*pulse");
        checkNear(fSlump.rightHand().x(), fKnee.rightHand().x() - 0.20 * pulse, 1e-12,
                "EXHAUSTED_SLUMP_PULL limp drooping right wrist -0.20*pulse");
        checkNear(fSlump.allBodyPosY(), fKnee.allBodyPosY() - 0.24 * pulse, 1e-12,
                "EXHAUSTED_SLUMP_PULL heavy allBodyPosY sag -0.24*pulse");
        var fSlumpFloor = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.LIQUID,
                strafeR, StrugglePose.Style.EXHAUSTED_SLUMP_PULL);
        checkNear(fSlumpFloor.rightForeArm().x(), 0.06, 1e-12,
                "EXHAUSTED_SLUMP_PULL sagging elbow clamps cleanly at >= 0.06");

        // SILK_RIP_SHRED: outward foreArm.z flare + tighter +0.24*pulse elbows + tense gripped wrists +0.18*pulse on BOTH tethered and WEB stages.
        checkNear(fSilk.rightForeArm().x(), fKnee.rightForeArm().x() + 0.24 * pulse, 1e-12,
                "SILK_RIP_SHRED tethered tighter elbow tension +0.24*pulse");
        check(fSilk.rightForeArm().z() < fKnee.rightForeArm().z() - 0.10
                        && fSilk.leftForeArm().z() > fKnee.leftForeArm().z() + 0.10,
                "SILK_RIP_SHRED tethered explosive outward elbow flare (foreArm.z)");
        checkNear(fSilk.rightHand().x(), fKnee.rightHand().x() + 0.18 * pulse, 1e-12,
                "SILK_RIP_SHRED tethered tense gripped wrist +0.18*pulse");

        var webPose = StrugglePose.evaluate(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                10.0, 3.8, 0, 0.55, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.SILK_RIP_SHRED);
        var fWebKnee = YsmBonePose.fromBodyPose(webPose, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        var fWebSilk = YsmBonePose.fromBodyPose(webPose, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.SILK_RIP_SHRED);
        check(fWebSilk.rightForeArm().x() > fWebKnee.rightForeArm().x() + 0.18
                        && fWebSilk.leftForeArm().x() > fWebKnee.leftForeArm().x() + 0.18,
                "SILK_RIP_SHRED WEB tighter elbow tension");
        check(fWebSilk.rightForeArm().z() < fWebKnee.rightForeArm().z() - 0.10
                        && fWebSilk.leftForeArm().z() > fWebKnee.leftForeArm().z() + 0.10,
                "SILK_RIP_SHRED WEB outward foreArm.z elbow flare");
        check(fWebSilk.rightHand().x() > fWebKnee.rightHand().x() + 0.04
                        && fWebSilk.leftHand().x() > fWebKnee.leftHand().x() + 0.02
                        && fWebSilk.rightHand().x() >= 0.355 && fWebSilk.leftHand().x() >= 0.355,
                "SILK_RIP_SHRED WEB peak drives both wrists into maximum gripped tension");
        var webMidPose = StrugglePose.evaluate(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                10.0, 0.5, 0, 0.55, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.SILK_RIP_SHRED);
        var fWebMidKnee = YsmBonePose.fromBodyPose(webMidPose, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        var fWebMidSilk = YsmBonePose.fromBodyPose(webMidPose, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.SILK_RIP_SHRED);
        checkNear(fWebMidSilk.rightHand().x(), fWebMidKnee.rightHand().x() + 0.18 * webMidPose.pulse(), 1e-12,
                "SILK_RIP_SHRED WEB mid-pulse right wrist adds exact +0.18*pulse");
        checkNear(fWebMidSilk.leftHand().x(), fWebMidKnee.leftHand().x() + 0.18 * webMidPose.pulse(), 1e-12,
                "SILK_RIP_SHRED WEB mid-pulse left wrist adds exact +0.18*pulse");

        // BREASTSTROKE_SWEEP: wide-sweeping outward elbow flare, palms-out pushing wrists, balanced wide knee tuck.
        var fBreastFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.BREASTSTROKE_SWEEP);
        checkNear(fBreastFull.upBody().x(), 0.25 * 0.52, 1e-12, "BREASTSTROKE_SWEEP upBody.x == 52% tx at pulse=1");
        checkNear(fBreastFull.upperBody().x(), 0.25 * 0.48, 1e-12, "BREASTSTROKE_SWEEP upperBody.x == 48% tx at pulse=1");
        checkNear(fBreast.allBodyPosY(), fKnee.allBodyPosY() + 0.14 * pulse, 1e-12,
                "BREASTSTROKE_SWEEP buoyant posY lift +0.14*pulse");
        checkNear(fBreast.rightForeArm().x(), fKnee.rightForeArm().x() + 0.16 * pulse, 1e-12,
                "BREASTSTROKE_SWEEP curved sweep right elbow +0.16*pulse");
        check(fBreast.rightForeArm().y() < fKnee.rightForeArm().y() - 0.08
                        && fBreast.leftForeArm().y() > fKnee.leftForeArm().y() + 0.08,
                "BREASTSTROKE_SWEEP flares both forearms outward in yaw");
        check(fBreast.rightForeArm().z() < fKnee.rightForeArm().z() - 0.12
                        && fBreast.leftForeArm().z() > fKnee.leftForeArm().z() + 0.12,
                "BREASTSTROKE_SWEEP wide outward elbow flare in roll");
        checkNear(fBreast.rightHand().x(), fKnee.rightHand().x() - 0.16 * pulse, 1e-12,
                "BREASTSTROKE_SWEEP palms-out pushing right wrist -0.16*pulse");
        check(fBreast.rightHand().z() > fKnee.rightHand().z() + 0.08
                        && fBreast.leftHand().z() < fKnee.leftHand().z() - 0.08,
                "BREASTSTROKE_SWEEP palms-out wrist roll flare");
        checkNear(fBreast.rightLeg().y(), fKnee.rightLeg().y() - 0.16 * pulse, 1e-12,
                "BREASTSTROKE_SWEEP balanced wide right hip turnout -0.16*pulse");
        checkNear(fBreast.leftLeg().y(), fKnee.leftLeg().y() + 0.16 * pulse, 1e-12,
                "BREASTSTROKE_SWEEP balanced wide left hip turnout +0.16*pulse");
        check(fBreast.rightLowerLeg().x() < fKnee.rightLowerLeg().x() - 0.12
                        && fBreast.leftLowerLeg().x() < fKnee.leftLowerLeg().x() - 0.07,
                "BREASTSTROKE_SWEEP balanced frog-style knee tuck on both legs");

        // CROSS_REACH_LUNGE: extended reaching lead elbow, sharply bent trailing elbow, diagonal upper-spine twist shear.
        var fLungeFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.CROSS_REACH_LUNGE);
        checkNear(fLungeFull.upBody().x(), 0.25 * 0.48, 1e-12, "CROSS_REACH_LUNGE upBody.x == 48% tx at pulse=1");
        checkNear(fLungeFull.upBody().y(), -0.35 * 0.38, 1e-12, "CROSS_REACH_LUNGE upBody.y == 38% ty at pulse=1");
        checkNear(fLungeFull.upperBody().y(), -0.35 * 0.62, 1e-12, "CROSS_REACH_LUNGE upperBody.y == 62% ty at pulse=1");
        checkNear(fLungeFull.upBody().z() + fLungeFull.upperBody().z(), -0.18, 1e-12,
                "CROSS_REACH_LUNGE diagonal roll shear conserves net torso roll");
        check(Math.abs(fLungeFull.upBody().z() - (-0.18 * 0.60)) > 0.02,
                "CROSS_REACH_LUNGE drives diagonal spine roll shear");
        check(fLunge.rightForeArm().x() < fKnee.rightForeArm().x() - 0.14 && fLunge.rightForeArm().x() >= 0.06 - 1e-12,
                "CROSS_REACH_LUNGE extends reaching lead elbow far forward: " + fLunge.rightForeArm().x());
        checkNear(fLunge.leftForeArm().x(), fKnee.leftForeArm().x() + 0.38 * pulse, 1e-12,
                "CROSS_REACH_LUNGE sharply bends trailing counterbalance elbow +0.38*pulse");
        var midPulsePose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 0.35,
                0.12, 0.15, -0.08,
                -0.25, 0.35, -0.18, 0.02,
                -1.05, 0.12, 0.28,
                -0.25, -0.10, -0.24,
                -0.28, 0.12, 0.06, -0.07,
                0.75, 0.0,
                0.0, 0.0
        );
        var fMidKnee = YsmBonePose.fromBodyPose(midPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        var fMidLunge = YsmBonePose.fromBodyPose(midPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.CROSS_REACH_LUNGE);
        checkNear(fLunge.rightHand().x(), fKnee.rightHand().x() - 0.16 * pulse, 1e-12,
                "CROSS_REACH_LUNGE opens reaching lead hand -0.16*pulse");
        checkNear(fLunge.leftHand().x(), 0.36, 1e-12,
                "CROSS_REACH_LUNGE trailing counterbalance wrist reaches +0.36 anatomical ceiling at high pulse");
        checkNear(fMidLunge.leftHand().x(), fMidKnee.leftHand().x() + 0.16 * 0.35, 1e-12,
                "CROSS_REACH_LUNGE mid-pulse trailing wrist adds exact +0.16*pulse");
        var fLungeFloor = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.LIQUID,
                strafeR, StrugglePose.Style.CROSS_REACH_LUNGE);
        checkNear(fLungeFloor.rightForeArm().x(), 0.06, 1e-12,
                "CROSS_REACH_LUNGE reaching lead elbow clamps cleanly at >= 0.06");

        // HIGH_FLAIL_REACH: high open elbows, skyward splayed wrists, upward chest lift (stylePosY > 0).
        var fFlailFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.HIGH_FLAIL_REACH);
        checkNear(fFlailFull.upBody().x(), 0.25 * 0.46, 1e-12, "HIGH_FLAIL_REACH upBody.x == 46% tx at pulse=1");
        checkNear(fFlail.allBodyPosY(), fKnee.allBodyPosY() + 0.28 * pulse, 1e-12,
                "HIGH_FLAIL_REACH upward chest lift +0.28*pulse");
        check(fFlail.rightForeArm().x() < fKnee.rightForeArm().x() - 0.12 && fFlail.rightForeArm().x() >= 0.08 - 1e-12,
                "HIGH_FLAIL_REACH opens right elbow skyward: " + fFlail.rightForeArm().x());
        checkNear(fFlail.leftForeArm().x(), fKnee.leftForeArm().x() - 0.22 * pulse, 1e-12,
                "HIGH_FLAIL_REACH opens left elbow skyward -0.22*pulse");
        check(fFlail.rightHand().x() < fKnee.rightHand().x() - 0.14 && fFlail.leftHand().x() < fKnee.leftHand().x() - 0.14,
                "HIGH_FLAIL_REACH splays both wrists open skyward");
        checkNear(fFlail.rightFoot().x(), fKnee.rightFoot().x() - 0.06 * pulse, 1e-12,
                "HIGH_FLAIL_REACH stretches lifting ankle downward -0.06*pulse");

        // CROUCH_SPRING_SURGE: coiled deep knee flexion, flexed bracing elbows, dip-to-surge torso lift modulation.
        check(fSpring.leftLowerLeg().x() < fKnee.leftLowerLeg().x() - 0.20,
                "CROUCH_SPRING_SURGE deepens coiled bracing knee flexion");
        check(fSpring.rightLowerLeg().x() < fKnee.rightLowerLeg().x() - 0.15,
                "CROUCH_SPRING_SURGE deepens coiled lifting knee tuck");
        checkNear(fSpring.leftLeg().x(), fKnee.leftLeg().x() + 0.14 * pulse, 1e-12,
                "CROUCH_SPRING_SURGE loads coiled bracing thigh +0.14*pulse");
        checkNear(fSpring.leftFoot().x(), fKnee.leftFoot().x() + 0.14 * pulse, 1e-12,
                "CROUCH_SPRING_SURGE dorsiflexes coiled bracing sole +0.14*pulse");
        check(fSpring.rightForeArm().x() > fKnee.rightForeArm().x() + 0.18
                        && fSpring.leftForeArm().x() > fKnee.leftForeArm().x() + 0.18,
                "CROUCH_SPRING_SURGE braces both elbows tightly");
        var springDipPose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 1.0,
                0.20, 0.0, 0.0,
                0.35, 0.0, 0.0, 0.0, // vanilla +0.35 forward lean -> YSM tx = -0.35 (coiled dip)
                -0.30, 0.0, 0.24, -0.30, 0.0, -0.24,
                -0.10, 0.08, 0.0, -0.08,
                0.40, 0.0, 0.0, 0.0
        );
        var springLaunchPose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 1.0,
                -0.20, 0.0, 0.0,
                -0.35, 0.0, 0.0, 0.0, // vanilla -0.35 arch/rise -> YSM tx = +0.35 (spring launch)
                -0.30, 0.0, 0.24, -0.30, 0.0, -0.24,
                -0.10, 0.08, 0.0, -0.08,
                0.40, 0.0, 0.0, 0.0
        );
        var fSpringDip = YsmBonePose.fromBodyPose(springDipPose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.CROUCH_SPRING_SURGE);
        var fSpringLaunch = YsmBonePose.fromBodyPose(springLaunchPose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.CROUCH_SPRING_SURGE);
        check(fSpringDip.allBodyPosY() < -0.40 && fSpringLaunch.allBodyPosY() > 0.20,
                "CROUCH_SPRING_SURGE modulates torso lift from coiled dip (" + fSpringDip.allBodyPosY()
                        + ") to upward surge (" + fSpringLaunch.allBodyPosY() + ")");
        check(fSpringDip.rightForeArm().x() > fSpringLaunch.rightForeArm().x() + 0.16,
                "CROUCH_SPRING_SURGE coils elbows tighter in dip than during upward surge");

        // BACK_ARCH_THRUST: dramatic 35/65 back-arch + upper-chest reverse arch, open chest elbows, vertical knee drive & downward toes.
        var fArchFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.BACK_ARCH_THRUST);
        checkNear(fArchFull.upBody().x(), 0.25 * 0.35, 1e-12, "BACK_ARCH_THRUST upBody.x == 35% tx at pulse=1");
        checkNear(fArchFull.upperBody().x(), 0.25 * 0.65 + 0.12, 1e-12,
                "BACK_ARCH_THRUST upperBody.x == 65% tx + 0.12 reverse chest arch at pulse=1");
        checkNear(fArch.allBodyPosY(), fKnee.allBodyPosY() + 0.24 * pulse, 1e-12,
                "BACK_ARCH_THRUST chest-thrust posY +0.24*pulse");
        checkNear(fArch.leftForeArm().x(), fKnee.leftForeArm().x() - 0.14 * pulse, 1e-12,
                "BACK_ARCH_THRUST opens chest elbows -0.14*pulse");
        check(fArch.rightForeArm().z() > fKnee.rightForeArm().z() + 0.04
                        && fArch.leftForeArm().z() < fKnee.leftForeArm().z() - 0.04,
                "BACK_ARCH_THRUST opens forearms externally across chest");
        check(fArch.rightLeg().x() > fKnee.rightLeg().x() + 0.05
                        && fArch.rightLowerLeg().x() < fKnee.rightLowerLeg().x() - 0.15,
                "BACK_ARCH_THRUST drives strong vertical thigh lift & deep vertical knee tuck");
        checkNear(fArch.rightFoot().x(), fKnee.rightFoot().x() - 0.12 * pulse, 1e-12,
                "BACK_ARCH_THRUST drags lifting toe downward -0.12*pulse");

        // TRIPLE_STUTTER_TUG: crisp sharp-flexed elbows, taut clenched wrists, lively hip/ankle yank.
        var fTripleFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.TRIPLE_STUTTER_TUG);
        checkNear(fTripleFull.upBody().y(), -0.35 * 0.50, 1e-12, "TRIPLE_STUTTER_TUG crisp 50/50 torso yaw snap");
        checkNear(fTriple.allBodyPosY(), fKnee.allBodyPosY() + 0.12 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG staccato posY jolt +0.12*pulse");
        checkNear(fTriple.rightForeArm().x(), fKnee.rightForeArm().x() + 0.36 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG crisp sharp-flexed right elbow +0.36*pulse");
        checkNear(fTriple.leftForeArm().x(), fKnee.leftForeArm().x() + 0.36 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG crisp sharp-flexed left elbow +0.36*pulse");
        checkNear(fTriple.rightHand().x(), fKnee.rightHand().x() + 0.24 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG taut clenched right wrist +0.24*pulse");
        checkNear(fTriple.rightLeg().y(), fKnee.rightLeg().y() - 0.12 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG lively lifting hip yank -0.12*pulse");
        checkNear(fTriple.leftLeg().y(), fKnee.leftLeg().y(), 1e-12,
                "TRIPLE_STUTTER_TUG leaves planted bracing hip yaw unchanged");
        checkNear(fTriple.rightFoot().x(), fKnee.rightFoot().x() - 0.14 * pulse, 1e-12,
                "TRIPLE_STUTTER_TUG snappy lifting ankle yank -0.14*pulse");
        checkNear(fTriple.leftFoot().x(), fKnee.leftFoot().x(), 1e-12,
                "TRIPLE_STUTTER_TUG leaves planted bracing ankle unchanged");

        // SHOULDER_SHOVE_ROLL: asymmetric tucked ramming shoulder/elbow vs wide high counter-elbow, pronounced roll shear.
        var fShoveFull = YsmBonePose.fromBodyPose(fullPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.SHOULDER_SHOVE_ROLL);
        checkNear(fShoveFull.upBody().z() + fShoveFull.upperBody().z(), -0.18, 1e-12,
                "SHOULDER_SHOVE_ROLL pronounced roll shear conserves net torso roll");
        check(Math.abs(fShoveFull.upBody().z() - (-0.18 * 0.60)) > 0.08,
                "SHOULDER_SHOVE_ROLL drives pronounced torso roll shear (>0.08 rad)");
        checkNear(fShove.allBodyPosY(), fKnee.allBodyPosY() - 0.10 * pulse, 1e-12,
                "SHOULDER_SHOVE_ROLL heavy ramming drop -0.10*pulse");
        check(fShove.rightForeArm().x() < fKnee.rightForeArm().x() - 0.10,
                "SHOULDER_SHOVE_ROLL opens high counter-elbow wide");
        checkNear(fShove.leftForeArm().x(), fKnee.leftForeArm().x() + 0.34 * pulse, 1e-12,
                "SHOULDER_SHOVE_ROLL tucks low ramming elbow tightly +0.34*pulse");
        check(fShove.rightForeArm().z() < fKnee.rightForeArm().z() - 0.10,
                "SHOULDER_SHOVE_ROLL flares high counter-elbow outward");
        checkNear(fShove.rightHand().x(), fKnee.rightHand().x() - 0.14 * pulse, 1e-12,
                "SHOULDER_SHOVE_ROLL opens high counter-wrist -0.14*pulse");
        checkNear(fShove.leftHand().x(), 0.36, 1e-12,
                "SHOULDER_SHOVE_ROLL clenches low ramming wrist to +0.36 anatomical ceiling at high pulse");
        var fMidShove = YsmBonePose.fromBodyPose(midPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.SHOULDER_SHOVE_ROLL);
        checkNear(fMidShove.leftHand().x(), fMidKnee.leftHand().x() + 0.18 * 0.35, 1e-12,
                "SHOULDER_SHOVE_ROLL mid-pulse low ramming wrist adds exact +0.18*pulse");
        checkNear(fShove.rightLeg().y(), fKnee.rightLeg().y() - 0.10 * pulse, 1e-12,
                "SHOULDER_SHOVE_ROLL braces right hip outward -0.10*pulse");

        // DESPERATE_CLIMB_SCRAMBLE: alternating high climbing elbows, clawing flexed wrists, high-drive vertical knee tuck.
        checkNear(fClimb.allBodyPosY(), fKnee.allBodyPosY() + 0.20 * pulse, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE climbing posY lift +0.20*pulse");
        checkNear(fClimb.rightForeArm().x(), fKnee.rightForeArm().x() + 0.14 * pulse, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE climbing hook on high arm +0.14*pulse");
        checkNear(fClimb.leftForeArm().x(), fKnee.leftForeArm().x() + 0.34 * pulse, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE forceful crank on pulling arm +0.34*pulse");
        checkNear(fClimb.rightHand().x(), fKnee.rightHand().x() + 0.24 * pulse, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE clawing high reaching wrist +0.24*pulse");
        checkNear(fClimb.leftHand().x(), 0.36, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE gripping pulling wrist reaches +0.36 anatomical ceiling at high pulse");
        var fMidClimb = YsmBonePose.fromBodyPose(midPulsePose, StrugglePose.MaterialFeel.GRANULAR,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.DESPERATE_CLIMB_SCRAMBLE);
        checkNear(fMidClimb.leftHand().x(), fMidKnee.leftHand().x() + 0.14 * 0.35, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE mid-pulse pulling wrist adds exact +0.14*pulse");
        check(fClimb.rightLeg().x() > fKnee.rightLeg().x() + 0.05
                        && fClimb.rightLowerLeg().x() < fKnee.rightLowerLeg().x() - 0.18,
                "DESPERATE_CLIMB_SCRAMBLE high-drive vertical knee tuck");
        checkNear(fClimb.rightFoot().x(), fKnee.rightFoot().x() - 0.10 * pulse, 1e-12,
                "DESPERATE_CLIMB_SCRAMBLE climbing toe scrape -0.10*pulse");

        // 2. Full 153-pair differentiation matrix (18 * 17 / 2): EVERY style pair visibly differs on BOTH fixed BodyPose AND live StrugglePose.evaluate!
        int stylePairs = 0;
        YsmBonePose.Frame[] liveBoardFrames = new YsmBonePose.Frame[allStyles.length];
        for (int i = 0; i < allStyles.length; i++) {
            var livePose = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    10.0, 3.6, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, allStyles[i]);
            liveBoardFrames[i] = YsmBonePose.fromBodyPose(livePose, StrugglePose.MaterialFeel.BOARD,
                    StrugglePose.ActionContext.NEUTRAL, allStyles[i]);
        }
        for (int i = 0; i < allStyles.length; i++) {
            if (allStyles[i] != StrugglePose.Style.KNEE_YANK) {
                double vsBaseFixed = maxFrameDelta(fixedFrames[i], fKnee);
                double vsBaseLive = maxFrameDelta(liveBoardFrames[i], liveBoardFrames[StrugglePose.Style.KNEE_YANK.ordinal()]);
                check(vsBaseFixed > 0.08, allStyles[i] + " clearly differs from KNEE_YANK on fixed pose (maxDelta=" + vsBaseFixed + ")");
                check(vsBaseLive > 0.12, allStyles[i] + " clearly differs from KNEE_YANK on live pose (maxDelta=" + vsBaseLive + ")");
            }
            for (int j = i + 1; j < allStyles.length; j++) {
                stylePairs++;
                double pairFixed = maxFrameDelta(fixedFrames[i], fixedFrames[j]);
                double pairLive = maxFrameDelta(liveBoardFrames[i], liveBoardFrames[j]);
                check(pairFixed > 0.05, allStyles[i] + " vs " + allStyles[j]
                        + " distinct in 14-joint YSM math (fixed maxDelta=" + pairFixed + ")");
                check(pairLive > 0.10, allStyles[i] + " vs " + allStyles[j]
                        + " distinct in full live choreography (live maxDelta=" + pairLive + ")");
            }
        }
        check(stylePairs == 153, "verified all 153 style pairs (18 * 17 / 2)");

        // Key contrasting style oppositions across existing and new styles.
        check(fHeave.allBodyPosY() > fSlump.allBodyPosY() + 0.35
                        && fHeave.rightForeArm().x() > fSlump.rightForeArm().x() + 0.30,
                "BOTH_ARMS_HEAVE vs EXHAUSTED_SLUMP_PULL strongly oppose in heave & elbow energy");
        double clawDeltaDiff = (fClaw.rightForeArm().x() - fKnee.rightForeArm().x())
                - (fClaw.leftForeArm().x() - fKnee.leftForeArm().x());
        double pryDeltaDiff = (fPry.rightForeArm().x() - fKnee.rightForeArm().x())
                - (fPry.leftForeArm().x() - fKnee.leftForeArm().x());
        double shoveDeltaDiff = (fShove.rightForeArm().x() - fKnee.rightForeArm().x())
                - (fShove.leftForeArm().x() - fKnee.leftForeArm().x());
        check(clawDeltaDiff < -0.30 && pryDeltaDiff > 0.35,
                "SURFACE_CLAW vs LATERAL_PRY drive opposite high/low elbow asymmetry (claw="
                        + clawDeltaDiff + ", pry=" + pryDeltaDiff + ")");
        check(shoveDeltaDiff < -0.35 && pryDeltaDiff > 0.35,
                "SHOULDER_SHOVE_ROLL vs LATERAL_PRY drive opposite ram-low vs pry-high elbow asymmetry (shove="
                        + shoveDeltaDiff + ", pry=" + pryDeltaDiff + ")");
        check(fArch.upperBody().x() > fSlump.upperBody().x() + 0.25,
                "BACK_ARCH_THRUST vs EXHAUSTED_SLUMP_PULL oppose strongly in upper-spine arch vs hunch");
        check(fLunge.rightHand().x() < fClaw.rightHand().x() - 0.28,
                "CROSS_REACH_LUNGE open reach contrasts sharply with SURFACE_CLAW curled claw hand");
        check(fHeave.upperBody().x() > fHeel.upperBody().x() + 0.05
                        && fHeave.rightHand().x() < fHeel.rightHand().x() - 0.30,
                "BOTH_ARMS_HEAVE vs HEEL_DRAG_PULL strongly contrast spine arch & wrist flexion");
    }

    private static void testAllStylesAnatomicalSafetyAndBindPoses() {
        StrugglePose.Style[] allStyles = StrugglePose.Style.values();
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        StrugglePose.MaterialFeel[] stageFeels = {
                StrugglePose.MaterialFeel.BOARD, StrugglePose.MaterialFeel.VISCOUS, StrugglePose.MaterialFeel.MUD,
                StrugglePose.MaterialFeel.GRANULAR, StrugglePose.MaterialFeel.LIQUID, StrugglePose.MaterialFeel.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        double[] elapsedSamples = {1.8, 3.6, 5.2, 8.5};
        double[][] legLengths = {
                {6.00, 5.00},
                {9.45, 9.20},
                {7.70, 8.70},
                {7.10, 9.35}
        };
        float wineRightBindZ = (float) Math.toRadians(18.0);
        float wineLeftBindZ = (float) Math.toRadians(-18.0);
        float saintHeelBindX = (float) Math.toRadians(-22.5);

        for (StrugglePose.Style style : allStyles) {
            for (int si = 0; si < stages.length; si++) {
                StrugglePose.Stage stage = stages[si];
                StrugglePose.MaterialFeel feel = stageFeels[si];
                for (int side = 0; side <= 1; side++) {
                    for (double el : elapsedSamples) {
                        var pose = StrugglePose.evaluate(stage, feel, 10.0, el, side, depths[si],
                                0.95, StrugglePose.ActionContext.NEUTRAL, 0.35, 1.0, style);
                        var f = YsmBonePose.fromBodyPose(pose, feel, StrugglePose.ActionContext.NEUTRAL, style);
                        String ctx = "safety/" + style + "/" + stage + "/s=" + side + "/el=" + el;
                        requireFiniteFrame(f, ctx);

                        check(f.rightForeArm().x() >= 0.0 && f.leftForeArm().x() >= 0.0
                                        && f.rightForeArm().x() <= 1.48 + 1e-12 && f.leftForeArm().x() <= 1.48 + 1e-12,
                                ctx + ": elbows strictly within [0, 1.48]: r=" + f.rightForeArm().x() + ", l=" + f.leftForeArm().x());
                        check(f.rightLowerLeg().x() <= 0.0 && f.leftLowerLeg().x() <= 0.0
                                        && f.rightLowerLeg().x() >= -2.52 - 1e-12 && f.leftLowerLeg().x() >= -2.52 - 1e-12,
                                ctx + ": knees strictly within [-2.52, 0]: r=" + f.rightLowerLeg().x() + ", l=" + f.leftLowerLeg().x());
                        check(f.rightHand().x() >= -0.26 - 1e-12 && f.rightHand().x() <= 0.36 + 1e-12
                                        && f.leftHand().x() >= -0.26 - 1e-12 && f.leftHand().x() <= 0.36 + 1e-12,
                                ctx + ": wrists within [-0.26, +0.36]");
                        check(f.rightFoot().x() >= -0.44 - 1e-12 && f.rightFoot().x() <= 0.35 + 1e-12
                                        && f.leftFoot().x() >= -0.44 - 1e-12 && f.leftFoot().x() <= 0.35 + 1e-12,
                                ctx + ": ankles within [-0.44, +0.35]");
                        check(f.allBodyPosY() >= -1.50 - 1e-12 && f.allBodyPosY() <= 1.40 + 1e-12,
                                ctx + ": allBodyPosY within [-1.50, +1.40]: " + f.allBodyPosY());

                        // Wine Fox +-18 deg bind pose safety: finite everywhere, overhead strictly outward on SUBMERGED.
                        float wineR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, f.rightArm().x(), f.rightArm().z(), 1.0);
                        float wineL = YsmBonePose.blendShoulderZ(wineLeftBindZ, wineLeftBindZ, f.leftArm().x(), f.leftArm().z(), 1.0);
                        check(Float.isFinite(wineR) && Float.isFinite(wineL)
                                        && Math.abs(wineR) < Math.toRadians(70.0) && Math.abs(wineL) < Math.toRadians(70.0),
                                ctx + ": Wine Fox shoulder Z stays natural & bounded: r=" + Math.toDegrees(wineR) + ", l=" + Math.toDegrees(wineL));
                        if (stage == StrugglePose.Stage.SUBMERGED) {
                            check(wineR < -0.10 && wineL > 0.10,
                                    ctx + ": Wine Fox SUBMERGED overhead arms splay strictly outward: r=" + wineR + ", l=" + wineL);
                        }

                        // 21_saint -22.5 deg high-heel bind pose safety: finite & strictly bounded everywhere.
                        float saintR = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, f.rightFoot().x(), 1.0);
                        float saintL = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, f.leftFoot().x(), 1.0);
                        check(Float.isFinite(saintR) && Float.isFinite(saintL)
                                        && saintR >= saintHeelBindX - 0.45f && saintR <= 0.0f
                                        && saintL >= saintHeelBindX - 0.45f && saintL <= 0.0f,
                                ctx + ": 21_saint -22.5 deg heel stays downward-arched and bounded: r=" + saintR + ", l=" + saintL);
                    }
                }
            }

            // Peak STICKY_BOARD vertical leg lift trajectory (zFoot directly under hip with ZERO forward kick)
            // + 21_saint yank-vs-brace ankle separation across ALL 18 styles and ALL 4 model leg proportions!
            var peakBoard = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                    10.0, 4.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, style);
            var fPeak = YsmBonePose.fromBodyPose(peakBoard, StrugglePose.MaterialFeel.BOARD,
                    StrugglePose.ActionContext.NEUTRAL, style);
            double theta = fPeak.rightLeg().x();
            double shinWorld = theta + fPeak.rightLowerLeg().x();
            check(shinWorld < -0.70, style + ": peak STICKY_BOARD tucks shin behind vertical (shinWorld=" + shinWorld + ")");
            double minLiftFrac = style == StrugglePose.Style.EXHAUSTED_SLUMP_PULL ? 0.40 : 0.52;
            for (double[] ll : legLengths) {
                double l1 = ll[0];
                double l2 = ll[1];
                double zFoot = -l1 * Math.sin(theta) - l2 * Math.sin(shinWorld);
                double dyFoot = l1 * (1.0 - Math.cos(theta)) + l2 * (1.0 - Math.cos(shinWorld));
                check(dyFoot > minLiftFrac * (l1 + l2),
                        style + ": vertical lift raises foot for L=(" + l1 + "," + l2 + "): dy=" + dyFoot);
                check(zFoot > -0.28 * l1 && zFoot < 0.35 * l2,
                        style + ": foot stays vertically under hip with zero forward kick for L=(" + l1 + "," + l2 + "): zFoot=" + zFoot);
            }
            float saintYank = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fPeak.rightFoot().x(), 1.0);
            float saintBrace = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fPeak.leftFoot().x(), 1.0);
            check(saintYank < saintBrace - 0.35f,
                    style + ": 21_saint yanking foot drags clearly steeper than bracing foot: yank=" + saintYank + ", brace=" + saintBrace);

            // Adversarial non-finite BodyPose + ActionContext sweep for each style.
            var badPose = new StrugglePose.BodyPose(StrugglePose.Stage.CHEST, 1.0, Double.NaN,
                    Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
                    Double.MAX_VALUE, -Double.MAX_VALUE, Double.NaN, Double.POSITIVE_INFINITY,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                    Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                    Double.NaN, Double.NaN);
            var badAct = new StrugglePose.ActionContext(Double.NaN, Double.POSITIVE_INFINITY, Double.NaN,
                    Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, Double.POSITIVE_INFINITY,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN);
            var fBad = YsmBonePose.fromBodyPose(badPose, StrugglePose.MaterialFeel.VISCOUS, badAct, style);
            requireFiniteFrame(fBad, "adversarial/" + style);
            check(fBad.rightForeArm().x() >= 0.0 && fBad.leftForeArm().x() >= 0.0
                            && fBad.rightLowerLeg().x() <= 0.0 && fBad.leftLowerLeg().x() <= 0.0
                            && fBad.allBodyPosY() >= -1.50 - 1e-12 && fBad.allBodyPosY() <= 1.40 + 1e-12,
                    "adversarial/" + style + ": joint & posY limits preserved");
        }
    }

    private static void testAllStylesLinearBlendAndMirrorSymmetry() {
        StrugglePose.Style[] allStyles = StrugglePose.Style.values();
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};
        var richAction = new StrugglePose.ActionContext(-0.5, 0.7, 0.6, 0.4, 0.3, 0.2, 0.5, -0.2, 0.6, 0.1, 1.7);
        var mirroredAction = mirrorActionContext(richAction);

        for (StrugglePose.Style style : allStyles) {
            for (int si = 0; si < stages.length; si++) {
                StrugglePose.Stage stage = stages[si];
                double depth = depths[si];

                // 1. Exact linear w blend scaling (zero w^2 sag) across ALL 18 styles x ALL 6 stages.
                var fullPose = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.VISCOUS,
                        13.0, 3.6, 0, depth, 0.9, richAction, 0.65, 1.0, style);
                var fullFrame = YsmBonePose.fromBodyPose(fullPose, StrugglePose.MaterialFeel.VISCOUS, richAction, style);
                for (double w : new double[]{0.25, 0.50, 0.75}) {
                    var partPose = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.VISCOUS,
                            13.0, 3.6, 0, depth, 0.9, richAction, 0.65, w, style);
                    var partFrame = YsmBonePose.fromBodyPose(partPose, StrugglePose.MaterialFeel.VISCOUS, richAction, style);
                    String ctx = "styleLinear/" + style + "/" + stage + "/w=" + w;

                    checkNear(partFrame.weight(), w, 1e-12, ctx + ": weight");
                    checkVecNear(partFrame.upBody(), fullFrame.upBody(), 1e-12, ctx + ": upBody");
                    checkVecNear(partFrame.upperBody(), fullFrame.upperBody(), 1e-12, ctx + ": upperBody");
                    checkVecNear(partFrame.headAdditive(), fullFrame.headAdditive(), 1e-12, ctx + ": headAdditive");
                    checkVecNear(partFrame.rightArm(), fullFrame.rightArm(), 1e-12, ctx + ": rightArm");
                    checkVecNear(partFrame.rightForeArm(), fullFrame.rightForeArm(), 1e-12, ctx + ": rightForeArm");
                    checkVecNear(partFrame.rightHand(), fullFrame.rightHand(), 1e-12, ctx + ": rightHand");
                    checkVecNear(partFrame.leftArm(), fullFrame.leftArm(), 1e-12, ctx + ": leftArm");
                    checkVecNear(partFrame.leftForeArm(), fullFrame.leftForeArm(), 1e-12, ctx + ": leftForeArm");
                    checkVecNear(partFrame.leftHand(), fullFrame.leftHand(), 1e-12, ctx + ": leftHand");
                    checkVecNear(partFrame.rightLeg(), fullFrame.rightLeg(), 1e-12, ctx + ": rightLeg");
                    checkVecNear(partFrame.rightLowerLeg(), fullFrame.rightLowerLeg(), 1e-12, ctx + ": rightLowerLeg");
                    checkVecNear(partFrame.rightFoot(), fullFrame.rightFoot(), 1e-12, ctx + ": rightFoot");
                    checkVecNear(partFrame.leftLeg(), fullFrame.leftLeg(), 1e-12, ctx + ": leftLeg");
                    checkVecNear(partFrame.leftLowerLeg(), fullFrame.leftLowerLeg(), 1e-12, ctx + ": leftLowerLeg");
                    checkVecNear(partFrame.leftFoot(), fullFrame.leftFoot(), 1e-12, ctx + ": leftFoot");
                    checkNear(partFrame.allBodyPosY(), fullFrame.allBodyPosY() * w, 1e-12,
                            ctx + ": allBodyPosY scales strictly linearly with w");

                    float blended = YsmBonePose.blendToTarget(0.18f, -0.06f, partFrame.rightForeArm().x(), partFrame.weight());
                    double expected = 0.18 * (1.0 - w) + (-0.06 + fullFrame.rightForeArm().x()) * w;
                    checkNear(blended, expected, 1e-5, ctx + ": blendToTarget exact linear without w^2 sag");
                }

                // 2. Exact 1e-12 algebraic mirror symmetry for side=0 <-> side=1 across ALL 18 styles x ALL 6 stages.
                var mirroredPose = mirrorBodyPose(fullPose);
                var mirroredFrame = YsmBonePose.fromBodyPose(mirroredPose, StrugglePose.MaterialFeel.VISCOUS,
                        mirroredAction, style);
                checkFrameMirror(fullFrame, mirroredFrame, "styleMirror/" + style + "/" + stage);

                // 3. Live side=0 vs side=1 StrugglePose.evaluate swaps active lifting leg & knee cleanly for every style.
                var s0 = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.GRANULAR,
                        10.0, 3.0, 0, depth, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, style);
                var s1 = StrugglePose.evaluate(stage, StrugglePose.MaterialFeel.GRANULAR,
                        10.0, 3.0, 1, depth, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, style);
                var f0 = YsmBonePose.fromBodyPose(s0, StrugglePose.MaterialFeel.GRANULAR,
                        StrugglePose.ActionContext.NEUTRAL, style);
                var f1 = YsmBonePose.fromBodyPose(s1, StrugglePose.MaterialFeel.GRANULAR,
                        StrugglePose.ActionContext.NEUTRAL, style);
                String liveCtx = "liveStyleSideSwap/" + style + "/" + stage;
                check(f0.rightLeg().x() > f0.leftLeg().x() + 0.15 && f1.leftLeg().x() > f1.rightLeg().x() + 0.15,
                        liveCtx + ": active leg swaps right <-> left");
                check(f0.rightLowerLeg().x() < f0.leftLowerLeg().x() - 0.10
                                && f1.leftLowerLeg().x() < f1.rightLowerLeg().x() - 0.10,
                        liveCtx + ": active knee tuck swaps right <-> left");
            }
        }
    }

    private static void testAllTenIdleActsArticulationAndSafety() {
        StrugglePose.IdleAct[] allActs = StrugglePose.IdleAct.values();
        check(allActs.length == 10, "StrugglePose.IdleAct defines exactly 10 trapped-idle vignettes");

        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        StrugglePose.MaterialFeel[] stageFeels = {
                StrugglePose.MaterialFeel.BOARD, StrugglePose.MaterialFeel.VISCOUS, StrugglePose.MaterialFeel.MUD,
                StrugglePose.MaterialFeel.GRANULAR, StrugglePose.MaterialFeel.LIQUID, StrugglePose.MaterialFeel.WEB
        };
        double[] depths = {0.08, 0.22, 0.55, 1.05, 1.55, 0.55};

        // 1. Exact null / 0 / <= 1e-5 / non-finite invariance across all 10 idle acts & all 6 stages.
        double[] inactiveStrengths = {0.0, -0.5, 1.0e-5, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY};
        for (int si = 0; si < stages.length; si++) {
            var basePose = StrugglePose.evaluate(stages[si], stageFeels[si], 20.0, -1.0, 0, depths[si],
                    0.95, StrugglePose.ActionContext.NEUTRAL, 0.9, 1.0, StrugglePose.Style.KNEE_YANK);
            var baseFrame = YsmBonePose.fromBodyPose(basePose, stageFeels[si],
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
            check(YsmBonePose.fromBodyPose(basePose, stageFeels[si], StrugglePose.ActionContext.NEUTRAL,
                    StrugglePose.Style.KNEE_YANK, null, 1.0).equals(baseFrame),
                    stages[si] + ": null idleAct with strength=1.0 equals 4-arg baseline");
            for (StrugglePose.IdleAct act : allActs) {
                for (double s : inactiveStrengths) {
                    var f = YsmBonePose.fromBodyPose(basePose, stageFeels[si], StrugglePose.ActionContext.NEUTRAL,
                            StrugglePose.Style.KNEE_YANK, act, s);
                    check(f.equals(baseFrame),
                            stages[si] + "/" + act + "/s=" + s + ": inactive idleStrength matches baseline bit-for-bit");
                }
            }
        }

        // 2. Exact bit-for-bit suppression under crouch == 1, rescue >= 0.5, and active struggle pulse >= 0.4.
        var idlePose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 0.0,
                0.08, 0.28, -0.08,        // headPitch, headYaw (+0.28 -> YSM headY=-0.21), headRoll
                0.15, 0.30, -0.18, 0.01,  // bodyPitch (+0.15 -> YSM tx=-0.15), bodyYaw (+0.30 -> ty=-0.30), bodyRoll (-0.18 -> tz=-0.18)
                -0.85, 0.10, 0.26,        // rightArm higher/active (YSM +0.85)
                -0.20, -0.08, -0.24,      // leftArm lower/idle (YSM +0.20)
                -0.20, 0.10, 0.04, -0.07,
                0.42, 0.0,                // right leg tentative tug, left leg planted
                0.0, 0.0
        );
        var activePulsePose = new StrugglePose.BodyPose(
                StrugglePose.Stage.SHALLOW, 1.0, 0.40,
                0.08, 0.28, -0.08,
                0.15, 0.30, -0.18, 0.01,
                -0.85, 0.10, 0.26,
                -0.20, -0.08, -0.24,
                -0.20, 0.10, 0.04, -0.07,
                0.42, 0.0,
                0.0, 0.0
        );
        var crouchFull = new StrugglePose.ActionContext(0, 0, 0, 0, 1.0, 0.0, 0, 0, 0, 0, 0.0);
        var rescueHalf = new StrugglePose.ActionContext(0, 0, 0, 0, 0.0, 0.5, 0, 0, 0, 0, 0.0);
        var rescueFull = new StrugglePose.ActionContext(0, 0, 0, 0, 0.0, 1.0, 0, 0, 0, 0, 0.0);

        var baseCrouch = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, crouchFull, StrugglePose.Style.KNEE_YANK);
        var baseRescueHalf = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, rescueHalf, StrugglePose.Style.KNEE_YANK);
        var baseRescueFull = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, rescueFull, StrugglePose.Style.KNEE_YANK);
        var basePulse = YsmBonePose.fromBodyPose(activePulsePose, StrugglePose.MaterialFeel.GRANULAR, StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);
        var baseIdle = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK);

        for (StrugglePose.IdleAct act : allActs) {
            check(YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, crouchFull,
                    StrugglePose.Style.KNEE_YANK, act, 1.0).equals(baseCrouch),
                    act + ": crouch==1 suppresses idle vignette bit-for-bit");
            check(YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, rescueHalf,
                    StrugglePose.Style.KNEE_YANK, act, 1.0).equals(baseRescueHalf),
                    act + ": rescue==0.5 suppresses idle vignette bit-for-bit");
            check(YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR, rescueFull,
                    StrugglePose.Style.KNEE_YANK, act, 1.0).equals(baseRescueFull),
                    act + ": rescue==1.0 suppresses idle vignette bit-for-bit");
            check(YsmBonePose.fromBodyPose(activePulsePose, StrugglePose.MaterialFeel.GRANULAR,
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, act, 1.0).equals(basePulse),
                    act + ": pulse==0.4 suppresses idle vignette bit-for-bit");
            // Smooth onset at tiny strength=1e-4 without pop.
            var fTiny = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR,
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, act, 1.0e-4);
            double tinyDiff = maxFrameDelta(baseIdle, fTiny);
            check(tinyDiff < 1.0e-3, act + ": smooth onset at idleActStrength=1e-4 (diff=" + tinyDiff + ")");
        }

        // 3. Bespoke 14-joint articulation checks for ALL 10 IdleActs on fixed idlePose.
        YsmBonePose.Frame[] fixedActFrames = new YsmBonePose.Frame[allActs.length];
        for (int i = 0; i < allActs.length; i++) {
            fixedActFrames[i] = YsmBonePose.fromBodyPose(idlePose, StrugglePose.MaterialFeel.GRANULAR,
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, allActs[i], 1.0);
        }
        var fScan = fixedActFrames[StrugglePose.IdleAct.SCAN_FOR_HELP.ordinal()];
        var fTug = fixedActFrames[StrugglePose.IdleAct.TEST_FOOT_TUG.ordinal()];
        var fWindmill = fixedActFrames[StrugglePose.IdleAct.BALANCE_WINDMILL.ordinal()];
        var fPat = fixedActFrames[StrugglePose.IdleAct.SURFACE_PAT_CHECK.ordinal()];
        var fSigh = fixedActFrames[StrugglePose.IdleAct.EXHAUSTED_SLUMP_SIGH.ordinal()];
        var fTwist = fixedActFrames[StrugglePose.IdleAct.SHOULDER_TWIST_TEST.ordinal()];
        var fWipe = fixedActFrames[StrugglePose.IdleAct.WIPE_OR_SHIELD_FACE.ordinal()];
        var fWave = fixedActFrames[StrugglePose.IdleAct.DESPERATE_WAVE_UP.ordinal()];
        var fWebPick = fixedActFrames[StrugglePose.IdleAct.WEB_SHIVER_PICK.ordinal()];
        var fRock = fixedActFrames[StrugglePose.IdleAct.ANKLE_SHIFT_ROCK.ordinal()];

        // SCAN_FOR_HELP: lifts searching elbow & head-aware shoulder posture.
        check(fScan.rightArm().x() > baseIdle.rightArm().x() + 0.10
                        && fScan.rightArm().x() > fScan.leftArm().x() - (baseIdle.rightArm().x() - baseIdle.leftArm().x()) + 0.03,
                "SCAN_FOR_HELP raises head-aware searching shoulder posture");
        check(fScan.rightForeArm().x() > baseIdle.rightForeArm().x() + 0.30,
                "SCAN_FOR_HELP lifts searching right elbow");
        checkNear(fScan.upBody().y(), -0.30 * 0.46, 1e-12, "SCAN_FOR_HELP shifts upper-body search yaw split to 46/54");
        checkNear(fScan.allBodyPosY(), baseIdle.allBodyPosY() + 0.10, 1e-12, "SCAN_FOR_HELP lifts alert posture posY +0.10");

        // TEST_FOOT_TUG: deepens knee tuck & toe point.
        check(fTug.rightLowerLeg().x() < baseIdle.rightLowerLeg().x() - 0.16,
                "TEST_FOOT_TUG deepens lifted knee tuck: tug=" + fTug.rightLowerLeg().x() + ", base=" + baseIdle.rightLowerLeg().x());
        checkNear(fTug.rightFoot().x(), baseIdle.rightFoot().x() - 0.14, 1e-12,
                "TEST_FOOT_TUG deepens downward toe point -0.14");
        checkNear(fTug.rightLeg().y(), baseIdle.rightLeg().y() - 0.10, 1e-12,
                "TEST_FOOT_TUG turns testing knee slightly outward -0.10");

        // BALANCE_WINDMILL: flares open elbows wide.
        check(fWindmill.leftForeArm().x() < baseIdle.leftForeArm().x() - 0.18,
                "BALANCE_WINDMILL opens elbows wide");
        check(fWindmill.rightForeArm().z() < baseIdle.rightForeArm().z() - 0.12
                        && fWindmill.leftForeArm().z() > baseIdle.leftForeArm().z() + 0.12,
                "BALANCE_WINDMILL flares elbows outward in roll");
        check(fWindmill.rightHand().x() < baseIdle.rightHand().x() - 0.12
                        && fWindmill.leftHand().x() < baseIdle.leftHand().x() - 0.12,
                "BALANCE_WINDMILL opens splayed balancing wrists");

        // SURFACE_PAT_CHECK: bends elbows & presses palms flat downward (hand.x < 0 on both hands!).
        checkNear(fPat.rightForeArm().x(), baseIdle.rightForeArm().x() + 0.28, 1e-12,
                "SURFACE_PAT_CHECK bends right elbow +0.28");
        checkNear(fPat.leftForeArm().x(), baseIdle.leftForeArm().x() + 0.28, 1e-12,
                "SURFACE_PAT_CHECK bends left elbow +0.28");
        check(fPat.rightHand().x() < -0.10 && fPat.leftHand().x() < -0.10,
                "SURFACE_PAT_CHECK presses both palms flat downward (hand.x < 0): r="
                        + fPat.rightHand().x() + ", l=" + fPat.leftHand().x());

        // EXHAUSTED_SLUMP_SIGH: hunches upperBody, drops allBodyPosY slightly, relaxes elbows & wrists.
        checkNear(fSigh.upperBody().x(), baseIdle.upperBody().x() - 0.16, 1e-12,
                "EXHAUSTED_SLUMP_SIGH hunches upperBody.x -0.16");
        checkNear(fSigh.allBodyPosY(), baseIdle.allBodyPosY() - 0.20, 1e-12,
                "EXHAUSTED_SLUMP_SIGH drops allBodyPosY -0.20");
        check(fSigh.leftForeArm().x() < baseIdle.leftForeArm().x() - 0.16
                        && fSigh.rightHand().x() < baseIdle.rightHand().x() - 0.14,
                "EXHAUSTED_SLUMP_SIGH relaxes elbows and droops wrists");

        // SHOULDER_TWIST_TEST: adds torso roll/yaw shear.
        checkNear(fTwist.upBody().y(), -0.30 * 0.38, 1e-12, "SHOULDER_TWIST_TEST shifts torso yaw shear 38/62");
        checkNear(fTwist.upBody().z() + fTwist.upperBody().z(), -0.18, 1e-12,
                "SHOULDER_TWIST_TEST roll shear conserves net torso roll");
        check(Math.abs(fTwist.upBody().z() - baseIdle.upBody().z()) > 0.06,
                "SHOULDER_TWIST_TEST adds clear torso roll shear");
        checkNear(fTwist.rightLeg().y(), baseIdle.rightLeg().y() - 0.14, 1e-12,
                "SHOULDER_TWIST_TEST braces hips against twist");

        // WIPE_OR_SHIELD_FACE: sharply bends raised elbow & snaps wrist outward.
        checkNear(fWipe.rightForeArm().x(), baseIdle.rightForeArm().x() + 0.52, 1e-12,
                "WIPE_OR_SHIELD_FACE sharply bends raised right elbow +0.52");
        check(fWipe.rightHand().y() < baseIdle.rightHand().y() - 0.18
                        && fWipe.rightHand().z() > baseIdle.rightHand().z() + 0.14,
                "WIPE_OR_SHIELD_FACE snaps raised wrist outward");

        // DESPERATE_WAVE_UP: flexes raised arm elbow & flicks wrist, lifts torso upward.
        checkNear(fWave.rightForeArm().x(), baseIdle.rightForeArm().x() + 0.38, 1e-12,
                "DESPERATE_WAVE_UP flexes raised arm elbow +0.38");
        check(fWave.rightForeArm().y() < baseIdle.rightForeArm().y() - 0.08,
                "DESPERATE_WAVE_UP waves raised forearm open outward");
        check(fWave.rightHand().x() > baseIdle.rightHand().x() + 0.05
                        && fWave.rightHand().z() < baseIdle.rightHand().z() - 0.08,
                "DESPERATE_WAVE_UP flicks raised wrist overhead");
        checkNear(fWave.allBodyPosY(), baseIdle.allBodyPosY() + 0.18, 1e-12,
                "DESPERATE_WAVE_UP stretches posture upward +0.18");

        // WEB_SHIVER_PICK: tightens chest-bound elbows on both general and WEB stages.
        checkNear(fWebPick.rightForeArm().x(), baseIdle.rightForeArm().x() + 0.34, 1e-12,
                "WEB_SHIVER_PICK tightens right elbow +0.34");
        checkNear(fWebPick.leftForeArm().x(), baseIdle.leftForeArm().x() + 0.34, 1e-12,
                "WEB_SHIVER_PICK tightens left elbow +0.34");
        check(fWebPick.rightForeArm().y() > baseIdle.rightForeArm().y() + 0.10
                        && fWebPick.leftForeArm().y() < baseIdle.leftForeArm().y() - 0.10,
                "WEB_SHIVER_PICK pulls both elbows tightly inward across chest");
        var webIdlePose = StrugglePose.evaluate(StrugglePose.Stage.WEB, StrugglePose.MaterialFeel.WEB,
                42.0, -1.0, 0, 0.55, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
        var fWebBase = YsmBonePose.fromBodyPose(webIdlePose, StrugglePose.MaterialFeel.WEB);
        var fWebAct = YsmBonePose.fromBodyPose(webIdlePose, StrugglePose.MaterialFeel.WEB,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, StrugglePose.IdleAct.WEB_SHIVER_PICK, 1.0);
        check(fWebAct.rightForeArm().x() > fWebBase.rightForeArm().x() + 0.25
                        && fWebAct.leftForeArm().x() > fWebBase.leftForeArm().x() + 0.25,
                "WEB_SHIVER_PICK tightens silk-bound elbows further on WEB stage");

        // ANKLE_SHIFT_ROCK: rocks ankle flexion & hip shift asymmetrically with torso roll.
        check(Math.abs(fRock.leftFoot().x() - baseIdle.leftFoot().x()) > 0.08
                        && (fRock.leftFoot().x() - baseIdle.leftFoot().x()) * (fRock.rightFoot().x() - baseIdle.rightFoot().x()) < 0.0,
                "ANKLE_SHIFT_ROCK rocks left & right ankle flexion in opposition");
        check(Math.abs(fRock.rightLeg().y() - baseIdle.rightLeg().y()) > 0.03
                        && Math.abs(fRock.leftLeg().y() - baseIdle.leftLeg().y()) > 0.12,
                "ANKLE_SHIFT_ROCK shifts hip turnout asymmetrically");

        // 4. Full 45-pair differentiation matrix (10 * 9 / 2) on BOTH fixed idlePose AND live StrugglePose.evaluate!
        YsmBonePose.Frame[] liveActFrames = new YsmBonePose.Frame[allActs.length];
        for (int i = 0; i < allActs.length; i++) {
            StrugglePose.IdleAct targetAct = allActs[i];
            StrugglePose.Stage liveStage = targetAct == StrugglePose.IdleAct.WEB_SHIVER_PICK
                    ? StrugglePose.Stage.WEB : StrugglePose.Stage.STICKY_BOARD;
            StrugglePose.MaterialFeel liveFeel = targetAct == StrugglePose.IdleAct.WEB_SHIVER_PICK
                    ? StrugglePose.MaterialFeel.WEB : StrugglePose.MaterialFeel.BOARD;
            double liveDepth = targetAct == StrugglePose.IdleAct.WEB_SHIVER_PICK ? 0.55 : 0.08;
            int foundSlot = -1;
            for (int slot = 0; slot < 24; slot++) {
                double probeT = slot * StrugglePose.IDLE_ACT_PERIOD_TICKS + 25.2;
                if (StrugglePose.selectIdleAct(liveStage, liveFeel, probeT, 1.0, 1.0) == targetAct) {
                    foundSlot = slot;
                    break;
                }
            }
            check(foundSlot >= 0, targetAct + ": reachable via StrugglePose.selectIdleAct");
            double phaseOffset = targetAct == StrugglePose.IdleAct.EXHAUSTED_SLUMP_SIGH ? 58.0 : 25.2;
            double liveT = foundSlot * StrugglePose.IDLE_ACT_PERIOD_TICKS + phaseOffset;
            double env = StrugglePose.idleActEnvelope(liveT);
            check(env > 0.45, targetAct + ": live sample sits inside active envelope (env=" + env + ")");
            var livePose = StrugglePose.evaluate(liveStage, liveFeel, liveT, -1.0, 0, liveDepth,
                    1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
            liveActFrames[i] = YsmBonePose.fromBodyPose(livePose, liveFeel,
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, targetAct, env);
        }

        int idlePairs = 0;
        for (int i = 0; i < allActs.length; i++) {
            double vsBaseFixed = maxFrameDelta(fixedActFrames[i], baseIdle);
            check(vsBaseFixed > 0.12, allActs[i] + " clearly differs from bare idle baseline (maxDelta=" + vsBaseFixed + ")");
            for (int j = i + 1; j < allActs.length; j++) {
                idlePairs++;
                double pairFixed = maxFrameDelta(fixedActFrames[i], fixedActFrames[j]);
                double pairLive = maxFrameDelta(liveActFrames[i], liveActFrames[j]);
                check(pairFixed > 0.05, allActs[i] + " vs " + allActs[j]
                        + " distinct in 14-joint idle math (fixed maxDelta=" + pairFixed + ")");
                check(pairLive > 0.10, allActs[i] + " vs " + allActs[j]
                        + " distinct in full live idle vignette (live maxDelta=" + pairLive + ")");
            }
        }
        check(idlePairs == 45, "verified all 45 idle-act pairs (10 * 9 / 2)");

        // 5. All 10 IdleActs x 6 Stages: anatomical bounds, Wine Fox +-18 deg & 21_saint -22.5 deg bind-pose safety,
        //    exact linear w blend (zero w^2 sag), and 1e-12 algebraic mirror symmetry!
        float wineRightBindZ = (float) Math.toRadians(18.0);
        float wineLeftBindZ = (float) Math.toRadians(-18.0);
        float saintHeelBindX = (float) Math.toRadians(-22.5);
        var mildAction = new StrugglePose.ActionContext(-0.3, 0.5, 0.2, 0.2, 0.25, 0.15, 0.2, -0.1, 0.0, 0.0, 0.9);
        var mirroredMild = mirrorActionContext(mildAction);

        for (StrugglePose.IdleAct act : allActs) {
            for (int si = 0; si < stages.length; si++) {
                StrugglePose.Stage stage = stages[si];
                StrugglePose.MaterialFeel feel = stageFeels[si];
                var fullPose = StrugglePose.evaluate(stage, feel, 126.0, -1.0, 0, depths[si],
                        0.9, mildAction, 0.5, 1.0, StrugglePose.Style.KNEE_YANK);
                var fullFrame = YsmBonePose.fromBodyPose(fullPose, feel, mildAction,
                        StrugglePose.Style.KNEE_YANK, act, 0.85);
                String ctx = "idleSafety/" + act + "/" + stage;
                requireFiniteFrame(fullFrame, ctx);

                check(fullFrame.rightForeArm().x() >= 0.0 && fullFrame.leftForeArm().x() >= 0.0
                                && fullFrame.rightForeArm().x() <= 1.48 + 1e-12 && fullFrame.leftForeArm().x() <= 1.48 + 1e-12,
                        ctx + ": elbows within [0, 1.48]");
                check(fullFrame.rightLowerLeg().x() <= 0.0 && fullFrame.leftLowerLeg().x() <= 0.0
                                && fullFrame.rightLowerLeg().x() >= -2.52 - 1e-12 && fullFrame.leftLowerLeg().x() >= -2.52 - 1e-12,
                        ctx + ": knees within [-2.52, 0]");
                check(fullFrame.rightHand().x() >= -0.26 - 1e-12 && fullFrame.rightHand().x() <= 0.36 + 1e-12
                                && fullFrame.leftHand().x() >= -0.26 - 1e-12 && fullFrame.leftHand().x() <= 0.36 + 1e-12,
                        ctx + ": wrists within [-0.26, +0.36]");
                check(fullFrame.rightFoot().x() >= -0.44 - 1e-12 && fullFrame.rightFoot().x() <= 0.35 + 1e-12
                                && fullFrame.leftFoot().x() >= -0.44 - 1e-12 && fullFrame.leftFoot().x() <= 0.35 + 1e-12,
                        ctx + ": ankles within [-0.44, +0.35]");
                check(fullFrame.allBodyPosY() >= -1.50 - 1e-12 && fullFrame.allBodyPosY() <= 1.40 + 1e-12,
                        ctx + ": allBodyPosY within [-1.50, +1.40]");

                // Wine Fox +-18 deg bind pose safety.
                float wineR = YsmBonePose.blendShoulderZ(wineRightBindZ, wineRightBindZ, fullFrame.rightArm().x(), fullFrame.rightArm().z(), 1.0);
                float wineL = YsmBonePose.blendShoulderZ(wineLeftBindZ, wineLeftBindZ, fullFrame.leftArm().x(), fullFrame.leftArm().z(), 1.0);
                check(Float.isFinite(wineR) && Float.isFinite(wineL)
                                && Math.abs(wineR) < Math.toRadians(70.0) && Math.abs(wineL) < Math.toRadians(70.0),
                        ctx + ": Wine Fox shoulder Z stays natural & bounded");
                if (stage == StrugglePose.Stage.SUBMERGED) {
                    check(wineR < -0.10 && wineL > 0.10,
                            ctx + ": Wine Fox SUBMERGED overhead arms splay strictly outward");
                }

                // 21_saint -22.5 deg high-heel bind pose safety.
                float saintR = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fullFrame.rightFoot().x(), 1.0);
                float saintL = YsmBonePose.blendToTarget(saintHeelBindX, saintHeelBindX, fullFrame.leftFoot().x(), 1.0);
                check(Float.isFinite(saintR) && Float.isFinite(saintL)
                                && saintR >= saintHeelBindX - 0.45f && saintR <= 0.0f
                                && saintL >= saintHeelBindX - 0.45f && saintL <= 0.0f,
                        ctx + ": 21_saint -22.5 deg heel preserved safely");

                // Exact linear w blend (zero w^2 sag).
                for (double w : new double[]{0.25, 0.50, 0.75}) {
                    var partPose = StrugglePose.evaluate(stage, feel, 126.0, -1.0, 0, depths[si],
                            0.9, mildAction, 0.5, w, StrugglePose.Style.KNEE_YANK);
                    var partFrame = YsmBonePose.fromBodyPose(partPose, feel, mildAction,
                            StrugglePose.Style.KNEE_YANK, act, 0.85);
                    String lCtx = "idleLinear/" + act + "/" + stage + "/w=" + w;
                    checkNear(partFrame.weight(), w, 1e-12, lCtx + ": weight");
                    checkVecNear(partFrame.upBody(), fullFrame.upBody(), 1e-12, lCtx + ": upBody");
                    checkVecNear(partFrame.upperBody(), fullFrame.upperBody(), 1e-12, lCtx + ": upperBody");
                    checkVecNear(partFrame.headAdditive(), fullFrame.headAdditive(), 1e-12, lCtx + ": headAdditive");
                    checkVecNear(partFrame.rightArm(), fullFrame.rightArm(), 1e-12, lCtx + ": rightArm");
                    checkVecNear(partFrame.rightForeArm(), fullFrame.rightForeArm(), 1e-12, lCtx + ": rightForeArm");
                    checkVecNear(partFrame.rightHand(), fullFrame.rightHand(), 1e-12, lCtx + ": rightHand");
                    checkVecNear(partFrame.leftArm(), fullFrame.leftArm(), 1e-12, lCtx + ": leftArm");
                    checkVecNear(partFrame.leftForeArm(), fullFrame.leftForeArm(), 1e-12, lCtx + ": leftForeArm");
                    checkVecNear(partFrame.leftHand(), fullFrame.leftHand(), 1e-12, lCtx + ": leftHand");
                    checkVecNear(partFrame.rightLeg(), fullFrame.rightLeg(), 1e-12, lCtx + ": rightLeg");
                    checkVecNear(partFrame.rightLowerLeg(), fullFrame.rightLowerLeg(), 1e-12, lCtx + ": rightLowerLeg");
                    checkVecNear(partFrame.rightFoot(), fullFrame.rightFoot(), 1e-12, lCtx + ": rightFoot");
                    checkVecNear(partFrame.leftLeg(), fullFrame.leftLeg(), 1e-12, lCtx + ": leftLeg");
                    checkVecNear(partFrame.leftLowerLeg(), fullFrame.leftLowerLeg(), 1e-12, lCtx + ": leftLowerLeg");
                    checkVecNear(partFrame.leftFoot(), fullFrame.leftFoot(), 1e-12, lCtx + ": leftFoot");
                    checkNear(partFrame.allBodyPosY(), fullFrame.allBodyPosY() * w, 1e-12,
                            lCtx + ": allBodyPosY scales strictly linearly with w");
                }

                // Exact 1e-12 algebraic mirror symmetry across all 10 idle acts x 6 stages!
                var mirroredPose = mirrorBodyPose(fullPose);
                var mirroredFrame = YsmBonePose.fromBodyPose(mirroredPose, feel, mirroredMild,
                        StrugglePose.Style.KNEE_YANK, act, 0.85);
                checkFrameMirror(fullFrame, mirroredFrame, "idleMirror/" + act + "/" + stage);
            }

            // Adversarial non-finite sweep per idle act.
            var badPose = new StrugglePose.BodyPose(StrugglePose.Stage.CHEST, 1.0, Double.NaN,
                    Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
                    Double.MAX_VALUE, -Double.MAX_VALUE, Double.NaN, Double.POSITIVE_INFINITY,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                    Double.NaN, Double.NaN, Double.NaN, Double.NaN,
                    Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                    Double.NaN, Double.NaN);
            var fBad = YsmBonePose.fromBodyPose(badPose, StrugglePose.MaterialFeel.VISCOUS,
                    StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK, act, 1.0);
            requireFiniteFrame(fBad, "idleAdversarial/" + act);
            check(fBad.rightForeArm().x() >= 0.0 && fBad.leftForeArm().x() >= 0.0
                            && fBad.rightLowerLeg().x() <= 0.0 && fBad.leftLowerLeg().x() <= 0.0
                            && fBad.allBodyPosY() >= -1.50 - 1e-12 && fBad.allBodyPosY() <= 1.40 + 1e-12,
                    "idleAdversarial/" + act + ": joint & posY bounds preserved");
        }

        // 6. Vertical foot-tug trajectory safety (zero forward kick) on live TEST_FOOT_TUG across all 4 real leg proportions!
        double[][] legLengths = {
                {6.00, 5.00},
                {9.45, 9.20},
                {7.70, 8.70},
                {7.10, 9.35}
        };
        double tugPeakT = 1.0 * StrugglePose.IDLE_ACT_PERIOD_TICKS + 42.0; // slot 1 on STICKY_BOARD = TEST_FOOT_TUG, actDir = -1 (left leg)
        check(StrugglePose.selectIdleAct(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD, tugPeakT, 1.0, 1.0)
                == StrugglePose.IdleAct.TEST_FOOT_TUG, "slot 1 STICKY_BOARD selects TEST_FOOT_TUG");
        var liveTugPose = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, StrugglePose.MaterialFeel.BOARD,
                tugPeakT, -1.0, 0, 0.08, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
        var fLiveTug = YsmBonePose.fromBodyPose(liveTugPose, StrugglePose.MaterialFeel.BOARD,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK,
                StrugglePose.IdleAct.TEST_FOOT_TUG, StrugglePose.idleActEnvelope(tugPeakT));
        double tugTheta = fLiveTug.leftLeg().x();
        double tugShinWorld = tugTheta + fLiveTug.leftLowerLeg().x();
        check(tugShinWorld < -0.60, "live TEST_FOOT_TUG tucks lifted shin cleanly behind vertical (shinWorld=" + tugShinWorld + ")");
        for (double[] ll : legLengths) {
            double l1 = ll[0];
            double l2 = ll[1];
            double zFoot = -l1 * Math.sin(tugTheta) - l2 * Math.sin(tugShinWorld);
            double dyFoot = l1 * (1.0 - Math.cos(tugTheta)) + l2 * (1.0 - Math.cos(tugShinWorld));
            check(dyFoot > 0.24 * (l1 + l2),
                    "live TEST_FOOT_TUG lifts foot cleanly upward for L=(" + l1 + "," + l2 + "): dy=" + dyFoot);
            check(zFoot > -0.28 * l1 && zFoot < 0.35 * l2,
                    "live TEST_FOOT_TUG keeps foot vertically under hip with zero forward kick for L=("
                            + l1 + "," + l2 + "): zFoot=" + zFoot);
        }
        // Also verify full unopposed TEST_FOOT_TUG peak (lift=0.58) stays cleanly vertical without forward kick.
        var peakTugPose = new StrugglePose.BodyPose(
                StrugglePose.Stage.STICKY_BOARD, 1.0, 0.0,
                0.36, 0.16, -0.14,
                -0.10, 0.24, -0.20, 0.026,
                0.24, 0.04, 0.30, -0.48, -0.04, -0.30,
                -0.22, 0.12, 0.0, -0.07,
                0.58, 0.0, 0.0, 0.0
        );
        var fPeakTug = YsmBonePose.fromBodyPose(peakTugPose, StrugglePose.MaterialFeel.BOARD,
                StrugglePose.ActionContext.NEUTRAL, StrugglePose.Style.KNEE_YANK,
                StrugglePose.IdleAct.TEST_FOOT_TUG, 1.0);
        double peakTugTheta = fPeakTug.rightLeg().x();
        double peakTugShinWorld = peakTugTheta + fPeakTug.rightLowerLeg().x();
        check(peakTugShinWorld < -0.90, "peak TEST_FOOT_TUG tucks shin cleanly behind vertical (shinWorld=" + peakTugShinWorld + ")");
        for (double[] ll : legLengths) {
            double l1 = ll[0];
            double l2 = ll[1];
            double zFoot = -l1 * Math.sin(peakTugTheta) - l2 * Math.sin(peakTugShinWorld);
            double dyFoot = l1 * (1.0 - Math.cos(peakTugTheta)) + l2 * (1.0 - Math.cos(peakTugShinWorld));
            check(dyFoot > 0.40 * (l1 + l2),
                    "peak TEST_FOOT_TUG lifts foot >40% of leg height for L=(" + l1 + "," + l2 + "): dy=" + dyFoot);
            check(zFoot > -0.28 * l1 && zFoot < 0.35 * l2,
                    "peak TEST_FOOT_TUG keeps foot vertically under hip with zero forward kick for L=("
                            + l1 + "," + l2 + "): zFoot=" + zFoot);
        }
    }

    private static double maxFrameDelta(YsmBonePose.Frame a, YsmBonePose.Frame b) {
        double max = Math.abs(a.allBodyPosY() - b.allBodyPosY());
        YsmBonePose.Vec3[] va = {
                a.upBody(), a.upperBody(), a.headAdditive(),
                a.rightArm(), a.rightForeArm(), a.rightHand(),
                a.leftArm(), a.leftForeArm(), a.leftHand(),
                a.rightLeg(), a.rightLowerLeg(), a.rightFoot(),
                a.leftLeg(), a.leftLowerLeg(), a.leftFoot()
        };
        YsmBonePose.Vec3[] vb = {
                b.upBody(), b.upperBody(), b.headAdditive(),
                b.rightArm(), b.rightForeArm(), b.rightHand(),
                b.leftArm(), b.leftForeArm(), b.leftHand(),
                b.rightLeg(), b.rightLowerLeg(), b.rightFoot(),
                b.leftLeg(), b.leftLowerLeg(), b.leftFoot()
        };
        for (int i = 0; i < va.length; i++) {
            max = Math.max(max, Math.abs(va[i].x() - vb[i].x()));
            max = Math.max(max, Math.abs(va[i].y() - vb[i].y()));
            max = Math.max(max, Math.abs(va[i].z() - vb[i].z()));
        }
        return max;
    }

    private static StrugglePose.ActionContext mirrorActionContext(StrugglePose.ActionContext a) {
        return new StrugglePose.ActionContext(
                a.moveForward(), -a.moveStrafe(), a.sprint(), a.jumpStrain(),
                a.crouch(), a.rescue(), a.hurtFlinch(), a.lookPitch(),
                a.swingLeft(), a.swingRight(), a.gaitPhase()
        );
    }

    private static void checkFrameMirror(YsmBonePose.Frame f0, YsmBonePose.Frame f1, String ctx) {
        checkNear(f1.weight(), f0.weight(), 1e-12, ctx + ": weight mirrored");
        checkNear(f1.allBodyPosY(), f0.allBodyPosY(), 1e-12, ctx + ": allBodyPosY mirrored");
        checkCenterMirror(f0.upBody(), f1.upBody(), ctx + ": upBody");
        checkCenterMirror(f0.upperBody(), f1.upperBody(), ctx + ": upperBody");
        checkCenterMirror(f0.headAdditive(), f1.headAdditive(), ctx + ": headAdditive");
        checkLimbMirror(f0.rightArm(), f1.leftArm(), ctx + ": rightArm <-> leftArm");
        checkLimbMirror(f0.leftArm(), f1.rightArm(), ctx + ": leftArm <-> rightArm");
        checkLimbMirror(f0.rightForeArm(), f1.leftForeArm(), ctx + ": rightForeArm <-> leftForeArm");
        checkLimbMirror(f0.leftForeArm(), f1.rightForeArm(), ctx + ": leftForeArm <-> rightForeArm");
        checkLimbMirror(f0.rightHand(), f1.leftHand(), ctx + ": rightHand <-> leftHand");
        checkLimbMirror(f0.leftHand(), f1.rightHand(), ctx + ": leftHand <-> rightHand");
        checkLimbMirror(f0.rightLeg(), f1.leftLeg(), ctx + ": rightLeg <-> leftLeg");
        checkLimbMirror(f0.leftLeg(), f1.rightLeg(), ctx + ": leftLeg <-> rightLeg");
        checkLimbMirror(f0.rightLowerLeg(), f1.leftLowerLeg(), ctx + ": rightLowerLeg <-> leftLowerLeg");
        checkLimbMirror(f0.leftLowerLeg(), f1.rightLowerLeg(), ctx + ": leftLowerLeg <-> rightLowerLeg");
        checkLimbMirror(f0.rightFoot(), f1.leftFoot(), ctx + ": rightFoot <-> leftFoot");
        checkLimbMirror(f0.leftFoot(), f1.rightFoot(), ctx + ": leftFoot <-> rightFoot");
    }

    private static StrugglePose.BodyPose mirrorBodyPose(StrugglePose.BodyPose p) {
        return new StrugglePose.BodyPose(
                p.stage(), p.weight(), p.pulse(),
                p.headPitch(), -p.headYaw(), -p.headRoll(),
                p.bodyPitch(), -p.bodyYaw(), -p.bodyRoll(), p.bodyBobY(),
                p.leftArmPitch(), -p.leftArmYaw(), -p.leftArmRoll(),
                p.rightArmPitch(), -p.rightArmYaw(), -p.rightArmRoll(),
                p.leftLegPitch(), -p.leftLegRoll(),
                p.rightLegPitch(), -p.rightLegRoll(),
                p.leftLegLift(), p.rightLegLift(),
                p.cameraPitch(), -p.cameraRoll()
        );
    }

    private static void testDepthSeamContinuityAcrossAllStylesAndIdleActs() {
        StrugglePose.Stage[] leftStages = {
                StrugglePose.Stage.SHALLOW, StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST
        };
        StrugglePose.Stage[] rightStages = {
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED
        };
        double[] seamDepths = {0.35, 0.85, 1.35};

        for (int s = 0; s < seamDepths.length; s++) {
            double d0 = seamDepths[s] - 0.0001;
            double d1 = seamDepths[s] + 0.0001;
            for (var style : StrugglePose.Style.values()) {
                var p0 = StrugglePose.evaluate(leftStages[s], StrugglePose.MaterialFeel.MUD,
                        10.0, 3.6, 0, d0, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, style);
                var p1 = StrugglePose.evaluate(rightStages[s], StrugglePose.MaterialFeel.MUD,
                        10.0, 3.6, 0, d1, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, style);
                var f0 = YsmBonePose.fromBodyPose(p0, StrugglePose.MaterialFeel.MUD, StrugglePose.ActionContext.NEUTRAL, style);
                var f1 = YsmBonePose.fromBodyPose(p1, StrugglePose.MaterialFeel.MUD, StrugglePose.ActionContext.NEUTRAL, style);
                double jump = maxFrameDelta(f0, f1);
                check(jump < 0.025,
                        "YSM seam " + leftStages[s] + "->" + rightStages[s] + " continuous for style " + style
                                + " (jump=" + jump + ")");
            }
            for (int slot = 0; slot < 9; slot++) {
                double midT = slot * StrugglePose.IDLE_ACT_PERIOD_TICKS + 42.0;
                var idleAct = StrugglePose.selectIdleAct(leftStages[s], StrugglePose.MaterialFeel.MUD, midT, 1.0, 1.0);
                double env = StrugglePose.idleActEnvelope(midT);
                var p0 = StrugglePose.evaluate(leftStages[s], StrugglePose.MaterialFeel.MUD,
                        midT, -1.0, 0, d0, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
                var p1 = StrugglePose.evaluate(rightStages[s], StrugglePose.MaterialFeel.MUD,
                        midT, -1.0, 0, d1, 1.0, StrugglePose.ActionContext.NEUTRAL, 1.0, 1.0, StrugglePose.Style.KNEE_YANK);
                var f0 = YsmBonePose.fromBodyPose(p0, StrugglePose.MaterialFeel.MUD, StrugglePose.ActionContext.NEUTRAL,
                        StrugglePose.Style.KNEE_YANK, idleAct, env);
                var f1 = YsmBonePose.fromBodyPose(p1, StrugglePose.MaterialFeel.MUD, StrugglePose.ActionContext.NEUTRAL,
                        StrugglePose.Style.KNEE_YANK, idleAct, env);
                double jump = maxFrameDelta(f0, f1);
                check(jump < 0.025,
                        "YSM seam " + leftStages[s] + "->" + rightStages[s] + " continuous for idleAct " + idleAct
                                + " (slot=" + slot + ", jump=" + jump + ")");
            }
        }
    }

    private static StrugglePose.BodyPose syntheticPose(
            StrugglePose.Stage stage, double weight, double pulse,
            double headPitch, double headYaw, double headRoll,
            double bodyPitch, double bodyYaw, double bodyRoll, double bodyBobY,
            double rArmX, double rArmY, double rArmZ,
            double lArmX, double lArmY, double lArmZ,
            double rLegX, double rLegZ, double lLegX, double lLegZ
    ) {
        return new StrugglePose.BodyPose(
                stage, weight, pulse,
                headPitch, headYaw, headRoll,
                bodyPitch, bodyYaw, bodyRoll, bodyBobY,
                rArmX, rArmY, rArmZ,
                lArmX, lArmY, lArmZ,
                rLegX, rLegZ, lLegX, lLegZ,
                0.0, 0.0
        );
    }

    private static void requireFiniteFrame(YsmBonePose.Frame f, String ctx) {
        check(f != null && Double.isFinite(f.weight()) && Double.isFinite(f.allBodyPosY()),
                ctx + ": scalar fields finite");
        YsmBonePose.Vec3[] vecs = {
                f.upBody(), f.upperBody(), f.headAdditive(),
                f.rightArm(), f.rightForeArm(), f.rightHand(),
                f.leftArm(), f.leftForeArm(), f.leftHand(),
                f.rightLeg(), f.rightLowerLeg(), f.rightFoot(),
                f.leftLeg(), f.leftLowerLeg(), f.leftFoot()
        };
        for (int i = 0; i < vecs.length; i++) {
            YsmBonePose.Vec3 v = vecs[i];
            check(v != null && Double.isFinite(v.x()) && Double.isFinite(v.y()) && Double.isFinite(v.z()),
                    ctx + ": vec[" + i + "] finite (" + v + ")");
        }
    }

    private static void checkCenterMirror(YsmBonePose.Vec3 a, YsmBonePose.Vec3 b, String label) {
        checkNear(b.x(), a.x(), 1e-12, label + ".x unchanged");
        checkNear(b.y(), -a.y(), 1e-12, label + ".y negated");
        checkNear(b.z(), -a.z(), 1e-12, label + ".z negated");
    }

    private static void checkLimbMirror(YsmBonePose.Vec3 a, YsmBonePose.Vec3 b, String label) {
        checkNear(b.x(), a.x(), 1e-12, label + ".x swapped");
        checkNear(b.y(), -a.y(), 1e-12, label + ".y swapped & negated");
        checkNear(b.z(), -a.z(), 1e-12, label + ".z swapped & negated");
    }

    private static void checkVecNear(YsmBonePose.Vec3 a, YsmBonePose.Vec3 b, double eps, String label) {
        checkNear(a.x(), b.x(), eps, label + ".x");
        checkNear(a.y(), b.y(), eps, label + ".y");
        checkNear(a.z(), b.z(), eps, label + ".z");
    }

    private static void checkNear(double actual, double expected, double eps, String message) {
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > eps) {
            throw new AssertionError(message + " (actual=" + actual + ", expected=" + expected + ")");
        }
        checks++;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        checks++;
    }
}
