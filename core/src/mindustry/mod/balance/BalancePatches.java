package mindustry.mod.balance;

import arc.*;
import arc.struct.*;
import arc.util.*;
import arc.util.serialization.*;
import arc.util.serialization.Jval.*;
import mindustry.mod.data.*;

import static mindustry.Vars.*;

public class BalancePatches{
    private static final String settingsKey = "balancepatches-enabled";
    private static final String[] metaFields = {"description", "author", "priority", "category"};

    private final Seq<BalancePatch> patches = new Seq<>(), modPatches = new Seq<>();
    private final ObjectSet<String> enabled = new ObjectSet<>();

    public void load(){
        enabled.clear();
        for(String id : Core.settings.getString(settingsKey, "").split("\n")){
            if(!id.isEmpty()) enabled.add(id);
        }

        patches.set(BalancePatchLoader.loadCached());

        mods.listFiles("balance", (mod, file) -> {
            if(!DataAssetType.patch.extensions.contains(file.extension())) return;

            try{
                BalancePatch patch = new BalancePatch(mod.name + "/" + file.name(), file.readString());
                if(patch.category.isEmpty()) patch.category = mod.meta.displayName;
                add(patch);
            }catch(Throwable t){
                Log.err("Failed to load mod balance patch '" + file + "'", t);
            }
        });
    }

    /**
     * Adds a patch from a mod. This has to be done on every launch.
     * IDs should look like "modname/patch.json". Patches without a category are listed under the mod name.
     * JSON mods can use the 'balance' folder instead.
     */
    public void add(BalancePatch patch){
        if(patch.category.isEmpty() && patch.id.contains("/")) patch.category = patch.id.substring(0, patch.id.indexOf('/'));
        modPatches.add(patch);
    }

    /** @param complete if false, patches that are missing from the new list are kept */
    public void set(Seq<BalancePatch> newPatches, boolean complete){
        Seq<BalancePatch> result = newPatches.copy();

        if(!complete){
            for(BalancePatch old : patches){
                if(!result.contains(p -> p.id.equals(old.id))) result.add(old);
            }
        }

        patches.set(result);

        if(complete){
            Seq<BalancePatch> all = all();
            enabled.removeAll(enabled.toSeq().select(id -> !all.contains(p -> p.id.equals(id))));
            save();
        }

        BalancePatchLoader.saveCached(patches);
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

    public void disableAll(){
        enabled.clear();
        save();
    }

    public Seq<PatchAsset> createAssets(){
        return active().map(patch -> {
            Jval json = Jval.read(patch.data);
            //these would show up as errors
            for(String field : metaFields) json.remove(field);

            PatchAsset asset = new PatchAsset(json.toString(Jformat.plain));
            asset.setPath("balance/" + patch.id);
            return asset;
        });
    }

    private void save(){
        Core.settings.put(settingsKey, enabled.toSeq().toString("\n"));
    }
}
