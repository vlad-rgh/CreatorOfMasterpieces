import conmod.logic.Programs;
import conmod.processing.Picture;
import conmod.preview.*;
import java.util.*;

public final class ExportTest {
    private static int checks;
    private static void expect(boolean ok,String label){
        if(!ok) throw new AssertionError(label);
        checks++;
    }

    private static void testPalette(int size,int bits){
        var rng=new Random(934);
        int[] colors=new int[1<<bits];
        for(int i=0;i<colors.length;i++) colors[i]=rng.nextInt()|255;
        int w=3*size,h=2*size;
        int[] raw=new int[w*h];
        for(int i=0;i<raw.length;i++) raw[i]=rng.nextInt()|255;
        int[] last=null;
        for(var mode:Picture.Dither.values()){
            var pic=new Picture(w,h,raw.clone());
            var ids=pic.palette(colors,mode);
            expect(!Arrays.equals(last,pic.rgba()),"dither "+mode);
            last=pic.rgba();
            for(int y=0;y<h;y+=size) for(int x=0;x<w;x+=size){
                byte[] packed=Picture.pack(ids,w,x,y,size,bits);
                expect(packed.length==size*size*bits/8,"data size");
                for(int k=0;k<size*size;k++){
                    int bit=k*bits,offset=bit/8;
                    int val=(packed[offset]&255) | ((offset+1<packed.length?packed[offset+1]&255:0)<<8);
                    int idx=(val>>(bit%8))&((1<<bits)-1);
                    expect(colors[idx]==pic.rgba()[(y+k/size)*w+x+k%size],"canvas unpack");
                }
            }
        }
    }

