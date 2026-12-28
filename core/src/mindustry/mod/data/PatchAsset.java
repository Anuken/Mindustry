package mindustry.mod.data;

import arc.files.*;
import arc.struct.*;
import arc.util.*;
import arc.util.serialization.*;
import arc.util.serialization.JsonWriter.*;
import arc.util.serialization.Jval.*;

import java.io.*;
import java.util.*;

public class PatchAsset extends DataAsset{
    private static final JsonValue emptyValue = new JsonValue("error");

    /** Patch metadata, used for display, sorting and credits. */
    public static final String[] metadataFields = {"name", "description", "author", "category", "priority", "info"};

    /** Raw string value, containing original formatting. */
    public String patch = "";
    /** Parsed JSON value. Can be an empty error value if parsing failed. */
    public JsonValue json = emptyValue;
    /** True if an error was encountered. */
    public boolean error;
    /** True if this patch is not used, because it requires a different planet. */
    public boolean skipped;
    /** Warnings encountered during patching. */
    public Seq<String> warnings = new Seq<>();

    public PatchAsset(String patch){
        //patches don't have a path by default, so make it something random when reading. TODO: this is a temporary measure until a proper editor is added.
        setPath("patch-" + UUID.randomUUID() + ".json");
        this.patch = patch;
    }

    PatchAsset(){}

    /** Sorts patches by their group: balance, map, server. balance patches are always first, server patches are always last */
    public float getPriority(){
        try{
            return Jval.read(patch).getFloat("priority", 0f);
        }catch(Throwable e){
            return 0f;
        }
    }

    @Override
    public byte[] getData(){
        return patch.getBytes(Strings.utf8);
    }

    @Override
    public void readFromZip(String path, Fi file){
        setPath(path);
        patch = file.readString();
    }

    @Override
    public void readOverride(String path, Fi file) throws IOException{
        setPath(path);
        patch = Jval.read(file.readString()).toString(Jformat.plain);
    }

    @Override
    public DataAssetType getType(){
        return DataAssetType.patch;
    }

    @Override
    public void read(DataInput stream) throws IOException{
        int len = stream.readInt();
        byte[] bytes = new byte[len];
        stream.readFully(bytes);
        patch = new String(bytes, Strings.utf8);
    }

    @Override
    public void write(DataOutput stream) throws IOException{
        byte[] bytes = patch.getBytes(Strings.utf8);
        stream.writeInt(bytes.length);
        stream.write(bytes);
    }

    @Override
    public String toString(){
        //the json can be a single 'error' value if it failed to parse
        return !json.isObject() ? patch : json.prettyPrint(OutputType.minimal, 2);
    }
}
