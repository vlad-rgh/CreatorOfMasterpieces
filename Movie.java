package conmod.animation;

import arc.struct.*;
import conmod.logic.*;
import conmod.preview.*;
import conmod.processing.*;
import conmod.schematics.Generator;
import mindustry.game.Schematic;
import mindustry.game.Schematic.Stile;
import mindustry.logic.LExecutor;
import mindustry.world.blocks.logic.*;
import java.util.*;
import java.util.concurrent.CancellationException;

/** Compile motion to ordinary Mindustry processors. No mod is required for playback. */
public final class Movie {
    public record Output(Generator.Result result,List<Picture> frames) {}
    private record Command(int color,String text){}
    private static final int maxChanges=976, maxWorkers=96, maxFrames=120;
    private static void guard(boolean ok){if(!ok)throw new IllegalArgumentException("gifDense");}
    private static void check(){if(Thread.currentThread().isInterrupted())throw new CancellationException();}

    public static Output generate(Gif gif,Generator.Options options,int fps,boolean loop,boolean smooth){
        return generate(gif,options,fps,loop,smooth,false,false);
    }
    public static Output generate(Gif gif,Generator.Options options,int fps,boolean loop,boolean smooth,boolean compact,boolean toggle){
        var s=options.screen();
        var p=options.plan();
        int n=s.pixels(),size=s.cells(),w=p.cols()*size,h=p.rows()*size;
        int pw=s.visible(p.cols()),ph=s.visible(p.rows()),count=gif.count();
        if(count>maxFrames || (long)pw*ph*count>Gif.maxPixels)
            throw new IllegalArgumentException("gifOutput");
        if(options.logic()==null)throw new IllegalArgumentException("gifLogic");
        if(Math.max(w,h)>options.cap() || (s.limit()>0 && Math.max(p.cols(),p.rows())>s.limit()))
            throw new IllegalArgumentException("tooBig");
        boolean tiled=s.block() instanceof TileableLogicDisplay;
        CanvasBlock canvas=s.block() instanceof CanvasBlock c?c:null;
        List<Picture> pics=new ArrayList<>();
        byte[][] ids=new byte[count][];
        int[] delays=new int[count];
        for(int f=0;f<count;f++){
            check();
            SourceImage frame=gif.frames().get(f);
            if(smooth)frame=frame.reduce(p.width(),p.height());
            Picture pic=options.render(frame,pw,ph);
            if(canvas!=null)ids[f]=pic.palette(canvas.palette,options.dither(),p,options.step());
            pics.add(pic);
            delays[f]=gif.ms(f,fps);
        }
        boolean solo=false;
        var workers=new Placement(w,h,options.cap(),size,tiled,options.sources());
        var tiles=new Seq<Stile>();
        for(int row=0;row<p.rows();row++)for(int col=0;col<p.cols();col++){
            check();
            int x=col*size+(size-1)/2,y=(p.rows()-1-row)*size+(size-1)/2;
            byte[] data=canvas==null?null:Picture.pack(ids[0],pw,col*n,row*n,n,canvas.bitsPerPixel);
            tiles.add(new Stile(s.block(),x,y,data,(byte)0));
            if(tiled && (col!=0 || row!=0)) continue;
            int width=tiled?pw:n, height=tiled?ph:n;
            var updates=new ArrayList<List<Command>>();
            int total=0;
            for(int f=0;f<count;f++){
                check();
                List<Command> cmds=canvas==null
                    ? rectangles(pics.get(f),f==0?null:pics.get(f-1),col*n,row*n,width,height)
                    : writes(ids[f],ids[(f+count-1)%count],pw,col*n,row*n,n);
                updates.add(cmds);
                total+=cmds.size();
                guard(total<=maxWorkers*990);
            }
            if(total==0)continue;
            if(tiled || p.cols()*p.rows()==1){
                String direct=single(updates,canvas!=null,width,height,delays,loop,toggle);
                if(direct!=null){
                    workers.add(List.of(direct),x,y);
                    solo=true;
                    continue;
                }
            }
            List<String> programs=compile(updates,canvas!=null,width,height,workers.count(),delays,compact,options.logic().instructionsPerTick);
            workers.add(programs,x,y);
        }
        int chips=workers.count();
        if(solo)workers.solo(tiles,options.logic(),LogicBlock.getLinkName(s.block())+"1",toggle);
        else if(chips>0){
            String clock=clock(chips,delays,loop,toggle);
            workers.animate(tiles,options.logic(),clock,LogicBlock.getLinkName(s.block())+"1",toggle);
            chips++;
        }
        var tags=StringMap.of("name","!"+gif.frames().get(0).name(),"description","Создано в Creator of Masterpieces · GIF");
        var scheme=new Schematic(tiles,tags,workers.width(),workers.height());
        return new Output(new Generator.Result(scheme,pics.get(0),chips),List.copyOf(pics));
    }