    /** Reconstruct every pixel from compiled rects, checking bounds and per-flush color. */
    private static void roundTrip(Picture pic,boolean split){
        int w=pic.w(),h=pic.h();
        int[] actual=new int[w*h];
        var codes=Programs.compile(pic,0,0,w,h,Programs.maxChips);
        expect((codes.size()>1)==split,"program count");
        for(String code:codes){
            String[] lines=code.split("\n");
            expect(lines.length<=1000 && code.length()<102400,"program limits");
            int color=0,queued=0;
            for(int i=0;i<lines.length;i++){
                String[] parts=lines[i].split(" ");
                switch(parts[0]){
                    case "draw" -> {
                        queued++;
                        int a=Integer.parseInt(parts[2]),b=Integer.parseInt(parts[3]);
                        int c=Integer.parseInt(parts[4]),d=Integer.parseInt(parts[5]);
                        if(parts[1].equals("color")) color=a<<24|b<<16|c<<8|d;
                        else{
                            if(!parts[1].equals("rect") || color==0 || a+c>w || b+d>h) throw new AssertionError("rect");
                            for(int x=a;x<a+c;x++) for(int y=b;y<b+d;y++){
                                int pos=(h-y-1)*w+x;
                                if(actual[pos]!=0) throw new AssertionError("overlap");
                                actual[pos]=color;
                            }
                        }
                    }
                    case "drawflush" -> {
                        expect(queued>0 && queued<=256 && lines[i-1].equals("jump "+(i-3)
                            +" greaterThan pending "+(1024-queued)) && lines[i-3].equals("wait 0.05"),"flush guard");
                        color=queued=0;
                    }
                }
            }
            expect(queued==0,"trailing commands");
        }
        expect(Arrays.equals(actual,pic.rgba()),"full raster");
    }
    private static void grids(){
        expect(Layout.fit(2560,1440,176,0,2,1).equals(new Layout(2,1,313,176,19,0)),"landscape");
        expect(Layout.fit(1440,2560,176,0,1,2).equals(new Layout(1,2,176,313,0,19)),"portrait");
        expect(Layout.fit(736,736,176,0,2,2).equals(new Layout(2,2,352,352,0,0)),"square");
        expect(Layout.fit(2560,1440,24,0,2,1).equals(new Layout(2,1,43,24,2,0)),"canvas");
        expect(Layout.fit(2560,1440,32,6,2,1).equals(new Layout(2,1,36,20,8,0)),"framed field");
        expect(Layout.fit(1,65535,12,0,2,1).width()==1,"thin image");
        expect(Layout.fit(65535,1,24,0,1,2).height()==1,"wide image");
        for(int size:new int[]{12,24,32,80,176}){
            int frame=size==32 ? 6 : 0;
            for(int cols=1;cols<=10;cols++) for(int rows=1;rows<=10;rows++){
                int w=size*cols-2*frame,h=size*rows-2*frame;
                var fit=Layout.fit(2560,1440,size,frame,cols,rows);
                expect(fit.cols()==cols && fit.rows()==rows && (fit.width()==w || fit.height()==h),"grid");
                expect(fit.width()<=w && fit.height()<=h && fit.left()==(w-fit.width())/2
                    && fit.top()==(h-fit.height())/2,"center");
                expect(Math.abs(fit.width()*9-fit.height()*16)<=8,"aspect");
            }
        }
        try{ Layout.fit(1,1,12,0,0,1); throw new AssertionError("zero columns"); }
        catch(IllegalArgumentException expected){ checks++; }
        var stripes=new SourceImage("test",3,1,3,1,new int[]{255,-1,255});
        expect(Arrays.equals(stripes.reduce(2,1).pixels(),new int[]{0x555555ff,0x555555ff}),"fractional coverage");
        var alpha=new SourceImage("alpha",2,1,2,1,new int[]{0xff0000ff,0x0000ff00});
        expect(alpha.reduce(1,1).pixels()[0]==0xff000080,"no transparent blue halo");
        var edges=new SourceImage("test",2,2,2,2,new int[]{0xff0000ff,0x00ff00ff,0x0000ffff,-1});
        expect(edges.reduce(1,1).pixels()[0]==0x808080ff,"four corners averaged");
        expect(edges.reduce(2,2)==edges && edges.reduce(4,4)==edges,"original resolution retained");
    }
    public static void main(String[] args){
        grids();
        var panel=Layout.calculate(220,120,32,false,6);
        expect(panel.equals(new Layout(8,5,220,120,12,14)),"tiled frame");
        expect(Layout.calculate(32,32,32,false,6).cols()==2,"32px does not fit");
        expect(Layout.calculate(220,120,32,true,6).equals(new Layout(1,1,20,11,0,4)),"fit");
        for(int x=1;x<=501;x++){
            var p=Layout.calculate(x,1,32,false,6);
            expect(p.cols()*32-12>=x && (p.cols()-1)*32-12<x,"visible extent");
        }
        var image=new SourceImage("test",3,1,3,1,new int[]{0x12345600,0xff000080,0xffff00ff});
        var p=Layout.calculate(3,1,3,false);
        var black=Picture.render(image,p,3,3,false,1);
        var white=Picture.render(image,p,3,3,true,1);
        expect(black.rgba()[3]==255 && black.rgba()[4]==0x800000ff,"black alpha");
        expect(white.rgba()[3]==-1 && white.rgba()[4]==0xff7f7fff,"white alpha");
        var grouped=Picture.render(image,p,3,3,false,2);
        expect(grouped.rgba()[3]==0x400000ff && grouped.rgba()[5]==0xffff00ff,"group tail");
        for(int edge:new int[]{80,176}){
            int span=2*edge+16;
            int[] coords=new int[span*span];
            for(int i=0;i<coords.length;i++)coords[i]=i<<8|255;
            var raw=new SourceImage("seams",span,span,span,span,coords);
            var wall=Layout.fit(span,span,edge,0,2,2).behindFrames(span,span,edge,false);
            expect(wall.width()==span && wall.height()==span,"continuous field");
            var cut=Picture.render(raw,wall,2*edge,2*edge,false,1);
            for(int y=0;y<edge*2;y++)for(int x=0;x<edge*2;x++){
                int sx=x+(x>=edge?16:0),sy=y+(y>=edge?16:0);
                expect(cut.rgba()[y*edge*2+x]==coords[sy*span+sx],"16 px behind each bezel");
            }
            var full=Layout.calculate(edge*2,edge,edge,false).behindFrames(edge*2,edge,edge,true);
            expect(full.left()==8 && full.top()==0 && full.width()==edge*2,"original centered");
        }
        testPalette(12,3);
        testPalette(24,4);
        roundTrip(black,false);
        int[] data=new int[176*176];
        Arrays.fill(data,0xffffffff);
        var pic=new Picture(176,176,data);
        roundTrip(pic,false);
        expect(Programs.compile(pic,0,0,176,176,1).get(0).contains("draw rect 0 0 176 176"),"merged block");
        var r=new Random(7);
        for(int i=0;i<data.length;i++)data[i]=r.nextInt()|255;
        roundTrip(pic,true);
        expect(Programs.compile(pic,0,0,176,176,64).size()<=64,"four dense displays");
        try{
            Programs.compile(pic,0,0,176,176,1);
            throw new AssertionError("budget");
        }catch(IllegalArgumentException ex){expect("complex".equals(ex.getMessage()),"too detailed");}
        System.out.println("CON export: "+checks+" checks passed");
    }
}
