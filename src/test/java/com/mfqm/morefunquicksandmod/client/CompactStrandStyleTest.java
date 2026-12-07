package com.mfqm.morefunquicksandmod.client;

import java.util.HashSet;

public final class CompactStrandStyleTest {
    private static int checks;
    public static void main(String[] args) {
        // Default glue snap distances (2.5 horizontal / 4.0 vertical): stay fully visible up to 85%.
        check(CompactStrandStyle.opacity(.2,.4,2.5,4)==1,"near-foot strands remain visible");
        check(CompactStrandStyle.opacity(.65,1.15,2.5,4)==1,"strands beyond old compact cutoff stay visible");
        check(CompactStrandStyle.opacity(1.2,3.4,2.5,4)==1,"strands stay visible across activity radius and 85% vertical reach");
        check(CompactStrandStyle.opacity(2.45,.4,2.5,4)>0 && CompactStrandStyle.opacity(2.45,.4,2.5,4)<1,"horizontal fade near snap limit prevents a hard pop");
        check(CompactStrandStyle.opacity(2.5,0,2.5,4)>0,"strands remain visible right at configured horizontal snap distance");
        check(CompactStrandStyle.opacity(.2,3.9,2.5,4)>0 && CompactStrandStyle.opacity(.2,3.9,2.5,4)<1,"vertical fade near snap limit prevents a hard pop");
        check(CompactStrandStyle.opacity(0,4,2.5,4)>0,"strands remain visible right at configured vertical snap distance");
        check(CompactStrandStyle.opacity(2.5+CompactStrandStyle.HORIZONTAL_MARGIN,0,2.5,4)==0,"strands vanish past horizontal snap distance plus margin");
        check(CompactStrandStyle.opacity(0,4+CompactStrandStyle.VERTICAL_MARGIN,2.5,4)==0,"strands vanish past vertical snap distance plus margin");
        // Custom larger configured limits (e.g., 6.0 / 10.0) expand visual reach accordingly.
        check(CompactStrandStyle.opacity(5,8,6,10)==1,"larger configured break limits keep long strands visible");
        check(CompactStrandStyle.opacity(6,10,6,10)>0,"strands remain visible up to custom configured snap limits");
        check(CompactStrandStyle.opacity(6+CompactStrandStyle.HORIZONTAL_MARGIN,0,6,10)==0,"custom horizontal limit still caps extreme stretch");
        // Minimum tiny limits (.566 / .25) remain monotonic and non-zero up to snap distance.
        check(CompactStrandStyle.opacity(.566,.25,.566,.25)>0,"tiny configured limits stay visible until snap");
        check(CompactStrandStyle.opacity(0,-.5,2.5,4)==CompactStrandStyle.opacity(0,.5,2.5,4),"vertical fade is symmetric");
        check(CompactStrandStyle.opacity(Double.NaN,0,2.5,4)==0,"invalid endpoints cannot reach the vertex buffer");
        check(CompactStrandStyle.opacity(0,0,0,4)==0 && CompactStrandStyle.opacity(0,0,2.5,-1)==0,"non-positive limits yield zero opacity");
        check(CompactStrandStyle.MAX_DENSITY==128,"64 contacts can display up to 8192 complete strands");
        check(CompactStrandStyle.density(8,2)==32,"fresh contact looks denser immediately");
        check(CompactStrandStyle.density(8,64)==8,"full default contact budget still tops out at 512");
        for(int base:new int[]{1,8,32,128})for(int groups=1;groups<=64;groups++)
            check(CompactStrandStyle.density(base,groups)*groups<=base*64,"adaptive density never exceeds the configured total budget");
        var identities=new HashSet<Long>();
        for(int contact=1;contact<=64;contact++)for(int i=0;i<128;i++)
            check(identities.add(CompactStrandStyle.seed(contact,i)),"larger density must not reuse another contact's random seed");
        for(long seed:new long[]{0,1,-1,17,Long.MAX_VALUE}) {
            var ends=new HashSet<Double>();
            for(int i=0;i<CompactStrandStyle.MAX_DENSITY;i++) {
                double angle=CompactStrandStyle.angle(seed,i);
                check(Double.isFinite(angle),"independent root direction stays finite");ends.add(angle%(Math.PI*2));
                check(angle==CompactStrandStyle.angle(seed,i),"root spread is stable across frames");
            }
            check(ends.size()==CompactStrandStyle.MAX_DENSITY,"independent strands do not stack every root on one line");
        }
        System.out.println("CompactStrandStyle: "+checks+" behavioral checks passed");
    }
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
