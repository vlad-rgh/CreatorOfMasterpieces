package conmod.ui;

import arc.Core;
import arc.files.Fi;
import arc.scene.ui.ScrollPane;
import arc.scene.ui.layout.Table;
import arc.util.Log;
import conmod.Masterpieces.Screen;
import conmod.preview.*;
import conmod.animation.*;
import mindustry.Vars;
import mindustry.content.Blocks;
import mindustry.world.Block;
import mindustry.world.blocks.logic.LogicBlock;
import conmod.processing.Picture;
import conmod.schematics.Generator;
import conmod.schematics.Storage;
import mindustry.gen.Icon;
import mindustry.graphics.Pal;
import mindustry.ui.*;
import mindustry.ui.dialogs.BaseDialog;
import java.util.List;
import static conmod.Masterpieces.text;

public final class Editor extends BaseDialog {
    private static float lastPanel=.25f;
    private static final String times=" × ";
    private final Board board=new Board();
    private final List<Screen> choices;
    private int index, width, height, request;
    private enum Scale { original, single, custom }
    private Scale scale=Scale.original;
    private int columns=2, rows=1;
    private boolean smooth=true, busy, saved, invalid;
    private final Table sizes=new Table();
    private final AnimationPanel animation=new AnimationPanel(board,()->busy,this::recalc);
    private SourceImage source;
    private Fi input;
    private long modified, length;
    private Generator.Result result;
    private Thread worker;
    private boolean sources=true;
    private int dither, detail, cpu, preset=0;
    private boolean bezels=true;
    private String status="";
    private final Table colorOptions=new Table();
    private static final String prefix="conmod.v2.";
    private static final String lastFile=prefix+"lastFile";
    private String filename="", summary="", warning="";

