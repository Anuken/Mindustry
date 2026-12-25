package mindustry.mod.balance;

import arc.*;
import arc.files.*;
import arc.func.*;
import arc.struct.*;
import arc.util.*;
import arc.util.Http.*;
import arc.util.serialization.*;
import arc.util.serialization.Jval.*;
import mindustry.mod.data.*;

import java.security.*;
import java.util.concurrent.atomic.*;

import static mindustry.Vars.*;

public class BalancePatchLoader{
    /** Only files in this folder are treated as patches; its subfolders are the default categories. */
    public static String repo = "Mindustry-Balancing/Balance-Patches", branch = "main", folder = "patches/";

    private static final Fi cacheDir = dataDirectory.child("balance-cache"), indexFile = cacheDir.child("index.json");

    /**
     * Both callbacks are called on the main thread.
     * @param done receives the patches, and whether the list is complete (false if some patches could not be downloaded or parsed)
     * @param failed only called if the listing itself failed
     */
    public static void load(Cons2<Seq<BalancePatch>, Boolean> done, Cons<Throwable> failed){
        Http.get(ghApi + "/repos/" + repo + "/git/trees/" + branch + "?recursive=1", res -> {
            Jval json = Jval.read(res.getResultAsString());
            if(json.getBool("truncated", false)) Log.warn("Balance repo tree was truncated; some patches won't be listed.");

            Seq<String[]> files = new Seq<>(); //{path, sha}
            for(Jval e : json.get("tree").asArray()){
                String path = e.getString("path", "");
                if(e.getString("type", "").equals("blob") && path.startsWith(folder) && DataAssetType.patch.extensions.contains(new Fi(path).extension())){
                    files.add(new String[]{path, e.getString("sha", "")});
                }
            }

            Seq<BalancePatch> results = new Seq<>();
            if(files.isEmpty()){
                Core.app.post(() -> done.get(results, true));
                return;
            }

            AtomicInteger remaining = new AtomicInteger(files.size);
            Runnable finish = () -> {
                if(remaining.decrementAndGet() == 0) Core.app.post(() -> done.get(results, results.size == files.size));
            };

            cacheDir.mkdirs();
            for(String[] f : files){
                fetch(f[0], f[1], p -> {
                    if(p != null) synchronized(results){ results.add(p); }
                    finish.run();
                });
            }
        }, err -> Core.app.post(() -> failed.get(err)));
    }

    /** @return the patches passed to the last {@link #saveCached} call. Does not need a connection. */
    public static Seq<BalancePatch> loadCached(){
        Seq<BalancePatch> result = new Seq<>();
        if(!indexFile.exists()) return result;

        try{
            for(Jval entry : Jval.read(indexFile.readString()).asArray()){
                String path = entry.getString("path", ""), hash = entry.getString("hash", "");
                Fi file = cacheDir.child(hash + ".json");
                if(!file.exists()) continue;

                byte[] data = file.readBytes();
                BalancePatch patch = blobHash(data).equals(hash) ? parse(path, hash, file, data) : null;
                if(patch != null) result.add(patch);
            }
        }catch(Throwable t){
            Log.err("Failed to load cached balance patches", t);
        }
        return result;
    }

    public static void saveCached(Seq<BalancePatch> patches){
        try{
            Jval array = Jval.newArray();
            for(BalancePatch patch : patches){
                array.add(Jval.newObject().put("path", patch.id).put("hash", patch.hash));
            }
            indexFile.writeString(array.toString(Jformat.plain));
        }catch(Throwable t){
            Log.err("Failed to cache balance patches", t);
        }
    }

    private static void fetch(String path, String sha, Cons<BalancePatch> out){
        Fi cached = cacheDir.child(sha + ".json");

        if(cached.exists()){
            byte[] data = cached.readBytes();
            //a mismatch means the file was cut off or modified; download it again
            if(blobHash(data).equals(sha)){
                out.get(parse(path, sha, cached, data));
                return;
            }
        }

        String url = Strings.encode(path).replace("+", "%20").replace("%2F", "/");
        Http.get("https://raw.githubusercontent.com/" + repo + "/" + branch + "/" + url, res -> {
            byte[] data = res.getResult();
            //raw files are cached by GitHub for 5 minutes, so this can be older than the listing; always use the hash of the real data
            String hash = blobHash(data);
            Fi file = cacheDir.child(hash + ".json");
            file.writeBytes(data);
            out.get(parse(path, hash, file, data));
        }, err -> {
            //rate limited / network failure: skip this one, keep going with the rest
            if(isRateLimit(err)) Log.warn("Rate limited while downloading balance patches.");
            else Log.err("Failed to download balance patch @", path, err);
            out.get(null);
        });
    }

    /** @return the hash git uses for a file with these contents. */
    private static String blobHash(byte[] data){
        try{
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            digest.update(("blob " + data.length + "\0").getBytes(Strings.utf8));
            StringBuilder out = new StringBuilder();
            for(byte b : digest.digest(data)){
                out.append(Character.forDigit((b >> 4) & 0xf, 16)).append(Character.forDigit(b & 0xf, 16));
            }
            return out.toString();
        }catch(NoSuchAlgorithmException e){
            throw new RuntimeException(e);
        }
    }

    private static @Nullable BalancePatch parse(String path, String sha, Fi file, byte[] data){
        try{
            Jval json = Jval.read(new String(data, Strings.utf8));
            BalancePatch p = new BalancePatch();
            p.id = path;
            p.hash = sha;
            p.file = file;
            p.name = json.getString("name", Strings.getFileNameWithoutExtension(path));
            p.description = json.getString("description", null);
            p.author = json.getString("author", null);
            p.priority = json.getFloat("priority", 0f);
            //folder-based default: first folder inside the patch folder, e.g. "patches/silicon/edit.json" -> "silicon"
            String relative = path.substring(folder.length());
            int slash = relative.indexOf('/');
            String folderCategory = slash == -1 ? "" : relative.substring(0, slash);
            //explicit field wins once you add it to data patches
            p.category = json.getString("category", folderCategory);
            p.sanitize();
            return p;
        }catch(Throwable t){
            Log.err("Invalid balance patch @", path, t);
            return null;
        }
    }

    private static boolean isRateLimit(Throwable t){
        return t instanceof HttpStatusException st && (st.status.code == 403 || st.status.code == 429);
    }
}