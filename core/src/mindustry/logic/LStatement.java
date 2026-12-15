package mindustry.logic;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.math.*;
import arc.scene.*;
import arc.scene.actions.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.logic.LCanvas.*;
import mindustry.logic.LExecutor.*;
import mindustry.ui.*;

import java.util.*;

import static mindustry.Vars.*;
import static mindustry.logic.LCanvas.*;

/**
 * A statement is an intermediate representation of an instruction, to be used mostly in UI.
 * Contains all relevant variable information. */
public abstract class LStatement{

    private static final String[] aligns = {"topLeft", "top", "topRight", "left", "center", "right", "bottomLeft", "bottom", "bottomRight"};
    public static final ObjectMap<String, Integer> nameToAlign = ObjectMap.of(
    "center", Align.center,
    "top", Align.top,
    "bottom", Align.bottom,
    "left", Align.left,
    "right", Align.right,
    "topLeft", Align.topLeft,
    "topRight", Align.topRight,
    "bottomLeft", Align.bottomLeft,
    "bottomRight", Align.bottomRight
    );
    public static final IntMap<String> alignToName = new IntMap<>();

    static {
        nameToAlign.each((k, v) -> alignToName.put(v, k));
    }

    public transient @Nullable StatementElem elem;

    public abstract void build(Table table);

    public abstract LInstruction build(LAssembler builder);

    public LCategory category(){
        return LCategory.unknown;
    }

    public LStatement copy(){
        StringBuilder build = new StringBuilder();
        write(build);
        //assume privileged when copying, because there's no way privileged instructions can appear here anyway, and the instructions get validated on load anyway
        Seq<LStatement> read = LAssembler.read(build.toString(), true);
        return read.size == 0 ? null : read.first();
    }

    public boolean useWrapping(){
        return true;
    }

    public boolean hidden(){
        return false;
    }

    /** Privileged instructions are only allowed in world processors. */
    public boolean privileged(){
        return false;
    }

    /** If true, this statement is considered useless with privileged processors and is not allowed in them. */
    public boolean nonPrivileged(){
        return false;
    }

    //protected methods are only for internal UI layout utilities

    protected void param(Cell<Label> label){
        String text = name() + "." + label.get().getText().toString().trim();
        tooltip(label, text);
    }

    /** Sanitizes variable input strings from text fields into values that will not break logic parsing. */
    public static String sanitize(String value){
        if(value.length() == 0){
            return "null";
        }else if(value.length() == 1){
            if(value.charAt(0) == '"' || value.charAt(0) == ';' || value.charAt(0) == ' ' ||
            value.charAt(0) == '\n' || value.charAt(0) == '\t' || value.charAt(0) == '#'){
                return "invalid";
            }
        }else{
            StringBuilder res = new StringBuilder(value.length());
            if(value.charAt(0) == '"' && value.charAt(value.length() - 1) == '"'){
                res.append('\"');
                //escape characters that would otherwise break out of the string or corrupt it.
                for(int i = 1; i < value.length() - 1; i++){
                    char c = value.charAt(i);
                    //exception: allow escape sequences in strings: \n, \", \\, uXXXX
                    if(c == '\\' && i + 1 < value.length() - 1){
                        char next = value.charAt(i + 1);
                        if(next == '"' || next == '\\' || next == 'n'){
                            res.append(c).append(next);
                            i ++; //consumed the escape target too
                            continue;
                        }else if(next == 'u' && i + 5 < value.length() - 1 && isHex(value, i + 2)){
                            res.append(value, i, i + 6);
                            i += 5; //consumed u and the 4 hex digits too
                            continue;
                        }
                    }
                    switch(c){
                        case '"' -> res.append("\\\"");
                        case '\\' -> res.append("\\\\");
                        case '\n' -> res.append("\\n");
                        default -> res.append(c);
                    }
                }
                res.append('\"');
            }else{
                //otherwise, strip out/replace anything the tokenizer would treat as a delimiter or
                //comment start for an unquoted token: semicolons, spaces, quotes, tabs, newlines and '#'
                for(int i = 0; i < value.length(); i++){
                    char c = value.charAt(i);
                    res.append(switch(c){
                        case ';' -> 's';
                        case '"' -> '\'';
                        case ' ', '\t', '\n', '#' -> '_';
                        default -> c;
                    });
                }
            }

            return res.toString();
        }

        return value;
    }

