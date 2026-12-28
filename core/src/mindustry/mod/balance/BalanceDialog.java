package mindustry.mod.balance;

import arc.*;
import arc.graphics.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.Http.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import static mindustry.Vars.*;

public class BalanceDialog extends BaseDialog{
    private static final String feedbackURL = "https://github.com/Mindustry-Balancing/Balance-Patches";

    private final Timekeeper downloadTimer = Timekeeper.ofSeconds(60f), refreshTimer = Timekeeper.ofSeconds(2f);
    private boolean downloading;
    private TextField searchField;
    private @Nullable String searchString, categoryFilter;
    private Table list, categories;
    private Cell<ScrollPane> categoryCell;

    public BalanceDialog(){
        super(""); //title is not displayed

        shown(() -> {
            searchString = null;
            categoryFilter = null;
            searchField.setText("");
            rebuildButtons();
            rebuildCategories();
            rebuild();
            if(downloadTimer.get()) downloadPatches(balanceCacheFile.exists());
        });

        makeButtonOverlay();
        titleTable.remove();

        addCloseListener();
        rebuildButtons();
        onResize(this::rebuildButtons);

        Table top = new Table();
        top.defaults().height(50f).pad(4f);
        top.table(Styles.grayPanel, t -> {
            t.margin(8f);
            t.add("@balance").color(Pal.accent);
        });
        top.add().growX();
        top.button("@balance.feedback", Icon.link, Styles.grayt, () -> Core.app.openURI(feedbackURL))
        .marginLeft(10f).size(200f, 50f).pad(4f);

        cont.top().left();
        cont.add(top).growX().left().row();

        cont.add("@balance.warning").color(Pal.accent).wrap().growX().pad(6f).row();

        cont.table(search -> {
            search.image(Icon.zoom);
            searchField = search.field("", t -> {
                searchString = t.length() > 0 ? t.toLowerCase() : null;
                rebuild();
            }).growX().get();
            searchField.setMessageText("@search");
        }).growX().row();

        categories = new Table();
        categoryCell = cont.pane(Styles.noBarPane, categories).scrollY(false).growX();
        cont.row();

        cont.pane(t -> list = t).scrollX(false).grow().top();

        downloadPatches(true);
    }

    private void rebuildButtons(){
        buttons.clearChildren();
        buttons.defaults().size(Core.graphics.isPortrait() ? 150f : 210f, 64f);

        buttons.button("@back", Icon.left, this::hide);
        buttons.button("@balance.disableall", Icon.cancel, () -> {
            balance.disableAll();
            rebuild();
        });
        buttons.button("@balance.refresh", Icon.refresh, () -> {
            if(refreshTimer.poll()) downloadPatches(false);
        });
    }

    private void rebuildCategories(){
        categories.clearChildren();
        categories.left().defaults().height(40f).pad(2f);

        Seq<String> names = new Seq<>();
        for(BalancePatch p : balance.all()){
            if(!p.category.isEmpty()) names.addUnique(p.category);
        }
        names.sort();

        if(categoryFilter != null && !names.contains(categoryFilter)) categoryFilter = null;
        categoryCell.height(names.isEmpty() ? 0f : 44f); //gets squashed on small screens otherwise
        cont.invalidateHierarchy();
        if(names.isEmpty()) return;

        addCategory("@balance.category.all", null);
        for(String name : names){
            addCategory(name, name);
        }
    }

    private void addCategory(String text, @Nullable String category){
        categories.button(text, Styles.flatTogglet, () -> {
            categoryFilter = category;
            rebuild();
        }).checked(b -> Structs.eq(categoryFilter, category)).minWidth(80f).get().getLabelCell().pad(0f, 10f, 0f, 10f);
    }

    private void downloadPatches(boolean quiet){
        downloadTimer.reset();
        downloading = true;
        if(!quiet) ui.loadfrag.show("@balance.downloading");

        BalancePatchLoader.fetch(result -> {
            downloading = false;
            if(!quiet) ui.loadfrag.hide();
            balance.set(result);
            rebuildCategories();
            rebuild();
        }, err -> {
            downloading = false;
            rebuild();
            if(quiet) return;
            ui.loadfrag.hide();
            ui.showErrorMessage(Core.bundle.format("connectfail", err instanceof HttpStatusException st ? Strings.capitalize(st.status.toString().toLowerCase()) : Core.bundle.get("error.io")));
        });
    }

    private void rebuild(){
        list.center().top();
        list.clearChildren();
        list.marginBottom(70f);

        for(BalancePatch p : balance.all().sort(Structs.comparing(p -> p.name, String.CASE_INSENSITIVE_ORDER))){
            if(searchString != null && !p.matches(searchString)) continue;
            if(categoryFilter != null && !categoryFilter.equals(p.category)) continue;

            boolean on = balance.isEnabled(p);

            list.table(Styles.grayPanel, row -> {
                row.touchable = Touchable.enabled;
                row.left().margin(8f);

                row.image(Tex.whiteui, on ? Pal.accent : Pal.gray).growY().width(4f).padRight(10f);
                row.image(Icon.ok).size(32f).color(on ? Color.lime : Color.darkGray).padRight(10f);

                row.table(info -> {
                    info.left().defaults().left();
                    info.add(p.author == null ? p.name : p.name + " [gray]by " + p.author).wrap().growX().row();
                    if(p.description != null && !p.description.isEmpty()){
                        info.add(p.description).color(Color.lightGray).wrap().growX().row();
                    }
                }).growX();

                row.addListener(new HandCursorListener());
                row.clicked(() -> {
                    balance.toggle(p);
                    rebuild();
                });
            }).growX().minHeight(70f).pad(3f);

            list.button(Icon.info, Styles.graySquarei, iconMed, () -> showInfo(p)).width(60f).fillY().pad(3f).disabled(p.info == null);
            list.button(Icon.eye, Styles.graySquarei, iconMed, () -> showPatch(p)).width(60f).fillY().pad(3f).row();
        }

        if(list.getChildren().isEmpty()){
            list.add(downloading ? "@balance.downloading" : "@balance.none").pad(20f);
        }
    }

    private void showPatch(BalancePatch patch){
        BaseDialog dialog = new BaseDialog(patch.name);
        dialog.cont.top().pane(p -> {
            p.top();
            p.table(Styles.grayPanel, in -> {
                in.add(patch.data.replace("\t", "  "), Styles.monoLabel).grow().wrap().left().labelAlign(Align.left);
            }).margin(6f).growX().pad(5f);
        }).scrollX(false).grow();
        dialog.addCloseButton();
        dialog.show();
    }

    private void showInfo(BalancePatch patch){
        BaseDialog dialog = new BaseDialog(patch.name);
        float width = Math.min(600f, Core.graphics.getWidth() / Scl.scl() - 60f);
        dialog.cont.pane(p -> p.add(patch.info).width(width).wrap().labelAlign(Align.left)
            .pad(10f)).scrollX(false).grow();
        dialog.addCloseButton();
        dialog.show();
    }
}
