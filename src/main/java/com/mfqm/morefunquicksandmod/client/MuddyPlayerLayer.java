package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.gameplay.GlueColors;
import com.mfqm.morefunquicksandmod.gameplay.QuicksandPhysics;
import com.mfqm.morefunquicksandmod.gameplay.SinkingState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

public final class MuddyPlayerLayer extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
    private final boolean slim;
    private static long firstPersonBodies,hiddenHeads;
    static long firstPersonBodies(){return firstPersonBodies;}
    static long hiddenHeads(){return hiddenHeads;}
    public record Coating(int level,int ticks,String material,int glueColor) {
        public Coating(int level,int ticks,String material){this(level,ticks,material,0);}
        public static Coating snapshot(SinkingState state){return new Coating(state.coatingLevel,state.coatingTicks,state.coatingType,state.glueColor);}
        public boolean glue(){return GlueColors.isGlueId(material) || material.equals("sticky_board");}
        public ResourceLocation texture() {
            if (material.equals("dense_web")) {
                return MFQM.id("textures/entity/weboverlays/weboverlay_height" + Mth.clamp(level - 1, 0, 9) + ".png");
            }
            boolean slimy=java.util.Set.of("sinking_slime","sinky_liquid","swallowing_flesh","meat","mucus","tar","honey","wax","larvae").contains(material);
            String family=glue()?"glueoverlay":switch(material){case "tar"->"taroverlay";case "honey","wax"->"honeyoverlay";default->slimy?"slimeoverlay":"mudoverlay";};
            return MFQM.id("textures/entity/mudoverlays/"+family+"_height"+Mth.clamp(level-1,0,9)+".png");
        }
        public int color() {
            int rgb;
            if(glue()) {
                var color=(glueColor==0 && !material.equals("glue") && !material.equals("sticky_board"))
                        ?GlueColors.colorOfBlockId(material):GlueColors.byId(glueColor);
                rgb=GlueColors.coatingRgb(color);
            } else {
                rgb=switch(material){case "dense_web"->0xeef0f2;case "tar"->0x191413;case "sinking_slime","mucus"->0x8bac43;case "honey","wax"->0xd59926;case "swallowing_flesh","meat"->0x99403d;case "quicksand","soft_quicksand"->0xbcb28d;default->0x665243;};
            }
            return (Mth.clamp((int)(255*Math.min(1,ticks/1000F)),0,255)<<24)|rgb;
        }
    }
    public MuddyPlayerLayer(RenderLayerParent<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> parent,boolean slim){super(parent);this.slim=slim;}
    @Override public void render(PoseStack pose,MultiBufferSource buffer,int light,AbstractClientPlayer player,float limbSwing,float limbSwingAmount,float partialTick,float ageInTicks,float netHeadYaw,float headPitch){
        Coating coat=Coating.snapshot(QuicksandPhysics.state(player));
        if(coat.level()<=0 || coat.ticks()<=50 || player.isInvisible() || player.isSpectator() || !ModConfig.CLIENT.coverPlayerWithMud.get())return;
        if (YsmCompatibility.replaces(player, false)) return;
        var parent=getParentModel();
        boolean detailed=Minecraft.getInstance().getEntityRenderDispatcher().distanceToSqr(player)<256;
        FirstPersonTetherProof.body(pose,parent,player);
        ResourceLocation skin=player.getSkinTextureLocation();
        // The native model has already run setupAnim for this exact pose.
        // In particular, FirstPersonModel can move/hide its head and selected arms.
        if(FirstPersonCompatibility.camera(player)){firstPersonBodies++;if(!parent.head.visible)hiddenHeads++;}
        else GlueCoatingRenderer.submit(parent.head,"head",slim,coat,pose,buffer,light,false,detailed,parent.hat,skin);
        GlueCoatingRenderer.submit(parent.body,"body",slim,coat,pose,buffer,light,false,detailed,parent.jacket,skin);
        GlueCoatingRenderer.submit(parent.leftArm,"left_arm",slim,coat,pose,buffer,light,false,detailed,parent.leftSleeve,skin);
        GlueCoatingRenderer.submit(parent.rightArm,"right_arm",slim,coat,pose,buffer,light,false,detailed,parent.rightSleeve,skin);
        GlueCoatingRenderer.submit(parent.leftLeg,"left_leg",slim,coat,pose,buffer,light,false,detailed,parent.leftPants,skin);
        GlueCoatingRenderer.submit(parent.rightLeg,"right_leg",slim,coat,pose,buffer,light,false,detailed,parent.rightPants,skin);
    }
}
