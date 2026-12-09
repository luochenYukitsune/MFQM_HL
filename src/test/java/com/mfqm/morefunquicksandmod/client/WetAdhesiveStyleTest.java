package com.mfqm.morefunquicksandmod.client;

import com.mfqm.morefunquicksandmod.client.CoatingVoxels.Vec;
import java.util.List;

public final class WetAdhesiveStyleTest {
    private static int checks;
    public static void main(String[] args) {
        check(Math.abs(WetAdhesiveStyle.height(.08,"sticky_board")-.025)<1e-9 && Math.abs(WetAdhesiveStyle.height(.8,"sticky_board")-.025)<1e-9,"sticky boards keep a thin sole-rim film");
        check(WetAdhesiveStyle.height(.08,"glue")<WetAdhesiveStyle.height(.35,"glue")
                && WetAdhesiveStyle.height(.35,"glue")<WetAdhesiveStyle.height(.8,"glue")
                && WetAdhesiveStyle.height(.8,"glue")<WetAdhesiveStyle.height(1.2,"glue")
                && WetAdhesiveStyle.height(3,"glue")<=.361,"fluid film grows smoothly from sole/ankle to knee");
        check(WetAdhesiveStyle.height(Double.NaN)==0,"invalid depth cannot produce geometry");
        check(WetAdhesiveStyle.width(.8,1)<WetAdhesiveStyle.width(.1,1),"pulling a strand makes it thinner");
        check(WetAdhesiveStyle.width(.2,0)!=WetAdhesiveStyle.width(.2,2),"separate contacts have different strand widths");
        check(WetAdhesiveStyle.width(.4,1,"glue")==3*WetAdhesiveStyle.width(.4,1,"tar"),"glue pulling strips are thicker without extra branches");
        check(WetAdhesiveStyle.width(.4,1,"sticky_board")==WetAdhesiveStyle.width(.4,1,"glue"),"glue-coated boards use the same thicker glue strand");
        check(WetAdhesiveStyle.taper(.5)<WetAdhesiveStyle.taper(0),"strand middle narrows between attached ends");
        check(WetAdhesiveStyle.taper(1)<WetAdhesiveStyle.taper(.5),"strand tapers from wide root toward upper foot attachment");
        check(Math.abs(WetAdhesiveStyle.rootWidth(.036,.4)-.072)<1e-12,"root width expands up to 2x foot width when horizontal space allows");
        check(Math.abs(WetAdhesiveStyle.rootWidth(.036,.066)-.066)<1e-12,"root width respects tighter horizontal limit above foot width");
        check(Math.abs(WetAdhesiveStyle.rootWidth(.036,.01)-.036)<1e-12,"root width never shrinks below foot width");
        check(WetAdhesiveStyle.rootWidth(0,.1)==0 && WetAdhesiveStyle.rootWidth(.03,Double.NaN)==0,"invalid rootWidth inputs return zero");
        check(WetAdhesiveStyle.sag(.8)<WetAdhesiveStyle.sag(.1),"tense strands sag less than relaxed strands");
        check(WetAdhesiveStyle.contraction(0)==1 && WetAdhesiveStyle.contraction(.5)==.25 && WetAdhesiveStyle.contraction(1)==0,"breaking retracts the entire continuous strand including its raised ankle endpoint");
        var skinFrame=new WetAdhesiveStyle.Frame(new Vec(0,0,0),new Vec(0,1,0),new Vec(1,0,0),new Vec(0,0,1),.125,.125);
        var skinEnd=WetAdhesiveStyle.endpoint(skinFrame,.1,17,new Vec(.4,-.1,0));
        var coarse=WetAdhesiveStyle.attachedTube(new Vec(.4,-.1,0),new SkinSurfaceContact.Hit(skinEnd,new Vec(1,0,0)),skinFrame,6,.04,.04,17);
        check(coarse.stream().filter(q->q.a().y()>.02 || q.b().y()>.02).flatMap(q->List.of(q.a(),q.b(),q.c(),q.d()).stream())
                .filter(p->p.y()>.02).allMatch(p->p.x()>=.125),"thick attached strand must not enter the leg even when its center is on the surface");
        for(var frame:List.of(
                new WetAdhesiveStyle.Frame(new Vec(0,0,0),new Vec(0,1,0),new Vec(1,0,0),new Vec(0,0,1),.135,.135),
                new WetAdhesiveStyle.Frame(new Vec(2,3,4),new Vec(0,1,0),new Vec(0,0,1),new Vec(-1,0,0),.135,.135))) {
            var mesh=WetAdhesiveStyle.film(frame,.1,17);
            check(mesh.size()==52,"one closed thin shell with inner wall, outer wall and solid rim per foot");
            closed(mesh.subList(0,48),"film shell has no open boundary edges");
            check(WetAdhesiveStyle.film(frame,.1,17).equals(mesh),"surface edge is stable and does not shimmer");
            for(var q:mesh) {
                check((q.color()>>>24)>0 && (q.color()>>>24)<=70,"wet film stays translucent");
                check(q.b().subtract(q.a()).cross(q.c().subtract(q.a())).dot(q.normal())>0,"film winding agrees with actual normal");
                for(var p:List.of(q.a(),q.b(),q.c(),q.d())) {
                    var offset=p.subtract(frame.center());
                    check(Math.abs(offset.dot(frame.right()))<=frame.halfWidth()+WetAdhesiveStyle.THICKNESS+.002,"film hugs model width");
                    check(Math.abs(offset.dot(frame.front()))<=frame.halfDepth()+WetAdhesiveStyle.THICKNESS+.002,"film hugs model depth");
                    check(offset.dot(frame.up())>=-.026 && offset.dot(frame.up())<=.12,"shallow film stays at the ankle");
                }
            }
            for(int i=0;i<5;i++) {
                var p=WetAdhesiveStyle.endpoint(frame,.1,17+i).subtract(frame.center());
                check(Math.abs(Math.max(Math.abs(p.dot(frame.right()))/(frame.halfWidth()+WetAdhesiveStyle.THICKNESS),Math.abs(p.dot(frame.front()))/(frame.halfDepth()+WetAdhesiveStyle.THICKNESS))-1)<1e-6,"continuous strand ends on outer film surface, not inside the leg");
            }
            var root=frame.center().add(frame.right().scale(.4));
            var facing=WetAdhesiveStyle.endpoint(frame,.1,17,root).subtract(frame.center());
            check(facing.dot(frame.right())>0 && Math.abs(facing.dot(frame.front()))<=frame.halfDepth(),"varied foot endpoint stays on the root-facing leg surface");
        }
        for(var end:List.of(new Vec(.5,.3,.1),new Vec(0,.6,0),new Vec(.3,0,0))) {
            var tube=WetAdhesiveStyle.tube(new Vec(0,0,0),end,6,.02,.008);
            check(tube.size()==48,"six-sided volumetric strand has bounded faces and closed end caps");
            closed(tube,"strand has no open boundary edges or crossed ribbon geometry");
            for(var q:tube) {
                check(Math.abs(q.normal().length()-1)<1e-6,"volumetric strand uses finite unit normals");
                check(q.b().subtract(q.a()).cross(q.c().subtract(q.a())).dot(q.normal())>0,"tube faces and caps face outwards");
            }
            double startRadius=tube.subList(0,6).stream().flatMap(q->List.of(q.a(),q.b(),q.c(),q.d()).stream())
                    .filter(p->Math.abs(p.dot(end.unit()))<1e-8).mapToDouble(Vec::length).max().orElseThrow();
            check(Math.abs(startRadius-.02)<1e-6,"strand starts with actual width regardless of face winding");
        }
        var strip=WetAdhesiveStyle.tube(new Vec(0,0,0),new Vec(.3,0,0),6,.02,.02);
        double vertical=strip.subList(0,6).stream().mapToDouble(q->Math.abs(q.a().y())).max().orElseThrow();
        check(vertical>.004 && vertical<.007,"pulling strip retains actual thickness without a round noodle cross-section");
        var submerged=WetAdhesiveStyle.submergedRoot(new Vec(.99,.9,.01),.15,.033);
        check(submerged.point().y()+submerged.radius()<.15 && submerged.point().y()-submerged.radius()>0,"entire root cap remains below the lowest rendered fluid corner");
        check(submerged.point().x()+submerged.radius()<1 && submerged.point().z()-submerged.radius()>0,"thicker root cap cannot cross cell sides");
        var deepRoot=WetAdhesiveStyle.submergedRoot(new Vec(.5,.85,.5),.89,.033);
        check(deepRoot.point().y()<.09,"medium end extends near the bottom instead of lying on the liquid surface");
        check(.95-deepRoot.point().y()>.3,"lowering the medium end gives a steeper strand without raising the fixed .95 body endpoint");
        check(WetAdhesiveStyle.taper(.5)>=.85,"regular strip avoids a pinched irregular silhouette");
        check(WetAdhesiveStyle.sag(.4)<=.002,"medium-side extension remains almost straight");
        check(WetAdhesiveStyle.width(.8,0,"glue")>=.024,"extended glue strip remains clearly visible without changing the body endpoint");
        var heights=new java.util.HashSet<Double>();
        var frame=new WetAdhesiveStyle.Frame(new Vec(0,0,0),new Vec(0,1,0),new Vec(1,0,0),new Vec(0,0,1),.135,.135);
        for(double boardDepth:new double[]{.08,.8}) {
            var boardFilm=WetAdhesiveStyle.film(frame,boardDepth,17,"sticky_board");
            for(var q:boardFilm)for(var p:List.of(q.a(),q.b(),q.c(),q.d())) {
                double y=p.subtract(frame.center()).dot(frame.up());
                check(y>=-.026 && y<=.026,"sticky board film stays locked to the sole rim");
            }
            for(long seed=0;seed<256;seed++) {
                double ah=WetAdhesiveStyle.attachmentHeight(frame,boardDepth,seed,"sticky_board");
                check(ah>=-.018-1e-9 && ah<=.022+1e-9,"sticky board attachments never spike to calf: "+ah);
            }
        }
        for(long seed=0;seed<256;seed++) {
            double shallowH=WetAdhesiveStyle.attachmentHeight(frame,.10,seed,"glue");
            check(shallowH>=-.018-1e-9 && shallowH<=WetAdhesiveStyle.height(.10,"glue")+1e-9,"shallow fluid stays at sole/ankle without calf spikes");
            double medH=WetAdhesiveStyle.attachmentHeight(frame,.55,seed,"glue");
            check(medH<=WetAdhesiveStyle.height(.55,"glue")+1e-9 && medH<=frame.calfHeight(),"medium depth scales proportionally to calf");
            double deepH=WetAdhesiveStyle.attachmentHeight(frame,1.2,seed,"glue");
            check(deepH<=frame.calfHeight()*1.35+1e-9 && deepH<=WetAdhesiveStyle.height(1.2,"glue")+1e-9,"deep immersion reaches up to knee bound");
        }
        for(long seed=0;seed<32;seed++) {
            var endpoint=WetAdhesiveStyle.endpoint(frame,.8,seed,new Vec(.4,0,0),"glue");double h=endpoint.y();heights.add(h);
            check(h>=0 && h<=WetAdhesiveStyle.height(.8,"glue")+1e-9,"mid-depth fluid attachments stay within depth cap");
            check(endpoint.equals(WetAdhesiveStyle.endpoint(frame,.8,seed,new Vec(.4,0,0),"glue")),"random endpoint does not flicker between frames");
        }
        check(heights.size()>16,"body endpoints use varied stable heights rather than a narrow ring");
        int upperReach=0;
        double deepCap=WetAdhesiveStyle.height(.8,"glue");
        for(long seed=0;seed<4096;seed++) {
            var p=WetAdhesiveStyle.endpoint(frame,.8,seed,new Vec(.4,0,0),"glue");
            if(p.y()>=deepCap*.78-1e-9)upperReach++;
            check(p.y()<=deepCap+1e-9 && p.y()<=frame.calfHeight()*1.35+1e-9,"no deep attachment passes scaled reach");
        }
        check(upperReach>4096*.20 && upperReach<4096*.30,"deep fluid sends about a quarter of strands to upper reach");
        var smallRotated=new WetAdhesiveStyle.Frame(new Vec(2,3,4),new Vec(1,0,0),new Vec(0,0,1),new Vec(0,1,0),.04,.04,.10);
        for(long seed=0;seed<128;seed++) {
            var p=WetAdhesiveStyle.endpoint(smallRotated,.8,seed,new Vec(2,4,4),"glue").subtract(smallRotated.center());
            check(p.dot(smallRotated.up())<=.10*1.35+1e-8,"small/rotated legs limit height proportionally in native model space");
            check(Math.abs(p.dot(smallRotated.front())-(.04+WetAdhesiveStyle.THICKNESS))<1e-8,"raised attachment still hugs root-facing leg surface");
        }
        for(double height:new double[]{.02,.0625,.15,.89})for(var desired:List.of(new Vec(.01,.9,.01),new Vec(.5,.9,.5),new Vec(.99,.9,.99))) {
            var roots=new java.util.HashSet<Vec>();
            for(int i=0;i<8;i++) {
                var independent=WetAdhesiveStyle.submergedRoot(desired,height,.033,17,i,8);var p=independent.point();double radius=independent.radius();roots.add(p);
                check(p.x()-radius>0 && p.x()+radius<1 && p.z()-radius>0 && p.z()+radius<1,"each dense strand root cap stays inside the medium sides");
                check(p.y()-radius>0 && p.y()+radius<height,"each dense strand root cap stays below even a thin fluid surface");
                check(independent.equals(WetAdhesiveStyle.submergedRoot(desired,height,.033,17,i,8)),"independent roots do not wander between frames");
            }
            check(roots.size()==8,"all eight strands have distinct roots even at a cell corner");
        }
        check(WetAdhesiveStyle.sag(.001)<.0001,"retracting short strands cannot curl into loose noodles");
        var widths=new java.util.HashSet<Double>();var sides=new java.util.HashSet<Double>();
        for(int i=0;i<128;i++) {
            long seed=CompactStrandStyle.seed(17,i);widths.add(WetAdhesiveStyle.width(.4,(int)seed,"glue"));
            sides.add(WetAdhesiveStyle.endpoint(frame,.1,seed,new Vec(.4,0,0)).z());
            var root8=WetAdhesiveStyle.submergedRoot(new Vec(.5,.9,.5),.89,.033,17,i,128);
            check(root8.equals(WetAdhesiveStyle.submergedRoot(new Vec(.5,.9,.5),.89,.033,17,i,CompactStrandStyle.MAX_DENSITY)),"root randomness does not depend on density");
            if(i<8)check(root8.equals(WetAdhesiveStyle.submergedRoot(new Vec(.5,.9,.5),.89,.033,17,i,8)),"adding extra strands does not teleport existing roots");
            var varied=WetAdhesiveStyle.tube(new Vec(0,0,0),new Vec(.3,.8,.1),3,.03,.025,seed);
            check(varied.equals(WetAdhesiveStyle.tube(new Vec(0,0,0),new Vec(.3,.8,.1),3,.03,.025,seed)),"size, thickness and bend are stable");
            closed(varied,"varied strip remains closed and unbranched");
        }
        check(widths.size()>100,"widths are continuous varied sizes, not three repeating stripes");
        check(sides.size()>100,"body attachments do not form an aligned fan on one narrow line");
        for(int i=0;i<128;i++) {
            long seed=CompactStrandStyle.seed(17,i);
            var before=WetAdhesiveStyle.endpoint(frame,.1,seed,new Vec(.400000001,0,.4));
            var after=WetAdhesiveStyle.endpoint(frame,.1,seed,new Vec(.4,0,.400000001));
            check(before.subtract(after).length()<1e-7,"turning past a leg corner must not teleport the random attachment");
        }
        check(WetAdhesiveStyle.tube(new Vec(0,0,0),new Vec(0,0,0),6,.02,.008).isEmpty(),"fully retracted strands cannot create NaN geometry");
        for(int i=0;i<1024;i++) {
            long seed=CompactStrandStyle.seed(i,i%128);
            double angle=CompactStrandStyle.variation(seed)*Math.PI*2;
            var root=new Vec(.4*Math.cos(angle),-.15,.4*Math.sin(angle));
            var end=WetAdhesiveStyle.endpoint(skinFrame,.6,seed,root);
            var normal=new Vec(end.x(),0,end.z()).unit();
            var hit=new SkinSurfaceContact.Hit(end,normal);
            double width=.02+.025*CompactStrandStyle.variation(seed^37);
            int segments=i%2==0?3:6;
            check(WetAdhesiveStyle.attachedTube(root,hit,skinFrame,segments,width,width,seed)
                    .equals(referenceAttached(root,hit,skinFrame,segments,width,width,seed)),"shared clipped ring vertices preserve every face, normal, color and winding "+i);
        }
        var boardLeg=new WetAdhesiveStyle.Frame(new Vec(.5,.18,.5),new Vec(0,1,0),new Vec(1,0,0),new Vec(0,0,1),.125,.125);
        for(double footWidth:new double[]{.030,.036,.048})for(var desired:List.of(new Vec(.01,.9,.01),new Vec(.5,.9,.5),new Vec(.99,.9,.99)))for(int i=0;i<8;i++) {
            long seed=CompactStrandStyle.seed(17,i);
            var root=WetAdhesiveStyle.submergedRoot(desired,.0625,footWidth,17,i,8);
            var p=root.point();
            double horizontalLimit=Math.min(Math.min(p.x(),1-p.x()),Math.min(p.z(),1-p.z()))-.006;
            double startRadius=WetAdhesiveStyle.rootWidth(footWidth,horizontalLimit);
            check(startRadius>=footWidth*1.8 && startRadius<=footWidth*2.2,"sticky board root width reaches ~2x foot width even near corners");
            var end=new Vec(.5,.24,.5);
            var mesh=WetAdhesiveStyle.tube(p,end,6,startRadius,footWidth,seed,root.radius());
            closed(mesh,"clamped sticky-board strand remains a closed mesh");
            for(var q:mesh) {
                check(Math.abs(q.normal().length()-1)<1e-6,"clamped sticky-board strand keeps unit normals");
                check(q.b().subtract(q.a()).cross(q.c().subtract(q.a())).dot(q.normal())>0,"clamped sticky-board strand faces point outwards");
            }
            double maxRootHoriz=0,maxRootVert=0,maxFootHoriz=0;
            for(int qIdx=mesh.size()-12;qIdx<mesh.size();qIdx+=2) {
                var q=mesh.get(qIdx);
                for(var v:List.of(q.a(),q.b(),q.c(),q.d())) {
                    check(v.x()>0 && v.x()<1 && v.z()>0 && v.z()<1,"sticky-board root vertices stay inside horizontal (0,1)");
                    check(v.y()>0 && v.y()<.0625,"sticky-board root vertices stay inside vertical (0,0.0625)");
                    maxRootHoriz=Math.max(maxRootHoriz,Math.hypot(v.x()-p.x(),v.z()-p.z()));
                    maxRootVert=Math.max(maxRootVert,Math.abs(v.y()-p.y()));
                }
            }
            for(int qIdx=mesh.size()-11;qIdx<mesh.size();qIdx+=2) {
                var q=mesh.get(qIdx);
                for(var v:List.of(q.a(),q.b(),q.c(),q.d()))
                    maxFootHoriz=Math.max(maxFootHoriz,Math.hypot(v.x()-end.x(),v.z()-end.z()));
            }
            double widthRatio=maxRootHoriz/maxFootHoriz;
            check(widthRatio>=1.8 && widthRatio<=2.2,"sticky-board root horizontal width is 1.8x~2.2x foot width: "+widthRatio);
            check(maxRootVert<=root.radius()+1e-9,"sticky-board root vertical thickness respects rootVerticalLimit");
            var legEnd=WetAdhesiveStyle.endpoint(boardLeg,.0625,seed,p);
            var hit=new SkinSurfaceContact.Hit(legEnd,new Vec(legEnd.x()-.5,0,legEnd.z()-.5).unit());
            for(int segments:new int[]{3,6}) {
                var unclipped=WetAdhesiveStyle.tube(p,legEnd,segments,startRadius,footWidth,seed,root.radius());
                var attached=WetAdhesiveStyle.attachedTube(p,hit,boardLeg,segments,startRadius,footWidth,seed,root.radius());
                check(!attached.isEmpty(),"attached sticky-board strand generates geometry");
                for(int qIdx=unclipped.size()-12;qIdx<unclipped.size();qIdx+=2) {
                    var rootCap=unclipped.get(qIdx);
                    check(attached.contains(rootCap),"attached strand preserves exact submerged root cap");
                    for(var v:List.of(rootCap.a(),rootCap.b(),rootCap.c(),rootCap.d())) {
                        check(v.x()>0 && v.x()<1 && v.z()>0 && v.z()<1,"attached root stays inside horizontal (0,1)");
                        check(v.y()>0 && v.y()<.0625,"attached root stays inside vertical (0,0.0625)");
                    }
                }
                for(var q:attached) {
                    check(Math.abs(q.normal().length()-1)<1e-6,"attached sticky-board strand keeps unit normals");
                    check(q.b().subtract(q.a()).cross(q.c().subtract(q.a())).dot(q.normal())>0,"attached sticky-board faces point outwards");
                    for(var v:List.of(q.a(),q.b(),q.c(),q.d())) {
                        if(v.subtract(p).length()>startRadius*1.00001 && v.subtract(boardLeg.center()).dot(boardLeg.up())>=-.035) {
                            check(v.subtract(hit.point()).dot(hit.normal())>=-1e-7,"attached sticky-board body stays outside skin face");
                        }
                    }
                }
            }
        }
        boolean rejectedInvalid=false;
        try{WetAdhesiveStyle.tube(new Vec(0,0,0),new Vec(.3,.1,0),6,.04,.02,17,0);}
        catch(IllegalArgumentException expected){rejectedInvalid=true;}
        check(rejectedInvalid,"non-positive rootVerticalLimit is rejected");
        var blendTube=WetAdhesiveStyle.tube(new Vec(.2,.046,.5),new Vec(.6,.046,.5),6,.08,.04,17,.0125);
        closed(blendTube,"smoothly blended strand remains closed");
        double startVertMax=blendTube.subList(0,6).stream().mapToDouble(q->Math.abs(q.a().y()-.046)).max().orElseThrow();
        double endVertMax=blendTube.subList(30,36).stream().mapToDouble(q->Math.abs(q.b().y()-.046)).max().orElseThrow();
        check(startVertMax<=.0125+1e-9,"root ring vertical half-thickness is clamped to rootVerticalLimit");
        check(endVertMax>=.04*WetAdhesiveStyle.taper(1)*.23*Math.sin(Math.PI/3)-1e-9,"upper strand recovers normal ribbon flatness");
        var thinRoot=WetAdhesiveStyle.submergedRoot(new Vec(.01,.9,.01),.15,.012,17,3,8);
        double thinHorizLimit=Math.min(Math.min(thinRoot.point().x(),1-thinRoot.point().x()),Math.min(thinRoot.point().z(),1-thinRoot.point().z()))-.006;
        double thinStart=WetAdhesiveStyle.rootWidth(.012,thinHorizLimit);
        check(thinStart/.012>=1.8 && thinStart/.012<=2.2,"non-glue viscous strands also widen ~2x at the root");
        closed(WetAdhesiveStyle.tube(thinRoot.point(),new Vec(.4,.3,.4),6,thinStart,.012,17,thinRoot.radius()),"widened viscous strand remains closed");
        for(int i=0;i<128;i++) {
            long seed=CompactStrandStyle.seed(51,i);
            var start=new Vec(.3,.04,.4);
            var end=WetAdhesiveStyle.endpoint(skinFrame,.4,seed,start);
            var hit=new SkinSurfaceContact.Hit(end,new Vec(end.x(),0,end.z()).unit());
            var direct=WetAdhesiveStyle.tube(start,end,3,.03,.015,seed,.02);
            var streamed=new java.util.ArrayList<CoatingVoxels.Quad>();
            WetAdhesiveStyle.emitTube(start,end,3,.03,.015,seed,.02,(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx,ny,nz,color)->
                    streamed.add(new CoatingVoxels.Quad(new Vec(ax,ay,az),new Vec(bx,by,bz),new Vec(cx,cy,cz),new Vec(dx,dy,dz),new Vec(nx,ny,nz),color)));
            check(direct.equals(streamed),"emitTube matches tube face-for-face "+i);
            var directAttached=WetAdhesiveStyle.attachedTube(start,hit,skinFrame,3,.03,.015,seed,.02);
            var streamedAttached=new java.util.ArrayList<CoatingVoxels.Quad>();
            WetAdhesiveStyle.emitAttachedTube(start,hit,skinFrame,3,.03,.015,seed,.02,(ax,ay,az,bx,by,bz,cx,cy,cz,dx,dy,dz,nx,ny,nz,color)->
                    streamedAttached.add(new CoatingVoxels.Quad(new Vec(ax,ay,az),new Vec(bx,by,bz),new Vec(cx,cy,cz),new Vec(dx,dy,dz),new Vec(nx,ny,nz),color)));
            check(directAttached.equals(streamedAttached),"emitAttachedTube matches attachedTube face-for-face "+i);
        }
        System.out.println("WetAdhesiveStyle: "+checks+" behavioral checks passed");
    }
    static List<CoatingVoxels.Quad> referenceAttached(Vec start,SkinSurfaceContact.Hit end,WetAdhesiveStyle.Frame leg,int segments,double startRadius,double endRadius,long seed) {
        var result=new java.util.ArrayList<CoatingVoxels.Quad>();
        for(var q:WetAdhesiveStyle.tube(start,end.point(),segments,startRadius,endRadius,seed)) {
            var a=referenceOutside(q.a(),start,end,leg,startRadius);var b=referenceOutside(q.b(),start,end,leg,startRadius);
            var c=referenceOutside(q.c(),start,end,leg,startRadius);var d=referenceOutside(q.d(),start,end,leg,startRadius);
            var normal=b.subtract(a).cross(c.subtract(a));if(normal.length()<1e-12)continue;
            result.add(new CoatingVoxels.Quad(a,b,c,d,normal.unit(),q.color()));
        }
        return List.copyOf(result);
    }
    private static Vec referenceOutside(Vec p,Vec root,SkinSurfaceContact.Hit skin,WetAdhesiveStyle.Frame leg,double rootRadius) {
        if(p.subtract(root).length()<=rootRadius*1.00001 || p.subtract(leg.center()).dot(leg.up())<-.035)return p;
        return SkinSurfaceContact.outside(p,skin);
    }
    private static void closed(List<CoatingVoxels.Quad> mesh,String message) {
        var edges=new java.util.HashMap<String,Integer>();
        for(var q:mesh) {
            var points=List.of(q.a(),q.b(),q.c(),q.d());
            for(int i=0;i<4;i++) {
                String a=key(points.get(i)),b=key(points.get((i+1)%4));if(a.equals(b))continue;
                String edge=a.compareTo(b)<0?a+"/"+b:b+"/"+a;
                edges.merge(edge,1,Integer::sum);
            }
        }
        check(edges.values().stream().allMatch(count->count==2),message);
    }
    private static String key(Vec point){return Math.round(point.x()*1e9)+","+Math.round(point.y()*1e9)+","+Math.round(point.z()*1e9);}
    private static void check(boolean value,String message){checks++;if(!value)throw new AssertionError(message);}
}