    public Editor(List<Screen> screens, boolean target) {
        super("CON  [accent] / []  Creator of Masterpieces");
        choices=screens;
        try{
            String id=Core.settings.getString(prefix+"block","");
            for(int i=0;i<screens.size();i++) if(screens.get(i).block().name.equals(id)) index=i;
            scale=Core.settings.getBool(prefix+"custom",false) ? Scale.custom :
                Core.settings.getBool(prefix+"single",false) ? Scale.single : Scale.original;
            columns=Core.settings.getInt(prefix+"columns",2);
            rows=Core.settings.getInt(prefix+"rows",1);
            smooth=Core.settings.getBool(prefix+"smooth",true);
            preset=Math.floorMod(Core.settings.getInt(prefix+"preset",0),4);
            cpu=Math.floorMod(Core.settings.getInt(prefix+"cpu",0),4);
            bezels=Core.settings.getBool(prefix+"bezels",true);
            board.white=Core.settings.getBool(prefix+"white",false);
            board.grid=Core.settings.getBool(prefix+"grid",true);
            dither=Math.floorMod(Core.settings.getInt(prefix+"dither",0),3);
            detail=Math.floorMod(Core.settings.getInt(prefix+"detail",0),4);
        }catch(RuntimeException e){Log.warn("[CON] Settings unavailable.");}
        applyPreset(preset);
        shouldPause=false;
        setFillParent(true);
        var left = new Table(Styles.black8);
        var empty = new Table();
        empty.image(Icon.fileImage).size(64).color(Pal.accent).row();
        empty.label(() -> busy ? text("loading") : text("start")).padTop(20).row();
        empty.button(text("pick"),Icon.add,this::choose).size(236,52).padTop(20).disabled(b -> busy);
        empty.visible(() -> width==0);
        left.stack(board,empty).grow().row();
        left.add(animation.transport).growX().row();
        left.table(Styles.black8, bar -> {
            bar.label(() -> width==0 ? "PNG  /  JPEG  /  GIF  /  MP4" : filename)
                .minWidth(0).ellipsis(true).left().growX().padLeft(12);
            bar.label(()->width==0 ? "" : width+times+height).right().pad(8);
            bar.button(text("forget"),this::forget).height(42).padRight(6)
                .disabled(b->busy || source==null).tooltip(text("forgetHint"));
            bar.button(Icon.refresh,board::resetView).size(46).tooltip(text("reset"));
        }).growX();

        Table options=new Table(Styles.black8);
        options.top().margin(14);
        options.defaults().growX().padBottom(6);
        options.button(text("pick"),Icon.fileImage,this::choose).height(48).disabled(b -> busy).row();
        String ff=Video.status();
        if(ff.equals("ffMissing")){
            options.button(text(ff),()->Core.app.openURI("https://github.com/vlad-rgh/CON-FFmpeg-Library/releases"))
                .height(42).name("ffLibrary").row();
        }else options.add(text(ff)).left().color(arc.graphics.Color.green).row();
        Table quality=section(options,"presets");
        quality.table(t->{
            for(int i=0;i<4;i++){
                int id=i;
                t.button(text("mode"+i),Styles.togglet,()->{
                    applyPreset(id);controls();sizeControls();recalc();
                }).height(42).growX().uniformX().minWidth(0).pad(2).name("preset"+i)
                  .disabled(b->busy).checked(b->preset==id);
                if(i%2==1)t.row();
            }
        }).growX().row();
        quality.labelWrap(()->text("about"+preset)).color(Pal.accent).growX().row();
        Table motion=section(options,"animation");
        motion.labelWrap(()->animation.gif==null?text("noClip"):"").growX().row();
        motion.add(animation.controls).growX().row();
        Table display=section(options,"screen");
        for(int i=0;i<screens.size();i++) {
            int id=i;
            var screen=screens.get(i);
            display.button(screen.label(),Styles.togglet,()->{if(index!=id){index=id; controls(); sizeControls(); recalc();}})
                .height(42).minWidth(0).checked(b -> index==id).disabled(b->busy)
                .with(b->b.getLabel().setEllipsis(true)).tooltip(screen.label()).row();
        }
        display.label(()->board.screen.visible(1)+times+board.screen.visible(1)+" px   /   "
            +board.screen.cells()+times+board.screen.cells()+" "+text("cells")).left().row();
        Table scaleGroup=section(options,"scale");
        modeButton(scaleGroup,"actual",Scale.original);
        modeButton(scaleGroup,"fit",Scale.single);
        modeButton(scaleGroup,"custom",Scale.custom);
        scaleGroup.add(sizes).growX().padBottom(0).row();
        sizeControls();
        Table appearance=section(options,"appearance");
        appearance.check(text("grid"),board.grid,v->board.grid=v).left().padTop(6).row();
        appearance.check(text("white"),board.white,v->{board.white=v;recalc();})
            .disabled(b->busy).left().row();
        appearance.add(colorOptions).growX().row();
        controls();
        Table processors=section(options,"chips");
        processors.button("",()->{cpu=(cpu+1)%4;recalc();}).height(44).minWidth(0).name("cpu")
            .with(b->b.getLabel().setText(()->text("cpu"+cpu))).disabled(b->busy || (board.screen.canvas() && !animation.animated())).row();
        processors.labelWrap(()->board.screen.canvas() && !animation.animated()?text("passive"):cpu==3?text("cryo"):text("cpuHint")).color(arc.graphics.Color.lightGray).row();
        processors.check(text("sources"),sources,v->{sources=v;recalc();}).name("sources").checked(b->sources).left()
            .disabled(b->busy || cpu!=3 || (board.screen.canvas() && !animation.animated())).row();
        processors.check(text("compact"),animation.compact,v->{animation.compact=v;recalc();})
            .left().name("packing").checked(b->animation.compact).tooltip(text("compactHint")).disabled(b->busy || !animation.animated()).row();
        options.add(text("result")).left().color(Pal.accent).padTop(14).row();
        options.labelWrap(()->summary).left().row();
        options.labelWrap(()->warning).left().row();
        if(!target) options.labelWrap(text("version")).color(Pal.accent).row();
        options.labelWrap(text("hint")).color(arc.graphics.Color.lightGray).padTop(6).row();
        options.labelWrap(text("preview")).color(arc.graphics.Color.gray).row();
        recalc();
        ScrollPane scroll=new ScrollPane(options);
        scroll.setScrollingDisabled(true,false);
        var split=new Split(left,scroll,lastPanel);
        cont.add(split).grow().row();
        cont.table(Styles.black8, actions->{
            actions.labelWrap(()->status).growX().minWidth(0).pad(8).left();
            actions.button(text("make"),Icon.hammer,this::prepare).height(54).minWidth(0)
                .pad(4).disabled(b->busy || invalid || source==null || result!=null);
            actions.button(text("save"),Icon.save,this::save).height(54).minWidth(0)
                .pad(4).disabled(b->busy || result==null);
        }).growX();
        addCloseButton();
        // Arc fires shown before attaching the dialog to the scene.
        shown(()->Core.app.post(this::restoreLast));
        hidden(()->{
            lastPanel=split.fraction();
            request++;
            if(worker!=null) worker.interrupt();
            animation.load(null);
            board.release();
            source=null;
            result=null;
            if(saved && Vars.ui.schematics.isShown()) Core.app.post(()->{
                if(Vars.ui.schematics.isShown()){
                    Vars.ui.schematics.hide(null);
                    Vars.ui.schematics.show();
                }
            });
        });
    }

