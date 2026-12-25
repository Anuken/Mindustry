package mindustry.mod.balance;

import arc.*;
import arc.struct.*;
import arc.util.*;
import arc.util.serialization.*;
import arc.util.serialization.Jval.*;
import mindustry.mod.data.*;

/** Keeps track of the downloaded balance patches, and which of them are enabled. Changes only take effect when the next map is loaded. */
public class BalancePatches{
    private static final String settingsKey = "balancepatches-enabled";
    /** Fields that describe the patch itself; the patcher would report these as invalid content. */
    private static final String[] metaFields = {"description", "author", "priority", "category"};

    private final Seq<BalancePatch> patches = new Seq<>();
    private final ObjectSet<String> enabled = new ObjectSet<>();

    /** Loads the selection and the last downloaded patches from disk. */
    public void load(){
        enabled.clear();
        for(String id : Core.settings.getString(settingsKey, "").split("\n")){
            if(!id.isEmpty()) enabled.add(id);
        }

        patches.set(BalancePatchLoader.loadCached());
    }

    /**
     * Replaces the patch list with a newly downloaded one.
     * @param complete if false, some patches failed to load, so the old versions of patches that aren't in the list are kept
     */
    public void set(Seq<BalancePatch> newPatches, boolean complete){
        Seq<BalancePatch> result = newPatches.copy();
        result.each(BalancePatch::sanitize);

        if(!complete){
            for(BalancePatch old : patches){
                if(!result.contains(p -> p.id.equals(old.id))) result.add(old);
            }
        }

        patches.set(result);

        if(complete){
            //forget selections for patches that no longer exist
            enabled.removeAll(enabled.toSeq().select(id -> !patches.contains(p -> p.id.equals(id))));
            save();
        }

        BalancePatchLoader.saveCached(patches);
    }

    public Seq<BalancePatch> all(){
        return patches;
    }

    /** @return the enabled patches in the order they are applied (last one wins). */
    public Seq<BalancePatch> active(){
        return patches.select(this::isEnabled).sort(BalancePatch.applyOrder);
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

    /** @return new assets for all enabled patches, in the order they should be applied. */
    public Seq<PatchAsset> createAssets(){
        Seq<PatchAsset> result = new Seq<>();
        for(BalancePatch patch : active()){
            try{
                Jval json = Jval.read(patch.file.readString());
                for(String field : metaFields) json.remove(field);

                PatchAsset asset = new PatchAsset(json.toString(Jformat.plain));
                asset.setPath("balance/" + patch.id);
                result.add(asset);
            }catch(Throwable t){
                Log.err("Failed to read balance patch: " + patch.id, t);
            }
        }
        return result;
    }

    private void save(){
        Core.settings.put(settingsKey, enabled.toSeq().toString("\n"));
    }
}
