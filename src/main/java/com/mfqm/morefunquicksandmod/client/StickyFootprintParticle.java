package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.registry.ModParticles;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.particle.SpriteSet;
import net.minecraft.client.renderer.state.QuadParticleRenderState;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import org.joml.Quaternionf;

/** Flat ground-aligned translucent footprint left by walking with sticky or muddy residue. */
public final class StickyFootprintParticle extends SingleQuadParticle {
    private static final float BASE_ALPHA = 0.85F;
    private static final int DEFAULT_LIFETIME = 140;

    private final float yawRad;
    private final boolean leftFoot;

    private StickyFootprintParticle(ClientLevel level, double x, double y, double z,
                                    TextureAtlasSprite sprite, int rgb, float yawDeg, boolean leftFoot) {
        super(level, x, y, z, sprite);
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
    public void extract(QuadParticleRenderState state, Camera camera, float partialTick) {
        float progress = Mth.clamp((this.age + partialTick) / Math.max(1.0F, this.lifetime), 0.0F, 1.0F);
        float fade = progress <= 0.3F ? 1.0F : 1.0F - (progress - 0.3F) / 0.7F;
        this.alpha = BASE_ALPHA * fade * fade;
        if (this.alpha <= 0.005F) return;
        Quaternionf rotation = new Quaternionf()
                .rotationY((float) Math.PI - this.yawRad)
                .rotateX(-Mth.HALF_PI);
        this.extractRotatedQuad(state, camera, rotation, partialTick);
    }

    @Override
    public Layer getLayer() {
        return Layer.TRANSLUCENT;
    }

    public static final class Provider implements ParticleProvider<ModParticles.StickyFootprintOptions> {
        private final SpriteSet sprites;

        public Provider(SpriteSet sprites) {
            this.sprites = sprites;
        }

        @Override
        public Particle createParticle(ModParticles.StickyFootprintOptions options, ClientLevel level,
                                       double x, double y, double z,
                                       double xd, double yd, double zd, RandomSource random) {
            return new StickyFootprintParticle(level, x, y, z, this.sprites.get(random),
                    options.rgb(), options.yaw(), options.leftFoot());
        }
    }
}
