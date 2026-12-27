package conmod.ui;

import arc.util.Log;
import conmod.schematics.Storage;
import mindustry.Vars;
import mindustry.game.Schematic;
import mindustry.gen.Icon;
import mindustry.ui.dialogs.BaseDialog;
import java.util.function.Consumer;
import static conmod.Masterpieces.text;

final class SaveDialog {
    private final Schematic draft;
    private final Consumer<String> saved;
    SaveDialog(Schematic draft,Consumer<String> saved){
        this.draft=draft;
        this.saved=saved;
    }
    void open(String name){
        if(Storage.blocked(draft)){ Vars.ui.showErrorMessage(text("rules")); return; }
        var found=Vars.schematics.all().select(s->s.name().equals(name));
        if(found.isEmpty()) { commit(name,null); return; }
        var old=found.first();
        boolean canReplace=found.size==1 && Storage.local(old);
        var dialog=new BaseDialog(text("conflict"));
        dialog.cont.add(name.replace("[","[[")).wrap().width(390).pad(14).row();
        if(!canReplace) dialog.cont.add(text("protected")).wrap().width(390).pad(10).row();
        dialog.cont.button(text("rename"),Icon.pencil,()->{
            dialog.hide();
            Vars.ui.showTextInput(text("rename"),text("name"),160,name, value->{
                String next=value.strip();
                if(next.isEmpty()) Vars.ui.showErrorMessage(text("emptyName"));
                else open(next);
            });
        }).size(310,52).pad(4).row();
        if(canReplace) dialog.cont.button(text("replace"),Icon.save,()->{
            dialog.hide();
            Vars.ui.showConfirm(text("replace"),text("confirm")+"\n"+name.replace("[","[["),()->commit(name,old));
        }).size(310,52).pad(4).row();
        dialog.buttons.button("@cancel",Icon.cancel,dialog::hide).size(210,52);
        dialog.addCloseListener();
        dialog.show();
    }
    private void commit(String name,Schematic old){
        try {
            Storage.save(draft,name,old);
        } catch(Exception | LinkageError e){
            Log.err(e);
            Vars.ui.showErrorMessage(text(Storage.blocked(draft)?"rules":"saveError"));
            return;
        }
        saved.accept(name);
    }
}
