package com.mfqm.morefunquicksandmod.client;

public final class StrugglePoseTest {
    private static int checks;
    private static void require(boolean condition,String reason) { checks++; if(!condition)throw new AssertionError(reason); }
    public static void main(String[] args) {
        require(StrugglePose.sample(-1,.1,0).amplitude()==0,"negative time is inactive");
        require(StrugglePose.sample(12,.1,0).amplitude()==0,"completed action is inactive");
        require(StrugglePose.sample(Double.NaN,1,0).amplitude()==0,"invalid time is inactive");
        var shallow=StrugglePose.sample(6,.1,0);
        require(shallow.rightLeg()<-.8 && shallow.leftLeg()==0,"shallow action pulls one foot up");
        var other=StrugglePose.sample(6,.1,1);
        require(other.leftLeg()==shallow.rightLeg() && other.rightLeg()==0,"alternating foot mirrors action");
        var deep=StrugglePose.sample(6,1.5,0);
        require(Math.abs(deep.bodyYaw())>.2 && deep.armPitch()<-.8,"deep action twists and braces");
        require(Math.abs(deep.rightLeg())<Math.abs(shallow.rightLeg()),"deep action reduces foot lift");
        for(int i=0;i<=120;i++) {
            var pose=StrugglePose.sample(i/10.,.5,0);
            require(Double.isFinite(pose.cameraPitch()) && Math.abs(pose.cameraPitch())<=.45,"camera remains subtle and finite");
            var right=StrugglePose.foot(pose,0,0,.6);
            var left=StrugglePose.foot(pose,1,0,.6);
            require(right.y()>=.05 && right.y()<.45 && left.y()>=.05,"foot endpoints stay below shins");
            var rotated=StrugglePose.foot(pose,0,90,.6);
            require(Math.abs(Math.hypot(right.x(),right.z())-Math.hypot(rotated.x(),rotated.z()))<1e-9,"yaw preserves endpoint radius");
        }
        var idle=StrugglePose.sample(0,0,0);
        require(idle.amplitude()==0,"initial action has no sudden jump");
        require(StrugglePose.foot(idle,0,0,.6).x()<0,"yaw zero right foot matches vanilla model coordinates");
        require(StrugglePose.sample(11.99,1,1).amplitude()<.01,"end smoothly fades");
        require(StrugglePose.width("mud",2) > StrugglePose.width("glue",2),"mud strings are thicker");
        require(StrugglePose.width("glue",2) < StrugglePose.width("glue",.2),"stretched strings narrow");
        var walk=StrugglePose.walking(0,.2);
        require(walk.rightLeg()>0 && walk.leftLeg()<0,"vanilla walking foot alternation");
        require(StrugglePose.foot(walk,0,0,.6).z()<0 && StrugglePose.foot(walk,1,0,.6).z()>0,"strings follow walking foot movement");
        require(StrugglePose.walking(Double.NaN,1).rightLeg()==0,"invalid walking input is inert");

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
        var boardYank = StrugglePose.evaluate(StrugglePose.Stage.STICKY_BOARD, 10, 6, 0, 0.08, 1.0, 0.0, 1.0);
        require(boardYank.rightLegPitch() < -0.8 && boardYank.leftLegPitch() > 0.0, "sticky board struggle yanks one foot up");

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

        var webIdle = StrugglePose.evaluate(StrugglePose.Stage.WEB, 10, -1, 0, 0.4, 1.0, 0.0, 1.0);
        require(webIdle.rightArmYaw() > 0.2 && webIdle.leftArmYaw() < -0.2, "dense web binds arms inward");

        require(StrugglePose.evaluate(StrugglePose.Stage.NONE, 10, 5, 0, 0, 1, 0, 1).weight() == 0, "NONE stage is zero");
        require(StrugglePose.evaluate(StrugglePose.Stage.WAIST, 10, 5, 0, 0.5, 1, 0, 0).weight() == 0, "zero blend is zero");

        System.out.println("STRUGGLE_POSE_TESTS_PASSED checks="+checks);
    }
}
