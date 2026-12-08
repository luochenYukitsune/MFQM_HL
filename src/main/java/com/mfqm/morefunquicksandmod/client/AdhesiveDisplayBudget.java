package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.ModConfig;
import com.mfqm.morefunquicksandmod.entity.AdhesiveTetherEntity;
import net.minecraft.world.level.Level;
import java.util.HashMap;
import java.util.Map;

/** One bounded lookup per target per tick, independent of the cosmetic strand density. */
final class AdhesiveDisplayBudget {
    record Allocation(int density,int totalStrands){}
    private record Selection(long tick,Map<Integer,Integer> rankById,int groups){}
    private static final Map<Integer,Selection> CACHE=new HashMap<>();
    private static java.lang.ref.WeakReference<Level> world=new java.lang.ref.WeakReference<>(null);
    static boolean visible(AdhesiveTetherEntity entity) {
        return density(entity)>0;
    }
    static int density(AdhesiveTetherEntity entity) {
        return allocate(entity).density();
    }
    static Allocation allocate(AdhesiveTetherEntity entity) {
        var level=entity.level();if(world.get()!=level){CACHE.clear();world=new java.lang.ref.WeakReference<>(level);}
        var target=entity.target();if(target==null)return new Allocation(0,0);
        var family=CoatingAppearance.family(entity.material());
        int globalLimit=ModConfig.CLIENT.strandDisplayLimit.get();
        int limit=Math.min(globalLimit,ModConfig.CLIENT.visuals(family).strands().get());
        if(limit==0)return new Allocation(0,0);
        long tick=level.getGameTime();var selection=CACHE.get(target.getId());
        if(selection==null || selection.tick()!=tick) {
            if(CACHE.size()>256)CACHE.clear();
            var sorted=level.getEntitiesOfClass(AdhesiveTetherEntity.class,target.getBoundingBox().inflate(20),a->a.target()==target)
                    .stream().sorted(java.util.Comparator.comparing(AdhesiveTetherEntity::breaking)
                            .thenComparing(java.util.Comparator.comparingInt(AdhesiveTetherEntity::getId).reversed()))
                    .limit(72).toList();
            var rankById=new HashMap<Integer,Integer>(sorted.size()*2+1);
            for(int i=0;i<sorted.size();i++)rankById.put(sorted.get(i).getId(),i);
            int groups=Math.min(globalLimit,sorted.size());
            selection=new Selection(tick,rankById,groups);CACHE.put(target.getId(),selection);
        }
        Integer rank=selection.rankById().get(entity.getId());
        if(rank==null || rank>=limit || selection.groups()==0)return new Allocation(0,0);
        int perGroup=CompactStrandStyle.density(ModConfig.CLIENT.strandDensity.get(),selection.groups());
        return new Allocation(perGroup,perGroup*selection.groups());
    }
    private AdhesiveDisplayBudget(){}
}
