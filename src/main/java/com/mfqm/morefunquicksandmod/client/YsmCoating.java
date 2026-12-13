package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.mixin.YsmBufferAccess;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Method;
import java.nio.ByteOrder;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import static com.mfqm.morefunquicksandmod.client.YsmGeometry.STRIDE;

/** Reuse the submitted body's UVs, including cutouts. No model files or shader programs are changed. */
final class YsmCoating {
    private static Method originalBuffer;
    private final float[] polygon = new float[YsmFaceMask.MAX_POINTS * STRIDE];
    private float[] vertices = new float[0];
    private VertexFormat format;
    private int start, first, uv, color, size;
    private byte[] alpha = new byte[0];

    private static BufferBuilder builder(VertexConsumer consumer) throws ReflectiveOperationException {
        if (consumer instanceof BufferBuilder buffer) return buffer;
        if (!consumer.getClass().getName().equals("me.jellysquid.mods.sodium.client.render.vertex.buffer.SodiumBufferBuilder"))
            return null;
        if (originalBuffer == null) originalBuffer = consumer.getClass().getMethod("getOriginalBufferBuilder");
        return (BufferBuilder) originalBuffer.invoke(consumer);
    }

    void begin(VertexConsumer consumer) throws ReflectiveOperationException {
        size = 0;
        format = null;
        BufferBuilder builder = builder(consumer);
        if (builder == null || !builder.building()) return;
        var read = (YsmBufferAccess) builder;
        var candidate = read.mfqm$format();
        var elements = candidate.getElements();
        if (read.mfqm$mode() != VertexFormat.Mode.QUADS || elements.isEmpty()
                || !elements.get(0).equals(DefaultVertexFormat.ELEMENT_POSITION)) return;
        int index = elements.indexOf(DefaultVertexFormat.ELEMENT_UV0);
        if (index < 0) return;
        uv = candidate.getOffset(index);
        int rgba = elements.indexOf(DefaultVertexFormat.ELEMENT_COLOR);
        color = rgba < 0 ? -1 : candidate.getOffset(rgba);
        start = read.mfqm$cursor();
        first = read.mfqm$count();
        format = candidate;
    }

    void end(VertexConsumer consumer, Matrix4f inverse) throws ReflectiveOperationException {
        if (format == null) return;
        BufferBuilder builder = builder(consumer);
        if (builder == null || !builder.building()) return;
        var read = (YsmBufferAccess) builder;
        int count = read.mfqm$count() - first;
        int bytes = format.getVertexSize();
        if (read.mfqm$format() != format || count <= 0 || count > YsmGeometry.MAX_VERTICES
                || read.mfqm$cursor() - start != count * bytes) return;
        if (vertices.length < count * STRIDE) vertices = new float[count * STRIDE];
        var source = read.mfqm$buffer().asReadOnlyBuffer().order(ByteOrder.nativeOrder());
        if (!YsmGeometry.copy(source, start, count, bytes, uv, inverse, vertices)) return;
        if (alpha.length < count / 4) alpha = new byte[count / 4];
        for (int q = 0; q < count / 4; q++) {
            // A YSM bone may hide or fade its faces even if its skin is opaque.
            alpha[q] = color < 0 ? (byte) 255 : source.get(start + q * 4 * bytes + color + 3);
        }
        size = count * STRIDE;
    }

    private static Vector3f point(float[] polygon, int i, Vector3f dest) {
        return dest.set(polygon[i], polygon[i+1], polygon[i+2]);
    }

    boolean draw(PoseStack.Pose pose, MultiBufferSource buffers, int light, ResourceLocation texture,
              MuddyPlayerLayer.Coating coat, float height, YsmResidue residue, float depth,
              boolean detailed) {
        if (size == 0) return false;
        String family = CoatingAppearance.family(coat.material());
        boolean granular = family.equals("mud");
        var settings = ModConfig.CLIENT.visuals(family);
        double opacity = ModConfig.CLIENT.coatingOpacity.get() * settings.opacity().get()
                * CoatingAppearance.materialOpacity(coat.material()) * (granular ? .82 : .54);
        int tint = CoatingAppearance.tint(0xffffffff, coat.color(), opacity);
        if ((tint >>> 24) == 0) return false;
        float lift = .0008f;
        if (detailed && ModConfig.CLIENT.glueCoating3d.get()) {
            lift += (float) (ModConfig.CLIENT.coatingThickness.get() * settings.thickness().get() * .0004);
        }
        if (residue != null) residue.prepare(vertices, size, coat.level(), height, depth, alpha);
        VertexConsumer out = null;
        int vertexOpacity = tint >>> 24;
        Vector3f a = new Vector3f(), normal = new Vector3f(), edge = new Vector3f();
        for (int i = 0; i < size; i += 4 * STRIDE) {
            int faceAlpha = alpha[i / (4 * STRIDE)] & 255;
            if (faceAlpha == 0) continue;
            int layers = residue == null ? 1 : residue.layers(i);
            if (layers == 0) continue;
            int n = residue == null ? YsmGeometry.clip(vertices, i, height, polygon)
                    : residue.clip(vertices, i, 0, polygon);
            if (layers == 1 && n < 3) continue;
            point(vertices, i, a);
            point(vertices, i + STRIDE, normal).sub(a).cross(point(vertices, i + 2 * STRIDE, edge).sub(a));
            if (normal.lengthSquared() < 1e-14f) continue;
            normal.normalize();
            if (out == null) {
                // Preserve full fade precision and reuse the same mask across players
                // unless an active shader pack may discard entity vertex alpha.
                boolean bakeAlpha = ShaderCompatibility.active();
                var mask = YsmFilmTextures.mask(texture, granular, bakeAlpha ? vertexOpacity : 255);
                if (bakeAlpha && !texture.equals(mask)) vertexOpacity = 255;
                out = buffers.getBuffer(RenderType.entityTranslucentCull(mask));
            }
            int color = (tint & 0x00ffffff) | (vertexOpacity * faceAlpha / 255 << 24);
            if (detailed && !granular) {
                pose.normal().transform(normal, edge).normalize();
                color = YsmSurface.sheen(color, edge.x, edge.y, edge.z);
            }
            for (int layer = 0; layer < layers; layer++) {
                if (layer != 0) n = residue.clip(vertices, i, layer, polygon);
                if (n < 3 || n > YsmFaceMask.MAX_POINTS) continue;
                // Preserve QUADS batching even for a clipped polygon with an odd vertex count.
                for (int k = 1; k + 1 < n; k += 2) {
                    for (int j = 0; j < 4; j++) {
                        int p = (j == 0 ? 0 : Math.min(n-1, k+j-1)) * STRIDE;
                        out.vertex(pose.pose(), polygon[p] + normal.x * lift,
                                        polygon[p+1] + normal.y * lift, polygon[p+2] + normal.z * lift)
                                .color(color).uv(polygon[p+3], polygon[p+4])
                                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                                .normal(pose.normal(), normal.x, normal.y, normal.z).endVertex();
                    }
                }
            }
        }
        return out != null;
    }
}
