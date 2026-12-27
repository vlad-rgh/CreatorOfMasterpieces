package conmod.logic;

import conmod.processing.Picture;
import mindustry.logic.LExecutor;
import java.util.*;

/** A group of processors paints disjoint, fully opaque rectangles. No clear/flicker. */
public final class Programs {
    public static final int maxChips=256;

    private static final class Rect {
        final int x,y,w,color;
        int h=1;
        Rect(int x,int y,int w,int color){this.x=x;this.y=y;this.w=w;this.color=color;}
    }

    /** Merge identical horizontal runs on successive scanlines, then group by color. */
    public static List<String> compile(Picture pic,int x0,int y0,int width,int height,int remaining){
        var rects=new ArrayList<Rect>();
        Rect[] above=new Rect[width];
        for(int y=0;y<height;y++){
            int base=(y0+y)*pic.w()+x0;
            for(int x=0;x<width;){
                int c=pic.rgba()[base+x],end=x+1;
                while(end<width && pic.rgba()[base+end]==c) end++;
                Rect p=above[x];
                if(p!=null && p.color==c && p.w==end-x && p.y+p.h==y) p.h++;
                else{
                    above[x]=new Rect(x,y,end-x,c);
                    rects.add(above[x]);
                    if(rects.size()>(long)remaining*LExecutor.maxInstructions) throw new IllegalArgumentException("complex");
                }
                x=end;
            }
        }
        rects.sort(Comparator.comparingInt(r->r.color));
        // Dense 176x176 panels need 64 rather than 65 processors with larger batches.
        // Four worst-case panels can then share the 256-chip budget.
        int batch=Math.min(rects.size()>=30000 ? 240 : 120,LExecutor.maxGraphicsBuffer);
        List<String> programs=new ArrayList<>();
        int max=Math.min(1000,LExecutor.maxInstructions);
        if(max<32) throw new IllegalArgumentException("complex");
        int idx=0;
        while(idx<rects.size()){
            if(programs.size()>=remaining) throw new IllegalArgumentException("complex");
            var code=new StringBuilder();
            code.append("getlink panel 0\njump 0 equal panel null\n")
                .append("sensor wide panel @displayWidth\njump 0 notEqual wide ").append(width)
                .append("\nsensor high panel @displayHeight\njump 0 notEqual high ").append(height)
                .append("\nwait ").append((programs.size()%53)*13/1000.0).append('\n');
            int lines=7;
            while(idx<rects.size() && lines+7<=max){
                int queued=0, color=0;
                // Every flush must set its own color. Other chips share the display.
                while(idx<rects.size() && lines+7<=max && queued+2<=batch){
                    Rect r=rects.get(idx++);
                    if(color!=r.color || queued==0){
                        color=r.color;
                        code.append("draw color ").append(color>>>24).append(' ').append(color>>>16&255)
                            .append(' ').append(color>>>8&255).append(" 255 0 0\n");
                        queued++; lines++;
                    }
                    code.append("draw rect ").append(r.x).append(' ').append(height-r.y-r.h).append(' ')
                        .append(r.w).append(' ').append(r.h).append(" 0 0\n");
                    queued++; lines++;
                }
                // Accumulate at least three instructions so the queue measurement,
                // conditional and flush run together, even on a micro processor.
                // Return to the wait when the display is off-screen or full.
                code.append("wait 0.05\nsensor pending panel @bufferSize\njump ").append(lines)
                    .append(" greaterThan pending ").append(LExecutor.maxDisplayBuffer-queued)
                    .append("\ndrawflush panel\n");
                lines+=4;
            }
            // Refresh after rebuilding, loading a save, or returning to the field of view.
            code.append("wait 3\n");
            programs.add(code.toString());
        }
        return programs;
    }
}
