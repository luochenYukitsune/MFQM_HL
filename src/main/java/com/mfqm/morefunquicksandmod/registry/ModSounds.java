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

    public static final RegistryObject<SoundEvent> GLUE_ENTER = sound("glue.enter");
    public static final RegistryObject<SoundEvent> GLUE_WADE = sound("glue.wade");
    public static final RegistryObject<SoundEvent> GLUE_STRUGGLE = sound("glue.struggle");
    public static final RegistryObject<SoundEvent> GLUE_STRETCH = sound("glue.stretch");
    public static final RegistryObject<SoundEvent> GLUE_SNAP = sound("glue.snap");
    public static final RegistryObject<SoundEvent> GLUE_POUR = sound("glue.pour");
    public static final RegistryObject<SoundEvent> GLUE_SCOOP = sound("glue.scoop");
    public static final RegistryObject<SoundEvent> GLUE_BOOT_STUCK = sound("glue.boot_stuck");
    public static final RegistryObject<SoundEvent> GLUE_BOOT_RECOVER = sound("glue.boot_recover");
    public static final RegistryObject<SoundEvent> GLUE_SOLE_STEP = sound("glue.sole_step");
    public static final RegistryObject<SoundEvent> GLUE_SCRAPE = sound("glue.scrape");

    public static final RegistryObject<SoundEvent> STICKY_BOARD_PLACE = sound("sticky_board.place");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_BREAK = sound("sticky_board.break");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_STEP = sound("sticky_board.step");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_REVEAL = sound("sticky_board.reveal");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_STRUGGLE = sound("sticky_board.struggle");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_RELEASE = sound("sticky_board.release");
    public static final RegistryObject<SoundEvent> STICKY_BOARD_COAT = sound("sticky_board.coat");

    public static final RegistryObject<SoundEvent> STRUGGLE_MUD = sound("struggle.mud");
    public static final RegistryObject<SoundEvent> STRUGGLE_SAND = sound("struggle.sand");
    public static final RegistryObject<SoundEvent> STRUGGLE_RESIN = sound("struggle.resin");
    public static final RegistryObject<SoundEvent> STRUGGLE_WEB = sound("struggle.web");
    public static final RegistryObject<SoundEvent> STRUGGLE_LIQUID = sound("struggle.liquid");

    private static RegistryObject<SoundEvent> sound(String id) {
        return SOUNDS.register(id, () -> SoundEvent.createVariableRangeEvent(MFQM.id(id)));
    }

    public static void register(IEventBus bus) { SOUNDS.register(bus); }
    private ModSounds() {}
}
