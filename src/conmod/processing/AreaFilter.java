package conmod.processing;

import java.util.concurrent.CancellationException;

/** Box resampling with exact fractional coverage. Source colors are premultiplied
 * during accumulation so hidden RGB values under transparent pixels cannot bleed. */
public final class AreaFilter {
    @FunctionalInterface public interface Pixel { int get(int x,int y); }

    public static int[] reduce(int sw,int sh,int w,int h,Pixel pixel){
        if(w<1 || h<1 || w>sw || h>sh || (long)sw*sh>100_000_000L ||
           (long)w*h>4_145_296L) throw new IllegalArgumentException("dimensions");
        int[] out=new int[w*h];
        // Intersections are measured in units of 1/w and 1/h of a source pixel.
        long area=(long)sw*sh;
        for(int y=0;y<h;y++){
            if(Thread.currentThread().isInterrupted()) throw new CancellationException();
            long top=(long)y*sh, bottom=top+sh;
            int firstY=(int)(top/h),lastY=(int)((bottom-1)/h);
            for(int x=0;x<w;x++){
                long left=(long)x*sw, right=left+sw;
                int firstX=(int)(left/w),lastX=(int)((right-1)/w);
                long alpha=0, red=0, green=0, blue=0;
                for(int j=firstY;j<=lastY;j++){
                    long dy=Math.min(bottom,(long)(j+1)*h)-Math.max(top,(long)j*h);
                    for(int i=firstX;i<=lastX;i++){
                        long dx=Math.min(right,(long)(i+1)*w)-Math.max(left,(long)i*w);
                        int c=pixel.get(i,j);
                        long a=(c&255)*dx*dy;
                        alpha+=a;
                        red+=a*(c>>>24);
                        green+=a*(c>>>16&255);
                        blue+=a*(c>>>8&255);
                    }
                }
                if(alpha!=0){
                    long half=alpha/2;
                    out[y*w+x]=((int)((red+half)/alpha)<<24) | ((int)((green+half)/alpha)<<16)
                        | ((int)((blue+half)/alpha)<<8) | (int)((alpha+area/2)/area);
                }
            }
        }
        return out;
    }
}