    private static List<Command> writes(byte[] now,byte[] old,int stride,int x0,int y0,int n){
        var list=new ArrayList<Command>();
        // Interleave four pixel phases so multi-tick writes do not sweep down the canvas.
        for(int phase=0;phase<4;phase++)
        for(int y=phase/2;y<n;y+=2)for(int x=(phase&1)^(phase/2);x<n;x+=2){
            int i=(y0+y)*stride+x0+x;
            if(now[i]!=old[i])list.add(new Command(0,"write "+(now[i]&255)+" panel "+(y*n+x)));
        }
        return list;
    }

    /** Frame zero restores the entire output on each loop, including the margins. */
    private static List<Command> rectangles(Picture now,Picture old,int x0,int y0,int w,int h){
        var out=new ArrayList<Command>();
        boolean[] used=new boolean[w*h];
        int[] a=now.rgba(),b=old==null?null:old.rgba();
        int stride=now.w();
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int pos=(y0+y)*stride+x0+x,k=y*w+x,color=a[pos];
            if(used[k] || (b!=null && b[pos]==color))continue;
            int rw=1,rh=1;
            while(x+rw<w && !used[k+rw] && a[pos+rw]==color && (b==null || b[pos+rw]!=color))rw++;
            outer: while(y+rh<h){
                for(int u=0;u<rw;u++){
                    int m=pos+rh*stride+u;
                    if(used[k+rh*w+u] || a[m]!=color || (b!=null && b[m]==color))break outer;
                }
                rh++;
            }
            for(int j=0;j<rh;j++)Arrays.fill(used,k+j*w,k+j*w+rw,true);
            out.add(new Command(color,"draw rect "+x+" "+(h-y-rh)+" "+rw+" "+rh+" 0 0"));
            guard(out.size()<=maxChanges);
        }
        out.sort(Comparator.comparingInt(Command::color));
        return out;
    }

    private static void pause(List<String> lines,int index){
        int pos=lines.size();
        lines.add("getlink toggle "+index);
        lines.add("sensor running toggle @enabled");
        lines.add("jump "+pos+" notEqual running 1");
    }
    // One panel can time its own flushes, avoiding the sync processor and per-frame handshake.
    private static String single(List<List<Command>> updates,boolean canvas,int w,int h,int[] delays,boolean loop,boolean toggle){
        var lines=new ArrayList<String>();
        lines.add("getlink panel 0");
        lines.add("sensor wide panel @displayWidth");
        lines.add("jump 0 notEqual wide "+w);
        lines.add("sensor high panel @displayHeight");
        lines.add("jump 0 notEqual high "+h);
        for(int f=0;f<delays.length;f++){
            var cmds=updates.get(f);
            int first=lines.size(),last=0;
            if(!canvas)for(var c:cmds){
                if(c.color!=last){
                    last=c.color;
                    lines.add("draw color "+(last>>>24)+" "+(last>>>16&255)+" "+(last>>>8&255)+" 255 0 0");
                }
                lines.add(c.text);
            }
            if(lines.size()-first>LExecutor.maxGraphicsBuffer)return null;
            if(!canvas){
                lines.add("sensor pending panel @bufferSize");
                lines.add("jump "+(lines.size()-1)+" greaterThan pending 0");
            }
            lines.add("jump "+lines.size()+" lessThan @tick due");
            if(toggle)pause(lines,1);
            if(canvas)for(var c:cmds)lines.add(c.text);
            else if(!cmds.isEmpty())lines.add("drawflush panel");
            lines.add("set phase "+(f+1));
            // A canvas changes during writes. Start its hold once all pixels are in place.
            lines.add("op add due @tick "+Math.max(1,Math.round(delays[f]*.06f)));
            if(lines.size()>=Math.min(1000,LExecutor.maxInstructions))return null;
        }
        lines.add(loop?"jump 0 always 0 0":"stop");
        return String.join("\n",lines)+"\n";
    }

    // One controller advances only after every worker has submitted its next frame.
    // Time comes from the game clock and stops while the game is paused.
    static String clock(int chips,int[] delays,boolean loop,boolean toggle){
        var lines=new ArrayList<String>();
        lines.add("set phase 0");
        lines.add("set target 1");
        lines.add("set due 0");
        for(int i=0;i<chips;i++)lines.add("jump "+lines.size()+" notEqual ack"+i+" target");
        lines.add("jump "+lines.size()+" lessThan @tick due");
        if(toggle)pause(lines,0);
        lines.add("set stamp @tick");
        lines.add("set phase target");
        lines.add("op add target phase 1");
        lines.add("jump "+(lines.size()+2)+" lessThanEq target "+delays.length);
        lines.add(loop?"set target 1":"stop");
        lines.add("op mul pos phase 2");
        lines.add("op add @counter pos "+(lines.size()-1));
        for(int ms:delays){
            lines.add("op add due stamp "+Math.max(1,Math.round(ms*0.06f)));
            lines.add("jump 3 always 0 0");
        }
        return String.join("\n",lines)+"\n";
    }

    private static List<String> compile(List<List<Command>> updates,boolean canvas,int w,int h,int base,int[] delays,boolean compact,int ipt){
        int frames=updates.size(),peak=0,total=0;
        for(var cmds:updates){
            int cost=cmds.size(),last=0;
            if(!canvas)for(Command c:cmds)if(last!=c.color){cost++;last=c.color;}
            if(!canvas)guard(cost<=maxChanges);
            peak=Math.max(peak,cost);
            total+=cost;
        }
        int max=Math.min(1000,LExecutor.maxInstructions);
        int budget=Math.max(1,max-(canvas?3:6)*frames-14);
        int target=Math.max(1,(total+budget-1)/budget);
        int minMs=Arrays.stream(delays).min().orElse(100);
        int per=compact?256:Math.max(24,Math.min(200,(int)(minMs*.06f*ipt)-10));
        target=Math.max(target,(peak+per-1)/per);
        for(int lanes=target;lanes+base<=maxWorkers;lanes++){
            check();
            int[] used=new int[frames];
            var out=new ArrayList<String>();
            boolean fits=true;
            for(int lane=0;lane<lanes;lane++){
                var lines=new ArrayList<String>();
                lines.add("jump 0 lessThan @links 2");
                lines.add("getlink panel 0");
                lines.add("getlink clock 1");
                lines.add("sensor wide panel @displayWidth");
                lines.add("jump 0 notEqual wide "+w);
                lines.add("sensor high panel @displayHeight");
                lines.add("jump 0 notEqual high "+h);
                for(int f=0;f<frames;f++){
                    var cmds=updates.get(f);
                    int start=cmds.size()*lane/lanes,end=cmds.size()*(lane+1)/lanes;
                    int first=lines.size(),last=0;
                    if(!canvas)for(int j=start;j<end;j++){
                        var c=cmds.get(j);
                        if(c.color!=last){
                            last=c.color;
                            lines.add("draw color "+(last>>>24)+" "+(last>>>16&255)+" "+(last>>>8&255)+" 255 0 0");
                        }
                        lines.add(c.text);
                    }
                    int queued=lines.size()-first;
                    used[f]+=queued;
                    guard(used[f]<=LExecutor.maxDisplayBuffer-16);
                    if(queued>LExecutor.maxGraphicsBuffer){fits=false;break;}
                    if(!canvas && lane==0 && !cmds.isEmpty()){
                        // Reserve enough room for all lanes before acknowledging.
                        int pos=lines.size();
                        lines.add("sensor pending panel @bufferSize");
                        lines.add("jump "+pos+" greaterThan pending 0");
                    }
                    lines.add("write "+(f+1)+" clock \"ack"+(base+lane)+"\"");
                    int read=lines.size();
                    lines.add("read signal clock \"phase\"");
                    lines.add("jump "+read+" notEqual signal "+(f+1));
                    if(canvas){
                        for(int j=start;j<end;j++)lines.add(cmds.get(j).text);
                    }else if(queued>0)lines.add("drawflush panel");
                }
                lines.add("jump 0 always 0 0");
                if(lines.size()>max || !fits){fits=false;break;}
                out.add(String.join("\n",lines)+"\n");
            }
            if(fits)return out;
        }
        throw new IllegalArgumentException("gifDense");
    }
}
