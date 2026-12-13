package com.mfqm.morefunquicksandmod.mixin;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.nio.ByteBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Read the current write cursor and format without flushing, wrapping or changing a consumer. */
@Mixin(BufferBuilder.class)
public interface YsmBufferAccess {
    @Accessor("buffer") ByteBuffer mfqm$buffer();
    @Accessor("nextElementByte") int mfqm$cursor();
    @Accessor("vertices") int mfqm$count();
    @Accessor("mode") VertexFormat.Mode mfqm$mode();
    @Accessor("format") VertexFormat mfqm$format();
}