    private Table section(Table parent,String key){
        Table content=new Table();
        content.defaults().growX().padBottom(5);
        String pref=prefix+"fold."+key;
        var fold=new arc.scene.ui.layout.Collapser(content,Core.settings.getBool(pref,false));
        parent.button("",Styles.flatt,()->{
            fold.toggle(false);
            Core.settings.put(pref,fold.isCollapsed());
        }).height(40).padTop(5).name("fold-"+key).with(b->{
            b.getLabel().setText(()->(fold.isCollapsed()?"[accent]+   ":"[accent]−   ")+text(key)+"[]");
            b.getLabel().setAlignment(arc.util.Align.left);
        }).row();
        parent.add(fold).growX().row();
        return content;
    }
    private void applyPreset(int id){
        preset=id;
        if(id==3)return;
        detail=id; dither=2-id; smooth=true; bezels=true;
        cpu=0; sources=true; animation.compact=true;
    }
    private void modeButton(Table t,String key,Scale mode){
        t.button(text(key),Styles.togglet,()->{
            if(scale==mode || busy) return;
            scale=mode;
            sizeControls();
            recalc();
        }).height(42).disabled(b->busy).checked(b->scale==mode).row();
    }

    private int gridLimit(){
        Screen s=choices.get(index);
        int limit=cap()/s.cells();
        return Math.max(1,s.limit()>0 ? Math.min(limit,Math.min(s.limit(),animation.animated()?16:64)) : limit);
    }
    private int clamp(int value){ return Math.max(1,Math.min(value,gridLimit())); }
    private void setSize(int x,int y){
        if(busy || scale!=Scale.custom) return;
        x=clamp(x);
        y=clamp(y);
        if(columns==x && rows==y) return;
        columns=x;
        rows=y;
        recalc();
    }
    private void preset(Table t,int x,int y){
        t.button(x+times+y,Styles.togglet,()->setSize(x,y))
            .height(38).uniformX().growX().minWidth(0).pad(2)
            .disabled(b->busy || x>gridLimit() || y>gridLimit())
            .checked(b->columns==x && rows==y);
    }
    private void dimension(String key,boolean horizontal){
        sizes.table(t->{
            t.add(text(key)).left().growX().minWidth(0).ellipsis(true);
            t.button("-",()->setSize(columns-(horizontal?1:0),rows-(horizontal?0:1)))
                .size(40).name(key+"-").disabled(b->busy || (horizontal?columns:rows)<=1);
            t.label(()->Integer.toString(horizontal?columns:rows)).width(46)
                .with(l->l.setAlignment(arc.util.Align.center));
            t.button("+",()->setSize(columns+(horizontal?1:0),rows+(horizontal?0:1)))
                .size(40).name(key+"+").disabled(b->busy || (horizontal?columns:rows)>=gridLimit());
        }).growX().padBottom(4).row();
    }
    private void sizeControls(){
        sizes.clearChildren();
        if(scale==Scale.custom){
            if(choices.get(index).frame()>0 && !animation.animated()){
                sizes.table(t->{preset(t,16,16);preset(t,24,24);preset(t,32,32);}).growX().row();
                sizes.table(t->{preset(t,48,48);preset(t,64,36);preset(t,64,64);}).growX().row();
            }
            sizes.table(t->{preset(t,2,1); preset(t,1,2); preset(t,2,2);}).growX().padBottom(4).row();
            dimension("columns",true);
            dimension("rows",false);
            sizes.check(text("smooth"),preset!=3 || smooth,v->{smooth=v;preset=3;controls();recalc();}).left().padBottom(4)
                .tooltip(text("smoothHint")).disabled(b->busy || source==null || board.plan==null ||
                    (width<=board.plan.width() && height<=board.plan.height())).row();
        }
        sizes.invalidateHierarchy();
    }

