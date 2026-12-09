package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.blockentity.MechanismBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Pulsing flesh organs and writhing larvae surfaces, replacing three legacy TESRs. */
public final class MechanismRenderer implements BlockEntityRenderer<MechanismBlockEntity> {
    public MechanismRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public void render(MechanismBlockEntity entity, float partialTick, PoseStack pose,
                       MultiBufferSource buffer, int packedLight, int packedOverlay) {
        Level level = entity.getLevel();
        String kind = entity.kind;
        float time = level == null ? 0 : level.getGameTime() + partialTick;
        float amplitude = 0.25F;
        int faces = 0;
        int variant = 0;
        BlockState blockState = entity.getBlockState();
        for (var property : blockState.getProperties()) {
            if (property.getName().equals("variant") && property instanceof IntegerProperty p) {
                variant = blockState.getValue(p);
            }
        }
        if (level != null) {
            for (Direction face : Direction.values()) {
                var neighborPos = entity.getBlockPos().relative(face);
                if (!level.getBlockState(neighborPos).isSolidRender(level, neighborPos)) {
                    faces |= 1 << face.ordinal();
                }
            }
            if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(entity.getBlockPos()).inflate(1.5)).isEmpty()) {
                amplitude = 0.3F;
            }
        }

        ResourceLocation texture = MFQM.id("textures/blocks/" + (kind.equals("larvae") ? "larvae" : "meat10") + ".png");
        VertexConsumer vertices = buffer.getBuffer(RenderType.entityCutoutNoCull(texture));
        for (Direction face : Direction.values()) {
            if ((faces & (1 << face.ordinal())) == 0) continue;
            if (kind.equals("blossom") && variant >= 6 && variant <= 9) {
                Direction requested = switch (variant) {
                    case 6 -> Direction.NORTH;
                    case 7 -> Direction.EAST;
                    case 8 -> Direction.SOUTH;
                    default -> Direction.WEST;
                };
                if (face != requested) continue;
            }
            pose.pushPose();
            pose.translate(0.5, 0.5, 0.5);
            rotate(pose, face);
            pose.translate(0, 0, 0.501);
            PoseStack.Pose matrix = pose.last();
            if (kind.equals("larvae")) {
                float wave = (float) Math.sin(time * 0.12) * 0.018F;
                var normal = new Vec3(-wave, wave, 1).normalize();
                vertex(vertices, matrix, -0.5F, -0.5F, 0, 0, 1, packedLight, normal);
                vertex(vertices, matrix, 0.5F, -0.5F, wave, 1, 1, packedLight, normal);
                vertex(vertices, matrix, 0.5F, 0.5F, 0, 1, 0, packedLight, normal);
                vertex(vertices, matrix, -0.5F, 0.5F, -wave, 0, 0, packedLight, normal);
            } else {
                int count = kind.equals("blossom") ? 6 : 3;
                for (int i = 0; i < count; i++) {
                    float px = (i % 3 - 1) * 0.27F;
                    float py = count == 6 ? (i < 3 ? 0.23F : -0.23F) : (i - 1) * 0.21F;
                    float pulse = (float) Math.sin(time * 0.09 + i * Math.PI * 0.5);
                    float size = 0.11F + pulse * 0.014F;
                    float protrusion = amplitude * (1 + pulse * 0.25F);
                    box(vertices, matrix, px - size, py - size, 0, px + size, py + size, protrusion, packedLight);
                }
            }
            pose.popPose();
        }
    }

    private static void rotate(PoseStack pose, Direction face) {
        switch (face) {
            case NORTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(90));
            default -> {}
        }
    }

    private static void box(VertexConsumer vertices, PoseStack.Pose matrix,
                            float x0, float y0, float z0, float x1, float y1, float z1, int light) {
        quad(vertices, matrix, new float[]{x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1}, light);
        quad(vertices, matrix, new float[]{x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0}, light);
        quad(vertices, matrix, new float[]{x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1}, light);
        quad(vertices, matrix, new float[]{x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0}, light);
        quad(vertices, matrix, new float[]{x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1}, light);
    }

    private static void quad(VertexConsumer vertices, PoseStack.Pose matrix, float[] coordinates, int light) {
        var a = new Vec3(coordinates[0], coordinates[1], coordinates[2]);
        var b = new Vec3(coordinates[3], coordinates[4], coordinates[5]);
        var c = new Vec3(coordinates[6], coordinates[7], coordinates[8]);
        var normal = b.subtract(a).cross(c.subtract(a)).normalize();
        for (int i = 0; i < 4; i++) {
            vertex(vertices, matrix, coordinates[i * 3], coordinates[i * 3 + 1], coordinates[i * 3 + 2],
                    i == 1 || i == 2 ? 1 : 0, i < 2 ? 1 : 0, light, normal);
        }
    }

    private static void vertex(VertexConsumer vertices, PoseStack.Pose matrix,
                               float x, float y, float z, float u, float v, int light, Vec3 normal) {
        vertices.vertex(matrix.pose(), x, y, z)
                .color(255, 255, 255, 255)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(matrix.normal(), (float) normal.x, (float) normal.y, (float) normal.z)
                .endVertex();
    }
}
