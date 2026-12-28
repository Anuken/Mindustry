package mindustry.mod.data;

import arc.files.*;
import arc.util.*;
import mindustry.*;
import mindustry.mod.*;

import java.io.*;
import java.util.*;

import static mindustry.Vars.*;

/** Abstract class for a kind of asset used in a data asset modification. */
public abstract class DataAsset implements Comparable<DataAsset>{
    /** Path prefix of assets loaded by the server. This helps avoid conflicts with assets of the map. */
    public static final String serverPrefix = "server-assets/";

    /** set by the server to force content files to point to a specific folder */
    private @Nullable Fi overrideCacheFile;

    /** File path, including name and extension, but excluding base folder prefix. */
    public String path = "";
    /** File name, excluding extension. This is taken from the path. */
    public String name = "";

    /** sha256 of the internal data. this is null for non-external assets. */
    public @Nullable byte[] byteHash;
    public @Nullable String stringHash;

    /** Caches this asset in the asset folder, and updates its hash to correspond to the appropriate cache file. */
    public void updateData(byte[] data){
        setHash(Vars.assetCache.add(data));
    }

    public void setHash(byte[] value){
        if(value.length != 32) throw new IllegalArgumentException("hash must be 32 bytes long: " + value.length);
        byteHash = value;
        stringHash = DataAssetCache.encodeHash(value);
    }

    public void setPath(String path){
        this.path = path.replace('\\', '/');
        this.name = Strings.getFileNameWithoutExtension(this.path);
    }

    public abstract DataAssetType getType();

    public String getFullPath(){
        return getType().folder + "/" + path;
    }

    /** @return for embedded assets, the data. Not implemented for non-embedded assets (use the cache file). */
    public byte[] getData(){
        throw new UnsupportedOperationException("Not implemented");
    }

    public boolean isAlwaysEmbedded(){
        return getType().embedded;
    }

    public boolean isCached(){
        return overrideCacheFile != null || (stringHash != null && Vars.assetCache.has(stringHash));
    }

    public Fi getCacheFileNoNull(){
        Fi file = getCacheFile();
        if(file == null) throw new RuntimeException("Cache file for asset " + path + " not found!");
        return file;
    }

    public @Nullable Fi getCacheFile(){
        return overrideCacheFile != null ? overrideCacheFile : Vars.assetCache.get(stringHash);
    }

    public void readFromZip(String path, Fi file){
        if(isAlwaysEmbedded()) throw new UnsupportedOperationException("Always-embedded assets need custom implementations for reading.");
        setPath(path);
        updateData(file.readBytes());
    }

    /** Reads this asset in from a file on disk, and makes its hash point to the specified file, instead of a new one in the cache folder. Only used on the server. */
    public void readOverride(String path, Fi file) throws IOException{
        setPath(path);
        setHash(file.sha256());
        this.overrideCacheFile = file;
        //manually make this asset's hash refer to its file in the folder instead of using a folder
        assetCache.addOverride(stringHash, file);
    }

    public void read(DataInput stream) throws IOException{
        int length = stream.readInt();
        if(length == 0){
            Log.err("Empty asset in save: @", path);
            return;
        }

        updateData(readBytes(stream, length));
    }

    /** Reads data of a stated length. Memory grows with the data actually read, so a wrong length in a file can't allocate more than the file has. */
    public static byte[] readBytes(DataInput stream, int length) throws IOException{
        if(length < 0) throw new IOException("Invalid data length: " + length);

        int chunk = 1 << 20;
        byte[] out = new byte[Math.min(length, chunk)];
        int read = 0;
        while(read < length){
            int next = Math.min(length - read, chunk);
            if(read + next > out.length) out = Arrays.copyOf(out, (int)Math.min(length, (long)out.length * 2));
            stream.readFully(out, read, next);
            read += next;
        }
        return out;
    }

    public void write(DataOutput stream) throws IOException{
        Fi file = getCacheFile();
        if(file == null || !file.exists()){
            Log.err("Failed to embed asset in save: missing cache file: " + path);
            stream.writeInt(0);
            return;
        }

        try{
            //TODO: would be more memory efficient to use streams to copy it without reading the whole file at once
            byte[] bytes = file.readBytes();
            stream.writeInt(bytes.length);
            stream.write(bytes);
        }catch(ArcRuntimeException e){
            Log.err("Failed to write asset to save: " + path, e);
            stream.writeInt(0);
        }
    }

    public static boolean validPath(String path){
        if(path.isEmpty() || path.indexOf(':') != -1 || path.indexOf('\0') != -1) return false;
        for(String part : path.replace('\\', '/').split("/", -1)){
            if(part.isEmpty() || part.equals("..") || part.equals(".")){
                return false;
            }
        }
        return true;
    }

    @Override
    public String toString(){
        return getClass().getSimpleName() + "{" + path + "}";
    }

    @Override
    public int compareTo(DataAsset asset){
        int cmp = getType().compareTo(asset.getType());
        if(cmp != 0) return cmp;
        return path.compareTo(asset.path);
    }
}
