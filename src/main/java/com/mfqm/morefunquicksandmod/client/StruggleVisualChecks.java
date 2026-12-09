package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Wolf;

/** Real client/model checks, invoked only from the isolated port-checks save. */
public final class StruggleVisualChecks {
    private static final class TestCat extends Cat {
        float lie;
        TestCat(net.minecraft.world.level.Level level){super(EntityType.CAT,level);}
        @Override public float getLieDownAmount(float partialTick){return lie;}
        @Override public float getLieDownAmountTail(float partialTick){return lie;}
    }
    private static final class TestRabbit extends Rabbit {
        float jump;
        TestRabbit(net.minecraft.world.level.Level level){super(EntityType.RABBIT,level);}
        @Override public float getJumpCompletion(float partialTick){return jump;}
    }
    public static void run(Minecraft game) {
        int cases=0;
        for(boolean slim:new boolean[]{false,true}) {
            var player=new PlayerModel<AbstractClientPlayer>(game.getEntityModels().bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim);
            var coating=new LegacyCoatingModel(slim);
            var actor=new RemotePlayer(game.level,new GameProfile(UUID.randomUUID(),"StruggleVisualCheck"));
            try {
                for(double depth:new double[]{.1,1.5})for(int side=0;side<2;side++) {
                    var frame=StrugglePose.sample(6,depth,side);
                    StruggleClient.setPose(actor,frame);
                    player.rightArmPose=StruggleEnumParams.STRUGGLE;player.leftArmPose=HumanoidModel.ArmPose.EMPTY;
                    player.setupAnim(actor,0,0,0,0,0);
                    coating.rightArmPose=StruggleEnumParams.STRUGGLE;coating.leftArmPose=HumanoidModel.ArmPose.EMPTY;
                    coating.setupAnim(actor,0,0,0,0,0);
                    require(Math.abs(player.rightLeg.xRot-frame.rightLeg())<1e-5,"deferred right leg action");
                    require(Math.abs(player.leftLeg.xRot-frame.leftLeg())<1e-5,"deferred left leg action");
                    require(Math.abs(player.body.yRot-frame.bodyYaw())<1e-5,"deep body twist");
                    require(Math.abs(player.rightLeg.xRot-coating.rightLeg.xRot)<1e-6,"coating right leg alignment");
                    require(Math.abs(player.leftArm.xRot-coating.leftArm.xRot)<1e-6,"coating arm alignment");
                    player.rightArmPose=HumanoidModel.ArmPose.EMPTY;coating.rightArmPose=HumanoidModel.ArmPose.EMPTY;
                    StruggleClient.setPose(actor,StrugglePose.sample(-1,0,0));
                    player.setupAnim(actor,0,0,0,0,0);coating.setupAnim(actor,0,0,0,0,0);
                    require(Math.abs(player.rightLeg.xRot)<1e-6 && Math.abs(coating.rightLeg.xRot)<1e-6,"finished action resets reused model");
                    cases++;
                }
            } finally { StruggleClient.clearPose(actor); }
        }
        var tether=ModEntities.ADHESIVE_TETHER.get().create(game.level);
        var renderer=(AdhesiveTetherRenderer)game.getEntityRenderDispatcher().getRenderer(tether);
        var sampler=renderer.feet();
        for(boolean slim:new boolean[]{false,true})for(int side=0;side<2;side++) {
            var actor=new RemotePlayer(game.level,new GameProfile(UUID.randomUUID(),"CrouchCheck"));
            try {
                var state=QuicksandPhysics.state(actor);
                state.struggleAnimationTick=game.level.getGameTime()-6;state.depth=.1;state.struggleSide=side;
                var before=sampler.avatar(actor,side,0,slim);
                actor.setPose(Pose.CROUCHING);
                var crouched=sampler.avatar(actor,side,0,slim);
                require(crouched.ankle().z-before.ankle().z<-.23,"crouch includes actual leg local Z offset");
                require(Math.abs(crouched.ankle().y-before.ankle().y+.125+.2*.9375/16)<1e-5,"crouch includes renderer translation");
                require(Math.abs(crouched.ankle().distanceTo(crouched.shin())-before.ankle().distanceTo(before.shin()))<1e-5,"crouch bounding box does not shorten the leg");
                cases++;
            } finally { StruggleClient.clearPose(actor); }
        }
        for(String kind:new String[]{"cow","pig","sheep"})for(int side=0;side<2;side++) {
            var entity=animalEntity(game,kind,false);
            var foot=sampler.animal(kind,entity,side,1);
            require(Math.abs(foot.ankle().z-(side==0?(kind.equals("cow")?6.:5.)/16:-7./16))<1e-5,"quadruped front/back feet use model positions");
            require(Math.abs(foot.ankle().x-(side==0?-1:1)*(kind.equals("cow")?4.:3.)/16)<1e-5,"quadruped feet use actual model lateral spacing");
            require(foot.ankle().y>=0 && foot.ankle().y<.04,"stationary quadruped ankle stays at ground");
            entity.walkAnimation.setSpeed(.3F);
            var walking=sampler.animal(kind,entity,side,1);
            // Vanilla QuadrupedModel gives right_front_leg and left_hind_leg the same
            // cos(phase + PI) diagonal gait, both swinging toward +Z at phase zero.
            require(walking.ankle().z-foot.ankle().z>.05,"quadruped diagonal walking phase kind="+kind+" side="+side+" rest="+foot.ankle()+" walking="+walking.ankle());
            require(walking.ankle().y<.12,"quadruped has walking ankle lift without a virtual player struggle");
            cases++;
        }
        for(String kind:new String[]{"cow","pig","sheep","cat","wolf","rabbit","chicken"})for(int side=0;side<2;side++) {
            var adult=animalEntity(game,kind,false);var young=animalEntity(game,kind,true);
            var full=sampler.animal(kind,adult,side,1);var small=sampler.animal(kind,young,side,1);
            finite(full,kind+" adult");finite(small,kind+" baby");
            require(Math.abs(small.ankle().x)<Math.abs(full.ankle().x)*.8,kind+" baby has baked lateral scaling");
            require(small.ankle().distanceTo(small.shin())<full.ankle().distanceTo(full.shin())*.85,kind+" baby uses shorter baked leg");
            // Sampling a different age and action must not leak into the next standing frame.
            var repeated=sampler.animal(kind,adult,side,1);
            require(repeated.ankle().distanceTo(full.ankle())<1e-6,kind+" private model resets between ages");
            for(boolean baby:new boolean[]{false,true}) {
                var entity=animalEntity(game,kind,baby);var rest=sampler.animal(kind,entity,side,1);
                if(entity instanceof Wolf wolf) {
                    wolf.setInSittingPose(true);
                    require(sampler.animal(kind,entity,side,1).ankle().distanceTo(rest.ankle())>.04,"wolf sitting foot follows folded model leg");
                } else if(entity instanceof TestCat cat) {
                    cat.setInSittingPose(true);
                    require(sampler.animal(kind,entity,side,1).ankle().distanceTo(rest.ankle())>.04,"cat sitting foot follows leg translation/rotation");
                    cat.setInSittingPose(false);cat.lie=1;
                    var lying=sampler.animal(kind,entity,side,1);
                    require(lying.ankle().distanceTo(rest.ankle())>.1,"cat lying foot includes renderer roll and leg pose");
                    cat.setPos(game.player.position());
                    try {
                        game.player.setSleepingPos(game.player.blockPosition());
                        require(Math.abs(sampler.animal(kind,entity,side,1).ankle().y-lying.ankle().y-.15)<1e-5,"cat sleeping-player offset follows rolled renderer transform");
                    } finally { game.player.clearSleepingPos(); }
                } else if(entity instanceof TestRabbit rabbit) {
                    rabbit.jump=.5F;
                    require(sampler.animal(kind,entity,side,1).ankle().distanceTo(rest.ankle())>.025,"rabbit jumping includes haunch and nested hind-foot transforms");
                } else {
                    entity.walkAnimation.setSpeed(.3F);
                    require(sampler.animal(kind,entity,side,1).ankle().distanceTo(rest.ankle())>.015,kind+" baby/adult walking follows actual model");
                }
                cases++;
            }
        }
        for(var type:new EntityType<?>[]{EntityType.COW,EntityType.PIG,EntityType.SHEEP,EntityType.CAT,EntityType.WOLF,EntityType.RABBIT,EntityType.CHICKEN})for(boolean baby:new boolean[]{false,true}) {
            var entity=(AgeableMob)type.create(game.level);
            require(entity!=null,"client can create supported animal");entity.setAge(baby?-24000:0);
            if(entity instanceof Cat cat)cat.setInSittingPose(true);
            if(entity instanceof Wolf wolf)wolf.setInSittingPose(true);
            // Goes through the sampler's real pose path.
            for(int side=0;side<2;side++)finite(sampler.sample(entity,side,.5F),"real entity "+type+" baby="+baby);
            cases++;
        }
        MFQM.LOGGER.info("MFQM_STRUGGLE_VISUAL_CHECKS_COMPLETE modelCases={}",cases);
    }
    private static AgeableMob animalEntity(Minecraft game,String kind,boolean baby) {
        AgeableMob entity=switch(kind) {
            case "cow"->EntityType.COW.create(game.level);
            case "pig"->EntityType.PIG.create(game.level);
            case "sheep"->EntityType.SHEEP.create(game.level);
            case "cat"->new TestCat(game.level);
            case "wolf"->EntityType.WOLF.create(game.level);
            case "rabbit"->new TestRabbit(game.level);
            case "chicken"->EntityType.CHICKEN.create(game.level);
            default->throw new IllegalArgumentException("Unsupported adhesive animal: "+kind);
        };
        require(entity!=null,"client can create "+kind);
        entity.setAge(baby?-24000:0);
        return entity;
    }
    private static void finite(AdhesiveFeetSampler.Foot foot,String message) {
        require(Double.isFinite(foot.ankle().lengthSqr()) && Double.isFinite(foot.shin().lengthSqr()),message+" finite endpoints");
        var frame=foot.surface();
        require(frame.halfWidth()>0 && frame.halfWidth()<.6 && frame.halfDepth()>0 && frame.halfDepth()<.6,message+" wet film uses bounded native foot dimensions");
        require(Math.abs(frame.up().length()-1)<1e-5 && Math.abs(frame.right().length()-1)<1e-5 && Math.abs(frame.front().length()-1)<1e-5,message+" wet film has normalized native axes");
        require(Math.abs(frame.up().dot(frame.right()))<1e-5 && Math.abs(frame.up().dot(frame.front()))<1e-5 && Math.abs(frame.right().dot(frame.front()))<1e-5,message+" wet film follows the bone without skewing");
    }
    private static void require(boolean value,String message) { if(!value)throw new IllegalStateException("Struggle visual validation failed: "+message); }
    private StruggleVisualChecks() {}
}
