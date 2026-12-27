package conmod.animation;

import conmod.preview.SourceImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.CancellationException;

/** Bounded GIF87a/89a decoder. No java.desktop module is required in the game. */
public record Gif(List<SourceImage> frames, int[] delays, boolean repeat, int[] spans) {
    public Gif(List<SourceImage> frames,int[] delays,boolean repeat){
        this(frames,delays,repeat,null);
    }
    public static final int maxDecoded=32_000_000;
    /** Compare against the last retained frame so a slow fade still accumulates. */
    public Gif merge(boolean similar){
        var kept=new ArrayList<SourceImage>();
        int[] times=new int[count()], lengths=new int[count()];
        for(int i=0;i<count();i++){
            SourceImage frame=frames.get(i);
            if(kept.isEmpty() || !same(kept.get(kept.size()-1),frame,similar))kept.add(frame);
            times[kept.size()-1]+=delays[i];
            lengths[kept.size()-1]+=spans==null?1:spans[i];
        }
        int n=kept.size();
        return new Gif(List.copyOf(kept),Arrays.copyOf(times,n),repeat,Arrays.copyOf(lengths,n));
    }
    private static boolean same(SourceImage a,SourceImage b,boolean similar){
        if(a==b)return true;
        int[] x=a.pixels(),y=b.pixels();
        if(!similar)return Arrays.equals(x,y);
        long limit=6L*x.length;
        for(int j=0;j<x.length;j++){
            int u=x[j],v=y[j];
            if(u==v)continue;
            if((u&255)!=(v&255))return false;
            limit-=Math.abs((u>>>24)-(v>>>24))+Math.abs((u>>>16&255)-(v>>>16&255))+Math.abs((u>>>8&255)-(v>>>8&255));
            if(limit<0)return false;
        }
        return true;
    }
    public static final int maxFrames=240, maxPixels=16_000_000;
    public int count(){return frames.size();}
    public int ms(int frame,int fps){return fps==0 ? delays[frame] : Math.round(1000f*(spans==null?1:spans[frame])/fps);}
    /** Keep source timing by assigning the skipped delays to the preceding sample. */
    public Gif every(int step){
        if(step<1)throw new IllegalArgumentException();
        if(step==1 || count()==1)return this;
        int n=(count()-1)/step+1;
        var sampled=new ArrayList<SourceImage>(n);
        int[] timing=new int[n];
        for(int i=0;i<count();i++){
            if(i%step==0)sampled.add(frames.get(i));
            timing[i/step]+=delays[i];
        }
        return new Gif(List.copyOf(sampled),timing,repeat);
    }
    public static Gif read(File file) throws IOException {
        if(file.length()>32L*1024*1024) throw new IOException("gifLimit");
        try(var in=new BufferedInputStream(new FileInputStream(file))){
            return new Reader(in).decode(file.getName());
        }
    }

    private static final class Reader {
        final InputStream in;
        final int[] prefix=new int[4096],suffix=new int[4096],stack=new int[4097];
        int blockLeft, bits, reservoir;
        Reader(InputStream in){this.in=in;}
        int u8()throws IOException{
            int b=in.read();
            if(b<0) throw new EOFException("gifBroken");
            return b;
        }
        int u16()throws IOException{return u8() | (u8()<<8);}
        void check(boolean ok)throws IOException{if(!ok) throw new IOException("gifBroken");}
        void limit(boolean ok)throws IOException{if(!ok) throw new IOException("gifLimit");}
        int[] table(int flags)throws IOException{
            if((flags&128)==0) return null;
            int[] colors=new int[2<<(flags&7)];
            for(int i=0;i<colors.length;i++)colors[i]=(u8()<<24)|(u8()<<16)|(u8()<<8)|255;
            return colors;
        }
        void skip()throws IOException{
            for(int n=u8();n>0;n=u8())in.skipNBytes(n);
        }
        int code(int width)throws IOException{
            while(bits<width){
                if(blockLeft==0){blockLeft=u8();check(blockLeft!=0);}
                reservoir|=u8()<<bits;
                bits+=8;blockLeft--;
            }
            int value=reservoir & ((1<<width)-1);
            bits-=width;reservoir>>>=width;
            return value;
        }

