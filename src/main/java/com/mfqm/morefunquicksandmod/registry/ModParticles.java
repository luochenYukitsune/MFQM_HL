package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE, MFQM.MOD_ID);
    public static final DeferredHolder<ParticleType<?>, SimpleParticleType> MUD_BUBBLE =
            PARTICLES.register("mud_bubble", () -> new SimpleParticleType(false));
    public static final DeferredHolder<ParticleType<?>, ParticleType<StickyFootprintOptions>> STICKY_FOOTPRINT =
            PARTICLES.register("sticky_footprint", () -> new ParticleType<>(false) {
                @Override
                public MapCodec<StickyFootprintOptions> codec() {
                    return StickyFootprintOptions.CODEC;
                }

                @Override
                public StreamCodec<? super RegistryFriendlyByteBuf, StickyFootprintOptions> streamCodec() {
                    return StickyFootprintOptions.STREAM_CODEC;
                }
            });

    public record StickyFootprintOptions(int rgb, float yaw, boolean leftFoot) implements ParticleOptions {
        public static final MapCodec<StickyFootprintOptions> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.INT.fieldOf("rgb").forGetter(StickyFootprintOptions::rgb),
                Codec.FLOAT.fieldOf("yaw").forGetter(StickyFootprintOptions::yaw),
                Codec.BOOL.fieldOf("left_foot").forGetter(StickyFootprintOptions::leftFoot)
        ).apply(instance, StickyFootprintOptions::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, StickyFootprintOptions> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, StickyFootprintOptions::rgb,
                ByteBufCodecs.FLOAT, StickyFootprintOptions::yaw,
                ByteBufCodecs.BOOL, StickyFootprintOptions::leftFoot,
                StickyFootprintOptions::new
        );

        @Override
        public ParticleType<StickyFootprintOptions> getType() {
            return STICKY_FOOTPRINT.get();
        }
    }

    private ModParticles() {}
}
