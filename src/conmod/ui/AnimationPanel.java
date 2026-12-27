package conmod.ui;

import arc.Core;
import arc.scene.ui.Slider;
import arc.scene.ui.layout.Table;
import conmod.animation.Gif;
import conmod.preview.Board;
import conmod.processing.Picture;
import mindustry.gen.Icon;
import mindustry.graphics.Pal;
import mindustry.ui.Styles;
import java.util.List;
import java.util.function.BooleanSupplier;
import static conmod.Masterpieces.text;

/** The preview clock uses real elapsed time, independent of in-world pause. */
final class AnimationPanel {
    final Table controls=new Table(), transport=new Table(Styles.black8);
    final Board board;
    final Runnable changed;
    final BooleanSupplier busy;
    private static final int[] rates={0,1,2,3,4,5,6,8,10,12,15,20,24,30};
    private Slider slider;
    private static final int[] intervals={1,2,3,4,6,8};
    private int rate,interval;
    private Gif original;
    private float elapsed;
    private boolean adjusting;
    private List<Picture> processed;
    Gif gif;
    int index;
    boolean playing,loop,still,similar,compact=true,withSwitch;

    AnimationPanel(Board board,BooleanSupplier busy,Runnable changed){
        this.board=board;
        this.busy=busy;
        this.changed=changed;
        transport.update(this::advance);
    }
    int fps(){return rates[rate];}
    boolean animated(){return gif!=null && gif.count()>1 && !still;}
    void load(Gif file){
        controls.clearChildren();
        transport.clearChildren();
        original=gif=file;
        interval=0;
        processed=null;
        elapsed=0;
        index=rate=0;
        still=false;
        playing=file!=null;
        slider=null;
        if(file==null)return;
        loop=file.repeat();
        similar=false;
        gif=file.merge(false);
        controls.add(text("animation")).left().color(Pal.accent).padTop(6).row();
        controls.table(t->{
            t.button("-",()->speed(-1)).size(42).name("fps-").disabled(b->locked() || rate==0);
            t.button("",()->{if(rate!=0){rate=0;elapsed=0;changed.run();}}).height(42).growX().minWidth(0)
                .with(b->b.getLabel().setText(()->fps()==0 ? text("sourceFPS") : fps()+" FPS"))
                .disabled(b->locked()).tooltip(text("fpsHint"));
            t.button("+",()->speed(1)).size(42).name("fps+").disabled(b->locked() || rate==rates.length-1);
        }).growX().padTop(4).row();
        if(file.count()>=3)controls.button("",this::sample).growX().minWidth(0).height(40).padTop(4)
            .disabled(b->locked()).with(b->b.getLabel().setText(()->interval==0?text("allFrames"):
                text("stride")+" "+intervals[interval]+"   ("+gif.count()+")")).row();
        controls.label(()->text("kept")+" "+gif.count()+" / "+original.count()+"   ·   "+gif.ms(index,fps())+" ms").left().padTop(4).row();
        controls.check(text("similar"),similar,v->{similar=v;resample();}).left().padTop(4)
            .tooltip(text("similarHint")).disabled(b->locked()).row();
        controls.check(text("switch"),withSwitch,v->{withSwitch=v;changed.run();}).left().padTop(4)
            .disabled(b->locked()).row();
        controls.check(text("loop"),loop,v->{loop=v;changed.run();}).left().padTop(4)
            .disabled(b->locked()).row();
        controls.check(text("still"),false,v->{
            still=v;
            if(v)playing=false;
            changed.run();
        }).left().padTop(4).disabled(b->busy.getAsBoolean()).row();
        controls.labelWrap(text("timing")).growX().color(arc.graphics.Color.lightGray).padTop(4).row();

        transport.button("",this::play).width(118).height(42).name("toggleGif")
            .disabled(b->locked()).with(b->b.getLabel().setText(()->text(playing?"pause":"play")));
        transport.button(Icon.leftSmall,()->seek(index-1)).size(42).name("prevFrame").disabled(b->busy.getAsBoolean());
        slider=new Slider(0,Math.max(1,gif.count()-1),1,false);
        slider.moved(v->{if(!adjusting && !busy.getAsBoolean())seek(Math.min(gif.count()-1,Math.round(v)));});
        transport.add(slider).minWidth(0).growX().pad(6);
        transport.button(Icon.rightSmall,()->seek(index+1)).size(42).name("nextFrame").disabled(b->busy.getAsBoolean());
        transport.label(()->(index+1)+" / "+gif.count()).width(108).padLeft(8);
    }
    private void sample(){
        if(locked())return;
        interval=(interval+1)%intervals.length;
        if(intervals[interval]>=original.count())interval=0;
        resample();
    }
    private void resample(){
        gif=original.every(intervals[interval]).merge(similar);
        index=0;
        elapsed=0;
        adjusting=true;
        try{slider.setRange(0,Math.max(1,gif.count()-1));}
        finally{adjusting=false;}
        changed.run();
    }
    private boolean locked(){return still || busy.getAsBoolean();}
    private void speed(int step){
        if(locked())return;
        if(rate==0 && step>0)rate=8;
        else rate=Math.max(0,Math.min(rates.length-1,rate+step));
        elapsed=0;
        changed.run();
    }
    private void play(){
        if(locked())return;
        if(!playing && index==gif.count()-1){index=0;elapsed=0;display();}
        playing=!playing;
    }
    private void seek(int pos){
        if(busy.getAsBoolean())return;
        playing=false;
        elapsed=0;
        int old=index;
        index=Math.floorMod(pos,gif.count());
        if(still && old!=index)changed.run();
        else if(!still || old!=index)display();
    }
    void resetResult(){
        processed=null;
        if(gif!=null)display();
    }
    void output(List<Picture> frames){
        processed=frames;
        index=0;
        elapsed=0;
        playing=true;
        display();
    }
    private void advance(){
        if(gif==null || !playing || locked())return;
        elapsed+=Math.min(.25f,Core.graphics.getDeltaTime())*1000f;
        int old=index;
        while(elapsed>=gif.ms(index,fps())){
            elapsed-=gif.ms(index,fps());
            if(index==gif.count()-1 && !loop){
                playing=false;elapsed=0;break;
            }
            index=(index+1)%gif.count();
        }
        if(index!=old)display();
    }
    private void display(){
        adjusting=true;
        try{slider.setValue(index);}finally{adjusting=false;}
        board.frame(gif.frames().get(index),processed==null ? null : processed.get(index));
    }
}
