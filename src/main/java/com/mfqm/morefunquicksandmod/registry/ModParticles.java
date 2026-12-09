package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModParticles {
    public static final DeferredRegister<ParticleType<?>> PARTICLES =
            DeferredRegister.create(ForgeRegistries.PARTICLE_TYPES, MFQM.MOD_ID);
    public static final RegistryObject<SimpleParticleType> MUD_BUBBLE =
            PARTICLES.register("mud_bubble", () -> new SimpleParticleType(false));
    public static final RegistryObject<ParticleType<StickyFootprintOptions>> STICKY_FOOTPRINT =
            PARTICLES.register("sticky_footprint", () -> new ParticleType<>(false, StickyFootprintOptions.DESERIALIZER) {
                @Override
                public Codec<StickyFootprintOptions> codec() {
                    return StickyFootprintOptions.CODEC;
                }
            });

    public record StickyFootprintOptions(int rgb, float yaw, boolean leftFoot) implements ParticleOptions {
        public static final Codec<StickyFootprintOptions> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("rgb").forGetter(StickyFootprintOptions::rgb),
                Codec.FLOAT.fieldOf("yaw").forGetter(StickyFootprintOptions::yaw),
                Codec.BOOL.fieldOf("left_foot").forGetter(StickyFootprintOptions::leftFoot)
        ).apply(instance, StickyFootprintOptions::new));

        @SuppressWarnings("deprecation")
        public static final ParticleOptions.Deserializer<StickyFootprintOptions> DESERIALIZER = new ParticleOptions.Deserializer<>() {
            @Override
            public StickyFootprintOptions fromCommand(ParticleType<StickyFootprintOptions> type, StringReader reader) throws CommandSyntaxException {
                reader.expect(' ');
                int rgb = reader.readInt();
                reader.expect(' ');
                float yaw = reader.readFloat();
                reader.expect(' ');
                boolean leftFoot = reader.readBoolean();
                return new StickyFootprintOptions(rgb, yaw, leftFoot);
            }

            @Override
            public StickyFootprintOptions fromNetwork(ParticleType<StickyFootprintOptions> type, FriendlyByteBuf buf) {
                return new StickyFootprintOptions(buf.readInt(), buf.readFloat(), buf.readBoolean());
            }
        };

        @Override
        public ParticleType<StickyFootprintOptions> getType() {
            return STICKY_FOOTPRINT.get();
        }

        @Override
        public void writeToNetwork(FriendlyByteBuf buf) {
            buf.writeInt(rgb);
            buf.writeFloat(yaw);
            buf.writeBoolean(leftFoot);
        }

        @Override
        @SuppressWarnings("deprecation")
        public String writeToString() {
            return String.format(Locale.ROOT, "%s %d %s %b",
                    BuiltInRegistries.PARTICLE_TYPE.getKey(getType()), rgb, Float.toString(yaw), leftFoot);
        }
    }

    public static void register(IEventBus bus) { PARTICLES.register(bus); }
    private ModParticles() {}
}
