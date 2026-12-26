package mindustry.logic;

import arc.*;
import arc.struct.*;
import arc.util.*;
import mindustry.game.EventType.*;

/** Shared differential backup history for logic processors. */
public class LogicHistory{
    public static final int maxBackups = 50;
    public static final Seq<Backup> backups = new Seq<>(maxBackups);
    private static final StringBuilder builder = new StringBuilder();
    static{
        Events.on(ResetEvent.class, e -> backups.clear());
    }

    public static void record(int buildId, @Nullable String before, @Nullable String after){
        String prev = before == null ? "" : before, next = after == null ? "" : after;
        if(prev.equals(next)) return;

        //discard forward history when branching off in the same processor
        backups.removeAll(b -> b.buildId == buildId && b.undone);

        int prevLength = prev.length() + 1, nextLength = next.length() + 1;
        int minLength = Math.min(prevLength, nextLength);

        int start = 0, startLine = 0;
        for(int i = 0; i < minLength && charAt(prev, i) == charAt(next, i); i++){
            if(charAt(prev, i) == '\n'){
                start = i + 1;
                startLine++;
            }
        }

        int shift = nextLength - prevLength, end = prevLength;
        for(int i = 1; i <= minLength - start && charAt(prev, prevLength - i) == charAt(next, nextLength - i); i++){
            int from = prevLength - i;
            if(isLineStart(prev, from) && isLineStart(next, from + shift)) end = from;
        }

        if(backups.size >= maxBackups) backups.remove(0); //delete oldest
        backups.add(new Backup(buildId, startLine, slice(prev, start, end), slice(next, start, end + shift)));
    }

    /** @return the character at the index or newline if it is the last. */
    private static char charAt(String code, int i){
        return i == code.length() ? '\n' : code.charAt(i);
    }

    private static boolean isLineStart(String code, int i){
        return i == 0 || charAt(code, i - 1) == '\n';
    }

    private static String slice(String code, int from, int to){
        if(from >= to) return "";
        if(to <= code.length()) return code.substring(from, to);

        builder.setLength(0);
        return builder.append(code, from, code.length()).append('\n').toString();
    }

    public static boolean canUndo(int buildId){
        return lastApplied(buildId) != null;
    }

    public static boolean canRedo(int buildId){
        return nextUndone(buildId) != null;
    }

    public static @Nullable String undo(int buildId, @Nullable String current){
        Backup backup = lastApplied(buildId);
        if(backup == null) return null;

        String result = applyPatch(current == null ? "" : current, backup.startLine, backup.added, backup.removed);
        if(result == null){
            clear(buildId);
            return null;
        }
        backup.undone = true;
        return result;
    }

    public static @Nullable String redo(int buildId, @Nullable String currentCode){
        Backup backup = nextUndone(buildId);
        if(backup == null) return null;

        String result = applyPatch(currentCode == null ? "" : currentCode, backup.startLine, backup.removed, backup.added);
        if(result == null){
            clear(buildId);
            return null;
        }
        backup.undone = false;
        return result;
    }

    public static void clear(int buildId){
        backups.removeAll(b -> b.buildId == buildId);
    }

    private static @Nullable Backup lastApplied(int buildId){
        for(int i = backups.size - 1; i >= 0; i--){
            Backup b = backups.get(i);
            if(b.buildId == buildId && !b.undone){
                return b;
            }
        }
        return null;
    }

    private static @Nullable Backup nextUndone(int buildId){
        for(int i = 0; i < backups.size; i++){
            Backup b = backups.get(i);
            if(b.buildId == buildId && b.undone){
                return b;
            }
        }
        return null;
    }

    private static @Nullable String applyPatch(String code, int startLine, String expected, String replacement){
        if(startLine < 0) return null;
        int length = code.length() + 1;

        int start = 0;
        for(int i = 0; i < startLine; i++){
            if(start >= length) return null;
            int newline = code.indexOf('\n', start);
            start = (newline == -1 ? code.length() : newline) + 1;
        }

        int end = start + expected.length();
        if(end > length) return null;
        if(!expected.isEmpty() && !code.regionMatches(start, expected, 0, Math.min(expected.length(), code.length() - start))) return null;

        builder.setLength(0);
        builder.append(code, 0, Math.min(start, code.length()));
        if(start > code.length()) builder.append('\n');
        builder.append(replacement);

        if(end <= code.length()) builder.append(code, end, code.length()).append('\n');
        if(builder.length() > 0) builder.setLength(builder.length() - 1); //drop the newline
        return builder.toString();
    }

    public static class Backup{
        public final int buildId;
        public final int startLine;
        public final String removed, added;
        public boolean undone;

        public Backup(int buildId, int startLine, String removed, String added){
            this.buildId = buildId;
            this.startLine = startLine;
            this.removed = removed;
            this.added = added;
        }
    }
}