package conmod.logic;

import conmod.processing.Picture;
import mindustry.logic.LExecutor;
import java.util.*;

/** A group of processors paints disjoint, fully opaque rectangles. No clear/flicker. */
public final class Programs {
    public static final int maxChips=1024;

    private static final class Rect {
        final int x,y,w,color;
        int h=1;
        Rect(int x,int y,int w,int color){this.x=x;this.y=y;this.w=w;this.color=color;}
    }

    /** Merge identical horizontal runs on successive scanlines, then group by color. */
    public static List<String> compile(Picture pic,int x0,int y0,int width,int height,int remaining){
        if(width>2036 || height>2036)throw new IllegalArgumentException("limit");
        List<String> all=new ArrayList<>();
        // Work in local regions, while all processors target the same display.
        for(int y=0;y<height;y+=1018)for(int x=0;x<width;x+=1018){
            int w=Math.min(1018,width-x),h=Math.min(1018,height-y);
            all.addAll(region(pic,x0+x,y0+y,w,h,remaining-all.size(),width,height,x,height-y-h,all.size()));
        }
        return all;
    }
    private static List<String> region(Picture pic,int x0,int y0,int width,int height,int remaining,int fullW,int fullH,int ox,int oy,int offset){
        boolean xl=fullW>1012 || fullH>1012;
        boolean wide=fullW>511 || fullH>511;
        int dx=wide?width/2:0,dy=wide?height/2:0;
        StringBuilder shift=new StringBuilder();
        if(wide){
            shift.append("draw reset 0 0 0 0 0 0\n");
            for(int x=ox+dx,y=oy+dy;x>0||y>0;x=Math.max(0,x-511),y=Math.max(0,y-511))
                shift.append("draw translate ").append(Math.min(x,511)).append(' ').append(Math.min(y,511)).append(" 0 0 0 0\n");
        }
        int start=(int)shift.toString().lines().count(),extra=start+(wide?1:0);
        var rects=new ArrayList<Rect>();
        Rect[] above=new Rect[width];
        for(int y=0;y<height;y++){
            int base=(y0+y)*pic.w()+x0;
            for(int x=0;x<width;){
                int c=pic.rgba()[base+x],end=x+1;
                while(end-x<511 && end<width && pic.rgba()[base+end]==c) end++;
                Rect p=above[x];
                if(p!=null && p.h<511 && p.color==c && p.w==end-x && p.y+p.h==y) p.h++;
                else{
                    above[x]=new Rect(x,y,end-x,c);
                    rects.add(above[x]);
                    if(rects.size()>(long)remaining*LExecutor.maxInstructions) throw new IllegalArgumentException("complex");
                }
                x=end;
            }
        }
        rects.sort(Comparator.comparingInt(r->r.color));
        int batch=Math.min(248,LExecutor.maxGraphicsBuffer);
        List<String> programs=new ArrayList<>();
        int max=Math.min(1000,LExecutor.maxInstructions);
        if(max<32) throw new IllegalArgumentException("complex");
        int idx=0;
        while(idx<rects.size()){
            if(programs.size()>=remaining) throw new IllegalArgumentException("complex");
            var code=new StringBuilder();
            code.append("getlink panel 0\njump 0 equal panel null\n")
                .append("sensor wide panel @displayWidth\njump 0 notEqual wide ").append(fullW)
                .append("\nsensor high panel @displayHeight\njump 0 notEqual high ").append(fullH)
                .append("\nwait ").append(xl ? (offset+programs.size())*4/1000.0 : ((programs.size()+17*x0+31*y0)%53)*13/1000.0).append('\n');
            int lines=7;
            while(idx<rects.size() && lines+7+extra<=max){
                code.append(shift);
                lines+=start;
                int queued=start, color=0;
                // Every flush must set its own color. Other chips share the display.
                while(idx<rects.size() && lines+(wide?8:7)<=max && queued+(wide?3:2)<=batch){
                    Rect r=rects.get(idx++);
                    if(color!=r.color || queued==start){
                        color=r.color;
                        code.append("draw color ").append(color>>>24).append(' ').append(color>>>16&255)
                            .append(' ').append(color>>>8&255).append(" 255 0 0\n");
                        queued++; lines++;
                    }
                    code.append("draw rect ").append(r.x-dx).append(' ').append(height-r.y-r.h-dy).append(' ')
                        .append(r.w).append(' ').append(r.h).append(" 0 0\n");
                    queued++; lines++;
                }
                if(wide){code.append("draw reset 0 0 0 0 0 0\n");queued++;lines++;}
                // Accumulate at least three instructions so the queue measurement,
                // conditional and flush run together, even on a micro processor.
                // Return to the wait when the display is off-screen or full.
                code.append("wait 0.05\nsensor pending panel @bufferSize\njump ").append(lines)
                    .append(" greaterThan pending ").append(LExecutor.maxDisplayBuffer-queued)
                    .append("\ndrawflush panel\n");
                lines+=4;
            }
            // Refresh after rebuilding, loading a save, or returning to the field of view.
            code.append(xl ? "wait 30\n" : "wait 3\n");
            programs.add(code.toString());
        }
        return programs;
    }
}