        byte[] lzw(int pixels)throws IOException{
            int min=u8();
            check(min>=2 && min<=8);
            int clear=1<<min,end=clear+1,next=end+1,width=min+1;
            int pos=0,prev=-1,first=0;
            byte[] out=new byte[pixels];
            blockLeft=bits=reservoir=0;
            while(true){
                int symbol=code(width);
                if(symbol==end) break;
                if(symbol==clear){width=min+1;next=end+1;prev=-1;continue;}
                check(symbol<next || (prev!=-1 && symbol==next && next<4096));
                int cur=symbol,depth=0;
                if(cur==next){stack[depth++]=first;cur=prev;}
                while(cur>=clear){
                    check(cur>end && cur<next && depth<4096);
                    stack[depth++]=suffix[cur];
                    cur=prefix[cur];
                }
                stack[depth++]=first=cur;
                check(pos+depth<=pixels);
                while(depth>0)out[pos++]=(byte)stack[--depth];
                if(prev!=-1 && next<4096){
                    prefix[next]=prev;
                    suffix[next++]=first;
                    if(next==(1<<width) && width<12)width++;
                }
                prev=symbol;
            }
            check(pos==pixels);
            in.skipNBytes(blockLeft);
            skip();
            return out;
        }

        Gif decode(String name)throws IOException{
            String signature=new String(in.readNBytes(6),java.nio.charset.StandardCharsets.US_ASCII);
            check(signature.equals("GIF89a") || signature.equals("GIF87a"));
            int w=u16(),h=u16(),flags=u8(),bg=u8();u8();
            limit(w>0 && h>0 && w<=4096 && h<=4096 && (long)w*h<=4_000_000L);
            int[] global=table(flags),canvas=new int[w*h];
            int background=global!=null && bg<global.length ? global[bg] : 0;
            int transparent=-1,disposal=0,delay=100;
            boolean repeat=true;
            var list=new ArrayList<SourceImage>();
            int[] delays=new int[maxFrames];
            long stored=0;
            while(true){
                if(Thread.currentThread().isInterrupted())throw new CancellationException();
                int type=u8();
                if(type==0x3b) break;
                if(type==0x21){
                    int kind=u8();
                    if(kind==0xf9){
                        check(u8()==4);
                        int packed=u8(),time=u16(),index=u8();
                        check(u8()==0);
                        delay=time==0?100:Math.max(20,time*10);
                        disposal=(packed>>2)&7;
                        transparent=(packed&1)!=0?index:-1;
                    }else if(kind==0xff){
                        int n=u8();
                        if(n==0)continue;
                        String id=new String(in.readNBytes(n),java.nio.charset.StandardCharsets.US_ASCII);
                        if(id.equals("NETSCAPE2.0") || id.equals("ANIMEXTS1.0")){
                            int count=u8();
                            if(count==0)continue;
                            if(count==3 && u8()==1){repeat=u16()==0;}
                            else if(count!=3) in.skipNBytes(count);
                            else in.skipNBytes(2);
                        }
                        skip();
                    }else skip();
                    continue;
                }
                check(type==0x2c);
                limit(list.size()<maxFrames);
                int left=u16(),top=u16(),fw=u16(),fh=u16(),packed=u8();
                check(fw>0 && fh>0 && left+fw<=w && top+fh<=h);
                int[] colors=table(packed);
                if(colors==null)colors=global;
                check(colors!=null);
                if(list.isEmpty() && transparent<0)Arrays.fill(canvas,background);
                int[] before=disposal==3 ? canvas.clone() : null;
                byte[] indices=lzw(fw*fh);
                int at=0;
                boolean interlaced=(packed&64)!=0;
                int[] first=interlaced ? new int[]{0,4,2,1} : new int[]{0};
                int[] stride=interlaced ? new int[]{8,8,4,2} : new int[]{1};
                for(int pass=0;pass<first.length;pass++)
                    for(int y=first[pass];y<fh;y+=stride[pass]){
                        int row=(top+y)*w+left;
                        for(int x=0;x<fw;x++){
                            int index=indices[at++]&255;
                            if(index!=transparent){
                                check(index<colors.length);
                                canvas[row+x]=colors[index];
                            }
                        }
                    }
                delays[list.size()]=delay;
                SourceImage prev=list.isEmpty()?null:list.get(list.size()-1);
                if(prev!=null && Arrays.equals(prev.pixels(),canvas))list.add(prev);
                else{
                    stored+=(long)w*h;
                    limit(stored<=maxDecoded);
                    list.add(new SourceImage(name,w,h,w,h,canvas.clone()));
                }
                if(disposal==3)canvas=before;
                if(disposal==2)for(int y=top;y<top+fh;y++)
                    Arrays.fill(canvas,y*w+left,y*w+left+fw,transparent>=0?0:background);
                transparent=-1;disposal=0;delay=100;
            }
            check(!list.isEmpty());
            return new Gif(List.copyOf(list),Arrays.copyOf(delays,list.size()),repeat);
        }
    }
}
