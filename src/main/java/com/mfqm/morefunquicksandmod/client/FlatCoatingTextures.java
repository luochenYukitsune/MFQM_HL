package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.MFQM;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.LinkedHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** Keeps the six-face distant/flat LOD while baking fade/intensity into texture alpha. */
final class FlatCoatingTextures {
    private record Key(ResourceLocation source,int intensity,ResourceLocation skin,String part){}
    private static final class Entry {
        final ResourceLocation texture;
        long used;
        Entry(ResourceLocation texture){this.texture=texture;used=frame;}
    }
    private static final LinkedHashMap<Key,Entry> CACHE=new LinkedHashMap<>(32,.75F,true);
    private static long frame;
    static void beginFrame() {
        frame++;
        if(CACHE.size()<=64)return;
        // Never release a texture retained by a current or immediately preceding deferred draw.
        var iterator=CACHE.entrySet().iterator();
        while(iterator.hasNext() && CACHE.size()>64) {
            var entry=iterator.next().getValue();
            if(entry.used>=frame-1)continue;
            Minecraft.getInstance().getTextureManager().release(entry.texture);iterator.remove();
        }
    }
    static void clear(){for(var entry:CACHE.values())Minecraft.getInstance().getTextureManager().release(entry.texture);CACHE.clear();}
    static ResourceLocation texture(ResourceLocation source,double opacity) {
        int intensity=(int)Math.round(CompatMath.clamp(opacity,0,8)*128);
        var key=new Key(source,intensity,null,"");var old=CACHE.get(key);
        if(old!=null){old.used=frame;return old.texture;}
        try(var stream=Minecraft.getInstance().getResourceManager().getResourceOrThrow(source).open()) {
            var image=NativeImage.read(stream);double factor=intensity/128.;
            for(int y=0;y<image.getHeight();y++)for(int x=0;x<image.getWidth();x++) {
                int pixel=image.getPixelRGBA(x,y),alpha=(int)CompatMath.clamp(Math.round((pixel>>>24)*factor),0,255);
                image.setPixelRGBA(x,y,pixel&0xffffff|alpha<<24);
            }
            // RenderType memoizes by ResourceLocation permanently: reuse an ID after eviction/reload.
            var id=MFQM.id("runtime/flat_coating/"+source.getNamespace()+"/"+source.getPath()+"/"+intensity);
            try{Minecraft.getInstance().getTextureManager().register(id,new DynamicTexture(image));}
            catch(RuntimeException error){image.close();throw error;}
            CACHE.put(key,new Entry(id));return id;
        }catch(IOException | RuntimeException error){MFQM.LOGGER.warn("Unable to bake flat coating alpha {}",source,error);return null;}
    }
    /** Six native clothing faces, with both coating coverage and skin cutouts in texture alpha. */
    static ResourceLocation outerTexture(ResourceLocation source,ResourceLocation skin,String part,double opacity,java.util.function.IntBinaryOperator mask) {
        int intensity=(int)Math.round(CompatMath.clamp(opacity,0,8)*128);
        var key=new Key(source,intensity,skin,part);var old=CACHE.get(key);
        if(old!=null){old.used=frame;return old.texture;}
        var image=new NativeImage(64,64,true);
        try {
            for(int y=0;y<64;y++)for(int x=0;x<64;x++) {
                int color=mask.applyAsInt(x,y),skinAlpha=NativeSkinSurface.skinAlpha(skin,(x+.5)/64.,(y+.5)/64.);
                // Match the detailed surface path: skin alpha selects present pixels;
                // the material itself determines film opacity at both LODs.
                int alpha=skinAlpha<32?0:(int)CompatMath.clamp(Math.round((color>>>24)*(intensity/128.)),0,255);
                image.setPixelRGBA(x,y,argbToAbgr(color&0xffffff|alpha<<24));
            }
            var id=MFQM.id("runtime/outer_coating/"+source.getNamespace()+"/"+source.getPath()+"/"+skin.getNamespace()+"/"+skin.getPath()+"/"+part+"/"+intensity);
            Minecraft.getInstance().getTextureManager().register(id,new DynamicTexture(image));
            CACHE.put(key,new Entry(id));return id;
        }catch(RuntimeException error){image.close();MFQM.LOGGER.warn("Unable to bake clothing coating alpha {}",source,error);return null;}
    }
    private static int argbToAbgr(int argb){return (argb&0xff00ff00)|((argb&0xff)<<16)|((argb>>>16)&0xff);}
    private FlatCoatingTextures(){}
}
