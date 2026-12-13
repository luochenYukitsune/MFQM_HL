package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.registry.ModParticles;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Flat ground-aligned translucent footprint left by walking with sticky or muddy residue. */
public final class StickyFootprintParticle extends TextureSheetParticle {
    private static final float BASE_ALPHA = 0.85F;
    private static final int DEFAULT_LIFETIME = 140;

    private final float yawRad;
    private final boolean leftFoot;

    private StickyFootprintParticle(ClientLevel level, double x, double y, double z,
                                    SpriteSet sprites, int rgb, float yawDeg, boolean leftFoot) {
        super(level, x, y, z);
        this.pickSprite(sprites);
        this.hasPhysics = false;
        this.gravity = 0.0F;
        this.xd = 0.0;
        this.yd = 0.0;
        this.zd = 0.0;
        this.setSize(0.2F, 0.02F);
        this.quadSize = 0.16F;
        this.lifetime = DEFAULT_LIFETIME;
        this.rCol = ((rgb >> 16) & 0xFF) / 255.0F;
        this.gCol = ((rgb >> 8) & 0xFF) / 255.0F;
        this.bCol = (rgb & 0xFF) / 255.0F;
        this.alpha = BASE_ALPHA;
        this.yawRad = yawDeg * Mth.DEG_TO_RAD;
        this.leftFoot = leftFoot;
    }

    @Override
    public void tick() {
        this.xo = this.x;
        this.yo = this.y;
        this.zo = this.z;
        if (this.age++ >= this.lifetime) {
            this.remove();
        }
    }

    @Override
    protected float getU0() {
        return this.leftFoot ? super.getU1() : super.getU0();
    }

    @Override
    protected float getU1() {
        return this.leftFoot ? super.getU0() : super.getU1();
    }

    @Override
    public void render(VertexConsumer vertices, Camera camera, float partialTick) {
        float progress = Mth.clamp((this.age + partialTick) / Math.max(1.0F, this.lifetime), 0.0F, 1.0F);
        float fade = progress <= 0.3F ? 1.0F : 1.0F - (progress - 0.3F) / 0.7F;
        this.alpha = BASE_ALPHA * fade * fade;
        if (this.alpha <= 0.005F) return;

        Vec3 cam = camera.getPosition();
        float px = (float) (Mth.lerp(partialTick, this.xo, this.x) - cam.x());
        float py = (float) (Mth.lerp(partialTick, this.yo, this.y) - cam.y());
        float pz = (float) (Mth.lerp(partialTick, this.zo, this.z) - cam.z());

        Quaternionf rotation = new Quaternionf()
                .rotationY((float) Math.PI - this.yawRad)
                .rotateX(-Mth.HALF_PI);

        Vector3f[] corners = new Vector3f[]{
                new Vector3f(-1.0F, -1.0F, 0.0F),
                new Vector3f(-1.0F, 1.0F, 0.0F),
                new Vector3f(1.0F, 1.0F, 0.0F),
                new Vector3f(1.0F, -1.0F, 0.0F)
        };
        float size = this.getQuadSize(partialTick);
        for (Vector3f corner : corners) {
            corner.rotate(rotation).mul(size).add(px, py, pz);
        }

        float u0 = this.getU0();
        float u1 = this.getU1();
        float v0 = this.getV0();
        float v1 = this.getV1();
        int light = this.getLightColor(partialTick);

        // The particle sheet culls back faces. Wind the quad toward +Y, keeping the toe UVs forward.
        vertices.vertex(corners[0].x(), corners[0].y(), corners[0].z()).uv(u1, v1).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(light).endVertex();
        vertices.vertex(corners[3].x(), corners[3].y(), corners[3].z()).uv(u0, v1).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(light).endVertex();
        vertices.vertex(corners[2].x(), corners[2].y(), corners[2].z()).uv(u0, v0).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(light).endVertex();
        vertices.vertex(corners[1].x(), corners[1].y(), corners[1].z()).uv(u1, v0).color(this.rCol, this.gCol, this.bCol, this.alpha).uv2(light).endVertex();
    }

    @Override
    public ParticleRenderType getRenderType() {
        return ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<ModParticles.StickyFootprintOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(ModParticles.StickyFootprintOptions options, ClientLevel level,
                                       double x, double y, double z,
                                       double xd, double yd, double zd) {
            return new StickyFootprintParticle(level, x, y, z, this.sprites,
                    options.rgb(), options.yaw(), options.leftFoot());
        }
    }
}
