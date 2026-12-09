package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.entity.ConnectorEntity;
import com.mfqm.morefunquicksandmod.entity.SurfaceEffectEntity;
import com.mfqm.morefunquicksandmod.entity.TentacleEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Procedural legacy helper geometry rendered in immediate mode without OpenGL global state. */
public final class HelperRenderer<T extends Entity> extends EntityRenderer<T> {
    private static long bubbleSubmissions;

    static long bubbleSubmissions() { return bubbleSubmissions; }

    record BubbleSample(ResourceLocation texture, float u0, float u1, float v0, float v1, float progress, long cosmeticSeed) {}

    public HelperRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public boolean shouldRender(T entity, Frustum frustum, double camX, double camY, double camZ) {
        return true;
    }

    static BubbleSample sampleBubble(SurfaceEffectEntity effect, float partialTick) {
        float progress = (effect.tickCount + partialTick) / Math.max(1, effect.lifetime());
        TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                .getTexture(effect.material(), effect.level(), effect.blockPosition());
        return new BubbleSample(sprite.atlasLocation(), sprite.getU0(), sprite.getU1(),
                sprite.getV0(), sprite.getV1(), progress, effect.getId());
    }

    @Override
    public void render(T entity, float entityYaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight) {
        String kind = "";
        ResourceLocation texture = null;
        Vec3 end = Vec3.ZERO;
        float height = 0.0F;
        float progress = 0.0F;
        float u0 = 0.0F, u1 = 1.0F, v0 = 0.0F, v1 = 1.0F;
        Vec3 origin = entity.getPosition(partialTick);

        if (entity instanceof ConnectorEntity connector) {
            kind = connector.kind();
            Entity owner = connector.visibleOwner();
            if (owner != null) {
                end = owner.getPosition(partialTick).add(0, owner.getBbHeight() * 0.65, 0).subtract(origin);
            }
            texture = texture("items/" + (kind.equals("hook") ? "cabletex" : "ropetex") + ".png");
        } else if (entity instanceof TentacleEntity tentacle) {
            kind = "tentacles";
            height = tentacle.extension();
            Entity victim = tentacle.victim();
            end = victim == null ? new Vec3(0, height, 0) : victim.getPosition(partialTick).add(0, victim.getBbHeight() * 0.55, 0).subtract(origin);
            texture = texture("blocks/tentacles" + Math.min(2, (int) height) + (tentacle.isMud() ? "_1" : "") + ".png");
        } else if (entity instanceof SurfaceEffectEntity effect) {
            kind = effect.kind();
            progress = (entity.tickCount + partialTick) / Math.max(1, effect.lifetime());
            TextureAtlasSprite sprite = Minecraft.getInstance().getBlockRenderer().getBlockModelShaper()
                    .getTexture(effect.material(), entity.level(), entity.blockPosition());
            ResourceLocation spriteId = sprite.contents().name();
            texture = new ResourceLocation(spriteId.getNamespace(), "textures/" + spriteId.getPath() + ".png");
            if (kind.equals("bubble")) {
                texture = sprite.atlasLocation();
                u0 = sprite.getU0();
                u1 = sprite.getU1();
                v0 = sprite.getV0();
                v1 = sprite.getV1();
            } else if (kind.equals("slime_hole")) {
                texture = texture("blocks/slimehole" + Math.min(3, (int) (progress * 4)) + ".png");
            } else if (kind.equals("tar_treads")) {
                texture = texture("blocks/tartread.png");
                Entity target = effect.target();
                if (target != null) {
                    end = target.getPosition(partialTick).add(0, target.getBbHeight() * 0.65, 0).subtract(origin);
                }
            }
        }

        if (texture == null || kind.equals("long_stick") || kind.equals("rescue")) return;
        if (kind.equals("bubble") && !ModConfig.CLIENT.bubbleEffects.get()) return;
        if (kind.equals("tar_treads") && !ModConfig.CLIENT.tarTreadsEffect.get()) return;

        float ageInTicks = entity.tickCount + partialTick;
        if (kind.equals("tentacles")) {
            int count = 6;
            for (int i = 0; i < count; i++) {
                double angle = i * Math.PI * 2 / count;
                Vec3 start = new Vec3(Math.cos(angle) * 0.38, 0.8, Math.sin(angle) * 0.38);
                Vec3 tip = end.scale(Math.min(1, height)).add(Math.sin(ageInTicks * 0.08 + i) * 0.08, 0, Math.cos(ageInTicks * 0.08 + i) * 0.08);
                strip(buffer, pose, texture, start, tip, 0.065F, packedLight);
            }
        } else if (kind.equals("rope") || kind.equals("hook") || kind.equals("tar_treads")) {
            strip(buffer, pose, texture, Vec3.ZERO, end, kind.equals("tar_treads") ? 0.025F : 0.015F, packedLight);
            if (kind.equals("hook")) {
                strip(buffer, pose, texture("items/grapplinghooktex.png"), new Vec3(-0.12, -0.12, 0), new Vec3(0.12, 0.12, 0), 0.08F, packedLight);
            }
        } else if (kind.equals("bubble")) {
            var mesh = SurfaceBubbleStyle.mesh(progress, entity.getId());
            bubbleSubmissions++;
            VertexConsumer vertices = buffer.getBuffer(RenderType.entityTranslucent(texture));
            PoseStack.Pose matrix = pose.last();
            for (var q : mesh) {
                var normal = new Vec3(q.normal().x(), q.normal().y(), q.normal().z());
                bubbleVertex(vertices, matrix, q.a(), u0, u1, v0, v1, packedLight, normal);
                bubbleVertex(vertices, matrix, q.b(), u0, u1, v0, v1, packedLight, normal);
                bubbleVertex(vertices, matrix, q.c(), u0, u1, v0, v1, packedLight, normal);
                bubbleVertex(vertices, matrix, q.d(), u0, u1, v0, v1, packedLight, normal);
            }
        } else {
            float radius = 0.4F, elevation = 0.01F;
            VertexConsumer vertices = buffer.getBuffer(RenderType.entityTranslucent(texture));
            PoseStack.Pose matrix = pose.last();
            var normal = new Vec3(0, 1, 0);
            vertex(vertices, matrix, new Vec3(-radius, elevation, -radius), 0, 0, packedLight, normal);
            vertex(vertices, matrix, new Vec3(-radius, elevation, radius), 0, 1, packedLight, normal);
            vertex(vertices, matrix, new Vec3(radius, elevation, radius), 1, 1, packedLight, normal);
            vertex(vertices, matrix, new Vec3(radius, elevation, -radius), 1, 0, packedLight, normal);
        }
        super.render(entity, entityYaw, partialTick, pose, buffer, packedLight);
    }

