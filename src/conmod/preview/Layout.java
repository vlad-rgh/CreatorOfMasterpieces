package conmod.preview;

/** Logical pixels, independent of UI zoom and world tiles. */
public record Layout(int cols, int rows, int width, int height, int left, int top, int gap) {
    public Layout(int cols,int rows,int width,int height,int left,int top){
        this(cols,rows,width,height,left,top,0);
    }
    /** The two 8 px borders hide a strip of the continuous virtual picture. */
    public Layout behindFrames(int srcW,int srcH,int tile,boolean original){
        if(cols==1 && rows==1)return this;
        int pitch=tile+16;
        Layout fit=fit(srcW,srcH,pitch,8,cols,rows);
        if(!original)return new Layout(cols,rows,fit.width,fit.height,fit.left,fit.top,16);
        return new Layout(cols,rows,srcW,srcH,(cols*pitch-16-srcW)/2,(rows*pitch-16-srcH)/2,16);
    }
    public int fieldWidth(int packed){return packed+gap*(cols-1);}
    public int fieldHeight(int packed){return packed+gap*(rows-1);}

    public static Layout calculate(int w, int h, int tile, boolean single) {
        return calculate(w,h,tile,single,0);
    }

    /** Tiled displays share a single outer frame, even when there is only one tile. */
    public static Layout calculate(int w, int h, int tile, boolean single, int frame) {
        if(single) return fit(w,h,tile,frame,1,1);
        int trim=frame*2;
        if(w<=0 || h<=0 || frame<0 || tile<=trim) throw new IllegalArgumentException();
        int cols=1+(w+trim-1)/tile, rows=1+(h+trim-1)/tile;
        return new Layout(cols, rows, w, h, (cols*tile-trim-w)/2, (rows*tile-trim-h)/2);
    }

    /** Fit the complete image into an exact grid, leaving any unused pixels as margins. */
    public static Layout fit(int w,int h,int tile,int frame,int cols,int rows){
        if(w<=0 || h<=0 || frame<0 || tile<=2*frame || cols<1 || rows<1)
            throw new IllegalArgumentException();
        int pw=Math.multiplyExact(cols,tile)-2*frame, ph=Math.multiplyExact(rows,tile)-2*frame;
        int rw=pw,rh=ph;
        if((long)pw*h<=(long)ph*w) rh=Math.max(1,(int)(((long)pw*h+w/2)/w));
        else rw=Math.max(1,(int)(((long)ph*w+h/2)/h));
        return new Layout(cols,rows,rw,rh,(pw-rw)/2,(ph-rh)/2);
    }

    public static float panel(float fraction) {
        return Math.max(.18f, Math.min(.35f, fraction));
    }
}
