package mindustry.mod.balance;

import arc.*;
import arc.func.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;

import java.io.*;
import java.util.zip.*;

import static mindustry.Vars.*;

public class BalancePatchLoader{

    public static void fetch(Cons<Seq<BalancePatch>> done, Cons<Throwable> failed){
        fetch(0, done, failed);
    }

    private static void fetch(int index, Cons<Seq<BalancePatch>> done, Cons<Throwable> failed){
        String url = balancePatchURLs[index];
        Http.get(url, res -> {
            byte[] data = res.getResult();
            Seq<BalancePatch> patches = read(url.substring(url.lastIndexOf('/') + 1), data);

            try{
                balanceCacheFile.writeBytes(data);
            }catch(Exception e){
                Log.err("Failed to write balance patch cache", e);
            }

            Core.app.post(() -> done.get(patches));
        }, err -> {
            if(index < balancePatchURLs.length - 1){
                Log.warn("Failed to download balance patches from @: @", url, Strings.getSimpleMessage(err));
                fetch(index + 1, done, failed);
            }else{
                Log.err("Failed to download balance patches", err);
                Core.app.post(() -> failed.get(err));
            }
        });
    }

    public static Seq<BalancePatch> loadCached(){
        try{
            if(balanceCacheFile.exists()) return read(balanceCacheFile.name(), balanceCacheFile.readBytes());
        }catch(Exception e){
            Log.err("Failed to load cached balance patches", e);
        }
        return new Seq<>();
    }

    private static Seq<BalancePatch> read(String name, byte[] data) throws IOException{
        if(data.length < 2 || data[0] != 'P' || data[1] != 'K') throw new IOException(name + " is not a zip file.");

        Seq<BalancePatch> result = new Seq<>();
        try(ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))){
            ZipEntry entry;
            while((entry = zip.getNextEntry()) != null){
                try{
                    result.add(new BalancePatch(entry.getName(), new String(Streams.copyBytes(zip), Strings.utf8)));
                }catch(RuntimeException e){
                    Log.err("Invalid balance patch '" + entry.getName() + "'", e);
                }
            }
        }

        return result;
    }
}