    @Override
    @SuppressWarnings("deprecation")
    public ResourceLocation getTextureLocation(T entity) {
        return TextureAtlas.LOCATION_BLOCKS;
    }

    private static ResourceLocation texture(String path) {
        return MFQM.id("textures/" + path);
    }

    private static void bubbleVertex(VertexConsumer vertices, PoseStack.Pose matrix, CoatingVoxels.Vec point,
                                     float u0, float u1, float v0, float v1, int light, Vec3 normal) {
        float u = (float) (0.5 + 0.5 * point.x() / SurfaceBubbleStyle.UV_RADIUS);
        float v = (float) (0.5 + 0.5 * point.z() / SurfaceBubbleStyle.UV_RADIUS);
        vertex(vertices, matrix, new Vec3(point.x(), point.y(), point.z()), u0 + (u1 - u0) * u, v0 + (v1 - v0) * v, light, normal);
    }

    private static void strip(MultiBufferSource buffer, PoseStack pose, ResourceLocation texture,
                              Vec3 start, Vec3 end, float width, int light) {
        Vec3 direction = end.subtract(start);
        if (direction.lengthSqr() < 1.0E-12) return;
        Vec3 side = new Vec3(-direction.z, 0, direction.x).normalize().scale(width);
        if (side.lengthSqr() < 1.0E-8) side = new Vec3(width, 0, 0);
        Vec3 cross = direction.normalize().cross(side).normalize().scale(width);
        VertexConsumer vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        PoseStack.Pose matrix = pose.last();
        quad(vertices, matrix, start, end, side, light);
        quad(vertices, matrix, start, end, cross, light);
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose matrix, Vec3 start, Vec3 end, Vec3 side, int light) {
        var normal = end.subtract(start).cross(side).normalize();
        vertex(vertices, matrix, start.subtract(side), 0, 0, light, normal);
        vertex(vertices, matrix, end.subtract(side), 0, 1, light, normal);
        vertex(vertices, matrix, end.add(side), 1, 1, light, normal);
        vertex(vertices, matrix, start.add(side), 1, 0, light, normal);
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose matrix, Vec3 position, float u, float v, int light, Vec3 normal) {
        vertices.vertex(matrix.pose(), (float) position.x, (float) position.y, (float) position.z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(matrix.normal(), (float) normal.x, (float) normal.y, (float) normal.z)
                .endVertex();
    }
}
