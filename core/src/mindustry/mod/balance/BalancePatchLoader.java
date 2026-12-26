package mindustry.mod.balance;

import arc.*;
import arc.files.*;
import arc.func.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.mod.data.*;

import java.io.*;
import java.util.zip.*;

import static mindustry.Vars.*;

public class BalancePatchLoader{

    public static void fetch(Cons<Seq<BalancePatch>> done, Cons<Throwable> failed){
        fetch(0, done, failed);
    }

    private static void fetch(int index, Cons<Seq<BalancePatch>> done, Cons<Throwable> failed){
        Http.get(balancePatchURLs[index], res -> {
            byte[] data = res.getResult();
            Seq<BalancePatch> patches = read(data);

            try{
                balanceCacheFile.writeBytes(data);
            }catch(Exception e){
                Log.err("Failed to write balance patch cache", e);
            }

            Core.app.post(() -> done.get(patches));
        }, err -> {
            if(index < balancePatchURLs.length - 1){
                //attempt fetching from the next URL upon failure
                Log.warn("Failed to fetch balance patches from @: @", balancePatchURLs[index], Strings.getSimpleMessage(err));
                fetch(index + 1, done, failed);
            }else{
                Log.err("Failed to fetch balance patches", err);
                Core.app.post(() -> failed.get(err));
            }
        });
    }

    public static Seq<BalancePatch> loadCached(){
        try{
            if(balanceCacheFile.exists()) return read(balanceCacheFile.readBytes());
        }catch(Exception e){
            Log.err("Failed to load cached balance patches", e);
        }
        return new Seq<>();
    }

    private static Seq<BalancePatch> read(byte[] data) throws IOException{
        Seq<BalancePatch> result = new Seq<>();
        boolean valid = false;

        try(ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))){
            ZipEntry entry;
            while((entry = zip.getNextEntry()) != null){
                valid = true;
                Fi file = new Fi(entry.getName());
                if(entry.isDirectory() || !DataAssetType.patch.extensions.contains(file.extension())) continue;

                try{
                    BalancePatch patch = new BalancePatch(entry.getName(), new String(Streams.copyBytes(zip), Strings.utf8));
                    //patches/silicon/edit.json -> silicon
                    String[] path = entry.getName().split("/");
                    if(patch.category.isEmpty() && path.length > 2) patch.category = path[1];
                    result.add(patch);
                }catch(RuntimeException e){
                    Log.err("Invalid balance patch '" + entry.getName() + "'", e);
                }
            }
        }

        //anything that isn't a zip reads as an empty one
        if(!valid) throw new IOException("Not a zip file.");
        return result;
    }
}
