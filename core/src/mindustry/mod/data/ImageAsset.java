package mindustry.mod.data;

import arc.graphics.*;
import mindustry.mod.*;

public class ImageAsset extends DataAsset{
    /** The largest image decoded from a map, save or server; images in the cache can be generated, so they are allowed to be larger than images made in the editor. */
    public static final int maxDecodeSize = DataPatcher.maxImageSize * 2;

    public ImageAsset(){}

    public ImageAsset(String path, byte[] hash){
        setPath(path);
        setHash(hash);
    }

    public boolean isGenerated(){
        return path.startsWith("generated/");
    }

    @Override
    public DataAssetType getType(){
        return DataAssetType.image;
    }

    /** Decodes a PNG of a map, save or server, unless it is larger than max, which could use up all memory. */
    public static Pixmap readPng(byte[] data, int max, String path){
        if(!isPngWithin(data, max)) throw new IllegalArgumentException("Image " + path + " is not a PNG of at most " + max + "x" + max);
        return new Pixmap(data);
    }

    /** @return whether data is a PNG with a size within max, read from its header without decoding it. */
    static boolean isPngWithin(byte[] data, int max){
        if(data.length < 24 || readInt(data, 0) != 0x89504e47 || readInt(data, 4) != 0x0d0a1a0a || readInt(data, 12) != 0x49484452) return false;
        int width = readInt(data, 16), height = readInt(data, 20);
        return width > 0 && height > 0 && width <= max && height <= max;
    }

    static int readInt(byte[] data, int offset){
        return ((data[offset] & 0xff) << 24) | ((data[offset + 1] & 0xff) << 16) | ((data[offset + 2] & 0xff) << 8) | (data[offset + 3] & 0xff);
    }
}
