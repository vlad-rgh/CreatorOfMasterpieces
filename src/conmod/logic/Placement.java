package conmod.logic;

import java.util.*;
import arc.struct.Seq;
import mindustry.Vars;
import mindustry.game.Schematic.Stile;
import mindustry.world.blocks.logic.LogicBlock;
import mindustry.world.blocks.logic.LogicBlock.LogicLink;

/** Keep all display blocks contiguous. All coordinates here are in world tiles. */
public final class Placement {
    private record Job(String program,int x,int y) {}
    private record Spot(int x,int y,int targetX,int targetY,LogicBlock chip) {}
    private final int w,h,cap,size;
    private final boolean tiled, sources;
    private final boolean[][] occupied;
    private final List<Job> jobs=new ArrayList<>();
    private int left,bottom,right,top;
    private int clockX,clockY;
    private boolean animation,withSwitch;
    private String screenName="display1";

    public Placement(int w,int h,int cap,int size,boolean tiled,boolean sources){
        this.sources=sources;
        this.w=w; this.h=h; this.cap=cap; this.size=size; this.tiled=tiled;
        right=w; top=h;
        occupied=new boolean[cap*2][cap*2];
    }
    public void add(List<String> codes,int x,int y){
        for(String code:codes) jobs.add(new Job(code,x,y));
    }
    public int count(){return jobs.size();}
    private int depth(Job j){
        return Math.min(Math.min(j.x,w-1-j.x),Math.min(j.y,h-1-j.y));
    }
    public int width(){return right-left;}
    public int height(){return top-bottom;}

    /** All animation workers must reach the same clock as well as their own panel. */
    public void solo(Seq<Stile> tiles,LogicBlock chip,String name,boolean toggle){
        screenName=name;
        withSwitch=toggle;
        place(tiles,chip,null);
    }

    private record Port(int x,int y){}
    // Search all four edges before committing to a processor position.
    private Port port(int x,int y,int n){
        int l=Math.min(left,x),b=Math.min(bottom,y),r=Math.max(right,x+n),t=Math.max(top,y+n);
        Port best=null;
        int score=Integer.MAX_VALUE;
        for(int i=0;i<n;i++)for(int dir=0;dir<4;dir++){
            int u=x+(dir==0?n:dir==1?-1:i),v=y+(dir==2?n:dir==3?-1:i);
            if(u>=0 && u<w && v>=0 && v<h)continue;
            int width=Math.max(r,u+1)-Math.min(l,u),height=Math.max(t,v+1)-Math.min(b,v);
            if(width>cap || height>cap || width*height>=score || !free(u,v,1))continue;
            best=new Port(u,v);
            score=width*height;
        }
        return best;
    }
    private void cool(Seq<Stile> tiles,LogicBlock chip,int x,int y){
        if(chip!=mindustry.content.Blocks.hyperProcessor)return;
        Port p=port(x,y,chip.size);
        if(p==null)throw new IllegalArgumentException("space");
        occupied[p.x+cap][p.y+cap]=true;
        if(!sources)return;
        left=Math.min(left,p.x);bottom=Math.min(bottom,p.y);
        right=Math.max(right,p.x+1);top=Math.max(top,p.y+1);
        tiles.add(new Stile(mindustry.content.Blocks.liquidSource,p.x,p.y,mindustry.content.Liquids.cryofluid,(byte)0));
    }

    private LogicLink toggle(Seq<Stile> tiles,int ax,int ay,int n){
        int off=(n-1)/2;
        for(int i=0;i<n;i++)for(int dir=0;dir<4;dir++){
            int x=ax-off+(dir==0?n:dir==1?-1:i);
            int y=ay-off+(dir==2?n:dir==3?-1:i);
            if(x>=0 && x<w && y>=0 && y<h)continue;
            if(Math.max(right,x+1)-Math.min(left,x)>cap || Math.max(top,y+1)-Math.min(bottom,y)>cap || !free(x,y,1))continue;
            occupied[x+cap][y+cap]=true;
            left=Math.min(left,x);bottom=Math.min(bottom,y);right=Math.max(right,x+1);top=Math.max(top,y+1);
            tiles.add(new Stile(mindustry.content.Blocks.switchBlock,x,y,Boolean.TRUE,(byte)0));
            return new LogicLink(x-ax,y-ay,"switch1",true);
        }
        throw new IllegalArgumentException("space");
    }

