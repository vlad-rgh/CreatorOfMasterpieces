import conmod.preview.*;
import java.util.*;
import java.io.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

// Run with gradlew check. No running client, display, or additional test libraries needed.
public class PreviewTest {
    static int checks;
    static void expect(boolean ok, String what) {
        if(!ok) throw new AssertionError(what);
        checks++;
    }
    static void testFile(Path p) throws IOException {
        var image=SourceImage.read(p.toFile());
        int[] rgb=image.pixels();
        int w=image.thumbW();
        expect(rgb[0]==0xff0000ff && rgb[w-1]==0x00ff00ff, "top "+p);
        expect(rgb[rgb.length-w]==0x0000ffff && rgb[rgb.length-1]==0xffff00ff,"bottom "+p);
    }
    public static void main(String[] args) throws Exception {
        arc.util.ArcNativesLoader.load();
        for(int tile : new int[]{12,24,32,80,176}) {
            for(int w : new int[]{1,tile-1,tile,tile+1,tile*3,1920,65535}) {
                for(int h : new int[]{1,tile,tile+1,1080}) {
                    var p=Layout.calculate(w,h,tile,false);
                    expect(p.width()==w && p.height()==h,"1:1");
                    expect(p.cols()*tile>=w && (p.cols()-1)*tile<w,"columns");
                    expect(p.rows()*tile>=h && (p.rows()-1)*tile<h,"rows");
                    expect(p.left()>=0 && p.top()>=0,"offsets");
                    var q=Layout.calculate(w,h,tile,true);
                    expect(q.cols()==1 && q.rows()==1 && Math.max(q.width(),q.height())==tile
                           && Math.min(q.width(),q.height())>0,"fit");
                }
            }
        }
        expect(Layout.calculate(220,120,176,true).equals(new Layout(1,1,176,96,0,40)),"220 fit");
        expect(Layout.calculate(220,120,176,false).equals(new Layout(2,1,220,120,66,28)),"220 full");
        expect(Layout.panel(.45f)==.35f && Layout.panel(.1f)==.18f,"panel");
        var tmp=Files.createTempFile("con-preview",".png");
        try {
            var in=new BufferedImage(2800,1400,BufferedImage.TYPE_INT_ARGB);
            in.setRGB(0,0,0x80ffa000);
            in.setRGB(2799,1399,0xffbb33aa);
            ImageIO.write(in,"png",tmp.toFile());
            var sample=SourceImage.read(tmp.toFile());
            expect(sample.width()==2800 && sample.height()==1400 && sample.thumbW()<=1280,"thumbnail");
            expect(sample.pixels()[0]==0xffa00080,"alpha");
            expect(sample.pixels()[sample.pixels().length-1]==0xbb33aaff,"last pixel");
            try (var bad=new DataOutputStream(Files.newOutputStream(tmp))) {
                bad.writeLong(0x89504e470d0a1a0aL);
                bad.writeInt(13); bad.writeInt(0x49484452);
                bad.writeInt(10001); bad.writeInt(10000);
            }
            try { SourceImage.read(tmp.toFile()); throw new AssertionError("oversized image"); }
            catch(SourceImage.ImageFailure e) { expect("dimensions".equals(e.key),"dimension diagnostic"); }
            Files.writeString(tmp,"invalid");
            try { SourceImage.read(tmp.toFile()); throw new AssertionError("corrupt file"); }
            catch(IOException expected) { checks++; }
        } finally { Files.deleteIfExists(tmp); }
        var dir=Path.of("tests/media");
        if(Files.isDirectory(dir)){
            try(var files=Files.newDirectoryStream(dir,"edge_*.png")) {
                for(var file:files) testFile(file);
            }
            var jpg=dir.resolve("Тест с пробелами.jpeg");
            if(Files.exists(jpg)) expect(SourceImage.read(jpg.toFile()).width()==320,"JPEG");
        }
        System.out.println("CON: "+checks+" checks passed");
    }
}
