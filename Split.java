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
    Split(Element left, Element right, float fraction) {
        this.left=left;
        this.right=right;
        this.fraction=Layout.panel(fraction);
        setTransform(false);
        grip=new Element(){
            @Override public void draw() {
                Styles.black8.draw(x,y,width,height);
                Draw.color(Pal.accent,parentAlpha);
                Fill.rect(x+width/2,y+height/2,Scl.scl(3),Math.min(height,Scl.scl(46)));
                Draw.reset();
            }
        };
        grip.touchable=Touchable.enabled;
        grip.addListener(new InputListener(){
            float startX, startWidth;
            @Override public boolean touchDown(InputEvent e,float x,float y,int ptr,KeyCode key){
                startX=e.stageX; startWidth=right.getWidth();
                return key==KeyCode.mouseLeft;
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
        float bar=Math.min(width*.05f,Scl.scl(14));
        left.setBounds(0,0,width-rw-bar,height);
        grip.setBounds(width-rw-bar,0,bar,height);
        right.setBounds(width-rw,0,rw,height);
    }
}
