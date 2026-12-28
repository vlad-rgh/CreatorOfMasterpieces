package conmod.ui;

import arc.graphics.g2d.*;
import arc.input.KeyCode;
import arc.scene.Element;
import arc.scene.event.*;
import arc.scene.ui.layout.*;
import conmod.preview.Layout;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;

/** Bound the real panel width, including at non-default game UI scales. */
final class Split extends WidgetGroup {
    private final Element left, right, grip;
    private float fraction;
    private boolean hover,drag;
    Split(Element left, Element right, float fraction) {
        this.left=left;
        this.right=right;
        this.fraction=Layout.panel(fraction);
        setTransform(false);
        grip=new Element(){
            @Override public void draw() {
                Styles.black8.draw(x,y,width,height);
                float u=Scl.scl(1),cx=x+width/2,cy=y+height/2;
                Draw.color(Pal.darkestGray,parentAlpha);
                Fill.rect(cx,cy,2*u,height);
                Fill.rect(cx,cy-2*u,18*u,54*u);
                Draw.color(hover||drag?arc.graphics.Color.white:Pal.accent,parentAlpha);
                Fill.rect(cx,cy,16*u,50*u);
                Fill.rect(cx,cy,12*u,54*u);
                Draw.color(drag?Pal.darkestGray:Pal.darkishGray,parentAlpha);
                Fill.rect(cx,cy-u,12*u,46*u);
                Draw.color(hover||drag?arc.graphics.Color.white:Pal.accent,parentAlpha);
                for(int i=-1;i<=1;i++)Fill.rect(cx,cy+i*7*u,8*u,3*u);
                Draw.reset();
            }
        };
        grip.touchable=Touchable.enabled;
        grip.addListener(new InputListener(){
            @Override public void enter(InputEvent e,float x,float y,int ptr,Element from){hover=true;}
            @Override public void exit(InputEvent e,float x,float y,int ptr,Element to){hover=false;}
            @Override public void touchUp(InputEvent e,float x,float y,int ptr,KeyCode key){drag=false;}
            float startX, startWidth;
            @Override public boolean touchDown(InputEvent e,float x,float y,int ptr,KeyCode key){
                startX=e.stageX; startWidth=right.getWidth();
                return drag=key==KeyCode.mouseLeft;
            }
            @Override public void touchDragged(InputEvent e,float x,float y,int ptr){
                Split.this.fraction=Layout.panel((startWidth+startX-e.stageX)/Math.max(1,width));
                invalidate();
            }
        });
        addChild(left); addChild(right); addChild(grip);
    }
    float fraction(){ return fraction; }
    @Override public void layout(){
        float rw=Math.min(width*.35f,Math.max(Scl.scl(260),width*fraction));
        float bar=Math.min(width*.05f,Scl.scl(20));
        left.setBounds(0,0,width-rw-bar,height);
        grip.setBounds(width-rw-bar,0,bar,height);
        right.setBounds(width-rw,0,rw,height);
    }
}
