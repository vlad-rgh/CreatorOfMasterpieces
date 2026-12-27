package conmod.processing;

import conmod.preview.Layout;
import conmod.preview.SourceImage;
import java.util.Arrays;

/** Top-left origin, opaque RGBA8888. Palette conversion happens before splitting. */
public record Picture(int w, int h, int[] rgba) {
    public enum Dither { none, bayer, diffusion }
    private static final int[] threshold={0,8,2,10,12,4,14,6,3,11,1,9,15,7,13,5};

    public static Picture render(SourceImage src, Layout p, int w, int h, boolean white, int step){
        if(p.gap()>0){
            Layout flat=new Layout(p.cols(),p.rows(),p.width(),p.height(),p.left(),p.top());
            Picture virtual=render(src,flat,p.fieldWidth(w),p.fieldHeight(h),white,step);
            int[] packed=new int[w*h];
            int tw=w/p.cols(),th=h/p.rows();
            for(int y=0;y<h;y++)for(int x=0;x<w;x+=tw)
                System.arraycopy(virtual.rgba,(y+y/th*p.gap())*virtual.w+x+x/tw*p.gap(),packed,y*w+x,tw);
            return new Picture(w,h,packed);
        }
        int[] out=new int[w*h];
        int bg=white?255:0;
        Arrays.fill(out, white ? 0xffffffff : 0xff);
        for(int y=0;y<p.height();y++){
            int sy=SourceImage.coordinate(y,p.height(),src.thumbH());
            for(int x=0;x<p.width();x++){
                int sx=SourceImage.coordinate(x,p.width(),src.thumbW());
                int c=src.pixels()[sy*src.thumbW()+sx];
                int a=c&255, k=bg*(255-a)+127;
                out[(y+p.top())*w+x+p.left()]=(((c>>>24)*a+k)/255<<24)
                    | ((((c>>>16)&255)*a+k)/255<<16) | ((((c>>>8)&255)*a+k)/255<<8) | 255;
            }
        }
        // Keep the 1:1 field and its margins. Only group pixels inside the picture.
        if(step>1){
            for(int y=p.top();y<p.top()+p.height();y+=step){
                int y2=Math.min(p.top()+p.height(),y+step);
                for(int x=p.left();x<p.left()+p.width();x+=step){
                    int x2=Math.min(p.left()+p.width(),x+step);
                    int r=0,g=0,b=0,n=(x2-x)*(y2-y);
                    for(int j=y;j<y2;j++) for(int i=x;i<x2;i++){
                        int c=out[j*w+i];
                        r+=c>>>24; g+=c>>>16&255; b+=c>>>8&255;
                    }
                    int avg=(r/n<<24)|(g/n<<16)|(b/n<<8)|255;
                    for(int j=y;j<y2;j++) Arrays.fill(out,j*w+x,j*w+x2,avg);
                }
            }
        }
        return new Picture(w,h,out);
    }

    // Quantize one averaged sample per group, then expand without touching the margins.
    public byte[] palette(int[] colors,Dither dither,Layout p,int step){
        if(step<=1)return palette(colors,dither);
        int cols=(p.width()+step-1)/step, rows=(p.height()+step-1)/step;
        Picture small=new Picture(cols,rows,new int[cols*rows]);
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++)
            small.rgba[y*cols+x]=rgba[(p.top()+y*step)*w+p.left()+x*step];
        byte[] grouped=small.palette(colors,dither);
        byte[] ids=palette(colors,Dither.none);
        for(int y=0;y<p.height();y++)for(int x=0;x<p.width();x++){
            int pos=(p.top()+y)*w+p.left()+x;
            ids[pos]=grouped[(y/step)*cols+x/step];
            rgba[pos]=colors[ids[pos]&255];
        }
        return ids;
    }

    /** Quantize in-place and retain indices for CanvasBlock's packed data format. */
    public byte[] palette(int[] colors,Dither dither) {
        byte[] ids=new byte[rgba.length];
        float[] row=new float[(w+2)*3], next=new float[row.length];
        for(int y=0;y<h;y++){
            for(int x=0;x<w;x++){
                int pos=y*w+x, c=rgba[pos], i=3*(x+1);
                float delta=dither==Dither.bayer ? (threshold[(y&3)*4+(x&3)]-7.5f)*5 : 0;
                float r=clip((c>>>24)+row[i]+delta);
                float g=clip((c>>>16&255)+row[i+1]+delta);
                float b=clip((c>>>8&255)+row[i+2]+delta);
                float best=Float.MAX_VALUE;
                int index=0;
                for(int j=0;j<colors.length;j++){
                    int q=colors[j];
                    float dr=r-(q>>>24),dg=g-(q>>>16&255),db=b-(q>>>8&255);
                    float cost=3*dr*dr+4*dg*dg+2*db*db;
                    if(cost<best){best=cost; index=j;}
                }
                int q=colors[index];
                rgba[pos]=q;
                ids[pos]=(byte)index;
                if(dither==Dither.diffusion){
                    diffuse(row,next,i,r-(q>>>24));
                    diffuse(row,next,i+1,g-(q>>>16&255));
                    diffuse(row,next,i+2,b-(q>>>8&255));
                }
            }
            float[] swap=row; row=next; next=swap;
            Arrays.fill(next,0);
        }
        return ids;
    }
    private static float clip(float n){return Math.max(0,Math.min(n,255));}
    private static void diffuse(float[] row,float[] next,int i,float error){
        float e=error/16;
        row[i+3]+=7*e;
        next[i-3]+=3*e;
        next[i]+=5*e;
        next[i+3]+=e;
    }
    public static byte[] pack(byte[] ids,int stride,int x,int y,int size,int bits){
        byte[] bytes=new byte[(size*size*bits+7)/8];
        int at=0;
        for(int j=0;j<size;j++) for(int i=0;i<size;i++){
            int id=ids[(y+j)*stride+x+i]&255;
            for(int k=0;k<bits;k++,at++){
                if((id&(1<<k))!=0) bytes[at>>>3]|=(byte)(1<<(at&7));
            }
        }
        return bytes;
    }
}
