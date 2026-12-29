package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.client.StruggleFirstPerson.CameraDelta;
import com.mfqm.morefunquicksandmod.client.StruggleFirstPerson.HandTransform;
import com.mfqm.morefunquicksandmod.client.StrugglePose.ActionContext;
import com.mfqm.morefunquicksandmod.client.StrugglePose.BodyPose;
import com.mfqm.morefunquicksandmod.client.StrugglePose.IdleAct;
import com.mfqm.morefunquicksandmod.client.StrugglePose.MaterialFeel;
import com.mfqm.morefunquicksandmod.client.StrugglePose.Stage;
import com.mfqm.morefunquicksandmod.client.StrugglePose.Style;

public final class StruggleFirstPersonTest {
    private static int checks;

    public static void main(String[] args) {
        testZeroAndGuardInputs();
        testWebInwardPullAndSymmetry();
        testStageDepthProgressionAndNoPitchCancellation();
        testRollSignConsistencyBelowHorizontalAndOverhead();
        testHeldTwoHandedShieldAndUseFactor();
        testExtremeAndNonFinitePoseSafety();
        testNextUseFactor();
        testCameraAndClampPitch();
        testBlendWeightContinuityAndRollSign();
        testDepthBoundaryContinuity();
        testLeftRightMirrorSymmetry();
        testActionContextBackwardCompatibilityAndGuards();
        testActionContextDirectionalHandResponsesAndClamps();
        testActionContextCameraRescueFlinchAndIdleCeiling();
        testStyleBackwardCompatibilityAndNullGuards();
        testStyleIdleInvarianceAndCameraCeiling();
        testAllEighteenStylesDistinctHandAndCameraFeel();
        testAllEighteenStylesPulseOnsetBoundsShieldTwoHandedAndLinearScaling();
        testIdleActBackwardCompatibilitySuppressionAndGuards();
        testAllTenIdleActsDistinctSymmetryBoundsAndCameraCeiling();
        System.out.println("StruggleFirstPerson: " + checks + " behavioral checks passed");
    }