    private void recalc(){
        result=null;
        board.clearOutput();
        animation.resetResult();
        if(!animation.animated() && detail>3)detail=0;
        status="";
        invalid=false;
        board.screen=choices.get(index);
        board.resetView();
        if(scale==Scale.custom){
            columns=clamp(columns);
            rows=clamp(rows);
        }
        if(width==0) { summary=text("empty"); return; }
        var s=board.screen;
        Layout p=scale==Scale.custom
            ? Layout.fit(width,height,s.pixels(),s.frame(),columns,rows)
            : Layout.calculate(width,height,s.pixels(),scale==Scale.single,s.frame());
        if(bezels && s.frame()==0 && !s.canvas())p=p.behindFrames(width,height,s.pixels(),scale==Scale.original);
        board.plan=p;
        summary=text("array")+"  "+p.cols()+times+p.rows()+"  ("+(p.cols()*p.rows())+")\n"
            +text("area")+"  "+p.fieldWidth(s.visible(p.cols()))+times+p.fieldHeight(s.visible(p.rows()))+" px\n"
            +text("picture")+"  "+p.width()+times+p.height()+" px";
        int fieldLimit=Math.min(s.limit(),animation.animated()?16:64);
        warning=s.limit()>0 && Math.max(p.cols(),p.rows())>fieldLimit
            ? "[scarlet]"+text("limit")+" "+fieldLimit+times+fieldLimit+"[]" : "";
        if(warning.isEmpty() && Math.max(p.cols(),p.rows())*s.cells()>cap())
            warning="[scarlet]"+text("tooBig")+" ("+cap()+times+cap()+")[]";
        if(warning.isEmpty() && animation.animated() && (animation.gif.count()>120 ||
            (long)s.visible(p.cols())*s.visible(p.rows())*animation.gif.count()>Gif.maxPixels))
            warning="[scarlet]"+text("gifOutput")+"[]";
        invalid=!warning.isEmpty();
        if(!invalid && s.limit()>0 && Math.max(p.cols(),p.rows())>16)warning="[orange]"+text("xl")+"[]";
        if(invalid) status=warning;
        else if(scale==Scale.custom) status="[accent]"+p.cols()+times+p.rows()+"[]    "
            +text("area")+"  "+p.fieldWidth(s.visible(p.cols()))+times+p.fieldHeight(s.visible(p.rows()))+" px    "
            +text("picture")+"  "+p.width()+times+p.height()+" px";
        else status=text("draft");
    }

    private void choose(){
        if(!busy) FileChooser.open("png","jpg","jpeg","gif","mp4").submit(file->Core.app.post(()->load(file,false)));
    }

    // Keep only the path in local game settings, never in the exported schematic.
    private void restoreLast(){
        if(request!=0 || !isShown())return;
        try{
            String path=Core.settings.getString(lastFile,"");
            if(!path.isEmpty())load(new Fi(new java.io.File(path)),true);
        }catch(RuntimeException e){unavailable();}
    }

