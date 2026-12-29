package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.entity.AdhesiveTetherEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.OutlineBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;

/** Wet foot films and independent complete volumetric strands; physics is server-owned. */
public final class AdhesiveTetherRenderer extends EntityRenderer<AdhesiveTetherEntity> {
    private static final boolean COLLECT_CHECK_STATE=Boolean.getBoolean("mfqm.clientChecks");
    private static final List<Deferred> DEFERRED = new ArrayList<>();
    private static Entity deferredTarget;
    private static PoseStack entityPassPose;
    private record Deferred(AdhesiveTetherRenderer renderer, AdhesiveTetherEntity entity,
                            float yaw, float tick, MultiBufferSource buffer, int packedLight) {}
    private final AdhesiveFeetSampler feet;
    record Filament(Vec3 root,Vec3 end,double width,double rootWidth,SkinSurfaceContact.Hit attachment,java.util.List<CoatingVoxels.Quad> geometry){}
    static final class PackedQuads {
        private float[] coords;
        private int[] colors;
        private int count;
        PackedQuads(int initialQuads) {
            int cap=Math.max(16,initialQuads);
            coords=new float[cap*15];
            colors=new int[cap];
        }
        void add(double ax,double ay,double az,double bx,double by,double bz,
                 double cx,double cy,double cz,double dx,double dy,double dz,
                 double nx,double ny,double nz,int color,double opacity) {
            int tinted=opacity>=1?color:CoatingAppearance.tint(color,0xffffffff,opacity);
            if(count==colors.length) {
                int next=colors.length*2;
                coords=java.util.Arrays.copyOf(coords,next*15);
                colors=java.util.Arrays.copyOf(colors,next);
            }
            int o=count*15;
            coords[o]=(float)ax;coords[o+1]=(float)ay;coords[o+2]=(float)az;
            coords[o+3]=(float)bx;coords[o+4]=(float)by;coords[o+5]=(float)bz;
            coords[o+6]=(float)cx;coords[o+7]=(float)cy;coords[o+8]=(float)cz;
            coords[o+9]=(float)dx;coords[o+10]=(float)dy;coords[o+11]=(float)dz;
            coords[o+12]=(float)nx;coords[o+13]=(float)ny;coords[o+14]=(float)nz;
            colors[count++]=tinted;
        }
        boolean isEmpty(){return count==0;}
        void emitAll(com.mojang.blaze3d.vertex.VertexConsumer vertices,PoseStack.Pose matrix,int tintColor,int light,double textureOpacity) {
            for(int i=0;i<count;i++) {
                int o=i*15;
                TranslucentGeometry.quadRaw(vertices,matrix,
                        coords[o],coords[o+1],coords[o+2],
                        coords[o+3],coords[o+4],coords[o+5],
                        coords[o+6],coords[o+7],coords[o+8],
                        coords[o+9],coords[o+10],coords[o+11],
                        coords[o+12],coords[o+13],coords[o+14],
                        colors[i],tintColor,light,textureOpacity);
            }
        }
    }
    public static final class State {
        double x,y,z;
        int lightCoords;
        Vec3 foot=Vec3.ZERO,shin=Vec3.ZERO;
        int color;
        boolean visible,cuff;
        boolean local;
        int segments,side;
        java.util.List<Filament> filaments=java.util.List.of();
        java.util.List<CoatingVoxels.Quad> membrane=java.util.List.of();
        java.util.List<CoatingVoxels.Quad> strands=java.util.List.of();
        PackedQuads packedStrands;
        WetAdhesiveStyle.Frame surface;
    }
    public AdhesiveTetherRenderer(EntityRendererProvider.Context context) { super(context);feet=new AdhesiveFeetSampler(context);FirstPersonCompatibility.sampler(feet); }
    public AdhesiveFeetSampler feet() { return feet; }
    @Override public boolean shouldRender(AdhesiveTetherEntity entity,Frustum frustum,double camX,double camY,double camZ) { return true; }
    @Override public ResourceLocation getTextureLocation(AdhesiveTetherEntity entity) { return TranslucentGeometry.TEXTURE; }
    State sampleState(AdhesiveTetherEntity entity,float tick) {
        return sampleState(entity,tick,getPackedLightCoords(entity,tick));
    }
    private State sampleState(AdhesiveTetherEntity entity,float tick,int baseLight) {
        var state=new State();
        state.x=entity.getX();state.y=entity.getY();state.z=entity.getZ();
        state.lightCoords=baseLight;
        if(ShaderCompatibility.shadowPass())return state;
        var target=entity.target();
        state.local=target==net.minecraft.client.Minecraft.getInstance().getCameraEntity() && !entity.breaking();state.side=entity.side();
        if(target==null || !target.isAlive() || target.isInvisible() || target.isSpectator() || !ModConfig.CLIENT.adhesiveTethers.get()
                || entity.material().equals("tar") && !ModConfig.CLIENT.tarTreadsEffect.get())return state;
        var allocation=AdhesiveDisplayBudget.allocate(entity);
        int density=allocation.density();if(density==0)return state;
        int totalStrands=allocation.totalStrands();
        var profile=com.mfqm.morefunquicksandmod.gameplay.AdhesionController.profile(entity.material());
        if(profile==null)return state;
        var original=entity.position();
        var cell=net.minecraft.core.BlockPos.containing(original);
        double surfaceHeight=RenderedAdhesiveSurface.minimumHeight(entity.level(),cell,entity.material());
        var root=RenderedAdhesiveSurface.root(cell,surfaceHeight,original,WetAdhesiveStyle.width(0,entity.getId(),entity.material()),0,0,1);
        if(root==null)return state;
        var base=root.point();
        // A surface anchor can be inside a dark block cell while the exposed leg is in daylight.
        // Sample both ends; preserve actual cave/night lighting rather than using emissive glue.
        int targetLight=net.minecraft.client.renderer.LevelRenderer.getLightColor(target.level(),net.minecraft.core.BlockPos.containing(target.getEyePosition()));
        state.lightCoords=net.minecraft.client.renderer.LightTexture.pack(
                Math.max(net.minecraft.client.renderer.LightTexture.block(baseLight),net.minecraft.client.renderer.LightTexture.block(targetLight)),
                Math.max(net.minecraft.client.renderer.LightTexture.sky(baseLight),net.minecraft.client.renderer.LightTexture.sky(targetLight)));
        var sampled=feet.sample(target,entity.side(),tick);
        var targetPosition=target.getPosition(tick);
        // Do not interpolate a sinking/flowing root above the newly lowered liquid surface.
        state.x=base.x;state.y=base.y;state.z=base.z;Vec3 origin=base;
        state.foot=targetPosition.add(sampled.ankle()).subtract(origin);
        state.shin=targetPosition.add(sampled.shin()).subtract(origin);
        double recoil=entity.breakProgress(tick),remaining=entity.breaking()?WetAdhesiveStyle.contraction(recoil):1;
        Vec3 endpointFoot=state.foot;
        if(entity.breaking()) {
            endpointFoot=entity.breakAnkle(state.foot);state.foot=endpointFoot.scale(remaining);
            state.shin=entity.breakShin(state.shin).scale(remaining);
        }
        state.cuff=entity.cuff() && !entity.breaking() && !YsmCompatibility.replaces(target, false);
        double distanceToCameraSq=this.entityRenderDispatcher.distanceToSqr(entity);
        int baseSegments=distanceToCameraSq>256 || totalStrands>640 || density>=48?2
                :distanceToCameraSq>64 || totalStrands>160 || density>=16?3:6;
        state.segments=baseSegments;
        var sampledSurface=sampled.surface();
        state.surface=new WetAdhesiveStyle.Frame(vector(endpointFoot).add(sampledSurface.center().subtract(vector(sampled.ankle()))),
                sampledSurface.up(),sampledSurface.right(),sampledSurface.front(),sampledSurface.halfWidth(),sampledSurface.halfDepth(),sampledSurface.calfHeight());
        double depth=com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics.state(target).depth;
        if(state.cuff) {
            var membrane=new java.util.ArrayList<CoatingVoxels.Quad>();
            appendFaded(membrane,WetAdhesiveStyle.film(state.surface,depth,entity.side(),entity.material()),1);
            state.membrane=java.util.List.copyOf(membrane);
        }
        boolean collectChecks=COLLECT_CHECK_STATE;
        java.util.List<Filament> filaments=collectChecks?new java.util.ArrayList<>(density):null;
        java.util.List<CoatingVoxels.Quad> strands=collectChecks?new java.util.ArrayList<>(density*(baseSegments*6+12)):null;
        PackedQuads packed=collectChecks?null:new PackedQuads(density*(baseSegments*6+12));
        var skinIndex=sampled.skinIndex();
        CoatingVoxels.Vec skinOffset=vector(sampled.skinOffset());
        for(int i=0;i<density;i++) {
            long seed=CompactStrandStyle.seed(entity.getId(),i);int widthSeed=(int)(seed^(seed>>>32));
            var anchor=RenderedAdhesiveSurface.root(cell,surfaceHeight,original,WetAdhesiveStyle.width(0,widthSeed,entity.material()),entity.getId(),i,density);
            if(anchor==null)continue;
            var localRoot=anchor.point().subtract(origin);
            var suggested=WetAdhesiveStyle.endpoint(sampled.surface(),depth,seed,vector(anchor.point().subtract(targetPosition)),entity.material());
            var rayOrigin=sampled.surface().center().add(sampled.surface().up().scale(WetAdhesiveStyle.attachmentHeight(sampled.surface(),depth,seed,entity.material())));
            var skin=skinIndex!=null
                    ?SkinSurfaceContact.project(rayOrigin.subtract(skinOffset),suggested.subtract(rayOrigin),skinIndex)
                    :SkinSurfaceContact.project(rayOrigin.subtract(skinOffset),suggested.subtract(rayOrigin),sampled.skin());
            CoatingVoxels.Vec attachedPoint=skin==null?suggested:skin.point().add(skinOffset).add(skin.normal().scale(.012/16));
            var attached=entity.breaking()?point(WetAdhesiveStyle.endpoint(state.surface,depth,seed,vector(localRoot),entity.material())):targetPosition.add(point(attachedPoint)).subtract(origin);
            var end=localRoot.add(attached.subtract(localRoot).scale(remaining));
            var delta=end.subtract(localRoot);
            double fade=entity.breaking()?1:CompactStrandStyle.opacity(delta.horizontalDistance(),end.y+origin.y-(cell.getY()+surfaceHeight),profile.maxDistance(),profile.verticalDistance());
            if(fade<=0)continue;
            double len=delta.length();
            int strandSegments=len<.22?Math.min(baseSegments,2):len<.45?Math.min(baseSegments,3):baseSegments;
            double width=WetAdhesiveStyle.width(len,widthSeed,entity.material())*Math.max(.05,remaining);
            double localX=anchor.point().x-cell.getX(),localZ=anchor.point().z-cell.getZ();
            double horizontalLimit=Math.min(.12,Math.min(Math.min(localX,1-localX),Math.min(localZ,1-localZ))-.006);
            double rootWidth=WetAdhesiveStyle.rootWidth(width,Math.max(0,horizontalLimit));
            double rootVerticalLimit=Math.min(anchor.radius(),surfaceHeight*.2);
            var normal=skin==null?attachedPoint.subtract(rayOrigin).unit():skin.normal();
            var endSurface=new SkinSurfaceContact.Hit(vector(end),normal);
            if(collectChecks) {
                var geometry=entity.breaking()?WetAdhesiveStyle.tube(vector(localRoot),vector(end),strandSegments,rootWidth,width,seed,rootVerticalLimit)
                        :WetAdhesiveStyle.attachedTube(vector(localRoot),endSurface,state.surface,strandSegments,rootWidth,width,seed,rootVerticalLimit);
                filaments.add(new Filament(localRoot,end,width,rootWidth,endSurface,geometry));
                appendFaded(strands,geometry,fade);
            } else {
                final double quadFade=fade;
                WetAdhesiveStyle.QuadSink sink=(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx,ny,nz,quadColor)->
                        packed.add(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx,ny,nz,quadColor,quadFade);
                if(entity.breaking())WetAdhesiveStyle.emitTube(vector(localRoot),vector(end),strandSegments,rootWidth,width,seed,rootVerticalLimit,sink);
                else WetAdhesiveStyle.emitAttachedTube(vector(localRoot),endSurface,state.surface,strandSegments,rootWidth,width,seed,rootVerticalLimit,sink);
            }
        }
        if(collectChecks) {
            state.filaments=java.util.List.copyOf(filaments);
            state.strands=java.util.List.copyOf(strands);
        } else {
            state.packedStrands=packed;
        }
        int rgb=switch(entity.material()) {
            case "glue","sticky_board"->entity.color()&0xffffff;
            case "dense_web"->0xeef0f2;
            case "tar"->0x201711;
            case "honey","wax"->0xd99b25;
            case "sinking_slime","mucus","sinky_liquid"->0x91b34a;
            default->0x70513a;
        };
        float strength=entity.strength();
        int alpha=Float.isFinite(strength)?(int)(255*CompatMath.clamp(strength,.2F,1F)*(1-recoil)*CoatingAppearance.strandOpacity(entity.material())):0;
        state.color=alpha<<24|rgb;
        boolean hasStrands=collectChecks?!strands.isEmpty():!packed.isEmpty();
        state.visible=alpha>0 && (hasStrands || !state.membrane.isEmpty());
        return state;
    }
    private static void appendFaded(java.util.List<CoatingVoxels.Quad> output,java.util.List<CoatingVoxels.Quad> mesh,double opacity) {
        for(var q:mesh)output.add(opacity>=1?q:new CoatingVoxels.Quad(q.a(),q.b(),q.c(),q.d(),q.normal(),CoatingAppearance.tint(q.color(),0xffffffff,opacity)));
    }

