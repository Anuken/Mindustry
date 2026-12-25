package mindustry.mod.balance;

import arc.files.*;
import arc.util.*;

public class BalancePatch{
    public String id;                 // stable key, e.g. repo path; used for selection + server sync
    public String name, description, author;
    public float priority = 0f;       // missing -> 0
    public @Nullable Fi file;         // downloaded patch data
    public @Nullable String hash; // git blob sha, send this to servers to verify both sides have identical data
    public String category = ""; // "" = uncategorized

    /** If true, alphabetically-first names are preferred in a tie (applied last, so they win). TODO: a-z or z-a is not decided yet */
    public static boolean alphabeticalWins = true;

    /** Application order: lowest priority first, then name preference, then id. Last applied wins. */
    public static final java.util.Comparator<BalancePatch> applyOrder = (a, b) -> {
        int c = Float.compare(a.priority, b.priority);
        if(c != 0) return c;
        c = a.name.compareToIgnoreCase(b.name);
        if(c != 0) return alphabeticalWins ? -c : c;
        c = a.id.compareTo(b.id); // always deterministic
        return alphabeticalWins ? -c : c;
    };

    /** Call after parsing; NaN would sort last and surprise everyone. */
    public void sanitize(){
        if(Float.isNaN(priority) || Float.isInfinite(priority)) priority = 0f;
        if(name == null || name.isEmpty()) name = id;
        if(category == null) category = "";
    }

    public boolean matches(String query){
        return name.toLowerCase().contains(query)
        || (author != null && author.toLowerCase().contains(query))
        || (description != null && description.toLowerCase().contains(query));
    }
}