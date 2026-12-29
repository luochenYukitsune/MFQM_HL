package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.CatModel;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PigModel;
import net.minecraft.client.model.RabbitModel;
import net.minecraft.client.model.SheepModel;
import net.minecraft.client.model.WolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.ChickenRenderer;
import net.minecraft.client.renderer.entity.CowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.PigRenderer;
import net.minecraft.client.renderer.entity.RabbitRenderer;
import net.minecraft.client.renderer.entity.SheepRenderer;
import net.minecraft.client.renderer.entity.WolfRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.animal.Rabbit;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import java.util.HashMap;
import java.util.Map;

/** Owns private baked models. Sampling never changes the renderer model queued for deferred drawing. */
public final class AdhesiveFeetSampler {
    public record Foot(Vec3 ankle,Vec3 shin,WetAdhesiveStyle.Frame surface,java.util.List<CoatingVoxels.Quad> skin,Vec3 skinOffset,SkinSurfaceContact.Index skinIndex) {
        public Foot { skin=java.util.List.copyOf(skin); }
        public Foot(Vec3 ankle,Vec3 shin,WetAdhesiveStyle.Frame surface,java.util.List<CoatingVoxels.Quad> skin,Vec3 skinOffset) {
            this(ankle,shin,surface,skin,skinOffset,skin.isEmpty()?null:SkinSurfaceContact.index(skin));
        }
        public Foot(Vec3 ankle,Vec3 shin,WetAdhesiveStyle.Frame surface){this(ankle,shin,surface,java.util.List.of(),Vec3.ZERO,null);}
        public Foot(Vec3 ankle,Vec3 shin){this(ankle,shin,new WetAdhesiveStyle.Frame(vector(ankle),vector(shin.subtract(ankle).normalize()),new CoatingVoxels.Vec(1,0,0),new CoatingVoxels.Vec(0,0,1),.08,.08,shin.distanceTo(ankle)));}
        public Foot translated(Vec3 offset){return new Foot(ankle.add(offset),shin.add(offset),new WetAdhesiveStyle.Frame(surface.center().add(vector(offset)),surface.up(),surface.right(),surface.front(),surface.halfWidth(),surface.halfDepth(),surface.calfHeight()),skin,skinOffset.add(offset),skinIndex);}
    }
    private record Bounds(double minX,double maxX,double minZ,double maxZ){}
    private static final Map<ModelPart,Bounds> BOUNDS=new java.util.WeakHashMap<>();
    private final AvatarSampler wide,slim;
    private final Map<String,AnimalSampler> animatedAnimals=new HashMap<>();
    private record Frame(java.lang.ref.WeakReference<Entity> target,long tick,float partialTick,Foot right,Foot left){}
    private final Map<Integer,Frame> frames=new HashMap<>();
    public AdhesiveFeetSampler(EntityRendererProvider.Context context) {
        wide=new AvatarSampler(context,false);slim=new AvatarSampler(context,true);
        animatedAnimals.put("cat",new CatSampler(context));
        animatedAnimals.put("wolf",new WolfSampler(context));
        animatedAnimals.put("rabbit",new RabbitSampler(context));
        animatedAnimals.put("chicken",new ChickenSampler(context));
        animatedAnimals.put("cow",new CowSampler(context));
        animatedAnimals.put("pig",new PigSampler(context));
        animatedAnimals.put("sheep",new SheepSampler(context));
    }
    public Foot sample(Entity target,int side,float partialTick) {
        if (target instanceof AbstractClientPlayer player && YsmCompatibility.replaces(player, false)) {
            return YsmCompatibility.foot(player, side, partialTick);
        }
        var cameraFoot=FirstPersonCompatibility.localFeet(target,side,partialTick);if(cameraFoot!=null)return cameraFoot;
        var old=frames.get(target.getId());long tick=target.level().getGameTime();
        if(old!=null && old.target().get()==target && old.tick()==tick && old.partialTick()==partialTick)return side==0?old.right():old.left();
        if(frames.size()>128)frames.clear();
        Foot right=uncached(target,0,partialTick),left=uncached(target,1,partialTick);
        frames.put(target.getId(),new Frame(new java.lang.ref.WeakReference<>(target),tick,partialTick,right,left));
        return side==0?right:left;
    }
    private Foot uncached(Entity target,int side,float partialTick) {
        if(target instanceof AbstractClientPlayer player) {
            var sampler="slim".equals(player.getModelName())?slim:wide;
            return sampler.sample(player,side,partialTick);
        }
        if(target instanceof LivingEntity living) {
            String kind=BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
            var animated=animatedAnimals.get(kind);
            if(animated!=null)return animated.sample(living,side,partialTick);
            return approximate(living, side, partialTick);
        }
        return new Foot(new Vec3(0,.04,0),new Vec3(0,.2,0));
    }
    static Foot approximate(LivingEntity living, int side, float partialTick) {
        double yaw = Math.toRadians(Mth.rotLerp(partialTick, living.yBodyRotO, living.yBodyRot));
        double cosYaw = Math.cos(yaw);
        double sinYaw = Math.sin(yaw);
        double scale = living.getBbWidth() / 0.6;
        double lateral = (side == 0 ? -1.9 : 1.9) * 0.9375 / 16.0 * scale;
        double calf = Math.min(0.3, living.getBbHeight() * 0.25);
        if (StruggleClient.supportsProceduralPose(living)) {
            var pose = StruggleClient.bodyPose(living, partialTick);
            if (pose.weight() > 1.0e-4) {
                double legPitch = side == 0 ? pose.rightLegPitch() : pose.leftLegPitch();
                double legRoll = side == 0 ? pose.rightLegRoll() : pose.leftLegRoll();
                double legLift = side == 0 ? pose.rightLegLift() : pose.leftLegLift();
                double liftBlocks = Double.isFinite(legLift)
                        ? CompatMath.clamp(legLift * 3.2, 0.0, 3.2) * (0.9375 / 16.0) * (living.getBbHeight() / 1.8)
                        : 0.0;
                double legLength = Math.max(0.25, living.getBbHeight() * (11.5 / 16.0) * 0.9375 / 1.8);
                Matrix3f basis = new Matrix3f()
                        .setColumn(0, (float) cosYaw, 0.0F, (float) sinYaw)
                        .setColumn(1, 0.0F, -1.0F, 0.0F)
                        .setColumn(2, (float) sinYaw, 0.0F, (float) -cosYaw)
                        .rotateZ((float) legRoll)
                        .rotateX((float) legPitch);
                Vec3 hip = new Vec3(lateral * cosYaw, 0.045 + legLength + liftBlocks, lateral * sinYaw);
                Vector3f offset = basis.transform(new Vector3f(0.0F, (float) legLength, 0.0F));
                Vec3 ankle = new Vec3(hip.x + offset.x, Math.max(0.01, hip.y + offset.y), hip.z + offset.z);
                Vector3f up = basis.transform(new Vector3f(0.0F, -1.0F, 0.0F)).normalize();
                Vector3f right = basis.transform(new Vector3f(1.0F, 0.0F, 0.0F)).normalize();
                Vector3f front = basis.transform(new Vector3f(0.0F, 0.0F, -1.0F)).normalize();
                Vec3 shin = ankle.add(up.x * calf, up.y * calf, up.z * calf);
                return new Foot(ankle, shin, new WetAdhesiveStyle.Frame(vector(ankle),
                        new CoatingVoxels.Vec(up.x, up.y, up.z),
                        new CoatingVoxels.Vec(right.x, right.y, right.z),
                        new CoatingVoxels.Vec(front.x, front.y, front.z),
                        0.125 * scale, 0.125 * scale, calf));
            }
        }
        Vec3 foot = new Vec3(lateral * cosYaw, 0.045, lateral * sinYaw);
        return new Foot(foot, foot.add(0, calf, 0), new WetAdhesiveStyle.Frame(vector(foot),
                new CoatingVoxels.Vec(0, 1, 0), new CoatingVoxels.Vec(cosYaw, 0, sinYaw),
                new CoatingVoxels.Vec(-sinYaw, 0, cosYaw), 0.125 * scale, 0.125 * scale, calf));
    }
    public Foot avatar(AbstractClientPlayer player,int side,float partialTick) {
        return avatar(player,side,partialTick,"slim".equals(player.getModelName()));
    }
    public Foot avatar(AbstractClientPlayer player,int side,float partialTick,boolean isSlim) {
        if (YsmCompatibility.replaces(player, false)) return YsmCompatibility.foot(player, side, partialTick);
        return (isSlim?slim:wide).sample(player,side,partialTick);
    }
    public Foot animal(String kind,LivingEntity entity,int side,float partialTick) {
        var animated=animatedAnimals.get(kind);
        if(animated!=null)return animated.sample(entity,side,partialTick);
        throw new IllegalArgumentException("Unsupported adhesive animal: "+kind);
    }
    private static Vec3 position(PoseStack pose,double x,double y,double z) {
        var point=pose.last().pose().transformPosition(new Vector3f((float)x,(float)y,(float)z));
        return new Vec3(point.x,point.y,point.z);
    }
    private static CoatingVoxels.Vec vector(Vec3 p){return new CoatingVoxels.Vec(p.x,p.y,p.z);}
    private static Foot surface(PoseStack pose,ModelPart part,Vec3 ankle,Vec3 shin,double ankleY,double padding) {
        var box=BOUNDS.computeIfAbsent(part,key->{
            double[] extents={Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY,Double.POSITIVE_INFINITY,Double.NEGATIVE_INFINITY};
            key.visit(new PoseStack(),(matrix,path,index,cube)->{if(path.isEmpty()){extents[0]=Math.min(extents[0],cube.minX);extents[1]=Math.max(extents[1],cube.maxX);extents[2]=Math.min(extents[2],cube.minZ);extents[3]=Math.max(extents[3],cube.maxZ);}});
            return Double.isFinite(extents[0])?new Bounds(extents[0],extents[1],extents[2],extents[3]):new Bounds(-1,1,-1,1);
        });
        var zero=position(pose,0,0,0);var right=position(pose,1./16,0,0).subtract(zero);var front=position(pose,0,0,1./16).subtract(zero);
        var center=position(pose,(box.minX()+box.maxX())/32,ankleY/16,(box.minZ()+box.maxZ())/32);
        var up=position(pose,0,-1./16,0).subtract(zero).normalize();
        return new Foot(ankle,shin,new WetAdhesiveStyle.Frame(vector(center),vector(up),vector(right.normalize()),vector(front.normalize()),
                ((box.maxX()-box.minX())*.5+padding)*right.length(),((box.maxZ()-box.minZ())*.5+padding)*front.length(),shin.distanceTo(ankle)),
                transformed(pose,NativeSkinSurface.base(part)),Vec3.ZERO);
    }
    private static java.util.List<CoatingVoxels.Quad> transformed(PoseStack pose,java.util.List<NativeSkinSurface.Face> faces) {
        if(faces.isEmpty())return java.util.List.of();
        var list=new java.util.ArrayList<CoatingVoxels.Quad>(faces.size());
        var last=pose.last();var mat=last.pose();var normMat=last.normal();
        var v=new Vector3f();var n=new Vector3f();
        for(int i=0;i<faces.size();i++) {
            var q=faces.get(i).quad();
            normMat.transform(n.set((float)q.normal().x(),(float)q.normal().y(),(float)q.normal().z())).normalize();
            mat.transformPosition(v.set((float)q.a().x(),(float)q.a().y(),(float)q.a().z()));var pa=new CoatingVoxels.Vec(v.x,v.y,v.z);
            mat.transformPosition(v.set((float)q.b().x(),(float)q.b().y(),(float)q.b().z()));var pb=new CoatingVoxels.Vec(v.x,v.y,v.z);
            mat.transformPosition(v.set((float)q.c().x(),(float)q.c().y(),(float)q.c().z()));var pc=new CoatingVoxels.Vec(v.x,v.y,v.z);
            mat.transformPosition(v.set((float)q.d().x(),(float)q.d().y(),(float)q.d().z()));var pd=new CoatingVoxels.Vec(v.x,v.y,v.z);
            list.add(new CoatingVoxels.Quad(pa,pb,pc,pd,new CoatingVoxels.Vec(n.x,n.y,n.z),q.color()));
        }
        return list;
    }
    private interface AnimalSampler {
        Foot sample(LivingEntity entity,int side,float partialTick);
    }
    @FunctionalInterface private interface PoseRotator<E extends LivingEntity> {
        void setupRotations(E entity,PoseStack pose,float bob,float bodyRot,float partialTick);
    }
    @FunctionalInterface private interface PoseScaler<E extends LivingEntity> {
        void scale(E entity,PoseStack pose,float partialTick);
    }
    private static <E extends LivingEntity,M extends EntityModel<E>> PoseStack preparePose(
            E entity,M model,float partialTick,Vec3 renderOffset,float attackTime,float bob,
            PoseRotator<E> rotator,PoseScaler<E> scaler,boolean rabbit) {
        model.attackTime=attackTime;
        boolean shouldSit=entity.isPassenger() && (entity.getVehicle()!=null && entity.getVehicle().shouldRiderSit());
        model.riding=shouldSit;
        model.young=entity.isBaby();
        float bodyRot=Mth.rotLerp(partialTick,entity.yBodyRotO,entity.yBodyRot);
        float headRot=Mth.rotLerp(partialTick,entity.yHeadRotO,entity.yHeadRot);
        float netHeadYaw=headRot-bodyRot;
        if(shouldSit && entity.getVehicle() instanceof LivingEntity vehicle) {
            bodyRot=Mth.rotLerp(partialTick,vehicle.yBodyRotO,vehicle.yBodyRot);
            netHeadYaw=headRot-bodyRot;
            float clamped=Mth.wrapDegrees(netHeadYaw);
            if(clamped<-85.0F)clamped=-85.0F;
            if(clamped>=85.0F)clamped=85.0F;
            bodyRot=headRot-clamped;
            if(clamped*clamped>2500.0F)bodyRot+=clamped*0.2F;
            netHeadYaw=headRot-bodyRot;
        }
        float headPitch=Mth.lerp(partialTick,entity.xRotO,entity.getXRot());
        if(LivingEntityRenderer.isEntityUpsideDown(entity)) {
            headPitch*=-1.0F;
            netHeadYaw*=-1.0F;
        }
        var pose=new PoseStack();
        pose.translate(renderOffset.x,renderOffset.y,renderOffset.z);
        if(entity.hasPose(Pose.SLEEPING)) {
            Direction bedDir=entity.getBedOrientation();
            if(bedDir!=null) {
                float eyeOffset=entity.getEyeHeight(Pose.STANDING)-0.1F;
                pose.translate((float)(-bedDir.getStepX())*eyeOffset,0.0F,(float)(-bedDir.getStepZ())*eyeOffset);
            }
        }
        rotator.setupRotations(entity,pose,bob,bodyRot,partialTick);
        pose.scale(-1.0F,-1.0F,1.0F);
        scaler.scale(entity,pose,partialTick);
        pose.translate(0.0F,-1.501F,0.0F);
        float walkSpeed=0.0F;
        float walkPos=0.0F;
        if(!shouldSit && entity.isAlive()) {
            walkSpeed=entity.walkAnimation.speed(partialTick);
            walkPos=entity.walkAnimation.position(partialTick);
            if(entity.isBaby())walkPos*=3.0F;
            if(walkSpeed>1.0F)walkSpeed=1.0F;
        }
        model.prepareMobModel(entity,walkPos,walkSpeed,partialTick);
        model.setupAnim(entity,walkPos,walkSpeed,bob,netHeadYaw,headPitch);
        if(rabbit) {
            if(model.young) {
                pose.scale(0.4F,0.4F,0.4F);
                pose.translate(0.0F,2.25F,0.0F);
            } else {
                pose.scale(0.6F,0.6F,0.6F);
                pose.translate(0.0F,1.0F,0.0F);
            }
        } else if(model.young) {
            pose.scale(0.5F,0.5F,0.5F);
            pose.translate(0.0F,1.5F,0.0F);
        }
        return pose;
    }
    private static Foot legFoot(PoseStack pose,ModelPart root,String part,double x,double ankleY,double shinY,double z) {
        var leg=root.getChild(part);leg.translateAndRotate(pose);
        return surface(pose,leg,position(pose,x/16,ankleY/16,z/16),position(pose,x/16,shinY/16,z/16),ankleY,.025);
    }
    private static final class CatSampler extends CatRenderer implements AnimalSampler {
        private final ModelPart root;
        private final CatModel<Cat> sampled;
        CatSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.CAT);sampled=new CatModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var cat=(Cat)input;
            var pose=preparePose(cat,sampled,partialTick,getRenderOffset(cat,partialTick),getAttackAnim(cat,partialTick),getBob(cat,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_front_leg":"left_hind_leg",0,side==0?9.5:5.5,side==0?5:2,side==0?1:2);
        }
    }
    private static final class WolfSampler extends WolfRenderer implements AnimalSampler {
        private final ModelPart root;
        private final WolfModel<Wolf> sampled;
        WolfSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.WOLF);sampled=new WolfModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var wolf=(Wolf)input;
            var pose=preparePose(wolf,sampled,partialTick,getRenderOffset(wolf,partialTick),getAttackAnim(wolf,partialTick),getBob(wolf,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_front_leg":"left_hind_leg",1,7.5,3,0);
        }
    }
    private static final class RabbitSampler extends RabbitRenderer implements AnimalSampler {
        private final ModelPart root;
        private final RabbitModel<Rabbit> sampled;
        RabbitSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.RABBIT);sampled=new RabbitModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var rabbit=(Rabbit)input;
            var pose=preparePose(rabbit,sampled,partialTick,getRenderOffset(rabbit,partialTick),getAttackAnim(rabbit,partialTick),getBob(rabbit,partialTick),this::setupRotations,this::scale,true);
            if(side==0)return legFoot(pose,root,"right_front_leg",0,6.5,3,0);
            var haunch=root.getChild("left_haunch");
            pose.pushPose();haunch.translateAndRotate(pose);
            Vec3 shin=position(pose,0,3./16,1./16);
            pose.popPose();
            var foot=root.getChild("left_hind_foot");foot.translateAndRotate(pose);
            return surface(pose,foot,position(pose,0,6./16,-.2/16),shin,6,.025);
        }
    }
    private static final class ChickenSampler extends ChickenRenderer implements AnimalSampler {
        private final ModelPart root;
        private final ChickenModel<Chicken> sampled;
        ChickenSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.CHICKEN);sampled=new ChickenModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var chicken=(Chicken)input;
            var pose=preparePose(chicken,sampled,partialTick,getRenderOffset(chicken,partialTick),getAttackAnim(chicken,partialTick),getBob(chicken,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_leg":"left_leg",.5,4.5,1,-1.5);
        }
    }
    private static final class CowSampler extends CowRenderer implements AnimalSampler {
        private final ModelPart root;
        private final CowModel<Cow> sampled;
        CowSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.COW);sampled=new CowModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var cow=(Cow)input;
            var pose=preparePose(cow,sampled,partialTick,getRenderOffset(cow,partialTick),getAttackAnim(cow,partialTick),getBob(cow,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_front_leg":"left_hind_leg",0,11.5,7,0);
        }
    }
    private static final class PigSampler extends PigRenderer implements AnimalSampler {
        private final ModelPart root;
        private final PigModel<Pig> sampled;
        PigSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.PIG);sampled=new PigModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var pig=(Pig)input;
            var pose=preparePose(pig,sampled,partialTick,getRenderOffset(pig,partialTick),getAttackAnim(pig,partialTick),getBob(pig,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_front_leg":"left_hind_leg",0,5.5,1,0);
        }
    }
    private static final class SheepSampler extends SheepRenderer implements AnimalSampler {
        private final ModelPart root;
        private final SheepModel<Sheep> sampled;
        SheepSampler(EntityRendererProvider.Context context) {
            super(context);root=context.bakeLayer(ModelLayers.SHEEP);sampled=new SheepModel<>(root);
        }
        public Foot sample(LivingEntity input,int side,float partialTick) {
            var sheep=(Sheep)input;
            var pose=preparePose(sheep,sampled,partialTick,getRenderOffset(sheep,partialTick),getAttackAnim(sheep,partialTick),getBob(sheep,partialTick),this::setupRotations,this::scale,false);
            return legFoot(pose,root,side==0?"right_front_leg":"left_hind_leg",0,11.5,7,0);
        }
    }
    private static final class AvatarSampler extends PlayerRenderer {
        private AvatarSampler(EntityRendererProvider.Context context,boolean slim) { super(context,slim); }
        private Foot sample(AbstractClientPlayer player,int side,float partialTick) {
            var model=getModel();
            model.crouching=player.isCrouching();
            model.hat.visible=player.isModelPartShown(PlayerModelPart.HAT);
            model.jacket.visible=player.isModelPartShown(PlayerModelPart.JACKET);
            model.leftPants.visible=player.isModelPartShown(PlayerModelPart.LEFT_PANTS_LEG);
            model.rightPants.visible=player.isModelPartShown(PlayerModelPart.RIGHT_PANTS_LEG);
            model.leftSleeve.visible=player.isModelPartShown(PlayerModelPart.LEFT_SLEEVE);
            model.rightSleeve.visible=player.isModelPartShown(PlayerModelPart.RIGHT_SLEEVE);
            model.rightArmPose=HumanoidModel.ArmPose.EMPTY;
            model.leftArmPose=HumanoidModel.ArmPose.EMPTY;
            model.swimAmount=player.getSwimAmount(partialTick);
            StruggleClient.capture(player,model,partialTick);
            PoseStack pose;
            try {
                pose=preparePose(player,model,partialTick,getRenderOffset(player,partialTick),getAttackAnim(player,partialTick),getBob(player,partialTick),this::setupRotations,this::scale,false);
            } finally {
                StruggleClient.clearModelPose(model);
            }
            var leg=side==0?model.rightLeg:model.leftLeg;
            leg.translateAndRotate(pose);
            var outer=side==0?model.rightPants:model.leftPants;
            var sampled=surface(pose,leg,position(pose,0,11.5/16,0),position(pose,0,7./16,0),11.5,.012);
            var skins=new java.util.ArrayList<CoatingVoxels.Quad>(sampled.skin());
            skins.addAll(transformed(pose,NativeSkinSurface.capture(outer,player.getSkinTextureLocation())));
            return new Foot(sampled.ankle(),sampled.shin(),sampled.surface(),skins,Vec3.ZERO);
        }
    }
}
