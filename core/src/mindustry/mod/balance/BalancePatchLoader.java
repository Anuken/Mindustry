package mindustry.mod.balance;

import arc.*;
import arc.func.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.mod.data.*;

import java.io.*;
import java.util.zip.*;

import static mindustry.Vars.*;

public class BalancePatchLoader{
    /** Maximum size of the zip, and of all files inside it. 100MB */
    private static final int maxSize = 100 * 1024 * 1024;

    /** Downloads all patches in the background. */
    public static void fetch(Cons<Seq<BalancePatch>> done, Cons<Throwable> failed){
        Threads.daemon("Balance Patches", () -> {
            try{
                Seq<BalancePatch> patches = download();
                Core.app.post(() -> done.get(patches));
            }catch(Throwable e){
                Log.err("Failed to download balance patches", e);
                Core.app.post(() -> failed.get(e));
            }
        });
    }

    /** Downloads all patches, and waits until they are downloaded. */
    public static Seq<BalancePatch> download() throws Throwable{
        Seq<BalancePatch> patches = new Seq<>();
        Seq<Throwable> errors = new Seq<>();

        for(String url : balancePatchURLs){
            int failures = errors.size;
            Http.get(url).error(errors::add).block(res -> {
                byte[] data = readBytes(res.getResultAsStream(), maxSize);
                patches.set(read(url.substring(url.lastIndexOf('/') + 1), data));

                try{
                    balanceCacheFile.writeBytes(data);
                }catch(Exception e){
                    Log.err("Failed to write balance patch cache", e);
                }
            });

            if(errors.size == failures) return patches;
            Log.warn("Failed to download balance patches from @: @", url, Strings.getSimpleMessage(errors.peek()));
        }

        throw errors.peek();
    }

    public static Seq<BalancePatch> loadCached(){
        try{
            if(balanceCacheFile.exists()) return read(balanceCacheFile.name(), balanceCacheFile.readBytes());
        }catch(Throwable e){
            Log.err("Failed to load cached balance patches", e);
        }
        return new Seq<>();
    }

    private static Seq<BalancePatch> read(String name, byte[] data) throws IOException{
        if(data.length < 2 || data[0] != 'P' || data[1] != 'K') throw new IOException(name + " is not a zip file.");

        Seq<BalancePatch> result = new Seq<>();
        try(ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(data))){
            ZipEntry entry;
            int remaining = maxSize;
            while((entry = zip.getNextEntry()) != null){
                //small zips can have huge files inside
                byte[] bytes = readBytes(zip, remaining);
                remaining -= bytes.length;

                if(!DataAssetType.patch.extensions.contains(Strings.getFileExtension(entry.getName()))) continue;

                try{
                    result.add(new BalancePatch(entry.getName(), new String(bytes, Strings.utf8)));
                }catch(RuntimeException e){
                    Log.err("Invalid balance patch '" + entry.getName() + "'", e);
                }
            }
        }

        return result;
    }

    private static byte[] readBytes(InputStream stream, int limit) throws IOException{
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[Streams.defaultBufferSize];
        int read;
        while((read = stream.read(buffer)) != -1){
            if(out.size() + read > limit) throw new IOException("Balance patches can't be larger than " + maxSize / 1024 / 1024 + " MB.");
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