    static void beginFrame() {
        YsmCompatibility.end();
        deferredTarget = null;
        entityPassPose = null;
        DEFERRED.clear();
    }

    static void beginEntityPass(RenderLevelStageEvent event) {
        if (ShaderCompatibility.shadowPass() || entityPassPose == event.getPoseStack()) return;
        beginFrame();
        var camera = event.getCamera();
        if (!camera.isDetached() && FirstPersonCompatibility.enabledForCamera(camera.getEntity())) {
            deferredTarget = camera.getEntity();
        }
        entityPassPose = event.getPoseStack();
        YsmCompatibility.begin(entityPassPose);
    }

    static void renderDeferred(RenderLevelStageEvent event) {
        if (ShaderCompatibility.shadowPass()) return;
        deferredTarget = null;
        entityPassPose = null;
        if (DEFERRED.isEmpty()) return;

        // This is the live world stack after FPM rendered and restored the camera player.
        // Batch all late tethers with the same translucent render type and quad sorting.
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        boolean drewAny = false;
        try {
            for (var draw : DEFERRED) {
                drewAny |= draw.renderer().renderTether(draw.entity(), draw.yaw(), draw.tick(),
                        pose, draw.buffer(), draw.packedLight(), camera);
            }
        } finally {
            DEFERRED.clear();
        }
        if (drewAny) Minecraft.getInstance().renderBuffers().bufferSource()
                .endBatch(RenderType.entityTranslucent(TranslucentGeometry.TEXTURE));
    }

