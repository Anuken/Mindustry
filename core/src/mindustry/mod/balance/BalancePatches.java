package mindustry.mod.balance;

import arc.*;
import arc.files.*;
import arc.struct.*;
import arc.util.*;
import mindustry.mod.data.*;

import static mindustry.Vars.*;

public class BalancePatches{
    private static final String settingsKey = "balancepatches-enabled";

    private final Seq<BalancePatch> patches = new Seq<>(), modPatches = new Seq<>();
    private final ObjectSet<String> enabled = new ObjectSet<>();

    public void load(){
        enabled.clear();
        for(String id : Core.settings.getString(settingsKey, "").split("\n")){
            if(!id.isEmpty()) enabled.add(id);
        }

        patches.set(BalancePatchLoader.loadCached());

        mods.eachEnabled(mod -> {
            for(Fi file : mod.root.child("patches").child("balance").findAll(f -> DataAssetType.patch.extensions.contains(f.extension()))){
                try{
                    BalancePatch patch = new BalancePatch(mod.name + "/" + file.path().split("patches/balance/")[1], file.readString());
                    if(patch.category.isEmpty()) patch.category = mod.meta.displayName;
                    add(patch);
                }catch(Throwable t){
                    Log.err("Failed to load mod balance patch '" + file + "'", t);
                }
            }
        });
    }

    /** Adds a patch from code. The ID must be unique and stay the same, as it is used to save whether the patch is enabled. */
    public void add(BalancePatch patch){
        if(patch.category.isEmpty() && patch.id.contains("/")) patch.category = patch.id.substring(0, patch.id.indexOf('/'));
        modPatches.add(patch);
    }

    /** Replaces all downloaded patches. */
    public void set(Seq<BalancePatch> newPatches){
        patches.set(newPatches);

        Seq<BalancePatch> all = all();
        enabled.removeAll(enabled.toSeq().select(id -> !all.contains(p -> p.id.equals(id))));
        save();
    }

    public Seq<BalancePatch> all(){
        return modPatches.copy().addAll(patches);
    }

    public Seq<BalancePatch> active(){
        return all().select(this::isEnabled).sort(BalancePatch.applyOrder);
    }

    public boolean isEnabled(BalancePatch patch){
        return enabled.contains(patch.id);
    }

    public void toggle(BalancePatch patch){
        if(!enabled.add(patch.id)) enabled.remove(patch.id);
        save();
    }

    /** Enables only the downloaded patches that have the same contents as one of the files. Used by servers. */
    public void enableFiles(Seq<Fi> files){
        patches.each(p -> enabled.remove(p.id));

        for(Fi file : files){
            try{
                String contents = BalancePatch.getContents(file.readString());
                BalancePatch patch = patches.find(p -> BalancePatch.getContents(p.data).equals(contents));

                if(patch != null){
                    enabled.add(patch.id);
                    Log.info("Enabled balance patch '@'.", patch.name);
                }else{
                    Log.warn("'@' is not the same as any downloaded balance patch, ignoring. It may be outdated.", file.name());
                }
            }catch(Exception e){
                Log.err("Failed to read balance patch '" + file + "'", e);
            }
        }
        save();
    }

    public void disableAll(){
        enabled.clear();
        save();
    }

    public Seq<PatchAsset> createAssets(){
        return active().map(patch -> {
            PatchAsset asset = new PatchAsset(patch.data);
            asset.setPath("balance/" + patch.id);
            return asset;
        });
    }

    private void save(){
        Core.settings.put(settingsKey, enabled.toSeq().toString("\n"));
    }
}
