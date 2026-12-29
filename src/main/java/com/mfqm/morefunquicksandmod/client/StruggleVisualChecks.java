package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.DrownedModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Drowned;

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
            // Prime vanilla's arm switch before the first custom action, as happens on a live client.
            player.setupAnim(actor,0,0,0,0,0);
            coating.setupAnim(actor,0,0,0,0,0);
            for(double depth:new double[]{.1,1.5})for(int side=0;side<2;side++) {
                var frame=StrugglePose.sample(6,depth,side);
                StruggleClient.setModelPose(player,actor,frame);
                player.setupAnim(actor,0,0,0,0,0);
                StruggleClient.setModelPose(coating,actor,frame);
                coating.setupAnim(actor,0,0,0,0,0);
                require(Math.abs(player.rightLeg.xRot-frame.rightLeg())<1e-5,"deferred right leg action");
                require(Math.abs(player.leftLeg.xRot-frame.leftLeg())<1e-5,"deferred left leg action");
                require(Math.abs(player.body.yRot-frame.bodyYaw())<1e-5,"deep body twist");
                require(Math.abs(player.rightLeg.xRot-coating.rightLeg.xRot)<1e-6,"coating right leg alignment");
                require(Math.abs(player.leftArm.xRot-coating.leftArm.xRot)<1e-6,"coating arm alignment");
                require(Math.abs(player.rightPants.xRot-player.rightLeg.xRot)<1e-6,"native outer layer uses the same pose");
                player.setupAnim(actor,0,0,0,0,0);coating.setupAnim(actor,0,0,0,0,0);
                require(Math.abs(player.rightLeg.xRot)<1e-6 && Math.abs(coating.rightLeg.xRot)<1e-6,"finished action resets reused model");
                cases++;
            }
            boolean sawNonZeroRoll=false;
            for(var stage:new StrugglePose.Stage[]{StrugglePose.Stage.STICKY_BOARD,StrugglePose.Stage.WAIST,StrugglePose.Stage.SUBMERGED,StrugglePose.Stage.WEB}) {
                double depthForStage=switch(stage) {
                    case STICKY_BOARD->0.08;
                    case WAIST->0.6;
                    case SUBMERGED->1.6;
                    case WEB->0.7;
                    default->0.2;
                };
                var bodyPose=StrugglePose.evaluate(stage,StrugglePose.MaterialFeel.GRANULAR,12.0,4.0,0,depthForStage,1.0,0.4,1.0,1.0);
                StruggleClient.setModelPose(player,actor,bodyPose);
                player.setupAnim(actor,0,0,0,0,0);
                StruggleClient.setModelPose(coating,actor,bodyPose);
                coating.setupAnim(actor,0,0,0,0,0);
                require(Math.abs(player.body.yRot-bodyPose.bodyYaw())<1e-5,stage+" body yaw matches BodyPose");
                require(Math.abs(player.rightArm.xRot-bodyPose.rightArmPitch())<1e-5,stage+" right arm pitch matches BodyPose");
                require(Math.abs(player.rightArm.yRot-bodyPose.rightArmYaw())<1e-5,stage+" right arm yaw matches BodyPose");
                require(Math.abs(player.rightArm.zRot-bodyPose.rightArmRoll())<1e-5,stage+" right arm roll matches BodyPose");
                require(Math.abs(player.rightLeg.xRot-bodyPose.rightLegPitch())<1e-5,stage+" right leg pitch matches BodyPose");
                require(Math.abs(player.rightLeg.zRot-bodyPose.rightLegRoll())<1e-5,stage+" right leg roll matches BodyPose");
                require(Math.abs(player.leftLeg.xRot-bodyPose.leftLegPitch())<1e-5,stage+" left leg pitch matches BodyPose");
                require(Math.abs(player.body.yRot-coating.body.yRot)<1e-6,stage+" coating body yaw parity");
                require(Math.abs(player.rightArm.xRot-coating.rightArm.xRot)<1e-6,stage+" coating right arm pitch parity");
                require(Math.abs(player.rightArm.yRot-coating.rightArm.yRot)<1e-6,stage+" coating right arm yaw parity");
                require(Math.abs(player.rightArm.zRot-coating.rightArm.zRot)<1e-6,stage+" coating right arm roll parity");
                require(Math.abs(player.rightLeg.xRot-coating.rightLeg.xRot)<1e-6,stage+" coating right leg pitch parity");
                require(Math.abs(player.rightLeg.zRot-coating.rightLeg.zRot)<1e-6,stage+" coating right leg roll parity");
                require(Math.abs(player.leftLeg.xRot-coating.leftLeg.xRot)<1e-6,stage+" coating left leg pitch parity");
                requireSynced(player.hat,player.head,stage+" hat");
                requireSynced(player.jacket,player.body,stage+" jacket");
                requireSynced(player.rightSleeve,player.rightArm,stage+" rightSleeve");
                requireSynced(player.leftSleeve,player.leftArm,stage+" leftSleeve");
                requireSynced(player.rightPants,player.rightLeg,stage+" rightPants");
                requireSynced(player.leftPants,player.leftLeg,stage+" leftPants");
                float expectedRightLegY=12.0F-(float)Math.min(3.2,Math.max(0.0,bodyPose.rightLegLift()*3.2));
                require(Math.abs(player.rightLeg.y-expectedRightLegY)<1e-5 && player.rightLeg.y<11.0F,
                        stage+" active pulling leg lifts vertically upward: y="+player.rightLeg.y+" expected="+expectedRightLegY);
                require(player.leftLeg.y==12.0F,stage+" bracing leg stays planted without bodyBobY displacement: y="+player.leftLeg.y);
                if(Math.abs(player.head.zRot)>1e-3 && Math.abs(player.body.zRot)>1e-3)sawNonZeroRoll=true;
                player.setupAnim(actor,0,0,0,0,0);
                coating.setupAnim(actor,0,0,0,0,0);
                require(player.rightLeg.y==12.0F && player.leftLeg.y==12.0F,stage+" resets leg vertical lift after struggle");
                require(Math.abs(player.head.zRot)<1e-6,stage+" clears player head zRot after struggle");
                require(Math.abs(player.hat.zRot)<1e-6,stage+" clears player hat zRot after struggle");
                require(Math.abs(player.body.zRot)<1e-6,stage+" clears player body zRot after struggle");
                require(Math.abs(player.jacket.zRot)<1e-6,stage+" clears player jacket zRot after struggle");
                require(Math.abs(coating.head.zRot)<1e-6,stage+" clears coating head zRot after struggle");
                require(Math.abs(coating.body.zRot)<1e-6,stage+" clears coating body zRot after struggle");
                cases++;
            }
            require(sawNonZeroRoll,"multi-stage BodyPose applied non-zero head and body roll prior to reset check");
            cases++;
        }
        var tether=ModEntities.ADHESIVE_TETHER.get().create(game.level);
        var renderer=(AdhesiveTetherRenderer)game.getEntityRenderDispatcher().getRenderer(tether);
        var sampler=renderer.feet();
        for(boolean slim:new boolean[]{false,true})for(int side=0;side<2;side++) {
            var actor=new RemotePlayer(game.level,new GameProfile(UUID.randomUUID(),"CrouchCheck"));
            var state=QuicksandPhysics.state(actor);
            state.struggleAnimationTick=game.level.getGameTime()-6;state.depth=.1;state.struggleSide=side;
            var before=sampler.avatar(actor,side,0,slim);
            actor.setPose(Pose.CROUCHING);
            var crouched=sampler.avatar(actor,side,0,slim);
            require(crouched.ankle().z-before.ankle().z<-.23,"crouch includes actual leg local Z offset");
            require(Math.abs(crouched.ankle().y-before.ankle().y+.125+.2*.9375/16)<1e-5,"crouch includes renderer translation");
            require(Math.abs(crouched.ankle().distanceTo(crouched.shin())-before.ankle().distanceTo(before.shin()))<1e-5,"crouch bounding box does not shorten the leg");
            cases++;
        }
        for(boolean slim:new boolean[]{false,true})for(int side=0;side<2;side++) {
            var actor=new RemotePlayer(game.level,new GameProfile(UUID.randomUUID(),"TrappedCrouchCheck"));
            var state=QuicksandPhysics.state(actor);
            state.material="sticky_board";state.depth=.08;state.adhesiveConnections=1;state.contactTicks=12;
            state.struggleAnimationTick=game.level.getGameTime()-6;state.struggleSide=side;
            var before=sampler.avatar(actor,side,0,slim);
            actor.setPose(Pose.CROUCHING);
            var crouched=sampler.avatar(actor,side,0,slim);
            finite(before,"trapped standing slim="+slim+" side="+side);
            finite(crouched,"trapped crouching slim="+slim+" side="+side);
            require(crouched.ankle().z-before.ankle().z<-.23,"trapped crouch includes actual leg local Z offset");
            require(Math.abs(crouched.ankle().y-before.ankle().y+.125+.2*.9375/16.)<1e-5,"trapped crouch includes renderer translation without leg bob");
            require(Math.abs(crouched.ankle().distanceTo(crouched.shin())-before.ankle().distanceTo(before.shin()))<1e-5,"trapped crouch bounding box does not shorten the leg");
            cases++;
        }
        for(int side=0;side<2;side++) {
            var zombie=EntityType.ZOMBIE.create(game.level);
            require(zombie!=null,"client can create zombie");
            var state=QuicksandPhysics.state(zombie);
            state.material="sticky_board";state.depth=.08;state.adhesiveConnections=1;state.contactTicks=12;
            state.struggleAnimationTick=game.level.getGameTime()-4;state.struggleSide=side;
            var foot=AdhesiveFeetSampler.approximate(zombie,side,0.0F);
            finite(foot,"trapped humanoid mob approximate");
            require(foot.ankle().y>.08,"trapped humanoid mob active leg ankle lifts above rest y="+foot.ankle().y);
            cases++;
        }
        {
            var mobZombie=EntityType.ZOMBIE.create(game.level);
            var mobDrowned=EntityType.DROWNED.create(game.level);
            var mobStray=EntityType.STRAY.create(game.level);
            var mobCreeper=EntityType.CREEPER.create(game.level);
            var mobEnderman=EntityType.ENDERMAN.create(game.level);
            require(mobZombie!=null && mobDrowned!=null && mobStray!=null && mobCreeper!=null && mobEnderman!=null,
                    "client can create mob pose discrimination entities");
            require(StruggleClient.supportsMobPose(mobZombie),"zombie supports humanoid mob pose");
            require(StruggleClient.supportsMobPose(mobDrowned),"drowned supports humanoid mob pose");
            require(StruggleClient.supportsMobPose(mobStray),"stray supports humanoid mob pose");
            require(!StruggleClient.supportsMobPose(mobCreeper),"creeper does not use humanoid mob pose");
            require(!StruggleClient.supportsMobPose(mobEnderman),"enderman excluded from humanoid mob pose");
            var creeperState=QuicksandPhysics.state(mobCreeper);
            creeperState.material="sticky_board";creeperState.depth=.08;creeperState.adhesiveConnections=1;creeperState.contactTicks=12;
            creeperState.struggleAnimationTick=game.level.getGameTime()-4;creeperState.struggleSide=0;
            var creeperFoot=AdhesiveFeetSampler.approximate(mobCreeper,0,0.0F);
            finite(creeperFoot,"non-humanoid creeper approximate");
            require(Math.abs(creeperFoot.ankle().y-.045)<1e-5,"non-humanoid creeper stays planted at rest y="+creeperFoot.ankle().y);
            cases++;

            var drownedState=QuicksandPhysics.state(mobDrowned);
            drownedState.material="sticky_board";drownedState.depth=.08;drownedState.adhesiveConnections=1;drownedState.contactTicks=12;
            drownedState.struggleAnimationTick=game.level.getGameTime()-4;drownedState.struggleSide=0;
            var parentModel=new DrownedModel<Drowned>(game.getEntityModels().bakeLayer(ModelLayers.DROWNED));
            var layerModel=new DrownedModel<Drowned>(game.getEntityModels().bakeLayer(ModelLayers.DROWNED_OUTER_LAYER));
            parentModel.setupAnim(mobDrowned,0,0,0,0,0);
            layerModel.setupAnim(mobDrowned,0,0,0,0,0);
            StruggleClient.captureMob(mobDrowned,parentModel,0.0F);
            parentModel.setupAnim(mobDrowned,0,0,0,0,0);
            require(StruggleClient.applyMobPose(parentModel,mobDrowned),"drowned parent applies mob struggle pose");
            require(Math.abs(parentModel.head.zRot)>1e-3 && Math.abs(parentModel.body.zRot)>1e-3,
                    "drowned parent has non-zero head and body zRot before outer-layer sync");
            layerModel.setupAnim(mobDrowned,0,0,0,0,0);
            StruggleClient.syncMobOuterLayer(parentModel,layerModel,mobDrowned);
            require(layerModel.rightArm.xRot==parentModel.rightArm.xRot,"drowned outer layer rightArm.xRot synced");
            require(layerModel.head.zRot==parentModel.head.zRot,"drowned outer layer head.zRot synced");
            require(layerModel.body.zRot==parentModel.body.zRot,"drowned outer layer body.zRot synced");
            StruggleClient.clearModelPose(parentModel);
            parentModel.setupAnim(mobDrowned,0,0,0,0,0);
            layerModel.setupAnim(mobDrowned,0,0,0,0,0);
            require(Math.abs(parentModel.head.zRot)<1e-6 && Math.abs(parentModel.body.zRot)<1e-6,
                    "drowned parent clears dirty head/body zRot on idle frame");
            require(Math.abs(layerModel.head.zRot)<1e-6 && Math.abs(layerModel.body.zRot)<1e-6,
                    "drowned outer layer clears dirty head/body zRot on idle frame");
            cases++;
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
    private static void requireSynced(ModelPart outer,ModelPart inner,String message) {
        require(Math.abs(outer.xRot-inner.xRot)<1e-6 && Math.abs(outer.yRot-inner.yRot)<1e-6
                && Math.abs(outer.zRot-inner.zRot)<1e-6 && Math.abs(outer.y-inner.y)<1e-6,
                message+" outer layer matches inner part");
    }
    private static void require(boolean value,String message) { if(!value)throw new IllegalStateException("Struggle visual validation failed: "+message); }
    private StruggleVisualChecks() {}
}
