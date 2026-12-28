package conmod;

import arc.Core;
import arc.Events;
import arc.util.Log;
import conmod.ui.Editor;
import mindustry.Vars;
import mindustry.core.Version;
import mindustry.game.EventType.ClientLoadEvent;
import mindustry.gen.Icon;
import mindustry.mod.Mod;
import mindustry.world.Block;
import mindustry.world.blocks.logic.*;
import java.util.*;

public final class Masterpieces extends Mod {
    public record Screen(String label, int pixels, int cells, int limit, int frame, Block block) {
        public boolean canvas(){ return block instanceof CanvasBlock; }
        public int visible(int count){ return count*pixels - 2*frame; }
    }

    public static String text(String key) { return Core.bundle.get("conmod." + key); }

    public Masterpieces() {
        Events.on(ClientLoadEvent.class, event -> {
            var self = Vars.mods.getMod(Masterpieces.class);
            if(self != null){
                self.meta.subtitle = text("modSubtitle");
                self.meta.description = text("modDescription");
            }
            if (Vars.headless || Vars.mobile) return;
            var ff=Vars.mods.getMod("con-ffmpeg-library");
            conmod.animation.Video.connect(ff!=null && ff.enabled()?ff.main:null);
            List<Screen> screens = new ArrayList<>();
            for(String name : List.of("logic-display", "large-logic-display", "tile-logic-display",
                                      "canvas", "large-canvas")) {
                try {
                    Block b = Vars.content.block(name);
                    int pixels = b instanceof LogicDisplay d ? d.displaySize :
                                 b instanceof CanvasBlock c ? c.canvasSize : 0;
                    if(pixels > 0 && b.size > 0) {
                        if(b instanceof TileableLogicDisplay panel && panel.maxDisplayDimensions==16)
                            panel.maxDisplayDimensions=64;
                        int limit = b instanceof TileableLogicDisplay tiled ? tiled.maxDisplayDimensions : 0;
                        int frame = b instanceof TileableLogicDisplay tiled ? tiled.frameSize : 0;
                        screens.add(new Screen(b.localizedName, pixels, b.size, limit, frame, b));
                    } else Log.warn("[CON] Unavailable block: @", name);
                } catch(LinkageError err) { Log.err(err); }
            }
            boolean target = Version.build == 160 && Version.revision == 9;
            Log.info("[CON] Build @.@, @ display types",Version.build, Version.revision,screens.size());
            Runnable open = () -> {
                if(screens.isEmpty()) Vars.ui.showErrorMessage(text("missing"));
                else new Editor(screens, target).show();
            };
            Vars.ui.menufrag.addButton(text("launch"), Icon.image, open);
            Vars.ui.schematics.buttons.button(text("launch"), Icon.add, open).width(265f);
        });
    }
}
