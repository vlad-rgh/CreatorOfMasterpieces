package conmod.preview;

import arc.graphics.Pixmap;
import conmod.processing.AreaFilter;
import java.io.*;
import java.nio.file.Files;

/** Decode on the worker with Mindustry's Arc library. No AWT or ImageIO required. */
public record SourceImage(String name, int width, int height, int thumbW, int thumbH, int[] pixels) {
    private static final int MAX_SIDE = 1280;
    private static final int MAX_FILE = 128 * 1024 * 1024;

    public static final class ImageFailure extends IOException {
        public final String key;
        ImageFailure(String key, String detail) {
            super(detail);
            this.key = key;
        }
    }

    public static SourceImage read(File file) throws IOException {
        return read(file,0,0,false);
    }

    /** Re-sample from the original when the preview was reduced. */
    public static SourceImage read(File file, int outW, int outH,boolean smooth) throws IOException {
        var path = file.toPath();
        long length = Files.size(path);
        if (length > MAX_FILE) throw new ImageFailure("bytes", length + " bytes");
        byte[] bytes;
        try (InputStream input = Files.newInputStream(path)) {
            bytes = input.readNBytes((int)length);
            if (bytes.length != length || input.read() != -1) throw new IOException("File changed during read");
        }

        // Check the header before Arc allocates a native RGBA buffer.
        int[] dimensions = dimensions(bytes);
        int w = dimensions[0], h = dimensions[1];
        if (w < 1 || h < 1 || Math.max(w, h) > 65535 || (long)w * h > 100_000_000L)
            throw new ImageFailure("dimensions", w + " × " + h);

        Pixmap pix;
        try { pix = new Pixmap(bytes); }
        catch (RuntimeException e) {
            throw new IOException("Arc: " + e.getMessage(), e);
        }
        try {
            if (pix.width != w || pix.height != h) throw new IOException("Inconsistent image dimensions");
            double scale = Math.min(1.0, MAX_SIDE / (double)Math.max(w,h));
            int tw = Math.max(1, (int)Math.round(w * scale));
            int th = Math.max(1, (int)Math.round(h * scale));
            if(outW>0 && outH>0){
                if((long)outW*outH>4_000_000L) throw new IOException("Output too large");
                tw=outW;
                th=outH;
            }
            if(smooth && (tw<w || th<h) && tw<=w && th<=h){
                return new SourceImage(file.getName(),w,h,tw,th,AreaFilter.reduce(w,h,tw,th,pix::getRaw));
            }
            int[] rgba = new int[tw*th];
            for (int y=0; y<th; y++) {
                int sy = coordinate(y, th, h);
                for (int x=0; x<tw; x++) rgba[y*tw+x] = pix.getRaw(coordinate(x,tw,w), sy);
            }
            return new SourceImage(file.getName(), w, h, tw, th, rgba);
        } finally { pix.dispose(); }
    }

    /** Apply the same area filter to full-resolution images already held in memory. */
    public SourceImage reduce(int tw,int th){
        if((tw>=thumbW && th>=thumbH) || tw>thumbW || th>thumbH) return this;
        return new SourceImage(name,width,height,tw,th,
            AreaFilter.reduce(thumbW,thumbH,tw,th,(x,y)->pixels[y*thumbW+x]));
    }

    // Sample both outside edges, including the last row/column.
    public static int coordinate(int p, int out, int in) {
        if (out == in) return p;
        if (out == 1) return in/2;
        return (p * (in-1) + (out-1)/2) / (out-1);
    }

    private static int[] dimensions(byte[] bytes) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        try {
            int sig = in.readUnsignedShort();
            if (sig == 0x8950 && in.readUnsignedShort() == 0x4e47 && in.readInt() == 0x0d0a1a0a
                    && in.readInt() == 13 && in.readInt() == 0x49484452) {
                return new int[]{in.readInt(), in.readInt()};
            }
            if (sig == 0xffd8) {
                while (in.readUnsignedByte() == 0xff) {
                    int marker;
                    do { marker = in.readUnsignedByte(); } while (marker == 0xff);
                    if (marker == 0xda || marker == 0xd9) break;
                    if (marker == 1 || (marker >= 0xd0 && marker <= 0xd7)) continue;
                    int size = in.readUnsignedShort();
                    if (size < 2) break;
                    if (marker >= 0xc0 && marker <= 0xcf && marker != 0xc4 && marker != 0xc8 && marker != 0xcc) {
                        if (size < 8) break;
                        in.readUnsignedByte();
                        int height = in.readUnsignedShort();
                        return new int[]{in.readUnsignedShort(), height};
                    }
                    in.skipNBytes(size - 2);
                }
            }
        } catch (EOFException ignored) {
            throw new ImageFailure("invalid", "Incomplete header");
        }
        throw new ImageFailure("invalid", "Expected PNG or JPEG");
    }
}