    @Override public void render(AdhesiveTetherEntity entity,float entityYaw,float tick,PoseStack pose,MultiBufferSource buffer,int packedLight) {
        // Only defer calls already accepted by LevelRenderer's entity/chunk visibility checks.
        // Keep outline draws on their original path, but retain shader mods' entity buffer wrappers.
        var target = entity.target();
        if (pose == entityPassPose && !entity.breaking() && !ShaderCompatibility.shadowPass()
                && !(buffer instanceof OutlineBufferSource) && target != null
                && (YsmCompatibility.replaces(target, false) ? !YsmCompatibility.captured(target)
                        : target == deferredTarget && !FirstPersonCompatibility.hasCameraFeet())) {
            DEFERRED.add(new Deferred(this, entity, entityYaw, tick, buffer, packedLight));
            return;
        }
        renderTether(entity, entityYaw, tick, pose, buffer, packedLight, null);
    }

    private boolean renderTether(AdhesiveTetherEntity entity,float entityYaw,float tick,PoseStack pose,MultiBufferSource buffer,int packedLight,Vec3 camera) {
        State state=sampleState(entity,tick,packedLight);
        if(!state.visible)return false;
        // A missing FPM body (e.g. vetoed by an activation handler) still draws once with
        // the ordinary foot sampler. Only the origin differs between the two draw paths.
        Vec3 origin=camera!=null?camera:renderOrigin(entity,tick);
        pose.pushPose();
        try {
            pose.translate(state.x-origin.x,state.y-origin.y,state.z-origin.z);
            var strands=state.strands;var packed=state.packedStrands;var membrane=state.membrane;
            int light=state.lightCoords,color=CoatingAppearance.tint(state.color,0xffebebeb,1);
            double textureOpacity=.70;
            VertexConsumer vertices=buffer.getBuffer(RenderType.entityTranslucent(TranslucentGeometry.TEXTURE));
            PoseStack.Pose matrix=pose.last();
            if(packed!=null)packed.emitAll(vertices,matrix,color,light,textureOpacity);
            else for(var q:strands)TranslucentGeometry.quad(vertices,matrix,q,color,light,textureOpacity);
            for(var q:membrane)TranslucentGeometry.quad(vertices,matrix,q,color,light,textureOpacity);
            FirstPersonTetherProof.tether(pose,state.foot,state.side,state.local,entity.getId(),camera!=null);
        } finally {
            pose.popPose();
        }
        if (camera == null) {
            super.render(entity,entityYaw,tick,pose,buffer,packedLight);
        } else {
            // Base entity labels need the dispatcher's entity-relative origin, not the tether root.
            Vec3 offset=renderOrigin(entity,tick).subtract(camera);
            pose.pushPose();
            try {
                pose.translate(offset.x,offset.y,offset.z);
                super.render(entity,entityYaw,tick,pose,buffer,packedLight);
            } finally {
                pose.popPose();
            }
        }
        return true;
    }
    private Vec3 renderOrigin(AdhesiveTetherEntity entity,float tick) {
        return FirstPersonCompatibility.renderPosition(entity,tick).add(getRenderOffset(entity,tick));
    }
    private static CoatingVoxels.Vec vector(Vec3 p){return new CoatingVoxels.Vec(p.x,p.y,p.z);}
    private static Vec3 point(CoatingVoxels.Vec p){return new Vec3(p.x(),p.y(),p.z());}
}
