package com.mfqm.morefunquicksandmod.entity;

import com.mfqm.morefunquicksandmod.MFQM;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = MFQM.MOD_ID)
public final class CaptureEvents {
    @SubscribeEvent public static void mounting(EntityMountEvent event) {
        if (event.isDismounting() && event.getEntityMounting().isAlive() && !event.getEntityMounting().isSpectator()
                && event.getEntityBeingMounted() instanceof BlobEntity blob && blob.preventsDismount()) event.setCanceled(true);
    }
    private CaptureEvents() {}
}