    public void animate(Seq<Stile> tiles,LogicBlock logic,String master,String name,boolean toggle){
        if(logic==null)throw new IllegalArgumentException("gifLogic");
        int n=logic.size;
        if(h+n>cap)throw new IllegalArgumentException("space");
        int x=Math.max(0,(w-n)/2);
        clockX=x+(n-1)/2;
        clockY=-n+(n-1)/2;
        for(int i=x;i<x+n;i++)for(int k=-n;k<0;k++)occupied[i+cap][k+cap]=true;
        bottom=-n;
        right=Math.max(right,x+n);
        cool(tiles,logic,x,-n);
        animation=true;
        screenName=name;
        tiles.add(new Stile(logic,clockX,clockY,LogicBlock.compress(master,toggle?Seq.with(toggle(tiles,clockX,clockY,n)):new Seq<>()),(byte)0));
        place(tiles,logic,null);
    }

    public void place(Seq<Stile> tiles,LogicBlock micro,LogicBlock logic){
        // Give the most constrained central displays first choice.
        jobs.sort(Comparator.comparingInt(this::depth).reversed());
        for(int pos=0;pos<jobs.size();pos++){
            Job j=jobs.set(pos,null);
            Spot s=find(j,micro);
            if(s==null) s=find(j,logic);
            if(s==null) throw new IllegalArgumentException("space");
            int n=s.chip.size, ax=s.x+(n-1)/2, ay=s.y+(n-1)/2;
            for(int i=s.x;i<s.x+n;i++) for(int k=s.y;k<s.y+n;k++) occupied[i+cap][k+cap]=true;
            left=Math.min(left,s.x); bottom=Math.min(bottom,s.y);
            right=Math.max(right,s.x+n); top=Math.max(top,s.y+n);
            cool(tiles,s.chip,s.x,s.y);
            var links=Seq.with(new LogicLink(s.targetX-ax,s.targetY-ay,screenName,true));
            if(withSwitch)links.add(toggle(tiles,ax,ay,n));
            if(animation)links.add(new LogicLink(clockX-ax,clockY-ay,"processor1",true));
            byte[] data=LogicBlock.compress(j.program,links);
            if(data.length>16000) throw new IllegalArgumentException("complex");
            tiles.add(new Stile(s.chip,ax,ay,data,(byte)0));
        }
        for(Stile tile:tiles){tile.x-=left; tile.y-=bottom;}
    }

    private Spot find(Job j,LogicBlock chip){
        if(chip==null) return null;
        int n=chip.size;
        double radius=chip.range/Vars.tilesize+size/2.0;
        double best=Double.POSITIVE_INFINITY;
        Spot spot=null;
        for(int y=top-cap;y<=bottom+cap-n;y++){
            for(int x=right-cap;x<=left+cap-n;x++){
                if(x<w && x+n>0 && y<h && y+n>0) continue;
                if(animation && Math.hypot(x+(n-1)/2-clockX,y+(n-1)/2-clockY)>chip.range/Vars.tilesize+n/2.0) continue;
                double cx=x+(n-1)*.5,cy=y+(n-1)*.5;
                // A tiled panel shares one buffer. Link to its nearest member.
                int tx=tiled ? Math.min(w-1,Math.max(0,x)) : j.x;
                int ty=tiled ? Math.min(h-1,Math.max(0,y)) : j.y;
                double dx=cx-tx-(size%2==0?.5:0),dy=cy-ty-(size%2==0?.5:0);
                double distance=dx*dx+dy*dy;
                if(distance>radius*radius) continue;
                int width=Math.max(right,x+n)-Math.min(left,x);
                int height=Math.max(top,y+n)-Math.min(bottom,y);
                double cost=width*height+distance*2;
                if(cost>=best || !free(x,y,n)) continue;
                if(chip==mindustry.content.Blocks.hyperProcessor && port(x,y,n)==null)continue;
                spot=new Spot(x,y,tx,ty,chip);
                best=cost;
            }
        }
        return spot;
    }
    private boolean free(int x,int y,int size){
        for(int i=x;i<x+size;i++) for(int k=y;k<y+size;k++)
            if(occupied[i+cap][k+cap]) return false;
        return true;
    }
}