    private static void testZeroAndGuardInputs() {
        check(HandTransform.ZERO.isZero(), "HandTransform.ZERO reports isZero");
        check(CameraDelta.ZERO.isZero(), "CameraDelta.ZERO reports isZero");

        BodyPose activeWaist = pose(Stage.WAIST, 1.0, 0.8,
                -0.15, 0.1, -0.05, 0.0, 0.2, -0.08, 0.02,
                -1.50, -0.22, 0.30, -0.45, 0.08, -0.30,
                0.30, -0.75);

        check(StruggleFirstPerson.computeHand(null, true, false, false, false, 1.0).isZero(),
                "null pose yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(BodyPose.ZERO, true, false, false, false, 1.0).isZero(),
                "NONE stage yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(withWeight(activeWaist, 0.02), true, false, false, false, 1.0).isZero(),
                "weight at or below 0.02 yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(withWeight(activeWaist, Double.NaN), true, false, false, false, 1.0).isZero(),
                "NaN weight yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, 0.0).isZero(),
                "zero useFactor yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, 0.01).isZero(),
                "tiny useFactor <= 0.01 yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, Double.NaN).isZero(),
                "NaN useFactor yields ZERO hand transform");
        check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, Double.POSITIVE_INFINITY).isZero(),
                "Infinite useFactor yields ZERO hand transform");

        check(StruggleFirstPerson.computeCamera(null, 1.0, false).isZero(),
                "null pose yields ZERO camera delta");
        check(StruggleFirstPerson.computeCamera(BodyPose.ZERO, 1.0, true).isZero(),
                "NONE stage yields ZERO camera delta");
        check(StruggleFirstPerson.computeCamera(withWeight(activeWaist, 1.0e-4), 0.1, true).isZero(),
                "weight <= 1e-4 yields ZERO camera delta");
        check(StruggleFirstPerson.computeCamera(withWeight(activeWaist, Double.NaN), 0.1, true).isZero(),
                "NaN weight yields ZERO camera delta");
    }

    private static void testWebInwardPullAndSymmetry() {
        // Corrected StrugglePose WEB convention: rightArmYaw < 0 is inward, leftArmYaw > 0 is inward.
        BodyPose webIdle = pose(Stage.WEB, 1.0, 0.0,
                0.02, 0.0, 0.0, 0.05, 0.0, 0.0, 0.0,
                -0.56, -0.32, 0.10, -0.56, 0.32, -0.10,
                0.0, 0.0);

        HandTransform right = StruggleFirstPerson.computeHand(webIdle, true, false, false, false, 1.0);
        HandTransform left = StruggleFirstPerson.computeHand(webIdle, false, false, false, false, 1.0);

        check(right.shiftX() < -0.06 && right.shiftX() >= -0.14,
                "WEB right hand shifts noticeably inward (-X): " + right.shiftX());
        check(right.yawDeg() > 8.0F && right.yawDeg() <= 18.0F,
                "WEB right hand yaws inward (+yawDeg): " + right.yawDeg());
        check(left.shiftX() > 0.06 && left.shiftX() <= 0.14,
                "WEB left hand shifts noticeably inward (+X): " + left.shiftX());
        check(left.yawDeg() < -8.0F && left.yawDeg() >= -18.0F,
                "WEB left hand yaws inward (-yawDeg): " + left.yawDeg());

        checkNear(right.shiftX(), -left.shiftX(), 1.0e-6, "WEB idle shiftX is mirror-symmetric");
        checkNear(right.liftY(), left.liftY(), 1.0e-6, "WEB idle liftY is mirror-symmetric");
        checkNear(right.pullZ(), left.pullZ(), 1.0e-6, "WEB idle pullZ is mirror-symmetric");
        checkNear(right.pitchDeg(), left.pitchDeg(), 1.0e-4, "WEB idle pitchDeg is mirror-symmetric");
        checkNear(right.yawDeg(), -left.yawDeg(), 1.0e-4, "WEB idle yawDeg is mirror-symmetric");
        checkNear(right.rollDeg(), -left.rollDeg(), 1.0e-4, "WEB idle rollDeg is mirror-symmetric");

        // Active silk-tug jerk differentiates lead vs trail hands while keeping inward bind.
        BodyPose webActive = pose(Stage.WEB, 1.0, 0.9,
                0.06, 0.14, -0.09, 0.0, 0.22, -0.08, 0.012,
                -0.86, -0.22, 0.14, -0.34, 0.22, -0.14,
                0.22, -0.65);
        HandTransform webLead = StruggleFirstPerson.computeHand(webActive, true, false, false, false, 1.0);
        HandTransform webTrail = StruggleFirstPerson.computeHand(webActive, false, false, false, false, 1.0);
        check(webLead.shiftX() < -0.04 && webLead.yawDeg() > 6.0F, "WEB active right stays bound inward");
        check(webTrail.shiftX() > 0.04 && webTrail.yawDeg() < -6.0F, "WEB active left stays bound inward");
        check(webLead.pullZ() < webTrail.pullZ() - 0.015, "WEB active lead hand tugs further forward than trail");
        check(Math.abs(webLead.pitchDeg() - webTrail.pitchDeg()) > 4.0F, "WEB active lead/trail pitches diverge crisply");
    }

    private static void testStageDepthProgressionAndNoPitchCancellation() {
        BodyPose boardIdle = pose(Stage.STICKY_BOARD, 1.0, 0.0,
                0.16, 0.0, 0.0, -0.06, 0.0, 0.0, 0.0,
                -0.14, 0.0, 0.26, -0.14, 0.0, -0.26, 0.0, 0.0);
        BodyPose shallowIdle = pose(Stage.SHALLOW, 1.0, 0.0,
                0.10, 0.0, 0.0, 0.04, 0.0, 0.0, 0.0,
                -0.26, 0.0, 0.24, -0.26, 0.0, -0.24, 0.0, 0.0);
        BodyPose waistIdle = pose(Stage.WAIST, 1.0, 0.0,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.34, -0.78, 0.10, -0.34, 0.0, 0.0);
        BodyPose chestIdle = pose(Stage.CHEST, 1.0, 0.0,
                -0.22, 0.0, 0.0, -0.08, 0.0, 0.0, 0.0,
                -1.52, -0.14, 0.30, -1.52, 0.14, -0.30, 0.0, 0.0);
        BodyPose submergedIdle = pose(Stage.SUBMERGED, 1.0, 0.0,
                -0.34, 0.0, 0.0, -0.10, 0.0, 0.0, 0.0,
                -2.42, 0.0, -0.22, -2.42, 0.0, 0.22, 0.0, 0.0);

        HandTransform hBoard = StruggleFirstPerson.computeHand(boardIdle, true, false, false, false, 1.0);
        HandTransform hShallow = StruggleFirstPerson.computeHand(shallowIdle, true, false, false, false, 1.0);
        HandTransform hWaist = StruggleFirstPerson.computeHand(waistIdle, true, false, false, false, 1.0);
        HandTransform hChest = StruggleFirstPerson.computeHand(chestIdle, true, false, false, false, 1.0);
        HandTransform hSubmerged = StruggleFirstPerson.computeHand(submergedIdle, true, false, false, false, 1.0);

        check(hBoard.liftY() < hShallow.liftY(), "STICKY_BOARD liftY < SHALLOW liftY");
        check(hShallow.liftY() < hWaist.liftY(), "SHALLOW liftY < WAIST liftY");
        check(hWaist.liftY() < hChest.liftY(), "WAIST liftY < CHEST liftY");
        check(hChest.liftY() < hSubmerged.liftY(), "CHEST liftY < SUBMERGED liftY");

        check(hWaist.liftY() >= 0.03 && hWaist.liftY() <= 0.07,
                "WAIST idle liftY sits in [0.03, 0.07]: " + hWaist.liftY());
        check(hChest.liftY() >= 0.06 && hChest.liftY() <= 0.10,
                "CHEST idle liftY sits in [0.06, 0.10]: " + hChest.liftY());
        check(hSubmerged.liftY() >= 0.09 && hSubmerged.liftY() <= 0.13,
                "SUBMERGED idle liftY sits in [0.09, 0.13]: " + hSubmerged.liftY());
        check(hSubmerged.pitchDeg() > 9.0F,
                "SUBMERGED tilts hands upward toward the surface: " + hSubmerged.pitchDeg());

        // Active WAIST stroke: verify monotonic downward claw on lead hand (no pitch cancellation!) & bracing trail.
        BodyPose waistMid = pose(Stage.WAIST, 1.0, 0.5,
                -0.12, 0.08, -0.03, -0.04, 0.17, -0.045, 0.011,
                -1.19, -0.20, 0.40, -0.62, 0.06, -0.40, 0.18, -0.38);
        BodyPose waistPeak = pose(Stage.WAIST, 1.0, 1.0,
                -0.18, 0.16, -0.06, -0.08, 0.34, -0.09, 0.022,
                -1.60, -0.30, -0.44, -0.46, 0.02, -0.44, 0.35, -0.75);

        HandTransform waistLeadMid = StruggleFirstPerson.computeHand(waistMid, true, false, false, false, 1.0);
        HandTransform waistLeadPeak = StruggleFirstPerson.computeHand(waistPeak, true, false, false, false, 1.0);
        HandTransform waistTrailPeak = StruggleFirstPerson.computeHand(waistPeak, false, false, false, false, 1.0);

        check(waistLeadPeak.pitchDeg() < waistLeadMid.pitchDeg() && waistLeadMid.pitchDeg() < hWaist.pitchDeg(),
                "WAIST lead hand pitch claws downward monotonically without cancellation: idle="
                        + hWaist.pitchDeg() + " mid=" + waistLeadMid.pitchDeg() + " peak=" + waistLeadPeak.pitchDeg());
        check(waistLeadPeak.pitchDeg() < -4.0F, "WAIST lead hand reaches decisive downward claw angle");
        check(waistLeadPeak.pullZ() < waistTrailPeak.pullZ() - 0.05,
                "WAIST lead hand reaches forward (-pullZ) while trail hand braces back");
        check(waistTrailPeak.pullZ() > 0.0, "WAIST trail hand braces back (+pullZ)");

        // Active CHEST stroke: strong alternating clawing sweep & forward reach.
        BodyPose chestPeak = pose(Stage.CHEST, 1.0, 1.0,
                -0.36, 0.20, -0.08, -0.14, 0.38, -0.10, 0.018,
                -2.24, -0.36, -0.46, -1.10, 0.04, -0.46, 0.40, -0.95);
        HandTransform chestLead = StruggleFirstPerson.computeHand(chestPeak, true, false, false, false, 1.0);
        HandTransform chestTrail = StruggleFirstPerson.computeHand(chestPeak, false, false, false, false, 1.0);
        check(chestLead.pullZ() < chestTrail.pullZ() - 0.08, "CHEST active lead reaches strongly forward vs trail");
        check(chestLead.pitchDeg() < hChest.pitchDeg() - 8.0F, "CHEST lead claws strongly downward from elevated baseline");
        check(chestLead.pitchDeg() < chestTrail.pitchDeg() - 12.0F, "CHEST lead and trail pitches separate strongly");

        // Active STICKY_BOARD counterbalance: forward counterbalance arm vs back bracing arm.
        BodyPose boardActive = pose(Stage.STICKY_BOARD, 1.0, 1.0,
                -0.02, 0.10, -0.08, -0.24, 0.20, -0.14, 0.035,
                0.21, 0.0, 0.48, -0.59, 0.0, -0.48, 0.32, -0.85);
        HandTransform boardRightBrace = StruggleFirstPerson.computeHand(boardActive, true, false, false, false, 1.0);
        HandTransform boardLeftCounter = StruggleFirstPerson.computeHand(boardActive, false, false, false, false, 1.0);
        check(boardRightBrace.pullZ() > boardLeftCounter.pullZ() + 0.03,
                "STICKY_BOARD bracing arm pulls further back than counterbalance arm");
        check(boardLeftCounter.pitchDeg() > boardRightBrace.pitchDeg() + 6.0F,
                "STICKY_BOARD counterbalance arm pitches higher than bracing arm");

        // Active SUBMERGED reach: both arms elevated, lead arm reaches higher than trail.
        BodyPose submergedActive = pose(Stage.SUBMERGED, 1.0, 1.0,
                -0.44, 0.22, -0.10, -0.15, 0.40, -0.11, 0.012,
                -2.77, 0.0, -0.32, -2.14, 0.0, 0.32, 0.42, -1.10);
        HandTransform subLead = StruggleFirstPerson.computeHand(submergedActive, true, false, false, false, 1.0);
        HandTransform subTrail = StruggleFirstPerson.computeHand(submergedActive, false, false, false, false, 1.0);
        check(subLead.liftY() > subTrail.liftY(), "SUBMERGED lead hand reaches higher than trail");
        check(subLead.pitchDeg() > subTrail.pitchDeg() + 4.0F, "SUBMERGED lead pitches further upward than trail");
    }

    private static void testRollSignConsistencyBelowHorizontalAndOverhead() {
        // Below horizontal (armPitch > -PI/2): rightArmRoll > 0 is outward, leftArmRoll < 0 is outward.
        // Screen convention: right outward -> rollDeg < 0 (CW), left outward -> rollDeg > 0 (CCW).
        BodyPose shallowOutward = pose(Stage.SHALLOW, 1.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.30, 0.0, 0.32, -0.30, 0.0, -0.32, 0.0, 0.0);
        HandTransform shallowRight = StruggleFirstPerson.computeHand(shallowOutward, true, false, false, false, 1.0);
        HandTransform shallowLeft = StruggleFirstPerson.computeHand(shallowOutward, false, false, false, false, 1.0);
        check(shallowRight.rollDeg() < -3.0F,
                "Below horizontal right outward roll is CW (< 0): " + shallowRight.rollDeg());
        check(shallowLeft.rollDeg() > 3.0F,
                "Below horizontal left outward roll is CCW (> 0): " + shallowLeft.rollDeg());
        checkNear(shallowRight.rollDeg(), -shallowLeft.rollDeg(), 1.0e-4, "SHALLOW roll is mirror-symmetric");

        // Overhead (SUBMERGED, armPitch < -PI/2): rightArmRoll < 0 is outward, leftArmRoll > 0 is outward.
        // Must produce the SAME screen roll directions (right < 0 CW, left > 0 CCW).
        BodyPose submergedOutward = pose(Stage.SUBMERGED, 1.0, 0.0,
                -0.34, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -2.42, 0.0, -0.32, -2.42, 0.0, 0.32, 0.0, 0.0);
        HandTransform subRight = StruggleFirstPerson.computeHand(submergedOutward, true, false, false, false, 1.0);
        HandTransform subLeft = StruggleFirstPerson.computeHand(submergedOutward, false, false, false, false, 1.0);
        check(subRight.rollDeg() < -3.0F,
                "Overhead right outward roll is CW (< 0): " + subRight.rollDeg());
        check(subLeft.rollDeg() > 3.0F,
                "Overhead left outward roll is CCW (> 0): " + subLeft.rollDeg());
        checkNear(subRight.rollDeg(), -subLeft.rollDeg(), 1.0e-4, "SUBMERGED roll is mirror-symmetric");
    }

    private static void testHeldTwoHandedShieldAndUseFactor() {
        BodyPose chestIdle = pose(Stage.CHEST, 1.0, 0.0,
                -0.22, 0.0, 0.0, -0.08, 0.0, 0.0, 0.0,
                -1.52, -0.14, 0.30, -1.52, 0.14, -0.30, 0.0, 0.0);
        BodyPose chestActive = pose(Stage.CHEST, 1.0, 0.9,
                -0.32, 0.18, -0.07, -0.12, 0.34, -0.09, 0.016,
                -2.18, -0.34, -0.44, -1.12, 0.05, -0.44, 0.35, -0.85);

        // Held item moderation (~0.65x translation, ~0.62x rotation).
        HandTransform bare = StruggleFirstPerson.computeHand(chestIdle, true, false, false, false, 1.0);
        HandTransform held = StruggleFirstPerson.computeHand(chestIdle, true, true, false, false, 1.0);
        checkNear(held.liftY(), bare.liftY() * 0.65, 1.0e-6, "heldItem scales liftY by 0.65");
        checkNear(held.pullZ(), bare.pullZ() * 0.65, 1.0e-6, "heldItem scales pullZ by 0.65");
        checkNear(held.shiftX(), bare.shiftX() * 0.65, 1.0e-6, "heldItem scales shiftX by 0.65");
        checkNear(held.pitchDeg(), bare.pitchDeg() * 0.62, 1.0e-3, "heldItem scales pitchDeg by 0.62");
        checkNear(held.yawDeg(), bare.yawDeg() * 0.62, 1.0e-3, "heldItem scales yawDeg by 0.62");
        checkNear(held.rollDeg(), bare.rollDeg() * 0.62, 1.0e-3, "heldItem scales rollDeg by 0.62");

        // Two-handed centered: strictly damped <= 0.4x and identical across left/right even on asymmetric poses.
        HandTransform twoRightIdle = StruggleFirstPerson.computeHand(chestIdle, true, true, true, false, 1.0);
        HandTransform twoLeftIdle = StruggleFirstPerson.computeHand(chestIdle, false, true, true, false, 1.0);
        check(twoRightIdle.equals(twoLeftIdle), "twoHandedCentered is symmetric on idle pose");
        check(twoRightIdle.shiftX() == 0.0 && twoRightIdle.yawDeg() == 0.0F,
                "twoHandedCentered eliminates lateral shiftX and yawDeg bias");
        check(Math.abs(twoRightIdle.liftY()) <= Math.abs(bare.liftY()) * 0.40 + 1.0e-9,
                "twoHandedCentered liftY is damped <= 0.4x bare");
        check(Math.abs(twoRightIdle.pitchDeg()) <= Math.abs(bare.pitchDeg()) * 0.40 + 1.0e-5,
                "twoHandedCentered pitchDeg is damped <= 0.4x bare");

        HandTransform twoRightActive = StruggleFirstPerson.computeHand(chestActive, true, true, true, false, 1.0);
        HandTransform twoLeftActive = StruggleFirstPerson.computeHand(chestActive, false, true, true, false, 1.0);
        check(twoRightActive.equals(twoLeftActive), "twoHandedCentered stays identical across left/right during active struggle");
        check(twoRightActive.shiftX() == 0.0 && twoRightActive.yawDeg() == 0.0F,
                "twoHandedCentered active keeps zero shiftX and yawDeg bias");

        // Shield safety across ALL stages including SUBMERGED & WEB.
        BodyPose[] allStages = new BodyPose[] {
                pose(Stage.STICKY_BOARD, 1.0, 1.0, 0, 0, 0, 0, 0, 0, 0.03, -0.60, 0, 0.4, 0.20, 0, -0.4, 0.3, -0.8),
                pose(Stage.SHALLOW, 1.0, 1.0, 0, 0, 0, 0, 0, 0, 0.03, -0.80, 0, 0.4, -0.05, 0, -0.4, 0.3, -0.6),
                pose(Stage.WAIST, 1.0, 1.0, 0, 0, 0, 0, 0, 0, 0.02, -1.60, -0.3, -0.4, -0.46, 0.1, -0.4, 0.35, -0.75),
                pose(Stage.CHEST, 1.0, 1.0, 0, 0, 0, 0, 0, 0, 0.02, -2.24, -0.35, -0.45, -1.10, 0.1, -0.45, 0.4, -0.95),
                pose(Stage.SUBMERGED, 1.0, 1.0, -0.44, 0.2, -0.1, -0.15, 0.4, -0.12, 0.02, -2.80, -0.2, -0.35, -2.10, 0.2, 0.35, 0.45, -1.1),
                pose(Stage.WEB, 1.0, 1.0, 0.05, 0.1, -0.08, 0.05, 0.2, -0.08, 0.01, -0.90, -0.35, 0.15, -0.40, 0.35, -0.15, 0.25, -0.7)
        };
        for (BodyPose stagePose : allStages) {
            for (boolean right : new boolean[] {true, false}) {
                for (boolean heldFlag : new boolean[] {true, false}) {
                    HandTransform sh = StruggleFirstPerson.computeHand(stagePose, right, heldFlag, false, true, 1.0);
                    check(sh.liftY() <= 0.035 + 1.0e-9,
                            "shield caps liftY <= 0.035 for " + stagePose.stage() + " right=" + right + ": " + sh.liftY());
                    double inward = right ? -sh.shiftX() : sh.shiftX();
                    check(inward <= 0.020 + 1.0e-9,
                            "shield dampens inward shiftX <= 0.020 for " + stagePose.stage() + ": " + inward);
                }
            }
        }

        // useFactor linear scaling (even when shield clamp is active!).
        BodyPose submergedPeak = allStages[4];
        HandTransform fullBare = StruggleFirstPerson.computeHand(submergedPeak, true, false, false, false, 1.0);
        HandTransform halfBare = StruggleFirstPerson.computeHand(submergedPeak, true, false, false, false, 0.5);
        checkScaled(halfBare, fullBare, 0.5, "bare hand scales linearly at useFactor=0.5");

        HandTransform fullShield = StruggleFirstPerson.computeHand(submergedPeak, true, true, false, true, 1.0);
        HandTransform halfShield = StruggleFirstPerson.computeHand(submergedPeak, true, true, false, true, 0.5);
        checkScaled(halfShield, fullShield, 0.5, "clamped shield scales linearly at useFactor=0.5");
        check(StruggleFirstPerson.computeHand(submergedPeak, true, true, false, true, 0.0).isZero(),
                "useFactor=0.0 returns ZERO");
    }

    private static void testExtremeAndNonFinitePoseSafety() {
        BodyPose extreme = pose(Stage.SUBMERGED, 5.0, 9.0,
                50.0, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0,
                -50.0, -50.0, 50.0, 50.0, 50.0, -50.0, 50.0, -50.0);
        HandTransform h = StruggleFirstPerson.computeHand(extreme, true, false, false, false, 1.0);
        assertHandWithinBounds(h, "extreme submerged");

        BodyPose nanPose = pose(Stage.CHEST, 1.0, Double.NaN,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, Double.POSITIVE_INFINITY);
        HandTransform hNan = StruggleFirstPerson.computeHand(nanPose, true, false, false, false, 1.0);
        assertHandWithinBounds(hNan, "non-finite fields pose");

        CameraDelta cNan = StruggleFirstPerson.computeCamera(nanPose, Double.NaN, true);
        check(Float.isFinite(cNan.pitchDeg()) && Float.isFinite(cNan.rollDeg()),
                "non-finite pose produces finite CameraDelta");
    }

    private static void testNextUseFactor() {
        double f = 1.0;
        f = StruggleFirstPerson.nextUseFactor(f, true, 1.0);
        check(f > 0.5 && f < 0.8, "after 1 tick using, factor decreases smoothly: " + f);
        f = StruggleFirstPerson.nextUseFactor(f, true, 1.0);
        check(f > 0.2 && f < 0.5, "after 2 ticks using, factor continues smoothly: " + f);
        f = StruggleFirstPerson.nextUseFactor(f, true, 1.0);
        check(f < 0.35, "after 3 ticks using, factor is < 0.35: " + f);
        check(f == 0.0, "reaches exact 0.0 by tick 3: " + f);

        // Frame-rate invariance: 6 half-ticks match 3 full ticks.
        double halfStep = 1.0;
        for (int i = 0; i < 6; i++) {
            halfStep = StruggleFirstPerson.nextUseFactor(halfStep, true, 0.5);
        }
        checkNear(halfStep, 0.0, 1.0e-9, "half-tick stepping reaches 0.0 in 3 ticks");

        // Smooth recovery over ~4 ticks after release.
        double r = 0.0;
        double r1 = StruggleFirstPerson.nextUseFactor(r, false, 1.0);
        double r2 = StruggleFirstPerson.nextUseFactor(r1, false, 1.0);
        double r3 = StruggleFirstPerson.nextUseFactor(r2, false, 1.0);
        double r4 = StruggleFirstPerson.nextUseFactor(r3, false, 1.0);
        check(r1 > 0.0 && r1 < r2 && r2 < r3 && r3 < r4, "recovery increases strictly each tick");
        checkNear(r4, 1.0, 1.0e-9, "recovers to 1.0 in 4 ticks");

        // Non-finite and negative delta safety.
        double[] badInputs = new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -2.0, 0.0};
        for (double badDt : badInputs) {
            double out = StruggleFirstPerson.nextUseFactor(0.6, true, badDt);
            check(Double.isFinite(out) && out >= 0.0 && out <= 1.0,
                    "nextUseFactor safe on bad deltaTicks=" + badDt + ": " + out);
        }
        double nanCurrent = StruggleFirstPerson.nextUseFactor(Double.NaN, true, 1.0);
        check(Double.isFinite(nanCurrent) && nanCurrent >= 0.0 && nanCurrent <= 1.0,
                "nextUseFactor safe on NaN current");
        double infCurrent = StruggleFirstPerson.nextUseFactor(Double.POSITIVE_INFINITY, false, -1.0);
        checkNear(infCurrent, 1.0, 1.0e-9, "nextUseFactor clamps +Inf current to 1.0");
        double negInfCurrent = StruggleFirstPerson.nextUseFactor(Double.NEGATIVE_INFINITY, true, 0.0);
        checkNear(negInfCurrent, 0.0, 1.0e-9, "nextUseFactor clamps -Inf current to 0.0");
    }

    private static void testCameraAndClampPitch() {
        // Idle camera stays ultra-subtle (<= 0.35 deg) even if raw pose has larger idle drift.
        BodyPose idleExaggerated = pose(Stage.SUBMERGED, 1.0, 0.0,
                -0.34, 0.0, 0.0, -0.10, 0.0, 0.25, 0.15,
                -2.42, 0.0, -0.22, -2.42, 0.0, 0.22, 1.2, -1.2);
        CameraDelta idleCam = StruggleFirstPerson.computeCamera(idleExaggerated, 1.0, true);
        check(Math.abs(idleCam.pitchDeg()) <= 0.35F + 1.0e-5F,
                "idle camera pitch stays <= 0.35 deg: " + idleCam.pitchDeg());
        check(Math.abs(idleCam.rollDeg()) <= 0.35F + 1.0e-5F,
                "idle camera roll stays <= 0.35 deg: " + idleCam.rollDeg());

        // Active struggle camera produces crisp non-zero pitch and roll within comfortable bounds.
        BodyPose activeSubmerged = pose(Stage.SUBMERGED, 1.0, 0.9,
                -0.43, 0.20, -0.09, -0.14, 0.36, -0.10, 0.011,
                -2.75, 0.0, -0.30, -2.15, 0.0, 0.30, 0.40, -1.05);
        CameraDelta activeNormal = StruggleFirstPerson.computeCamera(activeSubmerged, 1.0, true);
        check(Math.abs(activeNormal.pitchDeg()) > 0.25F && Math.abs(activeNormal.pitchDeg()) <= 2.2F + 1.0e-5F,
                "active camera pitch is crisp and <= 2.2 deg: " + activeNormal.pitchDeg());
        check(Math.abs(activeNormal.rollDeg()) > 0.80F && Math.abs(activeNormal.rollDeg()) <= 2.4F + 1.0e-5F,
                "active camera roll is crisp and <= 2.4 deg: " + activeNormal.rollDeg());

        // Low-air distress when eyesCovered && airRatio < 0.5 increases tremor/delta over normal air.
        BodyPose idleSubmerged = pose(Stage.SUBMERGED, 1.0, 0.0,
                -0.34, 0.0, 0.02, -0.10, 0.0, 0.06, 0.008,
                -2.42, 0.0, -0.22, -2.42, 0.0, 0.22, 0.0, 0.0);
        CameraDelta idleNormalAir = StruggleFirstPerson.computeCamera(idleSubmerged, 1.0, true);
        CameraDelta idleLowAirUncovered = StruggleFirstPerson.computeCamera(idleSubmerged, 0.05, false);
        CameraDelta idleLowAirCovered = StruggleFirstPerson.computeCamera(idleSubmerged, 0.05, true);

        check(idleNormalAir.equals(idleLowAirUncovered),
                "low air without eyesCovered does not trigger distress camera tremor");
        double idleNormalMag = Math.hypot(idleNormalAir.pitchDeg(), idleNormalAir.rollDeg());
        double idleLowAirMag = Math.hypot(idleLowAirCovered.pitchDeg(), idleLowAirCovered.rollDeg());
        check(idleLowAirMag > idleNormalMag + 0.25,
                "low air with eyesCovered increases idle distress delta: normal=" + idleNormalMag + " low=" + idleLowAirMag);
        check(Math.abs(idleLowAirCovered.pitchDeg()) <= 2.8F + 1.0e-5F
                        && Math.abs(idleLowAirCovered.rollDeg()) <= 3.0F + 1.0e-5F,
                "idle low-air distress stays within comfort bounds");

        CameraDelta activeLowAir = StruggleFirstPerson.computeCamera(activeSubmerged, 0.05, true);
        double activeNormalMag = Math.hypot(activeNormal.pitchDeg(), activeNormal.rollDeg());
        double activeLowAirMag = Math.hypot(activeLowAir.pitchDeg(), activeLowAir.rollDeg());
        check(activeLowAirMag > activeNormalMag + 0.25,
                "low air with eyesCovered increases active struggle camera delta: normal="
                        + activeNormalMag + " low=" + activeLowAirMag);
        check(Math.abs(activeLowAir.pitchDeg()) <= 2.8F + 1.0e-5F,
                "active low-air pitch stays <= 2.8 deg: " + activeLowAir.pitchDeg());
        check(Math.abs(activeLowAir.rollDeg()) <= 3.0F + 1.0e-5F,
                "active low-air roll stays <= 3.0 deg: " + activeLowAir.rollDeg());

        // Extreme camera input bounds under maximum distress.
        BodyPose extremeCam = pose(Stage.SUBMERGED, 1.0, 1.0,
                -5.0, 0.0, -5.0, 0.0, 0.0, -5.0, 0.0,
                -2.5, 0.0, -0.3, -2.5, 0.0, 0.3, 15.0, -15.0);
        CameraDelta clampedCam = StruggleFirstPerson.computeCamera(extremeCam, 0.0, true);
        check(Math.abs(clampedCam.pitchDeg()) <= 2.8F + 1.0e-5F, "extreme camera pitch clamped <= 2.8 deg");
        check(Math.abs(clampedCam.rollDeg()) <= 3.0F + 1.0e-5F, "extreme camera roll clamped <= 3.0 deg");

        // clampPitch boundary and non-finite checks.
        check(StruggleFirstPerson.clampPitch(89.5F, 3.0F) == 90.0F, "clampPitch caps at +90.0F");
        check(StruggleFirstPerson.clampPitch(-89.5F, -3.0F) == -90.0F, "clampPitch caps at -90.0F");
        checkNear(StruggleFirstPerson.clampPitch(12.5F, -2.25F), 10.25, 1.0e-5, "clampPitch adds normally in range");
        check(StruggleFirstPerson.clampPitch(Float.NaN, 2.0F) == 0.0F, "clampPitch returns 0 on NaN basePitch");
        check(StruggleFirstPerson.clampPitch(Float.POSITIVE_INFINITY, 2.0F) == 0.0F,
                "clampPitch returns 0 on Infinite basePitch");
        check(StruggleFirstPerson.clampPitch(45.0F, Float.NaN) == 45.0F,
                "clampPitch preserves clamped basePitch on NaN deltaPitch");
        check(StruggleFirstPerson.clampPitch(120.0F, Float.NEGATIVE_INFINITY) == 90.0F,
                "clampPitch clamps out-of-range basePitch on non-finite deltaPitch");
    }

    private static void testBlendWeightContinuityAndRollSign() {
        Stage[] stages = new Stage[] {
                Stage.STICKY_BOARD, Stage.SHALLOW, Stage.WAIST, Stage.CHEST, Stage.SUBMERGED, Stage.WEB
        };
        double[] depths = new double[] {0.0, 0.20, 0.55, 1.05, 1.55, 0.65};
        double[] elapsedSamples = new double[] {-1.0, 4.0};

        for (int i = 0; i < stages.length; i++) {
            Stage stage = stages[i];
            double depth = depths[i];
            boolean enforceOutwardSign = stage != Stage.WEB;

            for (double elapsed : elapsedSamples) {
                int[] sides = elapsed < 0.0 ? new int[] {0} : new int[] {0, 1};
                for (int side : sides) {
                    for (boolean right : new boolean[] {true, false}) {
                        // Exact threshold boundary: w=0.020 is ZERO, w=0.021 enters smoothly with zero snap.
                        BodyPose atThreshold = StrugglePose.evaluate(stage, 10.0, elapsed, side, depth, 1.0, 0.0, 0.020);
                        HandTransform hZero = StruggleFirstPerson.computeHand(atThreshold, right, false, false, false, 1.0);
                        check(hZero.isZero(), "w=0.020 returns ZERO for " + stage);

                        BodyPose justInside = StrugglePose.evaluate(stage, 10.0, elapsed, side, depth, 1.0, 0.0, 0.021);
                        HandTransform prev = StruggleFirstPerson.computeHand(justInside, right, false, false, false, 1.0);
                        String ctx = stage + " elapsed=" + elapsed + " side=" + side + " right=" + right;
                        check(Math.abs(prev.pitchDeg()) < 0.8F,
                                "no pitch entry snap at w=0.021 (" + ctx + "): " + prev.pitchDeg());
                        check(Math.abs(prev.rollDeg()) < 0.5F,
                                "no roll entry snap at w=0.021 (" + ctx + "): " + prev.rollDeg());
                        check(Math.abs(prev.liftY()) < 0.006,
                                "no liftY entry snap at w=0.021 (" + ctx + "): " + prev.liftY());
                        if (enforceOutwardSign) {
                            check(right ? prev.rollDeg() <= 1.0e-5F : prev.rollDeg() >= -1.0e-5F,
                                    "outward roll sign at w=0.021 (" + ctx + "): " + prev.rollDeg());
                        }

                        // Sweep w from 0.025 to 1.000 in 0.005 increments verifying C^0 continuity and outward roll sign.
                        double maxPitchStep = 0.0;
                        double maxRollStep = 0.0;
                        double maxLiftStep = 0.0;
                        boolean signConsistent = true;
                        double badSignW = -1.0;
                        float badSignRoll = 0.0F;
                        for (int step = 5; step <= 200; step++) {
                            double w = step * 0.005;
                            BodyPose bp = StrugglePose.evaluate(stage, 10.0, elapsed, side, depth, 1.0, 0.0, w);
                            HandTransform cur = StruggleFirstPerson.computeHand(bp, right, false, false, false, 1.0);
                            maxPitchStep = Math.max(maxPitchStep, Math.abs(cur.pitchDeg() - prev.pitchDeg()));
                            maxRollStep = Math.max(maxRollStep, Math.abs(cur.rollDeg() - prev.rollDeg()));
                            maxLiftStep = Math.max(maxLiftStep, Math.abs(cur.liftY() - prev.liftY()));
                            if (enforceOutwardSign && (right ? cur.rollDeg() > 1.0e-5F : cur.rollDeg() < -1.0e-5F)) {
                                signConsistent = false;
                                badSignW = w;
                                badSignRoll = cur.rollDeg();
                            }
                            prev = cur;
                        }
                        check(maxPitchStep <= 0.6,
                                "continuous pitch across w in [0.021,1.0] (" + ctx + "): maxStep=" + maxPitchStep);
                        check(maxRollStep <= 0.6,
                                "continuous roll across w in [0.021,1.0] (" + ctx + "): maxStep=" + maxRollStep);
                        check(maxLiftStep <= 0.004,
                                "continuous liftY across w in [0.021,1.0] (" + ctx + "): maxStep=" + maxLiftStep);
                        if (enforceOutwardSign) {
                            check(signConsistent,
                                    "consistent outward roll sign across all w (" + ctx + "): w=" + badSignW
                                            + " roll=" + badSignRoll);
                        }
                    }

                    // Camera blend continuity from w=0.0002 to 1.0 (including low-air distress on SUBMERGED).
                    boolean eyesCovered = stage == Stage.SUBMERGED;
                    double airRatio = eyesCovered ? 0.15 : 1.0;
                    BodyPose camStart = StrugglePose.evaluate(stage, 10.0, elapsed, side, depth, 1.0, 0.0, 0.0002);
                    CameraDelta prevCam = StruggleFirstPerson.computeCamera(camStart, airRatio, eyesCovered);
                    check(Math.abs(prevCam.pitchDeg()) < 0.05F && Math.abs(prevCam.rollDeg()) < 0.05F,
                            "no camera entry snap at w=0.0002 for " + stage);
                    double maxCamStep = 0.0;
                    for (int step = 1; step <= 100; step++) {
                        double w = step * 0.01;
                        BodyPose bp = StrugglePose.evaluate(stage, 10.0, elapsed, side, depth, 1.0, 0.0, w);
                        CameraDelta curCam = StruggleFirstPerson.computeCamera(bp, airRatio, eyesCovered);
                        maxCamStep = Math.max(maxCamStep, Math.abs(curCam.pitchDeg() - prevCam.pitchDeg()));
                        maxCamStep = Math.max(maxCamStep, Math.abs(curCam.rollDeg() - prevCam.rollDeg()));
                        prevCam = curCam;
                    }
                    check(maxCamStep <= 0.15, "continuous camera across w for " + stage + ": maxStep=" + maxCamStep);
                }
            }
        }
    }

    private static void testDepthBoundaryContinuity() {
        double[][] boundaries = new double[][] {
                {0.34, 0.36}, // SHALLOW -> WAIST
                {0.84, 0.86}, // WAIST -> CHEST
                {1.34, 1.36}  // CHEST -> SUBMERGED
        };
        double[] elapsedSamples = new double[] {-1.0, 4.0};

        for (double[] pair : boundaries) {
            double dBefore = pair[0];
            double dAfter = pair[1];
            Stage stageBefore = StrugglePose.classify("quicksand", dBefore, false);
            Stage stageAfter = StrugglePose.classify("quicksand", dAfter, false);
            check(stageBefore != stageAfter, "depth boundary crosses distinct stages: " + dBefore + " -> " + dAfter);

            for (double elapsed : elapsedSamples) {
                int[] sides = elapsed < 0.0 ? new int[] {0} : new int[] {0, 1};
                for (int side : sides) {
                    BodyPose pBefore = StrugglePose.evaluate(stageBefore, 10.0, elapsed, side, dBefore, 1.0, 0.0, 1.0);
                    BodyPose pAfter = StrugglePose.evaluate(stageAfter, 10.0, elapsed, side, dAfter, 1.0, 0.0, 1.0);
                    for (boolean right : new boolean[] {true, false}) {
                        HandTransform hBefore = StruggleFirstPerson.computeHand(pBefore, right, false, false, false, 1.0);
                        HandTransform hAfter = StruggleFirstPerson.computeHand(pAfter, right, false, false, false, 1.0);
                        String ctx = stageBefore + "(" + dBefore + ")->" + stageAfter + "(" + dAfter + ")"
                                + " elapsed=" + elapsed + " side=" + side + " right=" + right;
                        check(Math.abs(hAfter.pitchDeg() - hBefore.pitchDeg()) < 2.0F,
                                "smooth pitch across depth boundary (" + ctx + "): "
                                        + hBefore.pitchDeg() + " -> " + hAfter.pitchDeg());
                        check(Math.abs(hAfter.rollDeg() - hBefore.rollDeg()) < 1.5F,
                                "smooth roll across depth boundary (" + ctx + "): "
                                        + hBefore.rollDeg() + " -> " + hAfter.rollDeg());
                        check(Math.abs(hAfter.liftY() - hBefore.liftY()) < 0.012,
                                "smooth liftY across depth boundary (" + ctx + "): "
                                        + hBefore.liftY() + " -> " + hAfter.liftY());
                        check(Math.abs(hAfter.pullZ() - hBefore.pullZ()) < 0.015,
                                "smooth pullZ across depth boundary (" + ctx + "): "
                                        + hBefore.pullZ() + " -> " + hAfter.pullZ());
                        check(Math.abs(hAfter.yawDeg() - hBefore.yawDeg()) < 2.0F,
                                "smooth yawDeg across depth boundary (" + ctx + "): "
                                        + hBefore.yawDeg() + " -> " + hAfter.yawDeg());
                    }
                }
            }
        }
    }

    private static void testLeftRightMirrorSymmetry() {
        Stage[] stages = new Stage[] {
                Stage.STICKY_BOARD, Stage.SHALLOW, Stage.WAIST, Stage.CHEST, Stage.SUBMERGED, Stage.WEB
        };
        double[] depths = new double[] {0.0, 0.20, 0.55, 1.05, 1.55, 0.65};

        for (int i = 0; i < stages.length; i++) {
            Stage stage = stages[i];
            double depth = depths[i];
            BodyPose original = StrugglePose.evaluate(stage, 10.0, 4.0, 0, depth, 1.0, 0.25, 1.0);
            BodyPose mirrored = mirrorPose(original);

            for (boolean right : new boolean[] {true, false}) {
                HandTransform h = StruggleFirstPerson.computeHand(original, right, false, false, false, 1.0);
                HandTransform hm = StruggleFirstPerson.computeHand(mirrored, !right, false, false, false, 1.0);
                String ctx = stage + " right=" + right;
                checkNear(h.shiftX(), -hm.shiftX(), 1.0e-6, "exact mirror shiftX (" + ctx + ")");
                checkNear(h.liftY(), hm.liftY(), 1.0e-6, "exact mirror liftY (" + ctx + ")");
                checkNear(h.pullZ(), hm.pullZ(), 1.0e-6, "exact mirror pullZ (" + ctx + ")");
                checkNear(h.pitchDeg(), hm.pitchDeg(), 1.0e-4, "exact mirror pitchDeg (" + ctx + ")");
                checkNear(h.yawDeg(), -hm.yawDeg(), 1.0e-4, "exact mirror yawDeg (" + ctx + ")");
                checkNear(h.rollDeg(), -hm.rollDeg(), 1.0e-4, "exact mirror rollDeg (" + ctx + ")");
            }
        }

        // Verify live StrugglePose side=0 vs side=1 SUBMERGED active struggle has zero systematic left/right pitch bias.
        double sumRightLeadPitch = 0.0;
        double sumLeftLeadPitch = 0.0;
        int samples = 40;
        for (int k = 0; k < samples; k++) {
            double age = k * 5.0;
            BodyPose subSide0 = StrugglePose.evaluate(Stage.SUBMERGED, age, 4.0, 0, 1.55, 1.0, 0.0, 1.0);
            BodyPose subSide1 = StrugglePose.evaluate(Stage.SUBMERGED, age, 4.0, 1, 1.55, 1.0, 0.0, 1.0);
            sumRightLeadPitch += StruggleFirstPerson.computeHand(subSide0, true, false, false, false, 1.0).pitchDeg();
            sumLeftLeadPitch += StruggleFirstPerson.computeHand(subSide1, false, false, false, false, 1.0).pitchDeg();
        }
        double meanRightLead = sumRightLeadPitch / samples;
        double meanLeftLead = sumLeftLeadPitch / samples;
        check(Math.abs(meanRightLead - meanLeftLead) < 0.15,
                "live SUBMERGED active lead pitch has zero systematic left/right bias: meanRight="
                        + meanRightLead + " meanLeft=" + meanLeftLead);
    }

    private static void testActionContextBackwardCompatibilityAndGuards() {
        BodyPose waistIdle = StrugglePose.evaluate(Stage.WAIST, 10.0, -1.0, 0, 0.55, 1.0, 0.0, 1.0);
        for (boolean right : new boolean[] {true, false}) {
            for (boolean held : new boolean[] {false, true}) {
                HandTransform legacy = StruggleFirstPerson.computeHand(waistIdle, right, held, false, false, 1.0);
                HandTransform neutral = StruggleFirstPerson.computeHand(
                        waistIdle, right, held, false, false, 1.0, ActionContext.NEUTRAL);
                HandTransform nullCtx = StruggleFirstPerson.computeHand(
                        waistIdle, right, held, false, false, 1.0, null);
                check(legacy.equals(neutral), "6-arg computeHand matches 7-arg NEUTRAL (right=" + right + " held=" + held + ")");
                check(legacy.equals(nullCtx), "7-arg computeHand(null) matches NEUTRAL");
            }
        }
        CameraDelta legacyCam = StruggleFirstPerson.computeCamera(waistIdle, 1.0, false);
        CameraDelta neutralCam = StruggleFirstPerson.computeCamera(waistIdle, 1.0, false, ActionContext.NEUTRAL);
        CameraDelta nullCam = StruggleFirstPerson.computeCamera(waistIdle, 1.0, false, null);
        check(legacyCam.equals(neutralCam), "3-arg computeCamera matches 4-arg NEUTRAL");
        check(legacyCam.equals(nullCam), "4-arg computeCamera(null) matches NEUTRAL");

        // Non-neutral action still yields ZERO when pose is NONE, weight too small, or useFactor too small.
        ActionContext rescueFlinch = new ActionContext(-1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, 0.0, 0.0, 0.0, Double.NaN);
        check(StruggleFirstPerson.computeHand(BodyPose.ZERO, true, false, false, false, 1.0, rescueFlinch).isZero(),
                "NONE stage with active ActionContext yields ZERO hand");
        check(StruggleFirstPerson.computeHand(waistIdle, true, false, false, false, 0.0, rescueFlinch).isZero(),
                "zero useFactor with active ActionContext yields ZERO hand");
        check(StruggleFirstPerson.computeCamera(BodyPose.ZERO, 0.1, true, rescueFlinch).isZero(),
                "NONE stage with active ActionContext yields ZERO camera");

        // Non-finite ActionContext values sanitize cleanly within bounds.
        ActionContext nanAction = new ActionContext(
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NaN,
                Double.NEGATIVE_INFINITY, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        HandTransform nanHand = StruggleFirstPerson.computeHand(waistIdle, true, false, false, false, 1.0, nanAction);
        assertHandWithinBounds(nanHand, "non-finite ActionContext hand");
        CameraDelta nanCam = StruggleFirstPerson.computeCamera(waistIdle, 0.5, true, nanAction);
        check(Float.isFinite(nanCam.pitchDeg()) && Float.isFinite(nanCam.rollDeg()),
                "non-finite ActionContext camera is finite");
    }

    private static void testActionContextDirectionalHandResponsesAndClamps() {
        BodyPose basePose = pose(Stage.WAIST, 1.0, 0.0,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.34, -0.78, 0.10, -0.34, 0.0, 0.0);
        HandTransform neutralR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, ActionContext.NEUTRAL);
        HandTransform neutralL = StruggleFirstPerson.computeHand(basePose, false, false, false, false, 1.0, ActionContext.NEUTRAL);

        // Directional lateral counter-sway on moveStrafe (D=+1 counter-sways left/-X; A=-1 counter-sways right/+X).
        ActionContext strafeRight = new ActionContext(0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        ActionContext strafeLeft = new ActionContext(0.0, -1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform srR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, strafeRight);
        HandTransform slR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, strafeLeft);
        HandTransform slL = StruggleFirstPerson.computeHand(basePose, false, false, false, false, 1.0, strafeLeft);
        check(srR.shiftX() < neutralR.shiftX() - 0.015, "strafeRight counter-sways hand left (-X)");
        check(slR.shiftX() > neutralR.shiftX() + 0.015, "strafeLeft counter-sways hand right (+X)");
        check(srR.rollDeg() > neutralR.rollDeg() + 2.0F, "strafeRight rolls hand counter-clockwise");
        check(slR.rollDeg() < neutralR.rollDeg() - 2.0F, "strafeLeft rolls hand clockwise");
        checkNear(srR.shiftX(), -slL.shiftX(), 1.0e-6, "strafeRight right-hand mirrors strafeLeft left-hand shiftX");
        checkNear(srR.yawDeg(), -slL.yawDeg(), 1.0e-4, "strafeRight right-hand mirrors strafeLeft left-hand yawDeg");
        checkNear(srR.rollDeg(), -slL.rollDeg(), 1.0e-4, "strafeRight right-hand mirrors strafeLeft left-hand rollDeg");

        // Backward brace pull-up on back (moveForward = -1).
        ActionContext backward = new ActionContext(-1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform backR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, backward);
        check(backR.liftY() > neutralR.liftY() + 0.015, "backward brace lifts hand upward");
        check(backR.pullZ() > neutralR.pullZ() + 0.010, "backward brace pulls hand back toward body");
        check(backR.pitchDeg() > neutralR.pitchDeg() + 2.0F, "backward brace pitches hand upward");

        // Upward heave on jumpStrain.
        ActionContext jump = new ActionContext(0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform jumpR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, jump);
        check(jumpR.liftY() > neutralR.liftY() + 0.020, "jumpStrain heaves hand upward");
        check(jumpR.pitchDeg() > neutralR.pitchDeg() + 2.5F, "jumpStrain tilts hand upward");

        // Steady lowered guard on crouch.
        ActionContext crouch = new ActionContext(0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform crouchR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, crouch);
        check(crouchR.liftY() < neutralR.liftY() - 0.015, "crouch lowers hand into steady guard");
        check(crouchR.pitchDeg() < neutralR.pitchDeg() - 2.0F, "crouch angles hand downward");

        // High upward grasping reach on rescue.
        ActionContext rescue = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform rescueR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, rescue);
        check(rescueR.liftY() > jumpR.liftY() + 0.010, "rescue reaches higher than jumpStrain");
        check(rescueR.pullZ() < neutralR.pullZ() - 0.015, "rescue extends forward (-Z)");
        check(rescueR.pitchDeg() > neutralR.pitchDeg() + 5.0F, "rescue pitches strongly upward");

        // Crisp flinch jolt on hurtFlinch.
        ActionContext flinch = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, Double.NaN);
        HandTransform flinchR = StruggleFirstPerson.computeHand(basePose, true, false, false, false, 1.0, flinch);
        HandTransform flinchL = StruggleFirstPerson.computeHand(basePose, false, false, false, false, 1.0, flinch);
        check(flinchR.pullZ() > neutralR.pullZ() + 0.015, "hurtFlinch recoils hand backward (+Z)");
        check(flinchR.pitchDeg() > neutralR.pitchDeg() + 3.5F, "hurtFlinch jolts hand upward");
        check(Math.abs(flinchR.rollDeg() - neutralR.rollDeg()) > 3.0F, "hurtFlinch imparts crisp roll jolt");
        checkNear(flinchR.rollDeg(), -flinchL.rollDeg(), 1.0e-4, "hurtFlinch roll jolt is mirror-symmetric");

        // Extreme combined ActionContext + live submerged struggle respects ALL hard clamps, shield protection, and linear useFactor!
        ActionContext maxAll = new ActionContext(-1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, -1.0, 0.0, 0.0, Double.NaN);
        BodyPose liveSubmerged = StrugglePose.evaluate(
                Stage.SUBMERGED, StrugglePose.MaterialFeel.VISCOUS, 10.0, 4.0, 0, 1.65, 1.0, maxAll, 0.05, 1.0);
        for (boolean right : new boolean[] {true, false}) {
            HandTransform bareMax = StruggleFirstPerson.computeHand(liveSubmerged, right, false, false, false, 1.0, maxAll);
            assertHandWithinBounds(bareMax, "max combined bare hand right=" + right);

            HandTransform shieldMax = StruggleFirstPerson.computeHand(liveSubmerged, right, true, false, true, 1.0, maxAll);
            assertHandWithinBounds(shieldMax, "max combined shield right=" + right);
            check(shieldMax.liftY() <= 0.035 + 1.0e-9,
                    "shield caps liftY <= 0.035 even under rescue+jump+flinch: " + shieldMax.liftY());
            double inward = right ? -shieldMax.shiftX() : shieldMax.shiftX();
            check(inward <= 0.020 + 1.0e-9,
                    "shield caps inward shiftX <= 0.020 even under strafe+rescue+flinch: " + inward);
            check(shieldMax.pitchDeg() <= 8.0F + 1.0e-4F,
                    "shield caps upward pitch <= 8 deg even under rescue+flinch: " + shieldMax.pitchDeg());

            HandTransform shieldHalf = StruggleFirstPerson.computeHand(liveSubmerged, right, true, false, true, 0.5, maxAll);
            checkScaled(shieldHalf, shieldMax, 0.5, "action-overlaid shield scales linearly with useFactor");

            HandTransform twoHandedR = StruggleFirstPerson.computeHand(liveSubmerged, true, true, true, false, 1.0, maxAll);
            HandTransform twoHandedL = StruggleFirstPerson.computeHand(liveSubmerged, false, true, true, false, 1.0, maxAll);
            check(twoHandedR.equals(twoHandedL), "twoHandedCentered stays identical across hands with active ActionContext");
            check(twoHandedR.shiftX() == 0.0 && twoHandedR.yawDeg() == 0.0F,
                    "twoHandedCentered keeps zero shiftX/yawDeg with strafe+rescue ActionContext");
        }
    }

    private static void testActionContextCameraRescueFlinchAndIdleCeiling() {
        // Idle ceiling <= 0.35 deg preserved when pulse == 0 && rescue == 0 && hurtFlinch == 0,
        // even with full strafe/sprint/jump/crouch movement actions!
        ActionContext moveOnly = new ActionContext(-1.0, 1.0, 1.0, 1.0, 0.5, 0.0, 0.0, 0.5, 0.0, 0.0, 2.0);
        BodyPose idleMoving = StrugglePose.evaluate(
                Stage.CHEST, StrugglePose.MaterialFeel.VISCOUS, 12.0, -1.0, 0, 1.05, 1.0, moveOnly, 1.0, 1.0);
        CameraDelta idleMovingCam = StruggleFirstPerson.computeCamera(idleMoving, 1.0, false, moveOnly);
        check(Math.abs(idleMovingCam.pitchDeg()) <= 0.35F + 1.0e-5F,
                "idle moving camera pitch stays <= 0.35 deg: " + idleMovingCam.pitchDeg());
        check(Math.abs(idleMovingCam.rollDeg()) <= 0.35F + 1.0e-5F,
                "idle moving camera roll stays <= 0.35 deg: " + idleMovingCam.rollDeg());

        // Gentle upward tilt during rescue (<= 1.2 deg, negative pitch looks upward in Minecraft).
        ActionContext rescueCtx = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        BodyPose rescuePose = StrugglePose.evaluate(
                Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR, 10.0, -1.0, 0, 0.60, 1.0, rescueCtx, 1.0, 1.0);
        CameraDelta rescueCam = StruggleFirstPerson.computeCamera(rescuePose, 1.0, false, rescueCtx);
        check(rescueCam.pitchDeg() < -0.55F && Math.abs(rescueCam.pitchDeg()) <= 1.2F + 1.0e-5F,
                "rescue camera tilts gently upward within <= 1.2 deg: " + rescueCam.pitchDeg());
        check(Math.abs(rescueCam.rollDeg()) <= 0.35F + 1.0e-5F,
                "idle rescue camera keeps subtle roll <= 0.35 deg: " + rescueCam.rollDeg());

        // Brief involuntary recoil kick during hurtFlinch (<= 1.8 deg).
        ActionContext flinchCtx = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, Double.NaN);
        BodyPose flinchPose = StrugglePose.evaluate(
                Stage.WAIST, StrugglePose.MaterialFeel.GRANULAR, 10.0, -1.0, 0, 0.60, 1.0, flinchCtx, 1.0, 1.0);
        CameraDelta flinchCam = StruggleFirstPerson.computeCamera(flinchPose, 1.0, false, flinchCtx);
        check(flinchCam.pitchDeg() < -0.90F && Math.abs(flinchCam.pitchDeg()) <= 1.8F + 1.0e-5F,
                "hurtFlinch camera pitch recoils crisply within <= 1.8 deg: " + flinchCam.pitchDeg());
        check(Math.abs(flinchCam.rollDeg()) > 0.90F && Math.abs(flinchCam.rollDeg()) <= 1.8F + 1.0e-5F,
                "hurtFlinch camera roll recoils crisply within <= 1.8 deg: " + flinchCam.rollDeg());

        // Simultaneous extreme active struggle + low-air distress + rescue + hurtFlinch stays strictly <= DISTRESS bounds!
        ActionContext extremeAction = new ActionContext(-1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, -1.0, 0.0, 0.0, Double.NaN);
        BodyPose extremeCamPose = pose(Stage.SUBMERGED, 1.0, 1.0,
                -5.0, 0.0, -5.0, 0.0, 0.0, -5.0, 0.0,
                -2.5, 0.0, -0.3, -2.5, 0.0, 0.3, -15.0, 15.0);
        CameraDelta extremeCam = StruggleFirstPerson.computeCamera(extremeCamPose, 0.0, true, extremeAction);
        check(Math.abs(extremeCam.pitchDeg()) <= 2.8F + 1.0e-5F,
                "extreme action+distress camera pitch stays <= 2.8 deg: " + extremeCam.pitchDeg());
        check(Math.abs(extremeCam.rollDeg()) <= 3.0F + 1.0e-5F,
                "extreme action+distress camera roll stays <= 3.0 deg: " + extremeCam.rollDeg());
    }

    private static void testStyleBackwardCompatibilityAndNullGuards() {
        check(Style.values().length == 18, "StrugglePose.Style defines all 18 choreographies");

        ActionContext strafeJump = new ActionContext(0.4, -0.6, 0.5, 0.7, 0.0, 0.2, 0.3, -0.2, 0.0, 0.0, 1.5);
        BodyPose activeWaist = pose(Stage.WAIST, 1.0, 0.85,
                -0.15, 0.10, -0.05, 0.0, 0.20, -0.08, 0.02,
                -1.35, -0.18, 0.30, -0.55, 0.10, -0.30,
                0.30, -0.75);
        BodyPose idleWaist = pose(Stage.WAIST, 1.0, 0.0,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.34, -0.78, 0.10, -0.34,
                0.0, 0.0);

        for (BodyPose sample : new BodyPose[] {idleWaist, activeWaist}) {
            for (boolean right : new boolean[] {true, false}) {
                for (boolean held : new boolean[] {false, true}) {
                    HandTransform h6 = StruggleFirstPerson.computeHand(sample, right, held, false, false, 1.0);
                    HandTransform h7Neutral = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, ActionContext.NEUTRAL);
                    HandTransform h8Knee = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK);
                    HandTransform h8Null = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, ActionContext.NEUTRAL, null);
                    check(h6.equals(h7Neutral), "6-arg computeHand matches 7-arg NEUTRAL");
                    check(h6.equals(h8Knee), "6-arg computeHand matches 8-arg Style.KNEE_YANK");
                    check(h6.equals(h8Null), "8-arg computeHand(null style) matches Style.KNEE_YANK");

                    HandTransform h7Act = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, strafeJump);
                    HandTransform h8ActKnee = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, strafeJump, Style.KNEE_YANK);
                    HandTransform h8ActNull = StruggleFirstPerson.computeHand(
                            sample, right, held, false, false, 1.0, strafeJump, null);
                    check(h7Act.equals(h8ActKnee), "7-arg computeHand matches 8-arg with Style.KNEE_YANK");
                    check(h7Act.equals(h8ActNull), "7-arg computeHand matches 8-arg with null style");
                }
            }
            CameraDelta c3 = StruggleFirstPerson.computeCamera(sample, 0.8, false);
            CameraDelta c4Neutral = StruggleFirstPerson.computeCamera(sample, 0.8, false, ActionContext.NEUTRAL);
            CameraDelta c5Knee = StruggleFirstPerson.computeCamera(
                    sample, 0.8, false, ActionContext.NEUTRAL, Style.KNEE_YANK);
            CameraDelta c5Null = StruggleFirstPerson.computeCamera(sample, 0.8, false, ActionContext.NEUTRAL, null);
            check(c3.equals(c4Neutral), "3-arg computeCamera matches 4-arg NEUTRAL");
            check(c3.equals(c5Knee), "3-arg computeCamera matches 5-arg Style.KNEE_YANK");
            check(c3.equals(c5Null), "5-arg computeCamera(null style) matches Style.KNEE_YANK");

            CameraDelta c4Act = StruggleFirstPerson.computeCamera(sample, 0.4, true, strafeJump);
            CameraDelta c5ActKnee = StruggleFirstPerson.computeCamera(sample, 0.4, true, strafeJump, Style.KNEE_YANK);
            CameraDelta c5ActNull = StruggleFirstPerson.computeCamera(sample, 0.4, true, strafeJump, null);
            check(c4Act.equals(c5ActKnee), "4-arg computeCamera matches 5-arg with Style.KNEE_YANK");
            check(c4Act.equals(c5ActNull), "4-arg computeCamera matches 5-arg with null style");
        }

        // Guard inputs return ZERO and non-finite poses sanitize cleanly across all 18 styles.
        BodyPose nanPose = pose(Stage.CHEST, 1.0, 0.9,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.NaN, Double.POSITIVE_INFINITY, Double.NaN,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, Double.POSITIVE_INFINITY);
        ActionContext nanAction = new ActionContext(
                Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY,
                Double.NaN, Double.POSITIVE_INFINITY, Double.NaN,
                Double.NEGATIVE_INFINITY, Double.NaN, Double.NaN, Double.NaN, Double.NaN);

        for (Style style : Style.values()) {
            check(StruggleFirstPerson.computeHand(null, true, false, false, false, 1.0, strafeJump, style).isZero(),
                    style + " null pose yields ZERO hand");
            check(StruggleFirstPerson.computeHand(BodyPose.ZERO, true, false, false, false, 1.0, strafeJump, style).isZero(),
                    style + " NONE stage yields ZERO hand");
            check(StruggleFirstPerson.computeHand(withWeight(activeWaist, 0.02), true, false, false, false, 1.0, strafeJump, style).isZero(),
                    style + " weight <= 0.02 yields ZERO hand");
            check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, 0.01, strafeJump, style).isZero(),
                    style + " useFactor <= 0.01 yields ZERO hand");
            check(StruggleFirstPerson.computeHand(withWeight(activeWaist, Double.NaN), true, false, false, false, 1.0, strafeJump, style).isZero(),
                    style + " NaN weight yields ZERO hand");
            check(StruggleFirstPerson.computeHand(activeWaist, true, false, false, false, Double.NaN, strafeJump, style).isZero(),
                    style + " NaN useFactor yields ZERO hand");

            check(StruggleFirstPerson.computeCamera(null, 0.2, true, strafeJump, style).isZero(),
                    style + " null pose yields ZERO camera");
            check(StruggleFirstPerson.computeCamera(BodyPose.ZERO, 0.2, true, strafeJump, style).isZero(),
                    style + " NONE stage yields ZERO camera");
            check(StruggleFirstPerson.computeCamera(withWeight(activeWaist, 1.0e-4), 0.2, true, strafeJump, style).isZero(),
                    style + " weight <= 1e-4 yields ZERO camera");
            check(StruggleFirstPerson.computeCamera(withWeight(activeWaist, Double.NaN), 0.2, true, strafeJump, style).isZero(),
                    style + " NaN weight yields ZERO camera");

            HandTransform nanHand = StruggleFirstPerson.computeHand(nanPose, true, false, false, false, 1.0, nanAction, style);
            assertHandWithinBounds(nanHand, style + " non-finite pose+action hand");
            CameraDelta nanCam = StruggleFirstPerson.computeCamera(nanPose, Double.NaN, true, nanAction, style);
            check(Float.isFinite(nanCam.pitchDeg()) && Float.isFinite(nanCam.rollDeg())
                            && Math.abs(nanCam.pitchDeg()) <= 2.8F + 1.0e-5F
                            && Math.abs(nanCam.rollDeg()) <= 3.0F + 1.0e-5F,
                    style + " non-finite pose+action camera is finite and bounded");
        }
    }

    private static void testStyleIdleInvarianceAndCameraCeiling() {
        Stage[] stages = new Stage[] {
                Stage.STICKY_BOARD, Stage.SHALLOW, Stage.WAIST, Stage.CHEST, Stage.SUBMERGED, Stage.WEB
        };
        double[] depths = new double[] {0.08, 0.20, 0.55, 1.05, 1.55, 0.65};
        ActionContext moveOnly = new ActionContext(0.7, -0.5, 0.6, 0.4, 0.2, 0.0, 0.0, 0.3, 0.0, 0.0, 2.2);

        for (int i = 0; i < stages.length; i++) {
            Stage stage = stages[i];
            double depth = depths[i];
            BodyPose baselinePose = StrugglePose.evaluate(
                    stage, MaterialFeel.GRANULAR, 14.0, -1.0, 0, depth, 1.0, moveOnly, 1.0, 1.0, Style.KNEE_YANK);
            HandTransform baseRight = StruggleFirstPerson.computeHand(
                    baselinePose, true, false, false, false, 1.0, moveOnly, Style.KNEE_YANK);
            HandTransform baseLeft = StruggleFirstPerson.computeHand(
                    baselinePose, false, false, false, false, 1.0, moveOnly, Style.KNEE_YANK);
            CameraDelta baseCam = StruggleFirstPerson.computeCamera(
                    baselinePose, 1.0, false, moveOnly, Style.KNEE_YANK);

            check(Math.abs(baseCam.pitchDeg()) <= 0.35F + 1.0e-5F && Math.abs(baseCam.rollDeg()) <= 0.35F + 1.0e-5F,
                    "idle baseline camera <= 0.35 deg for " + stage);

            for (Style style : Style.values()) {
                BodyPose styleIdlePose = StrugglePose.evaluate(
                        stage, MaterialFeel.GRANULAR, 14.0, -1.0, 0, depth, 1.0, moveOnly, 1.0, 1.0, style);
                HandTransform r = StruggleFirstPerson.computeHand(
                        styleIdlePose, true, false, false, false, 1.0, moveOnly, style);
                HandTransform l = StruggleFirstPerson.computeHand(
                        styleIdlePose, false, false, false, false, 1.0, moveOnly, style);
                CameraDelta cam = StruggleFirstPerson.computeCamera(styleIdlePose, 1.0, false, moveOnly, style);

                check(r.equals(baseRight), "pulse==0 right hand invariant for " + stage + "/" + style);
                check(l.equals(baseLeft), "pulse==0 left hand invariant for " + stage + "/" + style);
                check(cam.equals(baseCam), "pulse==0 camera invariant for " + stage + "/" + style);
                check(Math.abs(cam.pitchDeg()) <= 0.35F + 1.0e-5F && Math.abs(cam.rollDeg()) <= 0.35F + 1.0e-5F,
                        "pulse==0 camera <= 0.35 deg for " + stage + "/" + style);
            }
        }
    }

    private static void testAllEighteenStylesDistinctHandAndCameraFeel() {
        // Shared mid-range active BodyPose (far from clamps) verifies each style's direct first-person signature.
        BodyPose sharedActive = pose(Stage.WAIST, 1.0, 0.85,
                -0.15, 0.08, -0.05, 0.02, 0.18, -0.08, 0.02,
                -1.05, -0.10, 0.25, -0.65, 0.06, -0.25,
                0.30, -0.75);

        Style[] allStyles = Style.values();
        HandTransform[] rightHands = new HandTransform[allStyles.length];
        HandTransform[] leftHands = new HandTransform[allStyles.length];
        CameraDelta[] cams = new CameraDelta[allStyles.length];

        for (int i = 0; i < allStyles.length; i++) {
            Style st = allStyles[i];
            rightHands[i] = StruggleFirstPerson.computeHand(
                    sharedActive, true, false, false, false, 1.0, ActionContext.NEUTRAL, st);
            leftHands[i] = StruggleFirstPerson.computeHand(
                    sharedActive, false, false, false, false, 1.0, ActionContext.NEUTRAL, st);
            cams[i] = StruggleFirstPerson.computeCamera(
                    sharedActive, 1.0, false, ActionContext.NEUTRAL, st);
            assertHandWithinBounds(rightHands[i], "sharedActive right " + st);
            assertHandWithinBounds(leftHands[i], "sharedActive left " + st);
            check(Math.abs(cams[i].pitchDeg()) <= 2.2F + 1.0e-5F && Math.abs(cams[i].rollDeg()) <= 2.4F + 1.0e-5F,
                    "sharedActive normal-air camera within active bounds for " + st);
        }

        HandTransform kneeR = rightHands[Style.KNEE_YANK.ordinal()];
        HandTransform kneeL = leftHands[Style.KNEE_YANK.ordinal()];
        CameraDelta kneeCam = cams[Style.KNEE_YANK.ordinal()];

        // 1. BOTH_ARMS_HEAVE: outward-downward push-off dip + upward camera lift.
        HandTransform heaveR = rightHands[Style.BOTH_ARMS_HEAVE.ordinal()];
        HandTransform heaveL = leftHands[Style.BOTH_ARMS_HEAVE.ordinal()];
        CameraDelta heaveCam = cams[Style.BOTH_ARMS_HEAVE.ordinal()];
        check(heaveR.liftY() < kneeR.liftY() - 0.015, "BOTH_ARMS_HEAVE dips hand downward");
        check(heaveR.shiftX() > kneeR.shiftX() + 0.015 && heaveL.shiftX() < kneeL.shiftX() - 0.015,
                "BOTH_ARMS_HEAVE pushes both hands outward");
        check(heaveR.pullZ() > kneeR.pullZ() + 0.010, "BOTH_ARMS_HEAVE pulls Z back during push-off");
        check(heaveR.pitchDeg() < kneeR.pitchDeg() - 3.0F, "BOTH_ARMS_HEAVE pitches hand downward");
        check(heaveCam.pitchDeg() < kneeCam.pitchDeg() - 0.30F, "BOTH_ARMS_HEAVE lifts camera upward");

        // 2. TORSO_WRENCH: dynamic yaw/roll twist + pronounced camera roll twist.
        HandTransform wrenchR = rightHands[Style.TORSO_WRENCH.ordinal()];
        CameraDelta wrenchCam = cams[Style.TORSO_WRENCH.ordinal()];
        check(wrenchR.yawDeg() > kneeR.yawDeg() + 3.5F, "TORSO_WRENCH twists right yaw inward");
        check(wrenchR.rollDeg() < kneeR.rollDeg() - 4.0F, "TORSO_WRENCH adds dynamic outward roll");
        check(Math.abs(wrenchCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.12F,
                "TORSO_WRENCH pronounces camera roll twist");

        // 3. DOUBLE_JERK: sharper high-tension grip + crisp camera punch.
        HandTransform jerkR = rightHands[Style.DOUBLE_JERK.ordinal()];
        CameraDelta jerkCam = cams[Style.DOUBLE_JERK.ordinal()];
        check(jerkR.pullZ() > kneeR.pullZ() + 0.018, "DOUBLE_JERK tightens grip (+pullZ)");
        check(jerkR.liftY() > kneeR.liftY() + 0.014, "DOUBLE_JERK raises tense grip");
        check(jerkR.pitchDeg() > kneeR.pitchDeg() + 2.5F, "DOUBLE_JERK pitches grip upward");
        check(Math.abs(jerkCam.pitchDeg()) > Math.abs(kneeCam.pitchDeg()) + 0.02F
                        && Math.abs(jerkCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.10F,
                "DOUBLE_JERK delivers crisp camera punch");

        // 4. SURFACE_CLAW: aggressive forward-reaching clawing + forward camera nod.
        HandTransform clawR = rightHands[Style.SURFACE_CLAW.ordinal()];
        CameraDelta clawCam = cams[Style.SURFACE_CLAW.ordinal()];
        check(clawR.pullZ() < kneeR.pullZ() - 0.030, "SURFACE_CLAW reaches aggressively forward (-pullZ)");
        check(clawR.liftY() > kneeR.liftY() + 0.020, "SURFACE_CLAW elevates clawing hand");
        check(clawR.pitchDeg() > kneeR.pitchDeg() + 3.5F, "SURFACE_CLAW pitches forward claw upward");
        check(clawCam.pitchDeg() > kneeCam.pitchDeg() + 0.22F, "SURFACE_CLAW nods camera forward/down");

        // 5. HEEL_DRAG_PULL: both hands flung forward-upward counterbalance + backward camera lean.
        HandTransform heelR = rightHands[Style.HEEL_DRAG_PULL.ordinal()];
        CameraDelta heelCam = cams[Style.HEEL_DRAG_PULL.ordinal()];
        check(heelR.liftY() > kneeR.liftY() + 0.025, "HEEL_DRAG_PULL flings hands high");
        check(heelR.pullZ() < kneeR.pullZ() - 0.020, "HEEL_DRAG_PULL extends counterbalance forward");
        check(heelR.pitchDeg() > kneeR.pitchDeg() + 4.0F, "HEEL_DRAG_PULL pitches counterbalance upward");
        check(heelCam.pitchDeg() < kneeCam.pitchDeg() - 0.28F, "HEEL_DRAG_PULL leans camera backward");

        // 6. LATERAL_PRY: wide lateral pry + stronger sideways camera tilt.
        HandTransform pryR = rightHands[Style.LATERAL_PRY.ordinal()];
        CameraDelta pryCam = cams[Style.LATERAL_PRY.ordinal()];
        check(pryR.shiftX() > kneeR.shiftX() + 0.025, "LATERAL_PRY pushes hand wide laterally");
        check(pryR.rollDeg() < kneeR.rollDeg() - 4.5F, "LATERAL_PRY applies strong lateral roll");
        check(Math.abs(pryCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.20F,
                "LATERAL_PRY increases sideways camera tilt");

        // 7. FRANTIC_THRASH: high-energy raised hand pump + urgent camera shake.
        HandTransform thrashR = rightHands[Style.FRANTIC_THRASH.ordinal()];
        CameraDelta thrashCam = cams[Style.FRANTIC_THRASH.ordinal()];
        check(thrashR.liftY() > kneeR.liftY() + 0.024, "FRANTIC_THRASH pumps hand high");
        check(thrashR.shiftX() > kneeR.shiftX() + 0.015, "FRANTIC_THRASH widens hand pump");
        check(thrashR.rollDeg() < kneeR.rollDeg() - 3.0F, "FRANTIC_THRASH adds urgent outward roll");
        check(Math.hypot(thrashCam.pitchDeg() - kneeCam.pitchDeg(), thrashCam.rollDeg() - kneeCam.rollDeg()) > 0.25,
                "FRANTIC_THRASH imparts urgent camera shake delta");

        // 8. EXHAUSTED_SLUMP_PULL: heavy downward hand sag + tired downward camera sag.
        HandTransform slumpR = rightHands[Style.EXHAUSTED_SLUMP_PULL.ordinal()];
        CameraDelta slumpCam = cams[Style.EXHAUSTED_SLUMP_PULL.ordinal()];
        check(slumpR.liftY() < kneeR.liftY() - 0.025, "EXHAUSTED_SLUMP_PULL sags hand downward");
        check(slumpR.pitchDeg() < kneeR.pitchDeg() - 4.0F, "EXHAUSTED_SLUMP_PULL droops hand pitch");
        check(slumpR.pullZ() > kneeR.pullZ() + 0.010, "EXHAUSTED_SLUMP_PULL drags hand back");
        check(slumpCam.pitchDeg() > kneeCam.pitchDeg() + 0.25F, "EXHAUSTED_SLUMP_PULL sags camera downward");

        // 9. SILK_RIP_SHRED: crisp outward chest-rip hand flare.
        HandTransform ripR = rightHands[Style.SILK_RIP_SHRED.ordinal()];
        CameraDelta ripCam = cams[Style.SILK_RIP_SHRED.ordinal()];
        check(ripR.shiftX() > kneeR.shiftX() + 0.030, "SILK_RIP_SHRED flares hand crisply outward");
        check(ripR.yawDeg() < kneeR.yawDeg() - 3.5F, "SILK_RIP_SHRED opens yaw outward");
        check(ripR.rollDeg() < kneeR.rollDeg() - 2.5F, "SILK_RIP_SHRED adds crisp outward roll");
        check(Math.hypot(ripCam.pitchDeg() - kneeCam.pitchDeg(), ripCam.rollDeg() - kneeCam.rollDeg()) > 0.10,
                "SILK_RIP_SHRED adds distinct taut camera feel");

        // 10. BREASTSTROKE_SWEEP: wide lateral outward sweep + forward glide + smooth symmetric camera swim surge.
        HandTransform breastR = rightHands[Style.BREASTSTROKE_SWEEP.ordinal()];
        HandTransform breastL = leftHands[Style.BREASTSTROKE_SWEEP.ordinal()];
        CameraDelta breastCam = cams[Style.BREASTSTROKE_SWEEP.ordinal()];
        check(breastR.shiftX() > kneeR.shiftX() + 0.032 && breastL.shiftX() < kneeL.shiftX() - 0.032,
                "BREASTSTROKE_SWEEP sweeps both hands wide outward");
        check(breastR.pullZ() < kneeR.pullZ() - 0.018, "BREASTSTROKE_SWEEP pushes forward (-pullZ)");
        check(breastR.yawDeg() < kneeR.yawDeg() - 3.0F && breastR.rollDeg() < kneeR.rollDeg() - 2.2F,
                "BREASTSTROKE_SWEEP imparts gentle outward yaw and roll");
        check(breastCam.pitchDeg() < kneeCam.pitchDeg() - 0.15F
                        && Math.abs(breastCam.rollDeg()) < Math.abs(kneeCam.rollDeg()) - 0.20F,
                "BREASTSTROKE_SWEEP produces smooth symmetric swim surge on camera");

        // 11. CROSS_REACH_LUNGE: committed forward-inward diagonal lunge on lead hand, pullback brace on trailing hand.
        HandTransform crossLead = rightHands[Style.CROSS_REACH_LUNGE.ordinal()];
        HandTransform crossTrail = leftHands[Style.CROSS_REACH_LUNGE.ordinal()];
        CameraDelta crossCam = cams[Style.CROSS_REACH_LUNGE.ordinal()];
        check(crossLead.shiftX() < kneeR.shiftX() - 0.008 && crossLead.yawDeg() > kneeR.yawDeg() + 3.0F,
                "CROSS_REACH_LUNGE drives lead hand inward diagonally");
        check(crossLead.pullZ() < kneeR.pullZ() - 0.016, "CROSS_REACH_LUNGE extends lead hand forward (-pullZ)");
        check(crossTrail.pullZ() > kneeL.pullZ() + 0.020 && crossTrail.shiftX() < kneeL.shiftX() - 0.018,
                "CROSS_REACH_LUNGE braces trailing hand wide and back (+pullZ)");
        check(Math.abs(crossCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.25F,
                "CROSS_REACH_LUNGE imparts crisp diagonal camera roll");

        // 12. HIGH_FLAIL_REACH: elevated skyward lifting hand reach + upward camera tilt.
        HandTransform highR = rightHands[Style.HIGH_FLAIL_REACH.ordinal()];
        CameraDelta highCam = cams[Style.HIGH_FLAIL_REACH.ordinal()];
        check(highR.liftY() > kneeR.liftY() + 0.038 && highR.liftY() <= 0.14 + 1.0e-9,
                "HIGH_FLAIL_REACH lifts hand skyward within MAX_LIFT_Y");
        check(highR.pitchDeg() > kneeR.pitchDeg() + 5.5F, "HIGH_FLAIL_REACH tilts hand skyward");
        check(highCam.pitchDeg() < kneeCam.pitchDeg() - 0.40F, "HIGH_FLAIL_REACH tilts camera upward");

        // 13. CROUCH_SPRING_SURGE: coiled downward-to-upward spring punch on hands & camera pitch.
        BodyPose coiledDip = pose(Stage.WAIST, 1.0, 0.85,
                0.08, 0.0, 0.0, 0.24, 0.0, 0.0, -0.055,
                -0.85, -0.08, 0.25, -0.85, 0.08, -0.25, 0.22, -0.55);
        BodyPose springLaunch = pose(Stage.WAIST, 1.0, 0.85,
                -0.18, 0.0, 0.0, -0.22, 0.0, 0.0, 0.065,
                -1.15, -0.08, 0.25, -1.15, 0.08, -0.25, -0.12, -0.55);
        HandTransform coilHand = StruggleFirstPerson.computeHand(
                coiledDip, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.CROUCH_SPRING_SURGE);
        HandTransform launchHand = StruggleFirstPerson.computeHand(
                springLaunch, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.CROUCH_SPRING_SURGE);
        HandTransform coilBase = StruggleFirstPerson.computeHand(
                coiledDip, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK);
        HandTransform launchBase = StruggleFirstPerson.computeHand(
                springLaunch, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK);
        check(coilHand.liftY() < coilBase.liftY() - 0.030 && coilHand.pitchDeg() < coilBase.pitchDeg() - 4.0F,
                "CROUCH_SPRING_SURGE coils hand downward during dip phase");
        check(launchHand.liftY() > launchBase.liftY() + 0.018 && launchHand.pitchDeg() > launchBase.pitchDeg() + 2.5F,
                "CROUCH_SPRING_SURGE punches hand upward during spring launch");
        CameraDelta coilCam = StruggleFirstPerson.computeCamera(
                coiledDip, 1.0, false, ActionContext.NEUTRAL, Style.CROUCH_SPRING_SURGE);
        CameraDelta launchCam = StruggleFirstPerson.computeCamera(
                springLaunch, 1.0, false, ActionContext.NEUTRAL, Style.CROUCH_SPRING_SURGE);
        CameraDelta coilCamBase = StruggleFirstPerson.computeCamera(
                coiledDip, 1.0, false, ActionContext.NEUTRAL, Style.KNEE_YANK);
        CameraDelta launchCamBase = StruggleFirstPerson.computeCamera(
                springLaunch, 1.0, false, ActionContext.NEUTRAL, Style.KNEE_YANK);
        check(coilCam.pitchDeg() > coilCamBase.pitchDeg() + 0.60F,
                "CROUCH_SPRING_SURGE dips camera pitch downward during coil");
        check(launchCam.pitchDeg() < launchCamBase.pitchDeg() - 0.30F,
                "CROUCH_SPRING_SURGE punches camera pitch upward during launch");

        // 14. BACK_ARCH_THRUST: strong backward pull (+pullZ), open-chest outward flare, upward camera pitch tilt.
        HandTransform archR = rightHands[Style.BACK_ARCH_THRUST.ordinal()];
        HandTransform archL = leftHands[Style.BACK_ARCH_THRUST.ordinal()];
        CameraDelta archCam = cams[Style.BACK_ARCH_THRUST.ordinal()];
        check(archR.pullZ() > kneeR.pullZ() + 0.025 && archR.pullZ() > 0.0,
                "BACK_ARCH_THRUST pulls hand strongly backward (+pullZ)");
        check(archR.shiftX() > kneeR.shiftX() + 0.028 && archL.shiftX() < kneeL.shiftX() - 0.028,
                "BACK_ARCH_THRUST flares both hands wide outward (open chest)");
        check(archCam.pitchDeg() < kneeCam.pitchDeg() - 0.45F,
                "BACK_ARCH_THRUST tilts camera pitch strongly upward");

        // 15. TRIPLE_STUTTER_TUG: crisp energetic staccato jolt accents on hand pitch/roll and camera pitch.
        HandTransform tripleR = rightHands[Style.TRIPLE_STUTTER_TUG.ordinal()];
        CameraDelta tripleCam = cams[Style.TRIPLE_STUTTER_TUG.ordinal()];
        check(tripleR.pitchDeg() > kneeR.pitchDeg() + 4.5F && tripleR.rollDeg() < kneeR.rollDeg() - 4.8F,
                "TRIPLE_STUTTER_TUG adds crisp staccato pitch/roll jolt on hand");
        check(tripleCam.pitchDeg() > kneeCam.pitchDeg() + 0.28F,
                "TRIPLE_STUTTER_TUG imparts energetic camera pitch jolt");

        // 16. SHOULDER_SHOVE_ROLL: asymmetric low-shove lead hand vs high-wide counterbalance hand + strong camera roll.
        HandTransform shoveLead = rightHands[Style.SHOULDER_SHOVE_ROLL.ordinal()];
        HandTransform shoveBalance = leftHands[Style.SHOULDER_SHOVE_ROLL.ordinal()];
        CameraDelta shoveCam = cams[Style.SHOULDER_SHOVE_ROLL.ordinal()];
        check(shoveLead.liftY() < kneeR.liftY() - 0.012 && shoveLead.pitchDeg() < kneeR.pitchDeg() - 3.0F,
                "SHOULDER_SHOVE_ROLL drops lead hand into low shove");
        check(shoveBalance.liftY() > kneeL.liftY() + 0.016 && shoveBalance.shiftX() < kneeL.shiftX() - 0.022,
                "SHOULDER_SHOVE_ROLL swings counterbalance hand high and wide outward");
        check(Math.abs(shoveCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.35F,
                "SHOULDER_SHOVE_ROLL delivers strong directional camera roll");

        // 17. DESPERATE_CLIMB_SCRAMBLE: vigorous high alternating climbing reach & pull + lively camera surge.
        HandTransform climbLead = rightHands[Style.DESPERATE_CLIMB_SCRAMBLE.ordinal()];
        HandTransform climbTrail = leftHands[Style.DESPERATE_CLIMB_SCRAMBLE.ordinal()];
        CameraDelta climbCam = cams[Style.DESPERATE_CLIMB_SCRAMBLE.ordinal()];
        check(climbLead.liftY() > kneeR.liftY() + 0.034 && climbLead.pullZ() < kneeR.pullZ() - 0.022,
                "DESPERATE_CLIMB_SCRAMBLE drives lead climbing hand high and forward");
        check(climbLead.liftY() - kneeR.liftY() > (climbTrail.liftY() - kneeL.liftY()) + 0.020,
                "DESPERATE_CLIMB_SCRAMBLE separates climbing reach lead from pulling trail hand");
        check(climbCam.pitchDeg() < kneeCam.pitchDeg() - 0.30F
                        && Math.abs(climbCam.rollDeg()) > Math.abs(kneeCam.rollDeg()) + 0.14F,
                "DESPERATE_CLIMB_SCRAMBLE imparts lively upward climbing surge on camera");

        // Pairwise distinctness across ALL 153 pairs on sharedActive pose (both hand AND camera).
        for (int i = 0; i < allStyles.length; i++) {
            for (int j = i + 1; j < allStyles.length; j++) {
                double handDist = handDistance(rightHands[i], rightHands[j]);
                check(handDist > 0.01, "distinct hand transforms on shared pose: "
                        + allStyles[i] + " vs " + allStyles[j] + " dist=" + handDist);
                double camDist = Math.hypot(
                        cams[i].pitchDeg() - cams[j].pitchDeg(),
                        cams[i].rollDeg() - cams[j].rollDeg());
                check(camDist > 0.02, "distinct camera deltas on shared pose: "
                        + allStyles[i] + " vs " + allStyles[j] + " dist=" + camDist);
            }
        }

        // Pairwise distinctness on live StrugglePose.evaluate(..., style) outputs + exact mirror symmetry for all 18 styles!
        HandTransform[] liveHands = new HandTransform[allStyles.length];
        CameraDelta[] liveCams = new CameraDelta[allStyles.length];
        for (int i = 0; i < allStyles.length; i++) {
            Style st = allStyles[i];
            BodyPose livePose = StrugglePose.evaluate(
                    Stage.WAIST, MaterialFeel.VISCOUS, 10.0, 3.6, 0, 0.60, 1.0, ActionContext.NEUTRAL, 1.0, 1.0, st);
            BodyPose mirrored = mirrorPose(livePose);
            liveHands[i] = StruggleFirstPerson.computeHand(
                    livePose, true, false, false, false, 1.0, ActionContext.NEUTRAL, st);
            HandTransform mirrorLeft = StruggleFirstPerson.computeHand(
                    mirrored, false, false, false, false, 1.0, ActionContext.NEUTRAL, st);
            checkNear(liveHands[i].shiftX(), -mirrorLeft.shiftX(), 1.0e-6, st + " mirror shiftX");
            checkNear(liveHands[i].liftY(), mirrorLeft.liftY(), 1.0e-6, st + " mirror liftY");
            checkNear(liveHands[i].pullZ(), mirrorLeft.pullZ(), 1.0e-6, st + " mirror pullZ");
            checkNear(liveHands[i].pitchDeg(), mirrorLeft.pitchDeg(), 1.0e-4, st + " mirror pitchDeg");
            checkNear(liveHands[i].yawDeg(), -mirrorLeft.yawDeg(), 1.0e-4, st + " mirror yawDeg");
            checkNear(liveHands[i].rollDeg(), -mirrorLeft.rollDeg(), 1.0e-4, st + " mirror rollDeg");

            liveCams[i] = StruggleFirstPerson.computeCamera(livePose, 1.0, false, ActionContext.NEUTRAL, st);
            CameraDelta mirrorCam = StruggleFirstPerson.computeCamera(mirrored, 1.0, false, ActionContext.NEUTRAL, st);
            checkNear(liveCams[i].pitchDeg(), mirrorCam.pitchDeg(), 1.0e-4, st + " mirror camera pitchDeg");
            checkNear(liveCams[i].rollDeg(), -mirrorCam.rollDeg(), 1.0e-4, st + " mirror camera rollDeg");
        }
        for (int i = 0; i < allStyles.length; i++) {
            for (int j = i + 1; j < allStyles.length; j++) {
                double liveHandDist = handDistance(liveHands[i], liveHands[j]);
                check(liveHandDist > 0.015, "live StrugglePose distinct hand: "
                        + allStyles[i] + " vs " + allStyles[j] + " dist=" + liveHandDist);
            }
        }
    }

    private static void testAllEighteenStylesPulseOnsetBoundsShieldTwoHandedAndLinearScaling() {
        ActionContext extremeAction = new ActionContext(-1.0, 1.0, 1.0, 1.0, 0.0, 1.0, 1.0, -1.0, 0.0, 0.0, 1.2);
        BodyPose extremeSynthetic = pose(Stage.SUBMERGED, 5.0, 9.0,
                50.0, 50.0, -50.0, 50.0, 50.0, -50.0, 50.0,
                -50.0, -50.0, 50.0, 50.0, 50.0, -50.0, 50.0, -50.0);
        Stage[] stages = new Stage[] {Stage.STICKY_BOARD, Stage.WAIST, Stage.SUBMERGED, Stage.WEB};
        double[] depths = new double[] {0.08, 0.62, 1.65, 0.70};

        // Zero pulse-onset snap verification across all 18 styles (elapsed = -1.0 vs elapsed = 0.05).
        BodyPose onsetIdle = StrugglePose.evaluate(
                Stage.WAIST, MaterialFeel.GRANULAR, 10.0, -1.0, 0, 0.60, 1.0, ActionContext.NEUTRAL, 1.0, 1.0, Style.KNEE_YANK);
        HandTransform onsetIdleR = StruggleFirstPerson.computeHand(
                onsetIdle, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK);
        CameraDelta onsetIdleCam = StruggleFirstPerson.computeCamera(
                onsetIdle, 1.0, false, ActionContext.NEUTRAL, Style.KNEE_YANK);

        // Shared unclipped mid-range pose for strict linear weight scaling verification across all 18 styles.
        BodyPose linearBaseFull = pose(Stage.WAIST, 1.0, 0.55,
                -0.10, 0.05, -0.03, 0.01, 0.10, -0.04, 0.01,
                -0.88, -0.06, 0.16, -0.68, 0.04, -0.16, 0.18, -0.45);
        BodyPose linearBaseHalf = scalePose(linearBaseFull, 0.5);

        for (Style style : Style.values()) {
            // Zero pulse-onset snap at elapsed = 0.05 ticks.
            BodyPose tinyPulsePose = StrugglePose.evaluate(
                    Stage.WAIST, MaterialFeel.GRANULAR, 10.0, 0.05, 0, 0.60, 1.0, ActionContext.NEUTRAL, 1.0, 1.0, style);
            HandTransform tinyHand = StruggleFirstPerson.computeHand(
                    tinyPulsePose, true, false, false, false, 1.0, ActionContext.NEUTRAL, style);
            CameraDelta tinyCam = StruggleFirstPerson.computeCamera(
                    tinyPulsePose, 1.0, false, ActionContext.NEUTRAL, style);
            check(handDistance(tinyHand, onsetIdleR) < 0.035,
                    style + " zero pulse-onset hand snap at elapsed=0.05: dist=" + handDistance(tinyHand, onsetIdleR));
            check(Math.hypot(tinyCam.pitchDeg() - onsetIdleCam.pitchDeg(), tinyCam.rollDeg() - onsetIdleCam.rollDeg()) < 0.25,
                    style + " zero pulse-onset camera snap at elapsed=0.05");

            // Linear weight scaling (w=0.5 == 0.5 * w=1.0 on unclipped mid-range active pose).
            HandTransform fullW = StruggleFirstPerson.computeHand(
                    linearBaseFull, true, false, false, false, 1.0, ActionContext.NEUTRAL, style);
            HandTransform halfW = StruggleFirstPerson.computeHand(
                    linearBaseHalf, true, false, false, false, 1.0, ActionContext.NEUTRAL, style);
            checkScaled(halfW, fullW, 0.5, style + " linear weight scaling w=0.5");

            // Extreme synthetic pose + extreme ActionContext stays strictly clamped.
            for (boolean right : new boolean[] {true, false}) {
                HandTransform extBare = StruggleFirstPerson.computeHand(
                        extremeSynthetic, right, false, false, false, 1.0, extremeAction, style);
                assertHandWithinBounds(extBare, style + " extreme bare right=" + right);

                HandTransform extShield = StruggleFirstPerson.computeHand(
                        extremeSynthetic, right, true, false, true, 1.0, extremeAction, style);
                assertHandWithinBounds(extShield, style + " extreme shield right=" + right);
                check(extShield.liftY() <= 0.035 + 1.0e-9,
                        style + " shield caps liftY <= 0.035: " + extShield.liftY());
                double inward = right ? -extShield.shiftX() : extShield.shiftX();
                check(inward <= 0.020 + 1.0e-9,
                        style + " shield caps inward shiftX <= 0.020: " + inward);
                check(extShield.pitchDeg() <= 8.0F + 1.0e-4F,
                        style + " shield caps upward pitch <= 8 deg: " + extShield.pitchDeg());

                HandTransform extShieldHalf = StruggleFirstPerson.computeHand(
                        extremeSynthetic, right, true, false, true, 0.5, extremeAction, style);
                checkScaled(extShieldHalf, extShield, 0.5, style + " extreme shield linear useFactor=0.5");
            }

            CameraDelta extCam = StruggleFirstPerson.computeCamera(extremeSynthetic, 0.0, true, extremeAction, style);
            check(Math.abs(extCam.pitchDeg()) <= 2.8F + 1.0e-5F,
                    style + " extreme camera pitch <= 2.8 deg: " + extCam.pitchDeg());
            check(Math.abs(extCam.rollDeg()) <= 3.0F + 1.0e-5F,
                    style + " extreme camera roll <= 3.0 deg: " + extCam.rollDeg());

            // Live multi-stage checks: bounds, shield crosshair protection, two-handed map centering, linear useFactor, blend continuity.
            for (int i = 0; i < stages.length; i++) {
                Stage stage = stages[i];
                double depth = depths[i];
                BodyPose livePose = StrugglePose.evaluate(
                        stage, MaterialFeel.VISCOUS, 10.0, 4.0, 0, depth, 1.0, extremeAction, 0.05, 1.0, style);

                HandTransform twoR = StruggleFirstPerson.computeHand(
                        livePose, true, true, true, false, 1.0, extremeAction, style);
                HandTransform twoL = StruggleFirstPerson.computeHand(
                        livePose, false, true, true, false, 1.0, extremeAction, style);
                assertHandWithinBounds(twoR, style + " twoHanded " + stage);
                check(twoR.equals(twoL), style + " twoHandedCentered identical left/right on " + stage);
                check(twoR.shiftX() == 0.0 && twoR.yawDeg() == 0.0F,
                        style + " twoHandedCentered zero shiftX/yawDeg on " + stage);

                for (boolean right : new boolean[] {true, false}) {
                    HandTransform fullBare = StruggleFirstPerson.computeHand(
                            livePose, right, false, false, false, 1.0, extremeAction, style);
                    HandTransform quarterBare = StruggleFirstPerson.computeHand(
                            livePose, right, false, false, false, 0.25, extremeAction, style);
                    assertHandWithinBounds(fullBare, style + " live bare " + stage + " right=" + right);
                    checkScaled(quarterBare, fullBare, 0.25,
                            style + " live bare linear useFactor=0.25 " + stage);

                    HandTransform fullShield = StruggleFirstPerson.computeHand(
                            livePose, right, true, false, true, 1.0, extremeAction, style);
                    HandTransform halfShield = StruggleFirstPerson.computeHand(
                            livePose, right, true, false, true, 0.5, extremeAction, style);
                    assertHandWithinBounds(fullShield, style + " live shield " + stage + " right=" + right);
                    check(fullShield.liftY() <= 0.035 + 1.0e-9,
                            style + " live shield liftY <= 0.035 on " + stage);
                    check(fullShield.pitchDeg() <= 8.0F + 1.0e-4F,
                            style + " live shield pitchDeg <= 8.0 on " + stage);
                    checkScaled(halfShield, fullShield, 0.5,
                            style + " live shield linear useFactor=0.5 " + stage);
                }

                // Smooth blend-weight entry from w=0.020 (ZERO) -> w=0.021 (no snap).
                BodyPose entryPose = StrugglePose.evaluate(
                        stage, MaterialFeel.GRANULAR, 10.0, 4.0, 0, depth, 1.0, ActionContext.NEUTRAL, 1.0, 0.021, style);
                HandTransform entryHand = StruggleFirstPerson.computeHand(
                        entryPose, true, false, false, false, 1.0, ActionContext.NEUTRAL, style);
                check(Math.abs(entryHand.pitchDeg()) < 0.8F && Math.abs(entryHand.rollDeg()) < 0.6F
                                && Math.abs(entryHand.liftY()) < 0.006,
                        style + " smooth hand entry at w=0.021 on " + stage);
            }
        }
    }

    private static void testIdleActBackwardCompatibilitySuppressionAndGuards() {
        check(IdleAct.values().length == 10, "StrugglePose.IdleAct defines all 10 living trapped-idle vignettes");

        BodyPose idleWaist = pose(Stage.WAIST, 1.0, 0.0,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.24, -0.78, 0.10, -0.24, 0.0, 0.0);
        ActionContext neutral = ActionContext.NEUTRAL;

        // null / 0 / tiny / negative / non-finite idleActStrength preserve 8-arg output bit-for-bit!
        for (boolean right : new boolean[] {true, false}) {
            HandTransform base8 = StruggleFirstPerson.computeHand(
                    idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK);
            check(base8.equals(StruggleFirstPerson.computeHand(
                    idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, null, 1.0)),
                    "10-arg computeHand(null IdleAct, 1.0) matches 8-arg bit-for-bit");
            for (IdleAct act : IdleAct.values()) {
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 0.0)),
                        act + " strength=0.0 matches 8-arg bit-for-bit");
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0e-5)),
                        act + " strength=1e-5 matches 8-arg bit-for-bit");
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, -0.5)),
                        act + " negative strength matches 8-arg bit-for-bit");
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, Double.NaN)),
                        act + " NaN strength matches 8-arg bit-for-bit");
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, Double.POSITIVE_INFINITY)),
                        act + " +Inf strength matches 8-arg bit-for-bit");
                check(base8.equals(StruggleFirstPerson.computeHand(
                        idleWaist, right, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, Double.NEGATIVE_INFINITY)),
                        act + " -Inf strength matches 8-arg bit-for-bit");
            }
        }

        // Guard inputs return ZERO across all 10 idle acts.
        for (IdleAct act : IdleAct.values()) {
            check(StruggleFirstPerson.computeHand(
                    null, true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0).isZero(),
                    act + " null pose yields ZERO");
            check(StruggleFirstPerson.computeHand(
                    BodyPose.ZERO, true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0).isZero(),
                    act + " NONE stage yields ZERO");
            check(StruggleFirstPerson.computeHand(
                    withWeight(idleWaist, 0.02), true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0).isZero(),
                    act + " weight <= 0.02 yields ZERO");
            check(StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 0.01, neutral, Style.KNEE_YANK, act, 1.0).isZero(),
                    act + " useFactor <= 0.01 yields ZERO");
        }

        // Strict suppression by crouch, rescue, and active struggle pulse!
        ActionContext fullCrouch = new ActionContext(0.0, 0.0, 0.0, 0.0, 1.0, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        ActionContext halfCrouch = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.5, 0.0, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        ActionContext halfRescue = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.5, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        ActionContext quarterRescue = new ActionContext(0.0, 0.0, 0.0, 0.0, 0.0, 0.25, 0.0, 0.0, 0.0, 0.0, Double.NaN);
        BodyPose activePulse = pose(Stage.WAIST, 1.0, 0.40,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.24, -0.78, 0.10, -0.24, 0.0, 0.0);
        BodyPose midPulse = pose(Stage.WAIST, 1.0, 0.20,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.24, -0.78, 0.10, -0.24, 0.0, 0.0);

        HandTransform baseFullCrouch = StruggleFirstPerson.computeHand(
                idleWaist, true, false, false, false, 1.0, fullCrouch, Style.KNEE_YANK);
        HandTransform baseHalfCrouch = StruggleFirstPerson.computeHand(
                idleWaist, true, false, false, false, 1.0, halfCrouch, Style.KNEE_YANK);
        HandTransform baseHalfRescue = StruggleFirstPerson.computeHand(
                idleWaist, true, false, false, false, 1.0, halfRescue, Style.KNEE_YANK);
        HandTransform baseQuarterRescue = StruggleFirstPerson.computeHand(
                idleWaist, true, false, false, false, 1.0, quarterRescue, Style.KNEE_YANK);
        HandTransform baseActivePulse = StruggleFirstPerson.computeHand(
                activePulse, true, false, false, false, 1.0, neutral, Style.KNEE_YANK);
        HandTransform baseMidPulse = StruggleFirstPerson.computeHand(
                midPulse, true, false, false, false, 1.0, neutral, Style.KNEE_YANK);

        for (IdleAct act : IdleAct.values()) {
            check(baseFullCrouch.equals(StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, fullCrouch, Style.KNEE_YANK, act, 1.0)),
                    act + " fully suppressed at crouch=1.0");
            check(baseHalfRescue.equals(StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, halfRescue, Style.KNEE_YANK, act, 1.0)),
                    act + " fully suppressed at rescue=0.5");
            check(baseActivePulse.equals(StruggleFirstPerson.computeHand(
                    activePulse, true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0)),
                    act + " fully suppressed at pulse=0.4");

            // Smooth partial attenuation (half-suppressed delta is non-zero and strictly smaller than full idle delta).
            HandTransform hHalfCrouch = StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, halfCrouch, Style.KNEE_YANK, act, 1.0);
            HandTransform hQuarterRescue = StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, quarterRescue, Style.KNEE_YANK, act, 1.0);
            HandTransform hMidPulse = StruggleFirstPerson.computeHand(
                    midPulse, true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0);
            HandTransform hFullNeutral = StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, neutral, Style.KNEE_YANK, act, 1.0);
            HandTransform hBaseNeutral = StruggleFirstPerson.computeHand(
                    idleWaist, true, false, false, false, 1.0, neutral, Style.KNEE_YANK);
            double fullDist = handDistance(hFullNeutral, hBaseNeutral);
            double crouchDist = handDistance(hHalfCrouch, baseHalfCrouch);
            double rescueDist = handDistance(hQuarterRescue, baseQuarterRescue);
            double pulseDist = handDistance(hMidPulse, baseMidPulse);
            check(crouchDist > 0.005 && crouchDist < fullDist * 0.65,
                    act + " smoothly half-attenuates at crouch=0.5");
            check(rescueDist > 0.005 && rescueDist < fullDist * 0.65,
                    act + " smoothly half-attenuates at rescue=0.25");
            check(pulseDist > 0.005 && pulseDist < fullDist * 0.65,
                    act + " smoothly half-attenuates at pulse=0.20");
        }
    }

    private static void testAllTenIdleActsDistinctSymmetryBoundsAndCameraCeiling() {
        BodyPose sharedIdle = pose(Stage.WAIST, 1.0, 0.0,
                -0.06, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
                -0.78, -0.10, 0.24, -0.78, 0.10, -0.24, 0.0, 0.0);
        BodyPose sharedIdleHalf = scalePose(sharedIdle, 0.5);
        BodyPose asymmetricIdle = pose(Stage.WAIST, 1.0, 0.0,
                -0.12, 0.08, -0.04, -0.04, 0.10, -0.05, 0.01,
                -1.02, -0.08, 0.24, -0.62, 0.08, -0.24, 0.0, 0.0);
        BodyPose asymmetricMirrored = mirrorPose(asymmetricIdle);

        HandTransform baseRight = StruggleFirstPerson.computeHand(
                sharedIdle, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK);
        IdleAct[] allActs = IdleAct.values();
        HandTransform[] rightIdleHands = new HandTransform[allActs.length];
        HandTransform[] leftIdleHands = new HandTransform[allActs.length];

        for (int i = 0; i < allActs.length; i++) {
            IdleAct act = allActs[i];
            rightIdleHands[i] = StruggleFirstPerson.computeHand(
                    sharedIdle, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK, act, 1.0);
            leftIdleHands[i] = StruggleFirstPerson.computeHand(
                    sharedIdle, false, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK, act, 1.0);
            assertHandWithinBounds(rightIdleHands[i], "idleAct right " + act);
            assertHandWithinBounds(leftIdleHands[i], "idleAct left " + act);
            check(handDistance(rightIdleHands[i], baseRight) > 0.015,
                    act + " imparts readable non-zero idle accent: dist=" + handDistance(rightIdleHands[i], baseRight));

            // Exact mirror symmetry on asymmetric idle pose!
            HandTransform asymR = StruggleFirstPerson.computeHand(
                    asymmetricIdle, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK, act, 0.9);
            HandTransform asymMirrorL = StruggleFirstPerson.computeHand(
                    asymmetricMirrored, false, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK, act, 0.9);
            checkNear(asymR.shiftX(), -asymMirrorL.shiftX(), 1.0e-6, act + " mirror shiftX");
            checkNear(asymR.liftY(), asymMirrorL.liftY(), 1.0e-6, act + " mirror liftY");
            checkNear(asymR.pullZ(), asymMirrorL.pullZ(), 1.0e-6, act + " mirror pullZ");
            checkNear(asymR.pitchDeg(), asymMirrorL.pitchDeg(), 1.0e-4, act + " mirror pitchDeg");
            checkNear(asymR.yawDeg(), -asymMirrorL.yawDeg(), 1.0e-4, act + " mirror yawDeg");
            checkNear(asymR.rollDeg(), -asymMirrorL.rollDeg(), 1.0e-4, act + " mirror rollDeg");

            // Strict linear weight scaling (w=0.5 == 0.5 * w=1.0).
            HandTransform halfW = StruggleFirstPerson.computeHand(
                    sharedIdleHalf, true, false, false, false, 1.0, ActionContext.NEUTRAL, Style.KNEE_YANK, act, 1.0);
            checkScaled(halfW, rightIdleHands[i], 0.5, act + " linear weight scaling w=0.5");

            // Smooth blend-weight entry at w=0.021 (no snap).
            HandTransform entryW = StruggleFirstPerson.computeHand(
                    scalePose(sharedIdle, 0.021), true, false, false, false, 1.0,
                    ActionContext.NEUTRAL, Style.KNEE_YANK, act, 1.0);
            check(Math.abs(entryW.pitchDeg()) < 0.6F && Math.abs(entryW.rollDeg()) < 0.5F
                            && Math.abs(entryW.liftY()) < 0.004,
                    act + " smooth entry at w=0.021");
        }

        // Pairwise distinctness across ALL 45 IdleAct pairs!
        for (int i = 0; i < allActs.length; i++) {
            for (int j = i + 1; j < allActs.length; j++) {
                double dist = handDistance(rightIdleHands[i], rightIdleHands[j]);
                check(dist > 0.015, "distinct idle hand transforms: "
                        + allActs[i] + " vs " + allActs[j] + " dist=" + dist);
            }
        }

        // Signature directional sanity across iconic idle acts.
        check(rightIdleHands[IdleAct.BALANCE_WINDMILL.ordinal()].shiftX() > baseRight.shiftX() + 0.020,
                "BALANCE_WINDMILL flares hand wide outward");
        check(rightIdleHands[IdleAct.SURFACE_PAT_CHECK.ordinal()].pullZ() < baseRight.pullZ() - 0.015
                        && rightIdleHands[IdleAct.SURFACE_PAT_CHECK.ordinal()].pitchDeg() < baseRight.pitchDeg() - 3.0F,
                "SURFACE_PAT_CHECK presses hand forward and palms-down");
        check(rightIdleHands[IdleAct.EXHAUSTED_SLUMP_SIGH.ordinal()].liftY() < baseRight.liftY() - 0.018
                        && rightIdleHands[IdleAct.EXHAUSTED_SLUMP_SIGH.ordinal()].pitchDeg() < baseRight.pitchDeg() - 3.5F,
                "EXHAUSTED_SLUMP_SIGH droops hand downward");
        check(rightIdleHands[IdleAct.DESPERATE_WAVE_UP.ordinal()].liftY() > baseRight.liftY() + 0.022
                        && rightIdleHands[IdleAct.DESPERATE_WAVE_UP.ordinal()].pitchDeg() > baseRight.pitchDeg() + 3.5F,
                "DESPERATE_WAVE_UP raises hand high upward");
        check(rightIdleHands[IdleAct.WEB_SHIVER_PICK.ordinal()].shiftX() < baseRight.shiftX() - 0.014
                        && rightIdleHands[IdleAct.WEB_SHIVER_PICK.ordinal()].yawDeg() > baseRight.yawDeg() + 3.0F,
                "WEB_SHIVER_PICK draws hand taut inward");

        // Shield crosshair safety, two-handed centering, hard bounds, and linear useFactor across all 10 IdleActs!
        Stage[] stages = new Stage[] {Stage.STICKY_BOARD, Stage.WAIST, Stage.SUBMERGED, Stage.WEB};
        double[] depths = new double[] {0.08, 0.62, 1.65, 0.70};
        ActionContext backJump = new ActionContext(-1.0, 0.8, 0.0, 1.0, 0.0, 0.0, 0.6, -0.5, 0.0, 0.0, Double.NaN);
        for (IdleAct act : allActs) {
            for (int i = 0; i < stages.length; i++) {
                BodyPose stageIdle = StrugglePose.evaluate(
                        stages[i], MaterialFeel.VISCOUS, 42.0, -1.0, 0, depths[i], 1.0, backJump, 1.0, 1.0);

                HandTransform twoR = StruggleFirstPerson.computeHand(
                        stageIdle, true, true, true, false, 1.0, backJump, Style.KNEE_YANK, act, 1.0);
                HandTransform twoL = StruggleFirstPerson.computeHand(
                        stageIdle, false, true, true, false, 1.0, backJump, Style.KNEE_YANK, act, 1.0);
                assertHandWithinBounds(twoR, act + " twoHanded " + stages[i]);
                check(twoR.equals(twoL), act + " twoHandedCentered identical left/right on " + stages[i]);
                check(twoR.shiftX() == 0.0 && twoR.yawDeg() == 0.0F,
                        act + " twoHandedCentered zero shiftX/yawDeg on " + stages[i]);

                for (boolean right : new boolean[] {true, false}) {
                    HandTransform bareFull = StruggleFirstPerson.computeHand(
                            stageIdle, right, false, false, false, 1.0, backJump, Style.KNEE_YANK, act, 1.0);
                    HandTransform bareQuarter = StruggleFirstPerson.computeHand(
                            stageIdle, right, false, false, false, 0.25, backJump, Style.KNEE_YANK, act, 1.0);
                    assertHandWithinBounds(bareFull, act + " bare " + stages[i] + " right=" + right);
                    checkScaled(bareQuarter, bareFull, 0.25, act + " bare linear useFactor=0.25 " + stages[i]);

                    HandTransform shieldFull = StruggleFirstPerson.computeHand(
                            stageIdle, right, true, false, true, 1.0, backJump, Style.KNEE_YANK, act, 1.0);
                    HandTransform shieldHalf = StruggleFirstPerson.computeHand(
                            stageIdle, right, true, false, true, 0.5, backJump, Style.KNEE_YANK, act, 1.0);
                    assertHandWithinBounds(shieldFull, act + " shield " + stages[i] + " right=" + right);
                    check(shieldFull.liftY() <= 0.035 + 1.0e-9,
                            act + " shield liftY <= 0.035 on " + stages[i] + ": " + shieldFull.liftY());
                    double inward = right ? -shieldFull.shiftX() : shieldFull.shiftX();
                    check(inward <= 0.020 + 1.0e-9,
                            act + " shield inward shiftX <= 0.020 on " + stages[i] + ": " + inward);
                    check(shieldFull.pitchDeg() <= 8.0F + 1.0e-4F,
                            act + " shield pitchDeg <= 8.0 on " + stages[i] + ": " + shieldFull.pitchDeg());
                    checkScaled(shieldHalf, shieldFull, 0.5, act + " shield linear useFactor=0.5 " + stages[i]);
                }
            }
        }

        // Idle camera strictly <= 0.35 deg across ALL 10 IdleAct vignettes & ageTicks in [0, 1000]!
        boolean[] seenIdleActs = new boolean[allActs.length];
        Stage[] camStages = new Stage[] {Stage.STICKY_BOARD, Stage.WAIST, Stage.CHEST, Stage.WEB};
        MaterialFeel[] camFeels = new MaterialFeel[] {
                MaterialFeel.BOARD, MaterialFeel.VISCOUS, MaterialFeel.GRANULAR, MaterialFeel.WEB
        };
        double[] camDepths = new double[] {0.08, 0.60, 1.05, 0.65};
        double[] staminaSamples = new double[] {1.0, 0.50};

        for (int sIdx = 0; sIdx < camStages.length; sIdx++) {
            for (double stamina : staminaSamples) {
                for (int t = 0; t <= 1000; t += 7) {
                    IdleAct activeAct = StrugglePose.selectIdleAct(camStages[sIdx], camFeels[sIdx], t, stamina, 1.0);
                    if (StrugglePose.idleActEnvelope(t) > 0.35) {
                        seenIdleActs[activeAct.ordinal()] = true;
                    }
                    BodyPose liveIdle = StrugglePose.evaluate(
                            camStages[sIdx], camFeels[sIdx], t, -1.0, 0, camDepths[sIdx],
                            stamina, ActionContext.NEUTRAL, 1.0, 1.0, Style.KNEE_YANK);
                    CameraDelta cam = StruggleFirstPerson.computeCamera(
                            liveIdle, 1.0, false, ActionContext.NEUTRAL, Style.KNEE_YANK);
                    check(Math.abs(cam.pitchDeg()) <= 0.35F + 1.0e-5F,
                            "idle camera pitch <= 0.35 deg at t=" + t + " stage=" + camStages[sIdx]
                                    + " act=" + activeAct + ": " + cam.pitchDeg());
                    check(Math.abs(cam.rollDeg()) <= 0.35F + 1.0e-5F,
                            "idle camera roll <= 0.35 deg at t=" + t + " stage=" + camStages[sIdx]
                                    + " act=" + activeAct + ": " + cam.rollDeg());
                }
            }
        }
        for (IdleAct act : allActs) {
            check(seenIdleActs[act.ordinal()],
                    "idle camera sweep covered all 10 IdleAct vignettes (missing " + act + ")");
        }
    }

    private static BodyPose scalePose(BodyPose p, double scale) {
        return new BodyPose(
                p.stage(), p.weight() * scale, p.pulse(),
                p.headPitch() * scale, p.headYaw() * scale, p.headRoll() * scale,
                p.bodyPitch() * scale, p.bodyYaw() * scale, p.bodyRoll() * scale, p.bodyBobY() * scale,
                p.rightArmPitch() * scale, p.rightArmYaw() * scale, p.rightArmRoll() * scale,
                p.leftArmPitch() * scale, p.leftArmYaw() * scale, p.leftArmRoll() * scale,
                p.rightLegPitch() * scale, p.rightLegRoll() * scale,
                p.leftLegPitch() * scale, p.leftLegRoll() * scale,
                p.cameraPitch() * scale, p.cameraRoll() * scale
        );
    }

    private static double handDistance(HandTransform a, HandTransform b) {
        double dTrans = Math.hypot(a.shiftX() - b.shiftX(),
                Math.hypot(a.liftY() - b.liftY(), a.pullZ() - b.pullZ()));
        double dRot = Math.hypot(a.pitchDeg() - b.pitchDeg(),
                Math.hypot(a.yawDeg() - b.yawDeg(), a.rollDeg() - b.rollDeg())) * 0.01;
        return Math.hypot(dTrans, dRot);
    }

    private static BodyPose mirrorPose(BodyPose p) {
        return new BodyPose(
                p.stage(), p.weight(), p.pulse(),
                p.headPitch(), -p.headYaw(), -p.headRoll(),
                p.bodyPitch(), -p.bodyYaw(), -p.bodyRoll(), p.bodyBobY(),
                p.leftArmPitch(), -p.leftArmYaw(), -p.leftArmRoll(),
                p.rightArmPitch(), -p.rightArmYaw(), -p.rightArmRoll(),
                p.leftLegPitch(), -p.leftLegRoll(),
                p.rightLegPitch(), -p.rightLegRoll(),
                p.cameraPitch(), -p.cameraRoll()
        );
    }

    private static void assertHandWithinBounds(HandTransform h, String label) {
        check(Double.isFinite(h.shiftX()) && Math.abs(h.shiftX()) <= 0.14 + 1.0e-9, label + " shiftX bounded");
        check(Double.isFinite(h.liftY()) && h.liftY() >= -0.08 - 1.0e-9 && h.liftY() <= 0.14 + 1.0e-9,
                label + " liftY bounded");
        check(Double.isFinite(h.pullZ()) && h.pullZ() >= -0.14 - 1.0e-9 && h.pullZ() <= 0.06 + 1.0e-9,
                label + " pullZ bounded");
        check(Float.isFinite(h.pitchDeg()) && Math.abs(h.pitchDeg()) <= 22.0F + 1.0e-4F, label + " pitchDeg bounded");
        check(Float.isFinite(h.yawDeg()) && Math.abs(h.yawDeg()) <= 18.0F + 1.0e-4F, label + " yawDeg bounded");
        check(Float.isFinite(h.rollDeg()) && Math.abs(h.rollDeg()) <= 18.0F + 1.0e-4F, label + " rollDeg bounded");
    }

    private static void checkScaled(HandTransform actual, HandTransform full, double scale, String label) {
        checkNear(actual.shiftX(), full.shiftX() * scale, 1.0e-6, label + " (shiftX)");
        checkNear(actual.liftY(), full.liftY() * scale, 1.0e-6, label + " (liftY)");
        checkNear(actual.pullZ(), full.pullZ() * scale, 1.0e-6, label + " (pullZ)");
        checkNear(actual.pitchDeg(), full.pitchDeg() * scale, 1.0e-4, label + " (pitchDeg)");
        checkNear(actual.yawDeg(), full.yawDeg() * scale, 1.0e-4, label + " (yawDeg)");
        checkNear(actual.rollDeg(), full.rollDeg() * scale, 1.0e-4, label + " (rollDeg)");
    }

    private static BodyPose withWeight(BodyPose base, double weight) {
        return new BodyPose(
                base.stage(), weight, base.pulse(),
                base.headPitch(), base.headYaw(), base.headRoll(),
                base.bodyPitch(), base.bodyYaw(), base.bodyRoll(), base.bodyBobY(),
                base.rightArmPitch(), base.rightArmYaw(), base.rightArmRoll(),
                base.leftArmPitch(), base.leftArmYaw(), base.leftArmRoll(),
                base.rightLegPitch(), base.rightLegRoll(),
                base.leftLegPitch(), base.leftLegRoll(),
                base.cameraPitch(), base.cameraRoll()
        );
    }

    private static BodyPose pose(
            Stage stage, double weight, double pulse,
            double headPitch, double headYaw, double headRoll,
            double bodyPitch, double bodyYaw, double bodyRoll, double bodyBobY,
            double rightArmPitch, double rightArmYaw, double rightArmRoll,
            double leftArmPitch, double leftArmYaw, double leftArmRoll,
            double cameraPitch, double cameraRoll
    ) {
        return new BodyPose(
                stage, weight, pulse,
                headPitch, headYaw, headRoll,
                bodyPitch, bodyYaw, bodyRoll, bodyBobY,
                rightArmPitch, rightArmYaw, rightArmRoll,
                leftArmPitch, leftArmYaw, leftArmRoll,
                0.0, 0.0, 0.0, 0.0,
                cameraPitch, cameraRoll
        );
    }

    private static void checkNear(double actual, double expected, double eps, String message) {
        check(Math.abs(actual - expected) <= eps, message + " (actual=" + actual + ", expected=" + expected + ")");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
        checks++;
    }
}
