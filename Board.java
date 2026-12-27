package conmod.preview;

import arc.Core;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.*;
import arc.scene.ui.layout.Scl;
import conmod.Masterpieces.Screen;
import conmod.processing.Picture;
import mindustry.graphics.Pal;

/** One texture for the whole source. Zoom changes the camera only. */
public final class Board extends Element {
    private static final Color field = Color.valueOf("15181d");
    private static final Color border = Color.valueOf("414852");
    private TextureRegion region, result;
    private final TextureRegion part=new TextureRegion();
    public boolean white;
    private float zoom=1, panX, panY;
    public boolean grid = true;
    public Screen screen;
    public Layout plan;

    public Board() {
        touchable = Touchable.enabled;
        addListener(new InputListener() {
            float px, py;
            @Override public boolean touchDown(InputEvent e,float a,float b,int ptr,KeyCode key) {
                px=e.stageX; py=e.stageY;
                return key==KeyCode.mouseLeft && zoom>1;
            }
            @Override public void touchDragged(InputEvent e,float a,float b,int ptr) {
                panX+=e.stageX-px; panY+=e.stageY-py;
                px=e.stageX; py=e.stageY;
            }
            @Override public void enter(InputEvent e,float a,float b,int ptr,Element from) {
                if(ptr == -1) Core.scene.setScrollFocus(Board.this);
            }
            @Override public void exit(InputEvent e,float a,float b,int ptr,Element to) {
                if(Core.scene.getScrollFocus()==Board.this) Core.scene.setScrollFocus(null);
            }
            @Override public boolean scrolled(InputEvent e,float a,float b,float sx,float sy) {
                if(region==null) return false;
                float next=Math.max(1f, Math.min(12f,zoom*(float)Math.pow(1.18,-sy)));
                float ratio=next/zoom;
                panX=panX*ratio+(a-width/2)*(1-ratio);
                panY=panY*ratio+(b-height/2)*(1-ratio);
                zoom=next;
                return true;
            }
        });
    }

    public void resetView() { zoom=1; panX=panY=0; }

    public void load(SourceImage data) {
        TextureRegion next=upload(data);
        release();
        region=next;
        resetView();
    }
    public void output(SourceImage data){
        clearOutput();
        result=upload(data);
    }
    public void clearOutput(){
        if(result!=null) result.texture.dispose();
        result=null;
    }
    /** Replace a frame without recreating the GPU texture or changing the camera. */
    public void frame(SourceImage raw,Picture output){
        TextureRegion dst=output==null?region:result;
        if(dst==null)return;
        int w=output==null?raw.thumbW():output.w(),h=output==null?raw.thumbH():output.h();
        int[] pixels=output==null?raw.pixels():output.rgba();
        Pixmap pix=new Pixmap(w,h);
        try{
            int i=0;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++)pix.setRaw(x,y,pixels[i++]);
            dst.texture.draw(pix);
        }finally{pix.dispose();}
    }
    private TextureRegion upload(SourceImage data) {
        Pixmap pix = new Pixmap(data.thumbW(),data.thumbH());
        try {
            int i=0;
            for(int y=0;y<data.thumbH();y++)
                for(int x=0;x<data.thumbW();x++) pix.setRaw(x,y,data.pixels()[i++]);
            return new TextureRegion(new Texture(pix));
        } finally { pix.dispose(); }
    }
    public void release() {
        clearOutput();
        if(region!=null) region.texture.dispose();
        region=null;
    }

    @Override public void draw() {
        if(width<2 || height<2 || !clipBegin()) return;
        try {
            Draw.color(field,parentAlpha);
            Fill.crect(x,y,width,height);
            float step=Scl.scl(26);
            Draw.color(border,.6f*parentAlpha);
            for(float a=x+step/2;a<x+width;a+=step)
                for(float b=y+step/2;b<y+height;b+=step) Fill.square(a,b,1f);
            if(plan==null || region==null) return;

            int cols=plan.cols(), rows=plan.rows(), size=screen.pixels();
            int pw=plan.fieldWidth(screen.visible(cols)), ph=plan.fieldHeight(screen.visible(rows));
            float pixel=.90f*zoom*Math.min(width/pw,height/ph), cell=pixel*size;
            float w=pw*pixel,h=ph*pixel, margin=screen.frame()*pixel;
            float maxX=Math.max(0,(w-width)/2), maxY=Math.max(0,(h-height)/2);
            panX=Math.max(-maxX,Math.min(maxX,panX));
            panY=Math.max(-maxY,Math.min(maxY,panY));
            float l=x+(width-w)/2+panX, bottom=y+(height-h)/2+panY;
            Draw.color(white ? Color.white : Color.black,parentAlpha);
            Fill.crect(l,bottom,w,h);
            Draw.color(Color.white,parentAlpha);
            if(result!=null && plan.gap()>0){
                float pitch=(size+plan.gap())*pixel;
                for(int r=0;r<rows;r++)for(int c=0;c<cols;c++){
                    part.set(result,c*size,r*size,size,size);
                    Draw.rect(part,l+c*pitch+cell/2,bottom+h-r*pitch-cell/2,cell,cell);
                }
            }else if(result!=null) Draw.rect(result,l+w/2,bottom+h/2,w,h);
            else Draw.rect(region,l+(plan.left()+plan.width()/2f)*pixel,
                bottom+h-(plan.top()+plan.height()/2f)*pixel,plan.width()*pixel,plan.height()*pixel);
            if(plan.gap()>0){
                float gap=plan.gap()*pixel;
                cell+=gap;
                margin=gap/2;
                Draw.color(border,parentAlpha);
                for(int i=1;i<cols;i++)Fill.crect(l+i*cell-gap,bottom,gap,h);
                for(int i=1;i<rows;i++)Fill.crect(l,bottom+i*cell-gap,w,gap);
            }
            Lines.stroke(Scl.scl(1f));
            if(grid && cell>=4f) {
                Draw.color(Pal.accent,.7f*parentAlpha);
                for(int i=1;i<cols;i++) Lines.line(l+i*cell-margin,bottom,l+i*cell-margin,bottom+h);
                for(int i=1;i<rows;i++) Lines.line(l,bottom+i*cell-margin,l+w,bottom+i*cell-margin);
            }
            Draw.color(border,parentAlpha);
            Lines.rect(l-1,bottom-1,w+2,h+2);
        } finally {
            Draw.reset();
            clipEnd();
        }
    }
}