    /** True if the 4 characters at value[from..from+3] are all hex digits. */
    private static boolean isHex(String value, int from){
        for(int i = from; i < from + 4; i++){
            if(Character.digit(value.charAt(i), 16) == -1) return false;
        }
        return true;
    }

    protected static boolean logicLocalization(){
        return Core.settings.getBool("logiclocalization", true);
    }

    public static String bundle(String key){
        if(!logicLocalization()) return key;
        return Core.bundle.get("name.token." + key, key);
    }

    protected static String bundle(Enum<?> value){
        if(value instanceof LogicOp op){
            return selectTranslate(op.symbol);
        }else if(value instanceof ConditionOp op){
            return selectTranslate(op.symbol);
        }
        String name = value.name().toLowerCase(Locale.ROOT);
        String labelKey = value.getClass().getSimpleName().toLowerCase(Locale.ROOT) + ".label." + name;
        if(logicLocalization() && Core.bundle.has(labelKey)){
            return Core.bundle.get(labelKey);
        }
        return value.name();
    }

    protected static String selectTranslate(String text){
        if(text == null || text.isEmpty() || !logicLocalization()) return text;
        return switch(text){
            case "not", "and", "or", "b-and", "xor", "flip", "always" -> bundle(text);
            default -> text;
        };
    }

    /** @deprecated kept for 159 mod compatibility. */
    @Deprecated
    protected Cell<TextField> fieldst(Table table, String desc, String value, Cons<String> setter){
        Cell[] result = {null};
        table.table(t -> {
            t.setColor(table.color);
            t.add(desc).padLeft(10).left().self(this::param);
            result[0] = field(t, value, setter).width(85f).padRight(10).left();
        });

        return result[0];
    }

    /** @deprecated layout now wraps automatically; kept for 159 mod compatibility. */
    @Deprecated
    protected void row(Table table){
        if(LCanvas.isCompact()){
            table.row();
        }
    }

    protected Cell<TextField> field(Table table, String value, Cons<String> setter){
        return table.field(value, Styles.nodeField, s -> setter.get(sanitize(s)))
            .size(180f, 40f).pad(2f).color(table.color);
    }

    protected Cell<TextField> fields(Table table, String desc, String value, Cons<String> setter){
        return fields(table, desc, LCanvas.isCompact(), value, setter);
    }

    protected Cell<TextField> fields(Table table, String value, Cons<String> setter){
        return field(table, value, setter).width(180f);
    }

    protected Cell<TextField> fields(Table table, String desc, boolean nameAfterField, String value, Cons<String> setter){
        Table sub = new Table();
        sub.setColor(table.color);
        table.add(sub);
        float width = 180f;
        String text = bundle(desc);

        if(nameAfterField){
            var result = field(sub, value, setter).width(width).padRight(4f).left();
            sub.add(text).padRight(12f).self(this::param);
            return result;
        }else{
            sub.add(text).padLeft(10).self(this::param);
            return field(sub, value, setter).width(width).padRight(10).left();
        }
    }

    /** Adds color edit button */
    protected Cell<Button> col(Table table, String value, Cons<Color> setter){
        return table.button(b -> {
            b.image(Icon.pencilSmall);
            b.clicked(() -> {
                Color current = Pal.accent.cpy();
                if(value.startsWith("%")){
                    try{
                        current = Color.valueOf(value.substring(1));
                    }catch(Exception ignored){}
                }

                ui.picker.show(current, setter);
            });
        }, Styles.logict, () -> {}).size(40f).padLeft(-11).color(table.color);
    }

    protected <T> void showSelect(Button b, T[] values, T current, Cons<T> getter, int cols, Cons<Cell> sizer){
        showSelectTable(b, (t, hide) -> {
            ButtonGroup<Button> group = new ButtonGroup<>();
            int i = 0;
            t.defaults().size(60f, 38f);

            for(T p : values){
                String btnText = (p instanceof Enum e) ? bundle(e) : bundle(p.toString());
                sizer.get(t.button(btnText, Styles.logicTogglet, () -> {
                    getter.get(p);
                    hide.run();
                }).self(c -> {
                    if(p instanceof Enum e){
                        tooltip(c, e);
                    }
                }).checked(current.equals(p)).group(group));

                if(++i % cols == 0) t.row();
            }
        });
    }

