package conmod.schematics;

import arc.struct.*;
import conmod.Masterpieces.Screen;
import conmod.preview.*;
import conmod.processing.Picture;
import conmod.logic.*;
import mindustry.game.Schematic;
import mindustry.game.Schematic.Stile;
import mindustry.world.blocks.logic.*;

public final class Generator {
    public record Options(Screen screen, Layout plan, boolean white, Picture.Dither dither,
                          int step, int cap, LogicBlock micro, LogicBlock logic,boolean sources) {
        public Options withStep(int value){return new Options(screen,plan,white,dither,value,cap,micro,logic,sources);}
        public Picture render(SourceImage src,int pw,int ph){
            Picture pic=Picture.render(src,plan,pw,ph,white,Math.max(1,step));
            if(!screen.canvas() && step<0){
                int tile=screen.pixels();
                boolean tiled=screen.block() instanceof TileableLogicDisplay;
                conmod.processing.Adaptive.apply(pic,tiled?pw:tile,tiled?ph:tile,-step);
            }
            return pic;
        }
    }
    public record Result(Schematic scheme,Picture picture,int chips) {}

    /** No game UI, GL operations, access to the world, or schematic IO on this thread. */
    public static Result generate(SourceImage src,Options opt){
        Screen s=opt.screen();
        Layout p=opt.plan();
        int n=s.pixels(), size=s.cells(), w=p.cols()*size,h=p.rows()*size;
        int pw=s.visible(p.cols()),ph=s.visible(p.rows());
        if(s.limit()>0 && Math.max(p.cols(),p.rows())>s.limit()) throw new IllegalArgumentException("limit");
        if(Math.max(w,h)>opt.cap() || (long)pw*ph>4_145_296L) throw new IllegalArgumentException("tooBig");
        Picture pic=opt.render(src,pw,ph);
        byte[] ids=null;
        int bits=0;
        if(s.block() instanceof CanvasBlock canvas){
            bits=canvas.bitsPerPixel;
            if(bits<1 || bits>8 || canvas.palette.length<1 || canvas.palette.length>(1<<bits))
                throw new IllegalArgumentException("palette");
            ids=pic.palette(canvas.palette,opt.dither(),opt.plan(),opt.step());
        }
        Seq<Stile> tiles=new Seq<>();
        boolean tiled=s.block() instanceof TileableLogicDisplay;
        Placement chips=new Placement(w,h,opt.cap(),size,tiled,opt.sources());
        for(int row=0;row<p.rows();row++) for(int col=0;col<p.cols();col++){
            if(Thread.currentThread().isInterrupted()) throw new java.util.concurrent.CancellationException();
            int x=col*size+(size-1)/2, y=(p.rows()-1-row)*size+(size-1)/2;
            byte[] data=null;
            if(ids!=null) data=Picture.pack(ids,pw,col*n,row*n,n,bits);
            else if(!tiled) chips.add(Programs.compile(pic,col*n,row*n,n,n,Programs.maxChips-chips.count()),x,y);
            tiles.add(new Stile(s.block(),x,y,data,(byte)0));
        }
        if(tiled) chips.add(Programs.compile(pic,0,0,pw,ph,Math.max(w,h)>32?3072:Programs.maxChips),0,0);
        chips.place(tiles,opt.micro(),opt.logic());
        StringMap tags=StringMap.of("name","!"+src.name(),"description","Создано в Creator of Masterpieces");
        return new Result(new Schematic(tiles,tags,chips.width(),chips.height()),pic,chips.count());
    }
}
