package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModSounds {
    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MFQM.MOD_ID);
    public static final RegistryObject<SoundEvent> BEE_SAY = SOUNDS.register("mob.bee.say",
            () -> SoundEvent.createVariableRangeEvent(MFQM.id("mob.bee.say")));
    public static final RegistryObject<SoundEvent> BEE_HURT = SOUNDS.register("mob.bee.hurt",
            () -> SoundEvent.createVariableRangeEvent(MFQM.id("mob.bee.hurt")));
    public static void register(IEventBus bus) { SOUNDS.register(bus); }
    private ModSounds() {}
}