    protected <T> void showSelect(Button b, T[] values, T current, Cons<T> getter){
        showSelect(b, values, current, getter, 4, c -> {});
    }

    protected void fieldAlignSelect(Table t, Prov<String> get, Cons<String> set, boolean hor, boolean ver) {
        t.button(b -> {
            b.image(Icon.pencilSmall);
            b.clicked(() -> {
                var current = get.get();
                showAlignSelect(b, current.startsWith("@") ? nameToAlign.get(current.substring(1), -1) : -1, align -> set.get("@" + alignToName.get(align)), hor, ver);
            });
        }, Styles.logict, () -> {}).size(40f).color(t.color).left().padLeft(-10);
    }

    public static void showAlignSelect(Button b, int current, Intc setter, boolean hor, boolean ver) {
        showSelectTable(b, (t, hide) -> {
            t.defaults().size(150f, 40f);

            int i = 0;
            for(String align : aligns){
                int val = nameToAlign.get(align);
                if(!hor && !Align.isCenterHorizontal(val)) continue;
                if(!ver && !Align.isCenterVertical(val)) continue;
                t.button(bundle(align), Styles.logicTogglet, () -> {
                    setter.get(val);
                    hide.run();
                }).checked(current == nameToAlign.get(align)).grow();

                if (++i % 3 == 0) t.row();
            }
        });
    }

    protected static void showSelectTable(Button b, Cons2<Table, Runnable> hideCons){
        showSelectTable(b, hideCons, () -> {});
    }

    protected static void showSelectTable(Button b, Cons2<Table, Runnable> hideCons, Runnable hideCallback){
        Table t = new Table(Tex.paneSolid){
            @Override
            public float getPrefHeight(){
                return Math.min(super.getPrefHeight(), Core.graphics.getHeight());
            }

            @Override
            public float getPrefWidth(){
                return Math.min(super.getPrefWidth(), Core.graphics.getWidth());
            }
        };
        t.margin(4);

        //triggers events behind the element to simulate deselection
        Element hitter = new Element();

        Runnable hide = () -> {
            Core.app.post(hitter::remove);
            t.actions(Actions.fadeOut(0.3f, Interp.fade), Actions.remove());
            hideCallback.run();
        };

        hitter.fillParent = true;
        hitter.tapped(hide);

        Core.scene.add(hitter);
        Core.scene.add(t);

        t.update(() -> {
            if(b.parent == null || !b.isDescendantOf(Core.scene.root)){
                Core.app.post(() -> {
                    hitter.remove();
                    t.remove();
                    hideCallback.run();
                });
                return;
            }

            b.localToStageCoordinates(Tmp.v1.set(b.getWidth()/2f, b.getHeight()/2f));
            t.setPosition(Tmp.v1.x, Tmp.v1.y, Align.center);
            if(t.getWidth() > Core.scene.getWidth()) t.setWidth(Core.graphics.getWidth());
            if(t.getHeight() > Core.scene.getHeight()) t.setHeight(Core.graphics.getHeight());
            t.keepInStage();
            t.invalidateHierarchy();
            t.pack();
        });
        t.actions(Actions.alpha(0), Actions.fadeIn(0.3f, Interp.fade));

        t.top().pane(inner -> {
            inner.top();
            hideCons.get(inner, hide);
        }).pad(0f).top().scrollX(false);

        t.pack();
    }

    public void afterRead(){}

    public void write(StringBuilder builder){
        LogicIO.write(this, builder);
    }

    public void setupUI(){

    }

    public void saveUI(){

    }

    public String typeName(){
        return getClass().getSimpleName().replace("Statement", "");
    }

    public String statementKey(){
        return typeName().toLowerCase(Locale.ROOT);
    }

    public String localizedName(){
        if(logicLocalization()) return Core.bundle.get("instruction." + statementKey(), name());
        return name();
    }

    public String name(){
        return Strings.insertSpaces(getClass().getSimpleName().replace("Statement", ""));
    }

}
