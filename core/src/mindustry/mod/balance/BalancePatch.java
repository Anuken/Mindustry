package mindustry.mod.balance;

import arc.*;
import arc.util.*;
import arc.util.serialization.*;
import arc.util.serialization.Jval.*;

import java.util.*;

public class BalancePatch{
    public static final Comparator<BalancePatch> applyOrder = (a, b) -> {
        int c = Float.compare(a.priority, b.priority);
        if(c != 0) return c;
        c = b.name.compareToIgnoreCase(a.name);
        //capital letters come before lowercase ones, C wins over c
        if(c == 0) c = b.id.compareTo(a.id);
        return c != 0 ? c : b.data.compareTo(a.data);
    };

    public final String id, data;
    public String name, category;
    public @Nullable String description, author, info;
    /** Sorts patches by their group: balance, map, server. balance patches are always first, server patches are always last */
    public float priority;

    public BalancePatch(String id, String data){
        this.id = id;
        this.data = data;

        Jval json = Jval.read(data);
        name = json.getString("name", Strings.getFileNameWithoutExtension(id));
        category = json.getString("category", "");
        info = json.getString("info", null);
        description = json.getString("description", null);
        author = json.getString("author", null);
        priority = json.getFloat("priority", 0f);
    }

    /** @return the contents of a patch without formatting. */
    static String getContents(String data){
        Jval json = Jval.read(data);
        json.remove("category");
        json.remove("info");
        return json.toString(Jformat.plain);
    }

    public boolean matches(String query){
        return name.toLowerCase().contains(query)
        || (author != null && author.toLowerCase().contains(query))
        || (description != null && description.toLowerCase().contains(query));
    }
}
