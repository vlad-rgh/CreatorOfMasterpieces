package conmod.animation;
import conmod.preview.SourceImage;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

/** Local, silent, bounded conversion of short clips to the same timeline as GIF. */
public final class Video {
    private static String token(InputStream in)throws IOException{
        var s=new StringBuilder();
        int b;
        while((b=in.read())>32 && s.length()<12)s.append((char)b);
        if(b<0)throw new EOFException();
        return s.toString();
    }
    private static volatile Object library;
    public static void connect(Object mod){
        library=null;
        if(mod==null)return;
        try{
            if(Boolean.TRUE.equals(mod.getClass().getMethod("supported").invoke(mod)))library=mod;
        }catch(ReflectiveOperationException ignored){}
    }
    private static String system(){
        boolean windows=File.separatorChar=='\\';
        if(windows)for(String path:new String[]{"C:/ffmpeg/ffmpeg.exe","C:/ffmpeg/bin/ffmpeg.exe"}){
            File exe=new File(path);
            if(exe.isFile() && exe.canExecute())return exe.getAbsolutePath();
        }
        for(String dir:System.getenv().getOrDefault("PATH","").split(File.pathSeparator)){
            File exe=new File(dir,windows?"ffmpeg.exe":"ffmpeg");
            if(exe.isAbsolute() && exe.isFile() && exe.canExecute())return exe.getAbsolutePath();
        }
        return null;
    }
    public static String status(){
        return system()!=null?"ffSystem":library!=null?"ffBundled":"ffMissing";
    }
    static String executable() throws IOException{
        String path=system();
        if(path!=null)return path;
        Object provider=library;
        if(provider!=null)try{
            return (String)provider.getClass().getMethod("executable").invoke(provider);
        }catch(ReflectiveOperationException e){throw new IOException("ffmpeg",e);}
        throw new IOException("ffmpeg");
    }
    public static Gif read(File file)throws Exception{
        if(file.length()>128L*1024*1024)throw new IOException("videoLimit");
        Process process;
        try{
            process=new ProcessBuilder(executable(),"-nostdin","-v","error","-protocol_whitelist","file",
                "-f","mov","-i",file.getAbsolutePath(),"-map","0:v:0","-an","-vf",
                "fps=12,scale=w='min(iw,480)':h='min(ih,480)':force_original_aspect_ratio=decrease:flags=lanczos",
                "-frames:v","121","-c:v","ppm","-f","image2pipe","pipe:1")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        }catch(IOException e){throw new IOException("ffmpeg");}
        var timer=Executors.newSingleThreadScheduledExecutor();
        timer.schedule(()->{process.destroyForcibly();},40,TimeUnit.SECONDS);
        try(var in=new BufferedInputStream(process.getInputStream())){
            var frames=new ArrayList<SourceImage>();
            int[] delays=new int[120];
            int t=0;
            while(true){
                in.mark(1);if(in.read()<0)break;in.reset();
                if(Thread.interrupted())throw new InterruptedException();
                if(t>=120)throw new IOException("videoLimit");
                if(!token(in).equals("P6"))throw new IOException();
                int w=Integer.parseInt(token(in)),h=Integer.parseInt(token(in));
                if(w<1||h<1||w>480||h>480||!token(in).equals("255") ||
                    t>0 && (frames.get(0).width()!=w||frames.get(0).height()!=h))throw new IOException();
                int[] rgba=new int[w*h];
                byte[] raw=in.readNBytes(3*rgba.length);
                if(raw.length!=3*rgba.length)throw new EOFException();
                for(int i=0,k=0;i<rgba.length;i++)
                    rgba[i]=raw[k++]<<24|(raw[k++]&255)<<16|(raw[k++]&255)<<8|255;
                frames.add(new SourceImage(file.getName(),w,h,w,h,rgba));
                delays[t]=(t+1)*1000/12-t*1000/12;
                t++;
            }
            if(process.waitFor()!=0 || t==0)throw new IOException();
            return new Gif(List.copyOf(frames),Arrays.copyOf(delays,t),true);
        }finally{timer.shutdownNow();process.destroyForcibly();}
    }
}
