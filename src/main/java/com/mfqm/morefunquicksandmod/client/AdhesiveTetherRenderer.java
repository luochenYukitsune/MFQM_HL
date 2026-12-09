package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.entity.AdhesiveTetherEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/** Wet foot films and independent complete volumetric strands; physics is server-owned. */
public final class AdhesiveTetherRenderer extends EntityRenderer<AdhesiveTetherEntity,AdhesiveTetherRenderer.State> {
    private static final boolean COLLECT_CHECK_STATE=Boolean.getBoolean("mfqm.clientChecks");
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
    public static final class State extends EntityRenderState {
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
    @Override public State createRenderState() { return new State(); }
    @Override protected boolean affectedByCulling(AdhesiveTetherEntity entity) { return false; }
    @Override public void extractRenderState(AdhesiveTetherEntity entity,State state,float tick) {
        super.extractRenderState(entity,state,tick);
        state.visible=false;state.packedStrands=null;
        state.filaments=java.util.List.of();state.strands=java.util.List.of();state.membrane=java.util.List.of();
        if(ShaderCompatibility.shadowPass())return;
        var target=entity.target();
        state.local=target==net.minecraft.client.Minecraft.getInstance().getCameraEntity() && !entity.breaking();state.side=entity.side();
        if(target==null || !target.isAlive() || target.isInvisible() || target.isSpectator() || !ModConfig.CLIENT.adhesiveTethers.get()
                || entity.material().equals("tar") && !ModConfig.CLIENT.tarTreadsEffect.get())return;
        var allocation=AdhesiveDisplayBudget.allocate(entity);
        int density=allocation.density();if(density==0)return;
        int totalStrands=allocation.totalStrands();
        var profile=com.mfqm.morefunquicksandmod.gameplay.AdhesionController.profile(entity.material());
        if(profile==null)return;
        var original=entity.position();
        var cell=net.minecraft.core.BlockPos.containing(original);
        double surfaceHeight=RenderedAdhesiveSurface.minimumHeight(entity.level(),cell,entity.material());
        var root=RenderedAdhesiveSurface.root(cell,surfaceHeight,original,WetAdhesiveStyle.width(0,entity.getId(),entity.material()),0,0,1);
        if(root==null)return;
        var base=root.point();
        // A surface anchor can be inside a dark block cell while the exposed leg is in daylight.
        // Sample both ends; preserve actual cave/night lighting rather than using emissive glue.
        int targetLight=net.minecraft.client.renderer.LevelRenderer.getLightColor(target.level(),net.minecraft.core.BlockPos.containing(target.getEyePosition()));
        state.lightCoords=net.minecraft.client.renderer.LightTexture.pack(
                Math.max(net.minecraft.client.renderer.LightTexture.block(state.lightCoords),net.minecraft.client.renderer.LightTexture.block(targetLight)),
                Math.max(net.minecraft.client.renderer.LightTexture.sky(state.lightCoords),net.minecraft.client.renderer.LightTexture.sky(targetLight)));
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
        state.cuff=entity.cuff() && !entity.breaking();
        int baseSegments=state.distanceToCameraSq>256 || totalStrands>640 || density>=48?2
                :state.distanceToCameraSq>64 || totalStrands>160 || density>=16?3:6;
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
            case "tar"->0x201711;
            case "honey","wax"->0xd99b25;
            case "sinking_slime","mucus","sinky_liquid"->0x91b34a;
            default->0x70513a;
        };
        float strength=entity.strength();
        int alpha=Float.isFinite(strength)?(int)(255*Math.clamp(strength,.2F,1F)*(1-recoil)*CoatingAppearance.strandOpacity(entity.material())):0;
        state.color=alpha<<24|rgb;
        boolean hasStrands=collectChecks?!strands.isEmpty():!packed.isEmpty();
        state.visible=alpha>0 && (hasStrands || !state.membrane.isEmpty());
    }
    private static void appendFaded(java.util.List<CoatingVoxels.Quad> output,java.util.List<CoatingVoxels.Quad> mesh,double opacity) {
        for(var q:mesh)output.add(opacity>=1?q:new CoatingVoxels.Quad(q.a(),q.b(),q.c(),q.d(),q.normal(),CoatingAppearance.tint(q.color(),0xffffffff,opacity)));
    }
    @Override public void submit(State state,PoseStack pose,SubmitNodeCollector collector,CameraRenderState camera) {
        if(!state.visible)return;
        FirstPersonTetherProof.tether(pose,state.foot,state.side,state.local);
        // Capture immutable values: a deferred callback must never retain the reused mutable render state.
        var strands=state.strands;var packed=state.packedStrands;var membrane=state.membrane;
        int light=state.lightCoords,color=CoatingAppearance.tint(state.color,0xffebebeb,1);
        double textureOpacity=.70;
        collector.submitCustomGeometry(pose,RenderTypes.entityTranslucent(TranslucentGeometry.TEXTURE),(matrix,vertices)->{
            if(packed!=null)packed.emitAll(vertices,matrix,color,light,textureOpacity);
            else for(var q:strands)TranslucentGeometry.quad(vertices,matrix,q,color,light,textureOpacity);
            for(var q:membrane)TranslucentGeometry.quad(vertices,matrix,q,color,light,textureOpacity);
        });
        super.submit(state,pose,collector,camera);
    }
    private static CoatingVoxels.Vec vector(Vec3 p){return new CoatingVoxels.Vec(p.x,p.y,p.z);}
    private static Vec3 point(CoatingVoxels.Vec p){return new Vec3(p.x(),p.y(),p.z());}
}
