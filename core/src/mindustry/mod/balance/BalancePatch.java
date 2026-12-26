package mindustry.mod.balance;

import arc.util.*;
import arc.util.serialization.*;

import java.util.*;

public class BalancePatch{
    //TODO a-z or z-a?
    public static boolean alphabeticalWins = true;

    public static final Comparator<BalancePatch> applyOrder = (a, b) -> {
        int c = Float.compare(a.priority, b.priority);
        if(c != 0) return c;
        c = a.name.compareToIgnoreCase(b.name);
        if(c == 0) c = a.id.compareTo(b.id);
        return alphabeticalWins ? -c : c;
    };

    public final String id, data;
    public String name, category;
    public @Nullable String description, author;
    /** Patches with a higher priority are loaded later, and override the ones before them. Ties are sorted by name. */
    public float priority;
    /** Git blob hash. Null if this patch was added by a mod. */
    public @Nullable String hash;

    public BalancePatch(String id, String data){
        this.id = id;
        this.data = data;

        Jval json = Jval.read(data);
        name = json.getString("name", Strings.getFileNameWithoutExtension(id));
        category = json.getString("category", "");
        description = json.getString("description", null);
        author = json.getString("author", null);
        priority = json.getFloat("priority", 0f);
    }

    public boolean matches(String query){
        return name.toLowerCase().contains(query)
        || (author != null && author.toLowerCase().contains(query))
        || (description != null && description.toLowerCase().contains(query));
    }
}