    private void remember(Fi file){
        try{
            if(file==null) Core.settings.remove(lastFile);
            else Core.settings.put(lastFile,file.file().getAbsolutePath());
        }catch(RuntimeException e){Log.warn("[CON] Last image setting unavailable.");}
    }

    private void forget(){
        if(busy)return;
        remember(null);
        animation.load(null);
        board.release();
        board.plan=null;
        source=null;
        input=null;
        width=height=0;
        filename=warning="";
        recalc();
    }

    private void unavailable(){
        forget();
        status=text("unavailable");
    }

    private void load(Fi file,boolean restore){
        if(!isShown() || busy) return;
        busy=true;
        int id=++request;
        worker=new Thread(()->{
            try {
                if(restore && !file.file().isFile())throw new java.io.FileNotFoundException();
                long time=file.lastModified(), bytes=file.length();
                Gif gif=file.extension().equalsIgnoreCase("mp4")?Video.read(file.file()):file.extension().equalsIgnoreCase("gif") ? Gif.read(file.file()) : null;
                var image=gif==null?SourceImage.read(file.file()):gif.frames().get(0);
                Core.app.post(()->{
                    if(id!=request || !isShown()) return;
                    try {
                        board.load(image);
                        animation.load(gif!=null && gif.count()>1 ? gif : null);
                        input=file;
                        source=image;
                        modified=time;
                        length=bytes;
                        filename=image.name().replace("[","[[");
                        width=image.width();
                        height=image.height();
                        recalc();
                        if(!restore)remember(file);
                    } catch(RuntimeException | LinkageError e) {
                        if(restore){busy=false;unavailable();}
                        else fail(file,"texture",e);
                    }
                    finally { busy=false; }
                });
            } catch(Exception | LinkageError e) {
                Core.app.post(()->{
                    if(id!=request || !isShown())return;
                    busy=false;
                    if(restore)unavailable();
                    else fail(file,"decode",e);
                });
            }
        },"CON-preview");
        worker.setDaemon(true);
        worker.start();
    }

    private static int cap(){return Math.min(64,Vars.maxSchematicSize);}
    private static LogicBlock processor(Block b){
        return b instanceof LogicBlock chip && (!Vars.state.isGame() || !Vars.state.rules.isBanned(b)) ? chip : null;
    }
    private void controls(){
        colorOptions.clearChildren();
        var s=choices.get(index);
        colorOptions.button("",()->{
            if(preset!=3){
                dither=preset==0?2:preset==1?1:0;
                preset=3; sizeControls();
            }else detail=(detail+1)%(animation.animated()?6:4);
            recalc();
        }).name("pixelGroup").growX().height(46).disabled(b->busy)
          .with(b->b.getLabel().setText(()->text("detail")+" "+(preset==3 || !animation.animated()?(1<<detail)+times+(1<<detail):text("groupAuto"))))
          .tooltip(text("group")).row();
        if(s.canvas()){
            colorOptions.button("",()->{
                if(preset!=3){dither=preset==0?2:preset==1?1:0;preset=3;sizeControls();}
                dither=(dither+1)%3; recalc();
            }).name("paletteMode").growX().height(46).disabled(b->busy)
              .with(b->b.getLabel().setText(()->text("dither"+(preset==3?dither:preset==0?2:preset==1?1:0)))).row();
        }else{
            if(s.frame()==0)colorOptions.check(text("bezels"),bezels,v->{preset=3;bezels=v;recalc();})
                .left().padTop(4).tooltip(text("bezelHint")).disabled(b->busy).row();
            if(s.frame()>0) colorOptions.labelWrap(text("frame")).growX().padTop(6).row();
        }
    }

