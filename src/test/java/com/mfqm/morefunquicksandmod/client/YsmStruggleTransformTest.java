package com.mfqm.morefunquicksandmod.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class YsmStruggleTransformTest {
    private static int checks;

    public static void main(String[] args) {
        testPivotY();
        testFromPose();
        testPlayerFacingLocalConjugation();
        testPoseStackSevenOpEquivalence();
        testPivotInvariance();
        testPreStruggleInverseAndMatrixAlignment();
        testPureQueryHelpers();
        System.out.println("YSM struggle transform checks: " + checks);
    }

    private static void testPivotY() {
        check(YsmStruggleTransform.pivotY(null, 1.0) == 0.0, "null stage uses zero pivot");
        check(YsmStruggleTransform.pivotY(StrugglePose.Stage.NONE, 1.0) == 0.0, "NONE stage uses zero pivot");
        check(YsmStruggleTransform.pivotY(StrugglePose.Stage.STICKY_BOARD, 0.08) == 0.0, "sticky board keeps feet planted");
        check(YsmStruggleTransform.pivotY(StrugglePose.Stage.STICKY_BOARD, 1.0) == 0.0, "sticky board ignores depth for pivot");
        check(YsmStruggleTransform.pivotY(StrugglePose.Stage.SHALLOW, 0.30) == 0.0, "shallow stage keeps feet planted");
        check(YsmStruggleTransform.pivotY(StrugglePose.Stage.SHALLOW, 0.80) == 0.0, "shallow stage ignores depth for pivot");

        for (StrugglePose.Stage deep : new StrugglePose.Stage[]{
                StrugglePose.Stage.WAIST,
                StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED,
                StrugglePose.Stage.WEB
        }) {
            checkNear(YsmStruggleTransform.pivotY(deep, 0.5), 0.325, 1.0e-9, deep + " depth 0.5 pivot");
            checkNear(YsmStruggleTransform.pivotY(deep, 1.0), 0.65, 1.0e-9, deep + " depth 1.0 pivot");
            checkNear(YsmStruggleTransform.pivotY(deep, 1.5), 0.85, 1.0e-9, deep + " depth 1.5 clamped at 0.85");
            checkNear(YsmStruggleTransform.pivotY(deep, 5.0), 0.85, 1.0e-9, deep + " huge depth clamped at 0.85");
            check(YsmStruggleTransform.pivotY(deep, -0.5) == 0.0, deep + " negative depth clamped to 0");
            check(YsmStruggleTransform.pivotY(deep, Double.NaN) == 0.0, deep + " NaN depth falls back to 0");
            check(YsmStruggleTransform.pivotY(deep, Double.POSITIVE_INFINITY) == 0.0, deep + " +Inf depth falls back to 0");
            check(YsmStruggleTransform.pivotY(deep, Double.NEGATIVE_INFINITY) == 0.0, deep + " -Inf depth falls back to 0");
        }
    }

    private static void testFromPose() {
        check(YsmStruggleTransform.fromPose(null, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "null pose -> ZERO");
        check(YsmStruggleTransform.fromPose(StrugglePose.BodyPose.ZERO, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "BodyPose.ZERO -> ZERO");
        check(new YsmStruggleTransform.Parameters(Double.NaN, Double.POSITIVE_INFINITY, 0.0, Double.NEGATIVE_INFINITY, 0.5).isZero(),
                "non-finite manual Parameters reports isZero");
        check(new YsmStruggleTransform.Parameters(0.0, 0.0, 0.0, 0.0, 0.7).isZero(),
                "zero motion with non-zero pivot reports isZero");
        checkMatrixNear(YsmStruggleTransform.localMatrix(45.0f,
                new YsmStruggleTransform.Parameters(1.0e300, 0.0, 0.0, 0.0, 0.0)),
                new Matrix4f(), 1.0e-6f, "double-to-float overflow sanitizes safely to identity");

        var tinyWeight = syntheticPose(StrugglePose.Stage.WAIST, 1.0e-4, 0.5, 0.2, 0.2, 0.2, 0.03);
        check(YsmStruggleTransform.fromPose(tinyWeight, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "weight <= 1e-4 -> ZERO");

        var nanWeight = syntheticPose(StrugglePose.Stage.WAIST, Double.NaN, 0.5, 0.2, 0.2, 0.2, 0.03);
        check(YsmStruggleTransform.fromPose(nanWeight, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "NaN weight -> ZERO");

        var infWeight = syntheticPose(StrugglePose.Stage.WAIST, Double.POSITIVE_INFINITY, 0.5, 0.2, 0.2, 0.2, 0.03);
        check(YsmStruggleTransform.fromPose(infWeight, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "+Inf weight -> ZERO");

        var noneStage = syntheticPose(StrugglePose.Stage.NONE, 1.0, 0.5, 0.2, 0.2, 0.2, 0.03);
        check(YsmStruggleTransform.fromPose(noneStage, 0.8).equals(YsmStruggleTransform.Parameters.ZERO), "NONE stage -> ZERO");

        // Active pulse (pulse > 0.01 -> swayBoost = 1.0)
        var pulsing = syntheticPose(StrugglePose.Stage.WAIST, 1.0, 0.6, 0.20, 0.30, 0.10, 0.04);
        var pPulsing = YsmStruggleTransform.fromPose(pulsing, 0.6);
        checkNear(pPulsing.bobY(), 0.04 * 1.25, 1.0e-9, "active bobY scaling");
        checkNear(pPulsing.yawRad(), 0.30 * 1.1, 1.0e-9, "active yaw scaling");
        checkNear(pPulsing.pitchRad(), 0.20 * 1.0, 1.0e-9, "active pitch scaling");
        checkNear(pPulsing.rollRad(), 0.10 * 1.15 * 1.0, 1.0e-9, "active roll scaling (swayBoost=1.0)");
        checkNear(pPulsing.pivotY(), 0.6 * 0.65, 1.0e-9, "active waist pivotY");

        // Idle trapped sway (pulse <= 0.01 -> swayBoost = 1.35)
        var idle = syntheticPose(StrugglePose.Stage.SHALLOW, 1.0, 0.0, 0.10, 0.10, 0.10, 0.01);
        var pIdle = YsmStruggleTransform.fromPose(idle, 0.25);
        checkNear(pIdle.rollRad(), 0.10 * 1.15 * 1.35, 1.0e-9, "idle roll scaling (swayBoost=1.35)");
        check(pIdle.pivotY() == 0.0, "shallow idle keeps pivotY = 0");

        // Saturation clamps
        var hugePos = syntheticPose(StrugglePose.Stage.SUBMERGED, 1.0, 0.5, 5.0, 5.0, 5.0, 5.0);
        var pHugePos = YsmStruggleTransform.fromPose(hugePos, 2.0);
        checkNear(pHugePos.bobY(), 0.08, 1.0e-9, "bobY max clamp");
        checkNear(pHugePos.yawRad(), 0.55, 1.0e-9, "yaw max clamp");
        checkNear(pHugePos.pitchRad(), 0.45, 1.0e-9, "pitch max clamp");
        checkNear(pHugePos.rollRad(), 0.38, 1.0e-9, "roll max clamp");
        checkNear(pHugePos.pivotY(), 0.85, 1.0e-9, "pivotY max clamp");

        var hugeNeg = syntheticPose(StrugglePose.Stage.CHEST, 1.0, 0.0, -5.0, -5.0, -5.0, -5.0);
        var pHugeNeg = YsmStruggleTransform.fromPose(hugeNeg, 1.0);
        checkNear(pHugeNeg.bobY(), -0.06, 1.0e-9, "bobY min clamp");
        checkNear(pHugeNeg.yawRad(), -0.55, 1.0e-9, "yaw min clamp");
        checkNear(pHugeNeg.pitchRad(), -0.45, 1.0e-9, "pitch min clamp");
        checkNear(pHugeNeg.rollRad(), -0.38, 1.0e-9, "roll min clamp");

        // Non-finite fields sanitize cleanly
        var nonFinite = syntheticPose(StrugglePose.Stage.CHEST, 1.0, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN, Double.POSITIVE_INFINITY);
        var pSanitized = YsmStruggleTransform.fromPose(nonFinite, Double.NaN);
        check(pSanitized.equals(YsmStruggleTransform.Parameters.ZERO), "all non-finite pose fields sanitize to 0");

        // Real StrugglePose integration sweep across all active stages
        StrugglePose.Stage[] stages = {
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW,
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST,
                StrugglePose.Stage.SUBMERGED, StrugglePose.Stage.WEB
        };
        double[] depths = {0.08, 0.25, 0.55, 1.05, 1.55, 0.60};
        for (int i = 0; i < stages.length; i++) {
            var pose = StrugglePose.evaluate(stages[i], StrugglePose.MaterialFeel.VISCOUS,
                    15.0, 5.0, i & 1, depths[i], 1.0, 0.5, 1.0, 1.0);
            var params = YsmStruggleTransform.fromPose(pose, depths[i]);
            check(Double.isFinite(params.bobY()) && Double.isFinite(params.yawRad())
                    && Double.isFinite(params.pitchRad()) && Double.isFinite(params.rollRad())
                    && Double.isFinite(params.pivotY()), stages[i] + " produces finite parameters");
            if (stages[i] == StrugglePose.Stage.STICKY_BOARD || stages[i] == StrugglePose.Stage.SHALLOW) {
                check(params.pivotY() == 0.0, stages[i] + " keeps feet pivot at 0");
            } else {
                check(params.pivotY() > 0.0 && params.pivotY() <= 0.85, stages[i] + " elevates pivot");
            }
        }
    }

    private static void testPlayerFacingLocalConjugation() {
        float pitch = 0.30f;
        float roll = 0.25f;
        float yaw = 0.40f;
        double pivotY = 0.45;
        float[] angles = {0.0f, 90.0f, 180.0f, 270.0f, 45.0f, 135.0f, -90.0f, 360.0f, 450.0f};

        for (float bodyRotDeg : angles) {
            double rad = Math.toRadians(bodyRotDeg);
            float facingX = (float) -Math.sin(rad);
            float facingZ = (float) Math.cos(rad);
            // Minecraft world right vector when facing (-sin, 0, +cos) with up (0, +1, 0): (-cos, 0, -sin).
            float rightX = (float) -Math.cos(rad);
            float rightZ = (float) -Math.sin(rad);

            // 1. Positive forward pitch ALWAYS leans toward player's facing direction (-sin(bodyRot), 0, +cos(bodyRot)).
            var pitchParams = new YsmStruggleTransform.Parameters(0.0, 0.0, pitch, 0.0, pivotY);
            Matrix4f pitchMat = YsmStruggleTransform.localMatrix(bodyRotDeg, pitchParams);
            Vector3f head = new Vector3f(0.0f, (float) pivotY + 1.0f, 0.0f);
            pitchMat.transformPosition(head);
            float expectedHorizontal = (float) Math.sin(pitch);
            checkNear(head.x, facingX * expectedHorizontal, 1.0e-5, "pitch leans along facing X at " + bodyRotDeg + " deg");
            checkNear(head.z, facingZ * expectedHorizontal, 1.0e-5, "pitch leans along facing Z at " + bodyRotDeg + " deg");
            checkNear(head.y, (float) (pivotY + Math.cos(pitch)), 1.0e-5, "pitch head Y at " + bodyRotDeg + " deg");

            // Confirm nose point along player's facing vector drops strictly in the sagittal plane (zero lateral drift).
            Vector3f nose = new Vector3f(facingX * 0.4f, (float) pivotY, facingZ * 0.4f);
            pitchMat.transformPosition(nose);
            float lateralDrift = nose.x * rightX + nose.z * rightZ;
            check(nose.y < pivotY - 0.1, "forward pitch lowers player nose at " + bodyRotDeg + " deg");
            checkNear(lateralDrift, 0.0, 1.0e-5, "forward pitch stays in sagittal plane at " + bodyRotDeg + " deg");

            // 2. Positive roll ALWAYS leans toward player's right vector (-cos(bodyRot), 0, -sin(bodyRot)).
            var rollParams = new YsmStruggleTransform.Parameters(0.0, 0.0, 0.0, roll, pivotY);
            Matrix4f rollMat = YsmStruggleTransform.localMatrix(bodyRotDeg, rollParams);
            Vector3f headRoll = new Vector3f(0.0f, (float) pivotY + 1.0f, 0.0f);
            rollMat.transformPosition(headRoll);
            float expectedRollShift = (float) Math.sin(roll);
            checkNear(headRoll.x, rightX * expectedRollShift, 1.0e-5, "roll leans along right X at " + bodyRotDeg + " deg");
            checkNear(headRoll.z, rightZ * expectedRollShift, 1.0e-5, "roll leans along right Z at " + bodyRotDeg + " deg");
            checkNear(headRoll.y, (float) (pivotY + Math.cos(roll)), 1.0e-5, "roll head Y at " + bodyRotDeg + " deg");

            // 3. Pure yaw rotates player facing vector identically around vertical +Y axis.
            var yawParams = new YsmStruggleTransform.Parameters(0.0, yaw, 0.0, 0.0, pivotY);
            Matrix4f yawMat = YsmStruggleTransform.localMatrix(bodyRotDeg, yawParams);
            Vector3f forward = new Vector3f(facingX, 0.0f, facingZ);
            yawMat.transformDirection(forward);
            double rotatedRad = rad - yaw;
            checkNear(forward.x, -Math.sin(rotatedRad), 1.0e-5, "yaw rotated facing X at " + bodyRotDeg + " deg");
            checkNear(forward.z, Math.cos(rotatedRad), 1.0e-5, "yaw rotated facing Z at " + bodyRotDeg + " deg");

            // 4. Combined rigid-body invariants (det == +1, preserves distance).
            var combined = new YsmStruggleTransform.Parameters(0.04, yaw, pitch, -roll, pivotY);
            Matrix4f mat = YsmStruggleTransform.localMatrix(bodyRotDeg, combined);
            checkNear(mat.determinant(), 1.0, 1.0e-5, "rigid transform determinant +1 at " + bodyRotDeg + " deg");
            Vector3f a = new Vector3f(0.3f, 0.1f, -0.2f);
            Vector3f b = new Vector3f(-0.4f, 1.7f, 0.5f);
            float origDist = a.distance(b);
            mat.transformPosition(a);
            mat.transformPosition(b);
            checkNear(a.distance(b), origDist, 1.0e-5, "rigid transform preserves distance at " + bodyRotDeg + " deg");
        }

        // Explicit cardinal regression proof: facing West (90 deg) leans West (-X), NEVER world South (+Z)!
        Matrix4f westPitch = YsmStruggleTransform.localMatrix(90.0f,
                new YsmStruggleTransform.Parameters(0.0, 0.0, 0.35, 0.0, 0.0));
        Vector3f westHead = westPitch.transformPosition(new Vector3f(0.0f, 1.6f, 0.0f));
        check(westHead.x < -0.5f && Math.abs(westHead.z) < 1.0e-5f,
                "90 deg facing West pitches strictly toward West (-X), never world South (+Z)");

        Matrix4f northPitch = YsmStruggleTransform.localMatrix(180.0f,
                new YsmStruggleTransform.Parameters(0.0, 0.0, 0.35, 0.0, 0.0));
        Vector3f northHead = northPitch.transformPosition(new Vector3f(0.0f, 1.6f, 0.0f));
        check(northHead.z < -0.5f && Math.abs(northHead.x) < 1.0e-5f,
                "180 deg facing North pitches strictly toward North (-Z)");

        Matrix4f eastPitch = YsmStruggleTransform.localMatrix(270.0f,
                new YsmStruggleTransform.Parameters(0.0, 0.0, 0.35, 0.0, 0.0));
        Vector3f eastHead = eastPitch.transformPosition(new Vector3f(0.0f, 1.6f, 0.0f));
        check(eastHead.x > 0.5f && Math.abs(eastHead.z) < 1.0e-5f,
                "270 deg facing East pitches strictly toward East (+X)");

        // Non-finite bodyRotDeg safely falls back to 0.0f; null/ZERO parameters yield identity.
        var sampleParams = new YsmStruggleTransform.Parameters(0.03, 0.2, 0.25, -0.15, 0.5);
        Matrix4f zeroDeg = YsmStruggleTransform.localMatrix(0.0f, sampleParams);
        checkMatrixNear(YsmStruggleTransform.localMatrix(Float.NaN, sampleParams), zeroDeg, 1.0e-6f, "NaN bodyRotDeg -> 0");
        checkMatrixNear(YsmStruggleTransform.localMatrix(Float.POSITIVE_INFINITY, sampleParams), zeroDeg, 1.0e-6f, "+Inf bodyRotDeg -> 0");
        checkMatrixNear(YsmStruggleTransform.localMatrix(Float.NEGATIVE_INFINITY, sampleParams), zeroDeg, 1.0e-6f, "-Inf bodyRotDeg -> 0");
        checkMatrixNear(YsmStruggleTransform.localMatrix(90.0f, null), new Matrix4f(), 1.0e-6f, "null params -> identity");
        checkMatrixNear(YsmStruggleTransform.localMatrix(90.0f, YsmStruggleTransform.Parameters.ZERO), new Matrix4f(), 1.0e-6f, "ZERO params -> identity");
    }

    /**
     * Proves the exact 7-operation PoseStack sequence executed in {@code YsmCompatibility.livingPre}
     * ({@code translate}, {@code Axis.YP.rotationDegrees(-bodyRot)}, {@code Axis.YP.rotation(yaw)},
     * {@code Axis.XP.rotation(pitch)}, {@code Axis.ZP.rotation(roll)}, {@code Axis.YP.rotationDegrees(bodyRot)},
     * {@code translate}) is algebraically identical to {@code M_world * localMatrix(bodyRot, params)}.
     */
    private static void testPoseStackSevenOpEquivalence() {
        float degToRad = (float) (Math.PI / 180.0);
        Matrix4f mWorld = new Matrix4f().translation(4.25f, -1.75f, 9.5f).rotateY(-0.85f).rotateX(0.32f);
        float[] bodyRots = {0.0f, 37.5f, 90.0f, 180.0f, 270.0f, -125.0f};
        YsmStruggleTransform.Parameters[] cases = {
                new YsmStruggleTransform.Parameters(0.05, 0.32, 0.24, -0.19, 0.0),
                new YsmStruggleTransform.Parameters(-0.03, -0.41, -0.28, 0.27, 0.52),
                new YsmStruggleTransform.Parameters(0.07, 0.50, 0.40, 0.35, 0.85)
        };
        for (float bodyRot : bodyRots) {
            for (YsmStruggleTransform.Parameters params : cases) {
                // Simulate Mojang PoseStack: translate(double, double, double) + mulPose(Axis.*.rotation*(...)).
                Matrix4f poseStackPose = new Matrix4f(mWorld)
                        .translate(0.0f, (float) (params.bobY() + params.pivotY()), 0.0f)
                        .rotate(new Quaternionf().rotationY(-bodyRot * degToRad))
                        .rotate(new Quaternionf().rotationY((float) params.yawRad()))
                        .rotate(new Quaternionf().rotationX((float) params.pitchRad()))
                        .rotate(new Quaternionf().rotationZ((float) params.rollRad()))
                        .rotate(new Quaternionf().rotationY(bodyRot * degToRad))
                        .translate(0.0f, (float) (-params.pivotY()), 0.0f);
                Matrix4f expected = new Matrix4f(mWorld).mul(YsmStruggleTransform.localMatrix(bodyRot, params));
                checkMatrixNear(poseStackPose, expected, 1.0e-5f,
                        "7-op PoseStack sequence equals M_world * localMatrix at bodyRot=" + bodyRot);
            }
        }
    }

    private static void testPivotInvariance() {
        float[] bodyRots = {0.0f, 53.0f, 90.0f, 180.0f, 270.0f};

        // STICKY_BOARD and SHALLOW: pivotY == 0 -> feet at (0, 0, 0) stay fixed at (0, bobY, 0).
        for (StrugglePose.Stage planted : new StrugglePose.Stage[]{
                StrugglePose.Stage.STICKY_BOARD, StrugglePose.Stage.SHALLOW
        }) {
            double pivot = YsmStruggleTransform.pivotY(planted, 0.25);
            check(pivot == 0.0, planted + " pivot must be 0");
            for (float rot : bodyRots) {
                double bobY = 0.045;
                var params = new YsmStruggleTransform.Parameters(bobY, 0.35, 0.28, -0.22, pivot);
                Matrix4f mat = YsmStruggleTransform.localMatrix(rot, params);
                Vector3f feet = mat.transformPosition(new Vector3f(0.0f, 0.0f, 0.0f));
                checkNear(feet.x, 0.0, 1.0e-6, planted + " feet X fixed at rot=" + rot);
                checkNear(feet.y, bobY, 1.0e-6, planted + " feet Y == bobY at rot=" + rot);
                checkNear(feet.z, 0.0, 1.0e-6, planted + " feet Z fixed at rot=" + rot);

                var zeroBob = new YsmStruggleTransform.Parameters(0.0, 0.35, 0.28, -0.22, pivot);
                Vector3f staticFeet = YsmStruggleTransform.localMatrix(rot, zeroBob)
                        .transformPosition(new Vector3f(0.0f, 0.0f, 0.0f));
                checkNear(staticFeet.length(), 0.0, 1.0e-6, planted + " feet strictly invariant when bobY=0");
            }
        }

        // WAIST, CHEST, SUBMERGED: pivotY > 0 -> pivot point (0, pivotY, 0) stays invariant under rotation.
        StrugglePose.Stage[] deepStages = {
                StrugglePose.Stage.WAIST, StrugglePose.Stage.CHEST, StrugglePose.Stage.SUBMERGED
        };
        double[] deepDepths = {0.60, 1.05, 1.55};
        for (int i = 0; i < deepStages.length; i++) {
            double pivot = YsmStruggleTransform.pivotY(deepStages[i], deepDepths[i]);
            check(pivot > 0.0, deepStages[i] + " pivot > 0");
            for (float rot : bodyRots) {
                var rotOnly = new YsmStruggleTransform.Parameters(0.0, -0.4, 0.32, 0.26, pivot);
                Matrix4f mat = YsmStruggleTransform.localMatrix(rot, rotOnly);
                Vector3f pivotPt = mat.transformPosition(new Vector3f(0.0f, (float) pivot, 0.0f));
                checkNear(pivotPt.x, 0.0, 1.0e-6, deepStages[i] + " pivot X invariant at rot=" + rot);
                checkNear(pivotPt.y, pivot, 1.0e-6, deepStages[i] + " pivot Y invariant at rot=" + rot);
                checkNear(pivotPt.z, 0.0, 1.0e-6, deepStages[i] + " pivot Z invariant at rot=" + rot);

                double bobY = 0.03;
                var withBob = new YsmStruggleTransform.Parameters(bobY, -0.4, 0.32, 0.26, pivot);
                Vector3f bobPivot = YsmStruggleTransform.localMatrix(rot, withBob)
                        .transformPosition(new Vector3f(0.0f, (float) pivot, 0.0f));
                checkNear(bobPivot.x, 0.0, 1.0e-6, deepStages[i] + " pivot X zero drift with bob");
                checkNear(bobPivot.y, pivot + bobY, 1.0e-6, deepStages[i] + " pivot Y shifts by bobY");
                checkNear(bobPivot.z, 0.0, 1.0e-6, deepStages[i] + " pivot Z zero drift with bob");
            }

            // Elevated pivot reduces head horizontal whip compared to pivotY = 0 for identical lean.
            Matrix4f grounded = YsmStruggleTransform.localMatrix(45.0f,
                    new YsmStruggleTransform.Parameters(0.0, 0.0, 0.35, 0.25, 0.0));
            Matrix4f elevated = YsmStruggleTransform.localMatrix(45.0f,
                    new YsmStruggleTransform.Parameters(0.0, 0.0, 0.35, 0.25, pivot));
            Vector3f headGrounded = grounded.transformPosition(new Vector3f(0.0f, 1.6f, 0.0f));
            Vector3f headElevated = elevated.transformPosition(new Vector3f(0.0f, 1.6f, 0.0f));
            double whipGrounded = Math.hypot(headGrounded.x, headGrounded.z);
            double whipElevated = Math.hypot(headElevated.x, headElevated.z);
            check(whipElevated < whipGrounded * 0.85,
                    deepStages[i] + " elevated pivot reduces head whip (" + whipElevated + " < " + whipGrounded + ")");
        }
    }

    private static void testPreStruggleInverseAndMatrixAlignment() {
        Matrix4f[] worlds = {
                new Matrix4f().translation(12.5f, -3.25f, 8.75f).rotateY(0.7f).rotateX(-0.35f),
                new Matrix4f().translation(-14.0f, 6.2f, 11.8f).rotateZ(0.15f).rotateY(-2.1f).rotateX(0.45f),
                new Matrix4f().translation(0.25f, -1.62f, -4.5f).rotateX(1.1f).rotateY(1.9f)
        };
        Matrix4f[] struggles = {
                YsmStruggleTransform.localMatrix(0.0f, new YsmStruggleTransform.Parameters(0.04, 0.25, 0.20, -0.18, 0.0)),
                YsmStruggleTransform.localMatrix(90.0f, new YsmStruggleTransform.Parameters(-0.02, -0.35, 0.30, 0.22, 0.55)),
                YsmStruggleTransform.localMatrix(225.0f, new YsmStruggleTransform.Parameters(0.05, 0.45, -0.25, 0.30, 0.85))
        };
        Matrix4f[] models = {
                new Matrix4f().rotateY((float) Math.PI).scale(0.9375f),
                new Matrix4f().translation(0.12f, 0.05f, -0.08f).rotateY(-1.2f).rotateX(0.3f).scale(0.85f),
                new Matrix4f().translation(-0.2f, 0.3f, 0.1f).rotateZ(0.4f).rotateY(2.4f).scale(1.1f)
        };

        for (int w = 0; w < worlds.length; w++) {
            Matrix4f mWorld = worlds[w];
            Matrix4f preStruggleInverse = new Matrix4f(mWorld).invert();
            for (int s = 0; s < struggles.length; s++) {
                Matrix4f mStruggle = struggles[s];
                for (int m = 0; m < models.length; m++) {
                    Matrix4f mModel = models[m];
                    Matrix4f drawPose = new Matrix4f(mWorld).mul(mStruggle).mul(mModel);

                    // Inputs must not be mutated.
                    Matrix4f invCopy = new Matrix4f(preStruggleInverse);
                    Matrix4f drawCopy = new Matrix4f(drawPose);
                    Matrix4f captured = YsmStruggleTransform.capturedModelMatrix(preStruggleInverse, drawPose);
                    checkMatrixNear(preStruggleInverse, invCopy, 0.0f, "preStruggleInverse not mutated");
                    checkMatrixNear(drawPose, drawCopy, 0.0f, "drawPose not mutated");

                    // Core algebraic identity: M_world^-1 * (M_world * S * M_model) == S * M_model
                    Matrix4f expected = new Matrix4f(mStruggle).mul(mModel);
                    checkMatrixNear(captured, expected, 1.0e-5f,
                            "capturedModelMatrix preserves S * M_model [" + w + "," + s + "," + m + "]");

                    // Guarantee 1: Tether foot endpoint tracks moving YSM shoe accurately (unlike post-struggle inverse).
                    Vector3f localFoot = new Vector3f(-0.18f, 0.08f, 0.06f);
                    Vector3f shoeInCaptured = captured.transformPosition(new Vector3f(localFoot));
                    Vector3f shoeViaDrawThenInv = preStruggleInverse.transformPosition(
                            drawPose.transformPosition(new Vector3f(localFoot)));
                    check(shoeInCaptured.distance(shoeViaDrawThenInv) < 1.0e-5f,
                            "foot tether tracks animated YSM shoe [" + w + "," + s + "," + m + "]");

                    // Contrast: a buggy post-struggle inverse cancels S and misses the animated shoe.
                    Matrix4f buggyPostInverse = new Matrix4f(mWorld).mul(mStruggle).invert();
                    Vector3f buggyFoot = new Matrix4f(buggyPostInverse).mul(drawPose)
                            .transformPosition(new Vector3f(localFoot));
                    check(buggyFoot.distance(shoeInCaptured) > 1.0e-2f,
                            "pre-struggle inverse preserves struggle displacement lost by post-struggle inverse");

                    // Guarantee 2: After popPose() restores M_world before FILM.draw,
                    // M_world * (S * M_model) == M_world * S * M_model == drawPose (zero double-transform!).
                    Matrix4f filmDrawPose = new Matrix4f(mWorld).mul(captured);
                    checkMatrixNear(filmDrawPose, drawPose, 1.0e-5f,
                            "M_world * (S * M_model) == drawPose after popPose() [" + w + "," + s + "," + m + "]");
                }
            }
        }

        // Null-safe fallback checks
        checkMatrixNear(YsmStruggleTransform.capturedModelMatrix(null, null), new Matrix4f(), 1.0e-6f, "null/null -> identity");
        Matrix4f sample = new Matrix4f().translation(1.0f, 2.0f, 3.0f);
        checkMatrixNear(YsmStruggleTransform.capturedModelMatrix(null, sample), sample, 1.0e-6f, "null inverse -> drawPose copy");
        checkMatrixNear(YsmStruggleTransform.capturedModelMatrix(sample, null), sample, 1.0e-6f, "null drawPose -> inverse copy");
    }

    private static void testPureQueryHelpers() {
        long start = 1000L;
        // Tick-0 bug fix: elapsed == 0 MUST be active!
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.STICKY_BOARD, start, start, 20),
                "isStrugglingActive returns true at elapsed == 0 (tick-0 bug fix)");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start + 1, 20),
                "isStrugglingActive returns true at elapsed == 1");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start + 6, 20),
                "isStrugglingActive returns true mid-pulse");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start + 11, 20),
                "isStrugglingActive returns true at last fresh tick (11 < 12)");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start + 12, 20),
                "isStrugglingActive returns false at exact duration end (12 >= 12)");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start + 50, 20),
                "isStrugglingActive returns false well after duration");

        // Exhausted player (foodLevel = 0 -> stamina = 0.45 -> duration = 15.96)
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.CHEST, start, start + 15, 0),
                "exhausted struggle still active at tick 15 (< 15.96)");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.CHEST, start, start + 16, 0),
                "exhausted struggle ends by tick 16");

        // Inactive / sentinel / out-of-range guards
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.NONE, start, start, 20),
                "NONE stage is never struggling");
        check(!YsmStruggleTransform.isStrugglingActive(null, start, start, 20),
                "null stage is never struggling");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, Long.MIN_VALUE, start, 20),
                "Long.MIN_VALUE sentinel is never struggling");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, start, start - 1, 20),
                "gameTime before struggle start is not struggling");
        check(!YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, Long.MIN_VALUE + 1L, 100L, 20),
                "long subtraction overflow does not falsely activate");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.WAIST, Long.MAX_VALUE - 5L, Long.MAX_VALUE, 20),
                "near Long.MAX_VALUE exact tick delta works");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.SHALLOW, start, start, -10),
                "negative food level clamps safely");
        check(YsmStruggleTransform.isStrugglingActive(StrugglePose.Stage.SHALLOW, start, start, 99),
                "high food level clamps safely");

        // Pure strugglePulseAt evaluation (blend = 1.0, no mutable BlendState)
        double p0 = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start, 0.0f, 20, 0.6);
        double pHalf = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start, 0.5f, 20, 0.6);
        double pPeak = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start + 5, 0.0f, 20, 0.6);
        double pPeakRepeat = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start + 5, 0.0f, 20, 0.6);
        double pEnd = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start + 12, 0.0f, 20, 0.6);
        check(p0 == 0.0, "pulse starts smoothly at 0.0 on elapsed == 0");
        check(pHalf > 0.0 && pHalf < 1.0, "pulse rises immediately during tick 0 sub-frame");
        check(pPeak > 0.85 && pPeak <= 1.0, "pulse reaches strong peak mid-cycle: " + pPeak);
        check(pPeak == pPeakRepeat, "strugglePulseAt is pure and deterministic");
        check(pEnd == 0.0, "pulse returns to 0.0 after duration");

        // Fatigue reduces peak amplitude and extends duration
        double pTiredPeak = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start + 6, 0.0f, 0, 0.6);
        double pTiredLate = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.VISCOUS, start, start + 13, 0.0f, 0, 0.6);
        check(pTiredPeak > 0.0 && pTiredPeak < pPeak, "fatigue lowers struggle pulse peak");
        check(pTiredLate > 0.0, "fatigue extends struggle pulse past 12 ticks");

        // Inactive, overflow, negative depth, and out-of-range food guards on strugglePulseAt
        check(YsmStruggleTransform.strugglePulseAt(StrugglePose.Stage.NONE, StrugglePose.MaterialFeel.GRANULAR, start, start + 5, 0.5f, 20, 0.5) == 0.0,
                "NONE stage pulse is 0");
        check(YsmStruggleTransform.strugglePulseAt(null, StrugglePose.MaterialFeel.GRANULAR, start, start + 5, 0.5f, 20, 0.5) == 0.0,
                "null stage pulse is 0");
        check(YsmStruggleTransform.strugglePulseAt(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD, Long.MIN_VALUE, start, 0.5f, 20, 0.5) == 0.0,
                "Long.MIN_VALUE pulse is 0");
        check(YsmStruggleTransform.strugglePulseAt(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD, Long.MIN_VALUE + 1L, 100L, 0.5f, 20, 0.5) == 0.0,
                "long subtraction overflow pulse is 0");
        check(YsmStruggleTransform.strugglePulseAt(StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD, start, start - 2, 0.5f, 20, 0.5) == 0.0,
                "pre-start pulse is 0");

        double pNegDepth = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD, start, start + 5, 0.0f, -15, -2.0);
        double pHighFood = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.MUD, start, start + 5, 0.0f, 99, 0.5);
        check(Double.isFinite(pNegDepth) && pNegDepth > 0.0 && pNegDepth <= 1.0, "negative depth/food clamped safely");
        check(Double.isFinite(pHighFood) && pHighFood > pNegDepth && pHighFood <= 1.0, "high food clamped safely to full stamina");

        double pNanPt = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, null, start, start + 5, Float.NaN, 20, Double.NaN);
        double pInfPt = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.BOARD, start, start + 5, Float.POSITIVE_INFINITY, 20, Double.POSITIVE_INFINITY);
        double pNegInfPt = YsmStruggleTransform.strugglePulseAt(
                StrugglePose.Stage.WAIST, StrugglePose.MaterialFeel.LIQUID, start, start + 5, Float.NEGATIVE_INFINITY, 20, Double.NEGATIVE_INFINITY);
        check(Double.isFinite(pNanPt) && pNanPt > 0.0 && pNanPt <= 1.0, "NaN partialTick/depth/null feel handled cleanly");
        check(Double.isFinite(pInfPt) && pInfPt > 0.0 && pInfPt <= 1.0, "+Inf partialTick/depth handled cleanly");
        check(Double.isFinite(pNegInfPt) && pNegInfPt > 0.0 && pNegInfPt <= 1.0, "-Inf partialTick/depth handled cleanly");
    }

    private static StrugglePose.BodyPose syntheticPose(
            StrugglePose.Stage stage, double weight, double pulse,
            double bodyPitch, double bodyYaw, double bodyRoll, double bodyBobY
    ) {
        return new StrugglePose.BodyPose(
                stage, weight, pulse,
                0, 0, 0,
                bodyPitch, bodyYaw, bodyRoll, bodyBobY,
                0, 0, 0,
                0, 0, 0,
                0, 0, 0, 0,
                0, 0
        );
    }

    private static void checkMatrixNear(Matrix4f actual, Matrix4f expected, float eps, String message) {
        float[] a = new float[16];
        float[] b = new float[16];
        actual.get(a);
        expected.get(b);
        for (int i = 0; i < 16; i++) {
            if (!Float.isFinite(a[i]) || Math.abs(a[i] - b[i]) > eps) {
                throw new AssertionError(message + " (entry " + i + ": actual=" + a[i] + ", expected=" + b[i] + ")");
            }
        }
        checks++;
    }

    private static void checkNear(double actual, double expected, double eps, String message) {
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > eps) {
            throw new AssertionError(message + " (actual=" + actual + ", expected=" + expected + ")");
        }
        checks++;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
        checks++;
    }
}
