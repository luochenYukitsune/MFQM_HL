package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.CompatMath;
import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Vec;
import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Quad;
import java.util.ArrayList;
import java.util.List;

/** Cosmetic wet-film geometry in world blocks, independent of entities and physics. */
public final class WetAdhesiveStyle {
    public record Frame(Vec center,Vec up,Vec right,Vec front,double halfWidth,double halfDepth,double calfHeight) {
        public Frame(Vec center,Vec up,Vec right,Vec front,double halfWidth,double halfDepth) {
            this(center,up,right,front,halfWidth,halfDepth,.28);
        }
    }
    public record Root(Vec point,double radius) {}
    public static final double THICKNESS=.003;
    private static final double[][] EDGE={{1,1},{0,1},{-1,1},{-1,0},{-1,-1},{0,-1},{1,-1},{1,0}};
    private static final double[] COS=new double[6],SIN=new double[6];
    static {
        for(int side=0;side<6;side++) {
            double angle=side*Math.PI/3;
            COS[side]=Math.cos(angle);SIN[side]=Math.sin(angle);
        }
    }
    /** Allocation-free streaming sink for high-density strand meshes. */
    public interface QuadSink {
        void accept(double ax,double ay,double az,double bx,double by,double bz,
                    double cx,double cy,double cz,double dx,double dy,double dz,
                    double nx,double ny,double nz,int color);
    }
    public static boolean isBoardMaterial(String material) {return "sticky_board".equals(material);}
    public static double height(double depth) {return height(depth,"glue");}
    public static double height(double depth,String material) {
        if(!Double.isFinite(depth))return 0;
        if(isBoardMaterial(material))return .025;
        return .035+.325*CompatMath.clamp(depth/1.15,0,1);
    }
    public static double width(double length,int variation) {return (.010+.006*CompactStrandStyle.variation(Integer.toUnsignedLong(variation)^0x8EBC6AF09C88C6E3L))/Math.sqrt(1+Math.max(0,length-.35)*1.2);}
    public static double width(double length,int variation,String material) {
        return width(length,variation)*("glue".equals(material) || "sticky_board".equals(material)?3:1);
    }
    public static double rootWidth(double footWidth,double horizontalLimit) {
        if(!Double.isFinite(footWidth) || footWidth<=0 || Double.isNaN(horizontalLimit))return 0;
        return Math.min(footWidth*2.0,Math.max(footWidth,horizontalLimit));
    }
    public static double taper(double t) {double remaining=1-CompatMath.clamp(t,0,1);return .92+.08*remaining*remaining;}
    public static double sag(double length) {return Math.min(Math.max(0,length)*.008,.002/(1+Math.max(0,length)*3));}
    public static double contraction(double progress){double remaining=1-CompatMath.clamp(progress,0,1);return remaining*remaining;}
    public static Vec endpoint(Frame f,double depth,long seed) {
        return endpoint(f,depth,seed,f.center.subtract(f.up));
    }
    public static Vec endpoint(Frame f,double depth,long seed,Vec root) {
        return endpoint(f,depth,seed,root,"glue");
    }
    /** Connect the surface facing this root, rather than selecting a random side of the leg. */
    public static Vec endpoint(Frame f,double depth,long seed,Vec root,String material) {
        Vec towards=root.subtract(f.center);double x=towards.dot(f.right),z=towards.dot(f.front);
        if(Math.abs(x)+Math.abs(z)<1e-8){x=0;z=1;}
        double halfWidth=f.halfWidth+THICKNESS,halfDepth=f.halfDepth+THICKNESS;
        double scale=1/Math.max(Math.abs(x)/halfWidth,Math.abs(z)/halfDepth);
        x*=scale;z*=scale;
        double offset=2*CompactStrandStyle.variation(seed^0x589965CC75374CC3L)-1;
        // Move along the continuous rectangle perimeter. Switching the random
        // offset axis at a corner would teleport attachments when the leg turns.
        double position;
        if(Math.abs(x)/halfWidth>=Math.abs(z)/halfDepth)
            position=x>=0?2*halfWidth+z+halfDepth:4*halfWidth+3*halfDepth-z;
        else position=z>=0?3*halfWidth+2*halfDepth-x:x+halfWidth;
        double perimeter=4*(halfWidth+halfDepth);
        position=(position+offset*Math.min(f.halfWidth,f.halfDepth)*.55+perimeter)%perimeter;
        if(position<=2*halfWidth){x=position-halfWidth;z=-halfDepth;}
        else if(position<=2*halfWidth+2*halfDepth){x=halfWidth;z=position-2*halfWidth-halfDepth;}
        else if(position<=4*halfWidth+2*halfDepth){x=3*halfWidth+2*halfDepth-position;z=halfDepth;}
        else{x=-halfWidth;z=4*halfWidth+3*halfDepth-position;}
        return f.center.add(f.right.scale(x)).add(f.front.scale(z))
                .add(f.up.scale(attachmentHeight(f,depth,seed,material)));
    }
    /** Sticky boards remain locked to the sole rim; fluids scale attachment reach smoothly with sinking depth. */
    public static double attachmentHeight(Frame f,double depth,long seed) {
        return attachmentHeight(f,depth,seed,"glue");
    }
    public static double attachmentHeight(Frame f,double depth,long seed,String material) {
        double calf=Math.max(0,f.calfHeight),variation=CompactStrandStyle.variation(seed^0x9E3779B97F4A7C15L);
        double soleLow=-Math.min(.018,calf*.15);
        if(isBoardMaterial(material)) {
            double soleHigh=Math.min(.022,calf*.18);
            return soleLow+(soleHigh-soleLow)*variation;
        }
        double maxReach=Math.min(height(depth,material),calf*1.35);
        double floor=soleLow*(1-CompatMath.clamp(depth/.35,0,1));
        if(CompactStrandStyle.variation(seed^0xD1B54A32D192ED03L)<.25) {
            return floor+(maxReach-floor)*(.78+.22*variation);
        }
        return floor+(maxReach-floor)*(.15+.65*variation);
    }
    private static double horizontalInset(double verticalRadius,double requestedRadius) {
        double expanded=Math.min(requestedRadius*2.0,.45);
        return Math.min(.48,Math.max(.035,Math.max(verticalRadius,expanded)+.006));
    }
    /** Local cell coordinates; a sphere around the full start cap stays below every fluid corner. */
    public static Root submergedRoot(Vec desired,double lowestHeight,double requestedRadius) {
        if(!Double.isFinite(lowestHeight+requestedRadius+desired.length()) || lowestHeight<=0 || requestedRadius<=0)return null;
        double radius=Math.min(requestedRadius,lowestHeight*.2),margin=.004;
        double low=radius+margin,high=lowestHeight-radius-margin;
        if(low>=high)return null;
        double inset=horizontalInset(radius,requestedRadius);
        // Lower the medium end, not the skin end. The whole cap still fits in shallow flowing cells and boards.
        return new Root(new Vec(CompatMath.clamp(desired.x(),inset,1-inset),CompatMath.clamp(Math.min(desired.y(),.06),low,high),CompatMath.clamp(desired.z(),inset,1-inset)),radius);
    }
    /** Independent roots share a contact cell, never a branching stem or an exposed cap. */
    public static Root submergedRoot(Vec desired,double lowestHeight,double requestedRadius,long seed,int index,int count) {
        if(count<1 || count>CompactStrandStyle.MAX_DENSITY || index<0 || index>=count)
            throw new IllegalArgumentException("Invalid strand density");
        var root=submergedRoot(desired,lowestHeight,requestedRadius);if(root==null || index==0)return root;
        double inset=horizontalInset(root.radius,requestedRadius),spread=Math.max(0,Math.min(.09,.5-inset));
        double x=CompatMath.clamp(root.point.x(),inset+spread,1-inset-spread),z=CompatMath.clamp(root.point.z(),inset+spread,1-inset-spread);
        double distance=spread*Math.sqrt(CompactStrandStyle.variation(seed^((index+1L)*0xD6E8FEB86659FD93L))),angle=CompactStrandStyle.angle(seed,index);
        return new Root(new Vec(x+distance*Math.cos(angle),root.point.y(),z+distance*Math.sin(angle)),root.radius);
    }
    public static List<Quad> film(Frame f,double depth,long seed) {
        return film(f,depth,seed,"glue");
    }
    public static List<Quad> film(Frame f,double depth,long seed,String material) {
        double height=Math.min(height(depth,material),Math.max(0,f.calfHeight)*1.35);if(height<=0)return List.of();var quads=new ArrayList<Quad>();
        for(int i=0;i<8;i++) {
            int j=(i+1)%8;
            Vec a=edge(f,i,-.025,THICKNESS),b=edge(f,j,-.025,THICKNESS),c=edge(f,j,height*.45,THICKNESS),d=edge(f,i,height*.45,THICKNESS);
            var normal=f.right.scale(EDGE[i][0]+EDGE[j][0]).add(f.front.scale(EDGE[i][1]+EDGE[j][1])).unit();
            add(quads,a,b,c,d,normal,0x38ffffff);
            Vec topJ=edge(f,j,height*edgeHeight(seed,j),THICKNESS),topI=edge(f,i,height*edgeHeight(seed,i),THICKNESS);
            add(quads,d,c,topJ,topI,normal,0x24ffffff);
            Vec innerA=edge(f,i,-.025,0),innerB=edge(f,j,-.025,0),innerC=edge(f,j,height*.45,0),innerD=edge(f,i,height*.45,0);
            Vec innerTopI=edge(f,i,height*edgeHeight(seed,i),0),innerTopJ=edge(f,j,height*edgeHeight(seed,j),0);
            add(quads,innerA,innerB,innerC,innerD,normal.scale(-1),0x18ffffff);
            add(quads,innerD,innerC,innerTopJ,innerTopI,normal.scale(-1),0x18ffffff);
            add(quads,innerTopI,innerTopJ,topJ,topI,f.up,0x32ffffff);
            add(quads,innerA,innerB,b,a,f.up.scale(-1),0x30ffffff);
        }
        // Narrow highlights are translucent and lit normally, never emissive.
        for(int side:new int[]{-1,1})for(int sign:new int[]{-1,1}) {
            var start=f.center.add(f.front.scale(side*(f.halfDepth+THICKNESS+.001))).add(f.right.scale(sign*f.halfWidth*.55));
            var across=f.right.scale(.002);var rise=f.up.scale(height*.65);
            add(quads,start.subtract(across),start.add(across),start.add(across).add(rise),start.subtract(across).add(rise),f.front.scale(side),0x16ffffff);
        }
        return List.copyOf(quads);
    }
    /** Closed flattened hexagonal strip: real thickness, without a round rope silhouette. */
    public static List<Quad> tube(Vec start,Vec end,int segments,double startRadius,double endRadius) {
        return tubeShape(start,end,segments,startRadius,endRadius,.30,0,1,Double.POSITIVE_INFINITY,null,null);
    }
    public static List<Quad> tube(Vec start,Vec end,int segments,double startRadius,double endRadius,long seed) {
        return tube(start,end,segments,startRadius,endRadius,seed,Double.POSITIVE_INFINITY);
    }
    public static List<Quad> tube(Vec start,Vec end,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit) {
        return seededTube(start,end,segments,startRadius,endRadius,seed,rootVerticalLimit,null,null);
    }
    private static List<Quad> seededTube(Vec start,Vec end,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit,SkinSurfaceContact.Hit skin,Frame leg) {
        double thickness=.23+.15*CompactStrandStyle.variation(seed^0xDB4F0B9175AE2165L);
        double bend=(CompactStrandStyle.variation(seed^0xBBE0563303A4615FL)-.5)*Math.min(.004,Math.min(startRadius,endRadius)*.18);
        double droop=.6+.8*CompactStrandStyle.variation(seed^0xA0F2EC75A1FE1575L);
        return tubeShape(start,end,segments,startRadius,endRadius,thickness,bend,droop,rootVerticalLimit,skin,leg);
    }
    public static void emitTube(Vec start,Vec end,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit,QuadSink sink) {
        seededEmitTube(start,end,segments,startRadius,endRadius,seed,rootVerticalLimit,null,null,sink);
    }
    private static void seededEmitTube(Vec start,Vec end,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit,SkinSurfaceContact.Hit skin,Frame leg,QuadSink sink) {
        double thickness=.23+.15*CompactStrandStyle.variation(seed^0xDB4F0B9175AE2165L);
        double bend=(CompactStrandStyle.variation(seed^0xBBE0563303A4615FL)-.5)*Math.min(.004,Math.min(startRadius,endRadius)*.18);
        double droop=.6+.8*CompactStrandStyle.variation(seed^0xA0F2EC75A1FE1575L);
        emitTubeShape(start,end,segments,startRadius,endRadius,thickness,bend,droop,rootVerticalLimit,skin,leg,sink);
    }
    /** The entire thick body end stays outside its real skin face, not just its center. */
    public static List<Quad> attachedTube(Vec start,SkinSurfaceContact.Hit end,Frame leg,int segments,double startRadius,double endRadius,long seed) {
        return attachedTube(start,end,leg,segments,startRadius,endRadius,seed,Double.POSITIVE_INFINITY);
    }
    public static List<Quad> attachedTube(Vec start,SkinSurfaceContact.Hit end,Frame leg,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit) {
        return seededTube(start,end.point(),segments,startRadius,endRadius,seed,rootVerticalLimit,end,leg);
    }
    public static void emitAttachedTube(Vec start,SkinSurfaceContact.Hit end,Frame leg,int segments,double startRadius,double endRadius,long seed,double rootVerticalLimit,QuadSink sink) {
        seededEmitTube(start,end.point(),segments,startRadius,endRadius,seed,rootVerticalLimit,end,leg,sink);
    }
    private static double len3(double x,double y,double z) {
        return Math.sqrt(x*x+y*y+z*z);
    }
    private static double outsideAxis(double px,double py,double pz,double rx,double ry,double rz,double rootLimit,
                                      double legCx,double legCy,double legCz,double legUx,double legUy,double legUz,
                                      double sx,double sy,double sz,double snx,double sny,double snz,int axis) {
        double dpx=px-rx,dpy=py-ry,dpz=pz-rz;
        if(len3(dpx,dpy,dpz)<=rootLimit
                || (px-legCx)*legUx+(py-legCy)*legUy+(pz-legCz)*legUz<-.035) {
            return axis==0?px:axis==1?py:pz;
        }
        double intrusion=(px-sx)*snx+(py-sy)*sny+(pz-sz)*snz;
        if(intrusion>=0)return axis==0?px:axis==1?py:pz;
        return axis==0?px-snx*intrusion:axis==1?py-sny*intrusion:pz-snz*intrusion;
    }
    private static double smoothStep(double x) {
        double u=CompatMath.clamp(x,0,1);
        return u*u*(3-2*u);
    }
    private static List<Quad> tubeShape(Vec start,Vec end,int segments,double startRadius,double endRadius,double thickness,double bend,double droop,double rootVerticalLimit,SkinSurfaceContact.Hit skin,Frame leg) {
        if(segments<1 || segments>6 || !Double.isFinite(startRadius+endRadius) || startRadius<=0 || endRadius<=0
                || Double.isNaN(rootVerticalLimit) || rootVerticalLimit<=0)
            throw new IllegalArgumentException("Invalid adhesive tube dimensions");
        Vec delta=end.subtract(start);double length=delta.length();
        if(!Double.isFinite(length) || length<1e-7)return List.of();
        var quads=new ArrayList<Quad>(segments*6+12);
        emitTubeShape(start,end,segments,startRadius,endRadius,thickness,bend,droop,rootVerticalLimit,skin,leg,
                (ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx,ny,nz,color)->quads.add(
                        new Quad(new Vec(ax,ay,az),new Vec(bx,by,bz),new Vec(cx,cy,cz),new Vec(dx,dy,dz),new Vec(nx,ny,nz),color)));
        return List.copyOf(quads);
    }
    private static void emitTubeShape(Vec start,Vec end,int segments,double startRadius,double endRadius,double thickness,double bend,double droop,double rootVerticalLimit,SkinSurfaceContact.Hit skin,Frame leg,QuadSink sink) {
        double sx=start.x(),sy=start.y(),sz=start.z();
        double dx=end.x()-sx,dy=end.y()-sy,dz=end.z()-sz;
        double length=len3(dx,dy,dz);
        if(!Double.isFinite(length) || length<1e-7)return;
        if(segments<1 || segments>6 || !Double.isFinite(startRadius+endRadius) || startRadius<=0 || endRadius<=0
                || Double.isNaN(rootVerticalLimit) || rootVerticalLimit<=0)
            throw new IllegalArgumentException("Invalid adhesive tube dimensions");
        double invLen=1/length;
        double ax=dx*invLen,ay=dy*invLen,az=dz*invLen;
        double rx=-az,ry=0,rz=ax;
        double rLen=len3(rx,0,rz);
        if(rLen<1e-8){rx=1;ry=0;rz=0;}else{double invR=1/rLen;rx*=invR;rz*=invR;}
        double ux=ay*rz-az*ry,uy=az*rx-ax*rz,uz=ax*ry-ay*rx;
        double invU=1/len3(ux,uy,uz);
        ux*=invU;uy*=invU;uz*=invU;

        int ringCount=segments+1;
        double[] cx=new double[ringCount],cy=new double[ringCount],cz=new double[ringCount];
        double[] ringX=new double[ringCount*6],ringY=new double[ringCount*6],ringZ=new double[ringCount*6];
        double sag=sag(length)*droop;
        for(int segment=0;segment<=segments;segment++) {
            double t=segment/(double)segments,horizontalRadius=(startRadius+(endRadius-startRadius)*t)*taper(t);
            double normalVertical=horizontalRadius*thickness;
            double clampedRootVertical=Math.min(normalVertical,rootVerticalLimit);
            double verticalRadius=clampedRootVertical+(normalVertical-clampedRootVertical)*smoothStep(t/.45);
            double curve=Math.sin(Math.PI*t);
            double bc=bend*curve;
            double centerX=sx+dx*t+rx*bc,centerY=sy+dy*t-sag*curve,centerZ=sz+dz*t+rz*bc;
            cx[segment]=centerX;cy[segment]=centerY;cz[segment]=centerZ;
            int base=segment*6;
            for(int side=0;side<6;side++) {
                double c=horizontalRadius*COS[side],s=verticalRadius*SIN[side];
                ringX[base+side]=centerX+rx*c+ux*s;
                ringY[base+side]=centerY+ry*c+uy*s;
                ringZ[base+side]=centerZ+rz*c+uz*s;
            }
        }
        double[] clipX=ringX,clipY=ringY,clipZ=ringZ;
        if(skin!=null) {
            int total=ringCount*6;
            clipX=new double[total];clipY=new double[total];clipZ=new double[total];
            double rootLimit=startRadius*1.00001;
            double legCx=leg.center().x(),legCy=leg.center().y(),legCz=leg.center().z();
            double legUx=leg.up().x(),legUy=leg.up().y(),legUz=leg.up().z();
            double spx=skin.point().x(),spy=skin.point().y(),spz=skin.point().z();
            double snx=skin.normal().x(),sny=skin.normal().y(),snz=skin.normal().z();
            for(int i=0;i<total;i++) {
                double px=ringX[i],py=ringY[i],pz=ringZ[i];
                clipX[i]=outsideAxis(px,py,pz,sx,sy,sz,rootLimit,legCx,legCy,legCz,legUx,legUy,legUz,spx,spy,spz,snx,sny,snz,0);
                clipY[i]=outsideAxis(px,py,pz,sx,sy,sz,rootLimit,legCx,legCy,legCz,legUx,legUy,legUz,spx,spy,spz,snx,sny,snz,1);
                clipZ[i]=outsideAxis(px,py,pz,sx,sy,sz,rootLimit,legCx,legCy,legCz,legUx,legUy,legUz,spx,spy,spz,snx,sny,snz,2);
            }
        }
        for(int segment=0;segment<segments;segment++) {
            int row=segment*6,nextRow=(segment+1)*6;
            double ccx=cx[segment],ccy=cy[segment],ccz=cz[segment];
            for(int side=0;side<6;side++) {
                int next=(side+1)%6;
                int ia=row+side,ib=nextRow+side,ic=nextRow+next,id=row+next;
                double oax=ringX[ia],oay=ringY[ia],oaz=ringZ[ia];
                double obx=ringX[ib],oby=ringY[ib],obz=ringZ[ib];
                double ocx=ringX[ic],ocy=ringY[ic],ocz=ringZ[ic];
                double odx=ringX[id],ody=ringY[id],odz=ringZ[id];
                double outX=(oax-ccx)+(odx-ccx),outY=(oay-ccy)+(ody-ccy),outZ=(oaz-ccz)+(odz-ccz);
                double invOut=1/len3(outX,outY,outZ);
                outX*=invOut;outY*=invOut;outZ*=invOut;
                int color=side==0?0xefffffff:0xd8ffffff;
                if(skin==null)emitOriented(sink,oax,oay,oaz,obx,oby,obz,ocx,ocy,ocz,odx,ody,odz,outX,outY,outZ,color);
                else emitClipped(sink,oax,oay,oaz,obx,oby,obz,ocx,ocy,ocz,outX,outY,outZ,
                        clipX[ia],clipY[ia],clipZ[ia],clipX[ib],clipY[ib],clipZ[ib],
                        clipX[ic],clipY[ic],clipZ[ic],clipX[id],clipY[id],clipZ[id],color);
            }
        }
        int lastRow=segments*6;
        double ex=end.x(),ey=end.y(),ez=end.z();
        for(int side=0;side<6;side++) {
            int next=(side+1)%6;
            if(skin==null) {
                emitOriented(sink,sx,sy,sz,ringX[side],ringY[side],ringZ[side],ringX[next],ringY[next],ringZ[next],sx,sy,sz,-ax,-ay,-az,0xd8ffffff);
                emitOriented(sink,ex,ey,ez,ringX[lastRow+side],ringY[lastRow+side],ringZ[lastRow+side],ringX[lastRow+next],ringY[lastRow+next],ringZ[lastRow+next],ex,ey,ez,ax,ay,az,0xd8ffffff);
            } else {
                emitClipped(sink,sx,sy,sz,ringX[side],ringY[side],ringZ[side],ringX[next],ringY[next],ringZ[next],-ax,-ay,-az,
                        sx,sy,sz,clipX[side],clipY[side],clipZ[side],clipX[next],clipY[next],clipZ[next],sx,sy,sz,0xd8ffffff);
                emitClipped(sink,ex,ey,ez,ringX[lastRow+side],ringY[lastRow+side],ringZ[lastRow+side],ringX[lastRow+next],ringY[lastRow+next],ringZ[lastRow+next],ax,ay,az,
                        ex,ey,ez,clipX[lastRow+side],clipY[lastRow+side],clipZ[lastRow+side],clipX[lastRow+next],clipY[lastRow+next],clipZ[lastRow+next],ex,ey,ez,0xd8ffffff);
            }
        }
    }
    private static void emitOriented(QuadSink sink,double ax,double ay,double az,double bx,double by,double bz,
                                     double cx,double cy,double cz,double dx,double dy,double dz,
                                     double nx,double ny,double nz,int color) {
        double abx=bx-ax,aby=by-ay,abz=bz-az,acx=cx-ax,acy=cy-ay,acz=cz-az;
        double rx=aby*acz-abz*acy,ry=abz*acx-abx*acz,rz=abx*acy-aby*acx;
        double inv=1/len3(rx,ry,rz);
        rx*=inv;ry*=inv;rz*=inv;
        if(rx*nx+ry*ny+rz*nz<0)sink.accept(dx,dy,dz,cx,cy,cz,bx,by,bz,ax,ay,az,-rx,-ry,-rz,color);
        else sink.accept(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,rx,ry,rz,color);
    }
    private static void emitClipped(QuadSink sink,double oax,double oay,double oaz,double obx,double oby,double obz,
                                    double ocx,double ocz_unused,double ocz,double outX,double outY,double outZ,
                                    double ax,double ay,double az,double bx,double by,double bz,
                                    double cx,double cy,double cz,double dx,double dy,double dz,int color) {
        double oabx=obx-oax,oaby=oby-oay,oabz=obz-oaz,oacx=ocx-oax,oacy=ocz_unused-oay,oacz=ocz-oaz;
        double orx=oaby*oacz-oabz*oacy,ory=oabz*oacx-oabx*oacz,orz=oabx*oacy-oaby*oacx;
        double oinv=1/len3(orx,ory,orz);
        if((orx*oinv)*outX+(ory*oinv)*outY+(orz*oinv)*outZ<0) {
            double pa=ax,pay=ay,paz=az,pb=bx,pby=by,pbz=bz;
            ax=dx;ay=dy;az=dz;bx=cx;by=cy;bz=cz;cx=pb;cy=pby;cz=pbz;dx=pa;dy=pay;dz=paz;
        }
        double abx=bx-ax,aby=by-ay,abz=bz-az,acx=cx-ax,acy=cy-ay,acz=cz-az;
        double nx=aby*acz-abz*acy,ny=abz*acx-abx*acz,nz=abx*acy-aby*acx;
        double len=len3(nx,ny,nz);
        if(len<1e-12)return;
        double inv=1/len;
        sink.accept(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx*inv,ny*inv,nz*inv,color);
    }
    private static double edgeHeight(long seed,int i){return .82+.06*Math.floorMod(seed+i*17,4);}
    private static Vec edge(Frame f,int i,double y,double extra) {return f.center.add(f.right.scale(EDGE[i][0]*(f.halfWidth+extra))).add(f.front.scale(EDGE[i][1]*(f.halfDepth+extra))).add(f.up.scale(y));}
    private static void add(List<Quad> list,Vec a,Vec b,Vec c,Vec d,Vec normal,int color) {
        Vec actual=b.subtract(a).cross(c.subtract(a)).unit();
        if(actual.dot(normal)<0)list.add(new Quad(d,c,b,a,actual.scale(-1),color));else list.add(new Quad(a,b,c,d,actual,color));
    }
    private WetAdhesiveStyle(){}
}
