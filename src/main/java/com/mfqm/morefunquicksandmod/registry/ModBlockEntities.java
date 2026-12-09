package com.mfqm.morefunquicksandmod.registry;

import com.mfqm.morefunquicksandmod.MFQM;
import com.mfqm.morefunquicksandmod.blockentity.MechanismBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import java.util.LinkedHashMap;
import java.util.Map;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MFQM.MOD_ID);
    private static final Map<String, RegistryObject<BlockEntityType<MechanismBlockEntity>>> TYPES = new LinkedHashMap<>();
    static {
        for (String id : new String[]{"lure", "blossom", "larvae", "meat_wall"}) {
            TYPES.put(id, BLOCK_ENTITIES.register(id, () -> BlockEntityType.Builder.of(
                    (pos, state) -> new MechanismBlockEntity(id, pos, state), ModBlocks.byId(id)).build(null)));
        }
    }
    public static BlockEntityType<MechanismBlockEntity> byId(String id) { return TYPES.get(id).get(); }
    public static void register(IEventBus bus) { BLOCK_ENTITIES.register(bus); }
    private ModBlockEntities() {}
}
