package conmod.processing;
import java.util.*;
import java.util.concurrent.CancellationException;

/** Allocate splits to the regions with the highest total squared RGB error. */
public final class Adaptive {
    private record Region(int x,int y,int w,int h,int color,double error){}
    private static Region measure(Picture p,int x,int y,int w,int h){
        long r=0,g=0,b=0,s=0;
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++){
            int c=p.rgba()[j*p.w()+i],a=c>>>24,d=c>>>16&255,e=c>>>8&255;
            r+=a;g+=d;b+=e;s+=a*a+d*d+e*e;
        }
        int n=w*h;
        int color=(int)(((r+n/2)/n<<24)|((g+n/2)/n<<16)|((b+n/2)/n<<8)|255);
        return new Region(x,y,w,h,color,s-(r*r+g*g+b*b)/(double)n);
    }
    public static void apply(Picture p,int width,int height,int budget){
        var q=new PriorityQueue<Region>(Comparator.comparingDouble(Region::error).reversed()
            .thenComparingInt(Region::y).thenComparingInt(Region::x));
        for(int y=0;y<p.h();y+=height)for(int x=0;x<p.w();x+=width){
            q.add(measure(p,x,y,width,height));
            while(q.size()<budget && q.peek().error>0){
                if(Thread.currentThread().isInterrupted())throw new CancellationException();
                var a=q.remove();
                int w=a.w,h=a.h,i=a.x,j=a.y;
                if(w>=h){
                    q.add(measure(p,i,j,w/2,h));q.add(measure(p,i+w/2,j,w-w/2,h));
                }else{
                    q.add(measure(p,i,j,w,h/2));q.add(measure(p,i,j+h/2,w,h-h/2));
                }
            }
            for(var a:q)for(int j=a.y;j<a.y+a.h;j++)
                Arrays.fill(p.rgba(),j*p.w()+a.x,j*p.w()+a.x+a.w,a.color);
            q.clear();
        }
    }
}
