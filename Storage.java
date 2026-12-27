package conmod.schematics;

import arc.files.Fi;
import arc.struct.StringMap;
import mindustry.Vars;
import mindustry.game.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Main-thread only. Use Mindustry's own codec, then commit a verified local .msch. */
public final class Storage {
    public static boolean blocked(Schematic s){
        if(!Vars.state.isGame()) return false;
        var rules=Vars.state.rules;
        return !rules.schematicsAllowed || s.tiles.contains(t->rules.isBanned(t.block));
    }

    public static boolean local(Schematic s){
        return s!=null && s.mod==null && s.getSteamID()==null && s.file!=null
            && s.file.parent().equals(Vars.schematicDirectory)
            && Files.isRegularFile(s.file.file().toPath(),LinkOption.NOFOLLOW_LINKS);
    }
    public static Schematic save(Schematic draft,String name,Schematic old) throws IOException {
        if(blocked(draft)) throw new IOException("rules");
        var book=Vars.schematics;
        var matches=book.all().select(t->t.name().equals(name));
        if((old==null && !matches.isEmpty()) ||
            (old!=null && (matches.size!=1 || matches.first()!=old || !local(old))))
            throw new IOException("conflict");
        var s=new Schematic(draft.tiles,new StringMap(draft.tags),draft.width,draft.height);
        s.tags.put("name",name);
        if(old!=null) s.labels.addAll(old.labels);
        Path dir=Vars.schematicDirectory.file().toPath();
        Files.createDirectories(dir);
        Path to=old==null ? dir.resolve("con-"+UUID.randomUUID()+"."+Vars.schematicExtension)
                          : old.file.file().toPath();
        Path tmp=Files.createTempFile(dir,"con-",".tmp");
        Schematic read;
        try{
            Schematics.write(s,new Fi(tmp.toFile()));
            read=Schematics.read(new Fi(tmp.toFile()));
            if(!read.name().equals(name) || read.width!=s.width || read.height!=s.height
                || s.tiles.size!=read.tiles.size) throw new IOException("Schematic verification failed");
            for(int i=0;i<s.tiles.size;i++){
                var a=s.tiles.get(i);
                var b=read.tiles.get(i);
                if(a.x!=b.x || a.y!=b.y || a.block!=b.block || a.rotation!=b.rotation
                    || !Objects.deepEquals(a.config,b.config)) throw new IOException("Block verification failed");
            }
            if(old==null) Files.move(tmp,to);
            else Files.move(tmp,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        }finally{ Files.deleteIfExists(tmp); }
        if(old!=null){
            // Invalidate cached thumbnail/loadout without deleting the just-replaced file.
            old.file=null;
            book.remove(old);
        }
        read.file=new Fi(to.toFile());
        book.all().add(read);
        book.all().sort();
        return read;
    }
}