    private void prepare(){
        if(source==null || busy || invalid || result!=null) return;
        var micro=processor(Blocks.microProcessor);
        var logic=processor(Blocks.logicProcessor);
        if(cpu!=0){
            logic=cpu==1?micro:cpu==2?logic:processor(Blocks.hyperProcessor);
            micro=null;
        }else if(animation.animated() && logic==null)logic=micro;
        if(Vars.state.isGame() && ((animation.animated() && animation.withSwitch && Vars.state.rules.isBanned(Blocks.switchBlock)) || !Vars.state.rules.schematicsAllowed
           || Vars.state.rules.isBanned(board.screen.block())
           || (!board.screen.canvas() && micro==null && logic==null))){
            Vars.ui.showErrorMessage(text("rules"));return;
        }
        if(cpu==3 && sources && (!board.screen.canvas() || animation.animated()) && Vars.state.isGame()
            && (!Vars.state.rules.infiniteResources || Vars.state.rules.isBanned(Blocks.liquidSource))){
            Vars.ui.showErrorMessage(text("sourceRules"));return;
        }
        var opt=new Generator.Options(board.screen,board.plan,board.white,Picture.Dither.values()[preset==3?dither:preset==0?2:preset==1?1:0],
            preset==3 || !animation.animated()?1<<detail:1,board.screen.frame()>0 && !animation.animated() && Math.max(board.plan.cols(),board.plan.rows())>32?96:cap(),micro,logic,cpu==3 && sources);
        int id=++request;
        busy=true;
        status=text("working");
        final int mode=preset;
        final boolean filter=smooth && scale!=Scale.original;
        final Gif clip=animation.animated()?animation.gif:null;
        final boolean loop=animation.loop, compact=animation.compact, withSwitch=animation.withSwitch;
        final int fps=animation.fps();
        SourceImage original=animation.still ? animation.gif.frames().get(animation.index) : source;
        Fi file=input;
        worker=new Thread(()->{
            try{
                Generator.Result ready;
                List<Picture> frames;
                if(clip!=null){
                    var movie=autoMovie(clip,opt,fps,loop,filter,compact,withSwitch,mode);
                    ready=movie.result();
                    frames=movie.frames();
                }else{
                    var img=original;
                    if(img.thumbW()!=img.width() || img.thumbH()!=img.height()){
                        if(file.lastModified()!=modified || file.length()!=length) throw new IllegalArgumentException("changed");
                        img=SourceImage.read(file.file(),opt.plan().width(),opt.plan().height(),filter);
                        if(img.width()!=original.width() || img.height()!=original.height()) throw new IllegalArgumentException("changed");
                    }else if(filter){
                        img=original.reduce(opt.plan().width(),opt.plan().height());
                    }
                    ready=autoImage(img,opt,mode);
                    frames=null;
                }
                Core.app.post(()->{
                    if(id!=request || !isShown()) return;
                    try{
                        Picture pic=ready.picture();
                        board.output(new SourceImage(original.name(),pic.w(),pic.h(),pic.w(),pic.h(),pic.rgba()));
                        if(frames!=null)animation.output(frames);
                        result=ready;
                        status="[accent]"+text("ready")+"[]   "+ready.scheme().width+times+ready.scheme().height
                            +" "+text("cells")+"    "+text("processors")+" "+ready.chips()+(ready.chips()>256?" [orange]"+text("heavy")+"[]":"")
                            +(clip!=null ? "    "+text("kept")+" × "+clip.count() : "");
                    }catch(RuntimeException | LinkageError e){ status=""; fail(file,"texture",e); }
                    finally{busy=false;}
                });
            }catch(Exception | LinkageError e){
                Core.app.post(()->{
                    if(id!=request || !isShown()) return;
                    busy=false;
                    status="";
                    if(e instanceof IllegalArgumentException && java.util.Set.of("space","complex","limit","palette","tooBig","changed","gifDense","gifLogic","gifOutput")
                        .contains(String.valueOf(e.getMessage()))) Vars.ui.showErrorMessage(text("gifDense".equals(e.getMessage()) && opt.screen().canvas()?"canvasDense":e.getMessage()));
                    else fail(file,"generate",e);
                });
            }
        },"CON-schematic");
        worker.setDaemon(true);
        worker.start();
    }

