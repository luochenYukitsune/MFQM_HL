package com.mfqm.morefunquicksandmod.mixin;

import com.mfqm.morefunquicksandmod.worldgen.VanillaStructureStickyBoards;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Places coated sticky boards right after a vanilla structure chunk finishes generating or /place finishes. */
@Mixin(StructureStart.class)
public abstract class StructureStartMixin {
    @Inject(method = "placeInChunk", at = @At("TAIL"))
    private void mfqm$placeVanillaStructureStickyBoards(
            WorldGenLevel level,
            StructureManager structureManager,
            ChunkGenerator generator,
            RandomSource random,
            BoundingBox chunkBox,
            ChunkPos chunkPos,
            CallbackInfo ci) {
        VanillaStructureStickyBoards.onStructurePlaced((StructureStart) (Object) this, level, chunkBox, chunkPos);
    }
}
