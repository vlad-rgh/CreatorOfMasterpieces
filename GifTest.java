import conmod.animation.Gif;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import javax.imageio.ImageIO;
import java.util.Arrays;
import java.util.Random;
import org.w3c.dom.Node;

/** These JDK reference reads run only during verification, never on a player's client. */
public class GifTest {
    private static int checks;
    private static void expect(boolean ok, String detail){
        if(!ok)throw new AssertionError(detail);
        checks++;
    }
    private static int attr(Node n,String key){return Integer.parseInt(n.getAttributes().getNamedItem(key).getNodeValue());}
    private static void verifySeam() throws Exception{
        File file=new File("tests/media/seam.gif");
        Gif decoded=Gif.read(file);
        expect(decoded.count()==20 && decoded.repeat(),"seam count");
        var reference=ImageIO.getImageReadersByFormatName("gif").next();
        try(var in=ImageIO.createImageInputStream(file)){
            reference.setInput(in);
            int[] canvas=new int[64*32];
            for(int i=0;i<20;i++){
                var frame=reference.read(i);
                Node node=reference.getImageMetadata(i).getAsTree("javax_imageio_gif_image_1.0").getFirstChild();
                while(!node.getNodeName().equals("ImageDescriptor"))node=node.getNextSibling();
                int left=attr(node,"imageLeftPosition"),top=attr(node,"imageTopPosition");
                for(int y=0;y<frame.getHeight();y++)for(int x=0;x<frame.getWidth();x++){
                    int argb=frame.getRGB(x,y);
                    if((argb>>>24)!=0)canvas[(top+y)*64+x+left]=Integer.rotateLeft(argb,8);
                }
                var gif=decoded.frames().get(i);
                expect(gif.width()==64 && gif.height()==32 && decoded.ms(i,0)==100,"dimensions and delay");
                expect(Arrays.equals(canvas,gif.pixels()),"composite "+i);
            }
        }finally{reference.dispose();}
        for(int step:new int[]{1,2,3,4,6,8}){
            var clip=decoded.every(step);
            expect(clip.count()==1+19/step && Arrays.stream(clip.delays()).sum()==2000,"stride "+step);
            for(int i=0;i<clip.count();i++){
                expect(clip.frames().get(i)==decoded.frames().get(i*step) && clip.ms(i,5)==200,"sampled timing");
            }
        }
    }

    private static void reject(Path path,byte[] bytes)throws Exception{
        Files.write(path,bytes);
        try{Gif.read(path.toFile());throw new AssertionError("corrupt GIF was accepted");}
        catch(IOException expected){checks++;}
    }

    // One red pixel over a two-pixel transparent canvas. Each image is a separate subframe.
    private static void disposal(Path file,int method)throws Exception{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        data.write("GIF89a".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        data.write(new byte[]{2,0,1,0,(byte)128,0,0,0,0,0,(byte)255,0,0});
        for(int i=0;i<2;i++){
            data.write(new byte[]{33,(byte)249,4,(byte)((method<<2)|1),5,0,0,0,44,(byte)i,0,0,0,1,0,1,0,0,2,2,76,1,0});
        }
        data.write(59);
        Files.write(file,data.toByteArray());
        var clip=Gif.read(file.toFile());
        int red=0xff0000ff;
        expect(Arrays.equals(clip.frames().get(0).pixels(),new int[]{red,0}),"transparent start");
        expect(Arrays.equals(clip.frames().get(1).pixels(),new int[]{method==1?red:0,red}),"disposal "+method);
    }
    public static void main(String[] args)throws Exception{
        verifySeam();
        var list=new java.util.ArrayList<conmod.preview.SourceImage>();
        for(int v:new int[]{0,0,1,2,3,6,6,6}){
            list.add(new conmod.preview.SourceImage("hold",1,1,1,1,new int[]{v*0x01010100+255}));
        }
        var hold=new Gif(list,new int[]{30,40,30,40,30,100,200,300},true);
        expect(Arrays.equals(hold.merge(false).delays(),new int[]{70,30,40,30,600}),"lossless holds");
        var near=hold.merge(true);
        expect(Arrays.equals(near.delays(),new int[]{140,30,600}),"compare with retained frame");
        expect(near.ms(0,10)==400 && near.ms(2,10)==300,"fixed FPS holds");
        expect(Arrays.stream(hold.every(2).merge(true).delays()).sum()==770,"step and hold");
        expect(near.repeat(),"loop preserved");
        Path tmp=Files.createTempFile("con-check-",".gif");
        try{
            for(int i=1;i<=3;i++)disposal(tmp,i);
            var noise=new BufferedImage(263,179,BufferedImage.TYPE_BYTE_INDEXED);
            Random rng=new Random(123);
            for(int y=0;y<noise.getHeight();y++)for(int x=0;x<noise.getWidth();x++)noise.setRGB(x,y,rng.nextInt()|0xff000000);
            ImageIO.write(noise,"GIF",tmp.toFile());
            var decoded=Gif.read(tmp.toFile());
            var img=ImageIO.read(tmp.toFile());
            for(int y=0;y<img.getHeight();y++){
                for(int x=0;x<img.getWidth();x++){
                    if(Integer.rotateLeft(img.getRGB(x,y),8)!=decoded.frames().get(0).pixels()[y*img.getWidth()+x])
                        throw new AssertionError("LZW / interlace "+x+","+y);
                }
                checks++;
            }
            byte[] data=Files.readAllBytes(tmp);
            reject(tmp,Arrays.copyOf(data,data.length/2));
            reject(tmp,new byte[]{1,2});
            data[6]=data[7]=(byte)255;
            reject(tmp,data);
        }finally{Files.deleteIfExists(tmp);}
        System.out.println("CON GIF: "+checks+" checks passed");
    }
}