    private static boolean retry(IllegalArgumentException ex){
        return java.util.Set.of("space","complex","gifDense").contains(String.valueOf(ex.getMessage()));
    }
    private static Movie.Output autoMovie(Gif gif,Generator.Options opt,int fps,boolean loop,boolean filter,boolean compact,boolean toggle,int mode){
        if(mode!=3 && opt.screen().canvas()){
            try{return Movie.generate(gif,opt,fps,loop,filter,compact,toggle);}
            catch(IllegalArgumentException ex){
                if(!retry(ex) || opt.dither()==Picture.Dither.none)throw ex;
                var plain=new Generator.Options(opt.screen(),opt.plan(),opt.white(),Picture.Dither.none,1,opt.cap(),opt.micro(),opt.logic(),opt.sources());
                return Movie.generate(gif,plain,fps,loop,filter,compact,toggle);
            }
        }
        if(mode==3)return Movie.generate(gif,opt,fps,loop,filter,compact,toggle);
        if(mode==0){
            try{return Movie.generate(gif,opt.withStep(1),fps,loop,filter,compact,toggle);}
            catch(IllegalArgumentException ex){if(!retry(ex))throw ex;}
        }
        int[] budgets={400,260,160,96,56,30,16,8,4,1};
        for(int i=mode==0?0:mode==1?2:4;;i++){
            try{return Movie.generate(gif,opt.withStep(-budgets[i]),fps,loop,filter,compact,toggle);}
            catch(IllegalArgumentException ex){if(!retry(ex)||i==budgets.length-1)throw ex;}
        }
    }
    private static Generator.Result autoImage(SourceImage img,Generator.Options opt,int mode){
        return Generator.generate(img,opt);
    }

    private void save(){
        if(busy || result==null) return;
        if(Storage.blocked(result.scheme())){ Vars.ui.showErrorMessage(text("rules")); return; }
        new SaveDialog(result.scheme(),name->{
            saved=true;
            status="[accent]"+text("saved")+"[] "+name.replace("[","[[");
            try{
                Core.settings.put(prefix+"preset",preset);
                Core.settings.put(prefix+"cpu",cpu);
                Core.settings.put(prefix+"bezels",bezels);
                Core.settings.put(prefix+"block",board.screen.block().name);
                Core.settings.put(prefix+"single",scale==Scale.single);
                Core.settings.put(prefix+"custom",scale==Scale.custom);
                Core.settings.put(prefix+"columns",columns);
                Core.settings.put(prefix+"rows",rows);
                Core.settings.put(prefix+"smooth",smooth);
                Core.settings.put(prefix+"grid",board.grid);
                Core.settings.put(prefix+"white",board.white);
                Core.settings.put(prefix+"dither",dither);
                Core.settings.put(prefix+"detail",Math.min(3,detail));
            }catch(RuntimeException e){Log.err(e);}
        }).open(result.scheme().name());
    }

    private void fail(Fi file,String phase,Throwable err){
        String key = phase;
        if(err instanceof SourceImage.ImageFailure problem) key=problem.key;
        else if(err instanceof java.nio.file.FileSystemException || err instanceof SecurityException) key="access";
        else if(err instanceof LinkageError) key="runtime";
        else if(file.extension().equalsIgnoreCase("mp4") && phase.equals("decode"))
            key="ffmpeg".equals(err.getMessage())?"ffmpeg":"videoLimit".equals(err.getMessage())?"videoLimit":"videoError";
        else if(file.extension().equalsIgnoreCase("gif") && phase.equals("decode"))
            key="gifLimit".equals(err.getMessage())?"gifLimit":"gifBroken";
        Log.err("[CON 0.7.1] " + phase + " / " + file.name());
        Log.err(err);
        String detail=err.getMessage();
        if(detail==null || detail.isBlank() || key.equals("access")) detail=err.getClass().getSimpleName();
        detail=detail.replace('\n',' ').replace('\r',' ');
        if(detail.length()>180) detail=detail.substring(0,177)+"...";
        Vars.ui.showErrorMessage(text(key)+"\n"+file.name().replace("[","[[")+
            "\n[lightgray]CON 0.7.1 / "+phase+" / "+detail.replace("[","[[")+"[]");
    }
}
