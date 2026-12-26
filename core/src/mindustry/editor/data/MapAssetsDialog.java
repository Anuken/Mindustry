package mindustry.editor.data;

import arc.*;
import arc.files.*;
import arc.graphics.*;
import arc.scene.style.*;
import arc.scene.ui.ImageButton.*;
import arc.scene.ui.TextButton.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.ctype.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.mod.*;
import mindustry.mod.data.*;
import mindustry.ui.*;
import mindustry.ui.dialogs.*;

import java.io.*;
import java.util.*;
import java.util.zip.*;

import static mindustry.Vars.*;

public class MapAssetsDialog extends BaseDialog{
    private static final TextureRegionDrawable[] typeIcons = {
        Icon.fileCode,
        Icon.box,
        Icon.fileText,
        Icon.image,
        Icon.volumeUp,
        Icon.music
    };

    private AssetView[] views = {
        new MapPatchesView(),
        new MapContentView(),
        new MapBundlesView(),
        new MapImagesView(),
        new MapAudioView(DataAssetType.sound),
        new MapAudioView(DataAssetType.music),
    };

    TextField searchField;
    @Nullable String searchString;

    private Table list, types = new Table();
    private DataAssetType currentType = DataAssetType.music;

    public MapAssetsDialog(){
        super(""); //title is not displayed

        shown(() -> {
            searchString = null;
            searchField.setText("");
            rebuildTypes();
            changeType(DataAssetType.patch);
        });

        hidden(() -> {
            list.clearChildren();
            //in case items are added
            DataPatcher.fixContentArrays();
            //show new blocks
            ui.editor.rebuildBlockSelection();
        });

        makeButtonOverlay();
        titleTable.remove();

        onResize(this::rebuildTypes);

        cont.top().left();

        cont.add(types).growX().left().row();

        cont.table(search -> {
            search.image(Icon.zoom);

            searchField = search.field("", t -> {
                searchString = t.length() > 0 ? t.toLowerCase() : null;
                rebuild();
            }).growX().get();
            searchField.setMessageText("@search");
        }).growX().row();

        cont.pane(t -> list = t).grow().top();
    }

    void rebuildTypes(){
        boolean compact = mobile && (Core.graphics.isPortrait() || Core.graphics.getWidth() < Scl.scl(940f));

        ImageButtonStyle infoStyle = new ImageButtonStyle(Styles.graySquarei){{
            up = Styles.flatDown;
        }};

        types.clearChildren();
        types.left();

        types.table(t -> {
            t.defaults().size(50f).pad(4f);

            t.button(Icon.menu, Styles.graySquarei, this::showEditMenu);

            t.image(Tex.whiteui, Pal.accent).size(4f, 50f);

            for(DataAssetType type : DataAssetType.all){
                t.button(typeIcons[type.ordinal()], Styles.grayTogglei, () -> changeType(type))
                .checked(b -> currentType == type).tooltip(type.localized());
            }
            if(!compact) t.image(Tex.whiteui, Pal.accent).size(4f, 50f);
        }).left();

        if(compact) types.row();

        types.table(t -> {
            t.defaults().height(50f).pad(4f);

            t.table(Styles.grayPanel, name -> {
                name.margin(8f);
                name.label(() -> currentType.localized());
            });

            if(compact){
                t.add().growX();
                t.button(Icon.info, infoStyle, this::showInfo).size(50f);
                return;
            }

            if(mobile){
                t.add().growX();
                t.button(Icon.info, infoStyle, () -> {}).size(50f)
                .tooltip(true, tip -> tip.background(Styles.black8).margin(8f).add("@balance.editor").color(Color.lightGray).width(220f).wrap());
            }else{
                //hidden if there is no space for it
                t.add("@balance.editor").color(Pal.accent).growX().wrap().labelAlign(Align.right).padRight(12f)
                .with(l -> l.visible(() -> l.getWidth() > Scl.scl(50f) && l.getPrefHeight() <= Scl.scl(50f)));
            }

            t.button("@asset.guide", Icon.link, Styles.grayt, () -> Core.app.openURI(patchesGuideURL)).marginLeft(10f).size(200f, 50f);
        }).growX();
    }

    void showInfo(){
        BaseDialog dialog = new BaseDialog("@asset.title");
        dialog.cont.add("@balance.editor").width(400f).wrap().labelAlign(Align.center).padBottom(40f).row();
        dialog.cont.table(t -> {
            t.table(Tex.pane, i -> {
                i.image(Icon.book).padLeft(14f).padRight(18f);
                i.add("@asset.guide").color(Pal.accent).growX();
            }).grow();
            t.button(Icon.link, Styles.squarei, () -> Core.app.openURI(patchesGuideURL)).size(80f).padLeft(-4f);
        }).size(400f, 80f);
        dialog.addCloseButton();
        dialog.show();
    }

    void changeType(DataAssetType type){
        currentType = type;

        buttons.clearChildren();
        addCloseButton();
        views[currentType.ordinal()].buildButtons(this, buttons);

        //make sure new assets appear correctly when switching to the content view
        if(type == DataAssetType.content){
            state.data.reloadContent(false);
            state.data.regenerateContentSprites(false);
        }

        rebuild();
    }

    void rebuild(){
        list.center().top();
        list.clearChildren();
        list.marginBottom(70f);

        views[currentType.ordinal()].build(this, list);
    }

    void showEditMenu(){
        BaseDialog dialog = new BaseDialog("@edit.menu");
        dialog.cont.pane(p -> {
            p.margin(10f);
            p.table(Tex.button, t -> {
                TextButtonStyle style = Styles.flatt;
                t.defaults().size(280f, 60f).left();
                t.button("@asset.importzip", Icon.download, style, () -> FileChooser.open("zip").submit(file -> {

                    //Android doesn't allow accessing the file contents outside the callback; other platforms either copy it already, or don't have dumb permission issues
                    Fi targetFile;
                    if(OS.isAndroid){
                        targetFile = tmpDirectory.child(file.name());
                        file.copyTo(targetFile);
                    }else{
                        targetFile = file;
                    }

                    dialog.hide();
                    ui.loadAnd(() -> {
                        try{
                            Seq<DataAsset> results = new Seq<>();
                            Fi zipped = new ZipFi(targetFile);
                            Seq<String> errors = new Seq<>();
                            //force regen
                            state.data.clearGeneratedImages();

                            for(var type : DataAssetType.all){
                                Fi folder = zipped.child(type.folder);

                                //content has sub-dirs based on type, which need to be passed as context to the reader
                                if(type == DataAssetType.content){
                                    for(ContentType ctype : ContentAsset.loadableContent){
                                        Fi subfolder = folder.child(ctype.folderName);

                                        Seq<Fi> files = subfolder.findAll(f -> type.extensions.contains(f.extension().toLowerCase(Locale.ROOT)));

                                        for(Fi cfile : files){
                                            String path = cfile.absolutePath().substring(subfolder.absolutePath().length() + 1);
                                            if(state.data.hasAssetNameOrPath(type, Strings.getFileNameWithoutExtension(path), path)){
                                                errors.add("Asset of type '" + type + "' with name/path '" + path + "' already exists.");
                                                continue;
                                            }

                                            try{
                                                ContentAsset asset = new ContentAsset(cfile.absolutePath().substring(subfolder.absolutePath().length() + 1), ctype, cfile.readString());
                                                results.add(asset);
                                            }catch(Throwable e){
                                                Log.err(e);
                                                errors.add("Error loading content asset: " + cfile + ": " + Strings.getSimpleMessage( e));
                                            }
                                        }
                                    }
                                }else{
                                    Seq<Fi> files = folder.findAll(f -> type.extensions.contains(f.extension().toLowerCase(Locale.ROOT)));

                                    for(Fi cfile : files){
                                        String path = cfile.absolutePath().substring(folder.absolutePath().length() + 1);
                                        if(state.data.hasAssetNameOrPath(type, Strings.getFileNameWithoutExtension(path), path)){
                                            errors.add("Asset of type '" + type + "' with name/path '" + path + "' already exists.");
                                            continue;
                                        }
                                        try{
                                            var asset = type.create();
                                            asset.readFromZip(path, cfile);
                                            results.add(asset);
                                        }catch(Throwable e){
                                            Log.err(e);
                                            errors.add("Error loading data asset: " + cfile + ": " + Strings.getSimpleMessage(e));
                                        }
                                    }
                                }
                            }

                            //close zip file contents
                            zipped.delete();

                            if(results.size > 0){
                                var prev = state.data.getAllAssets().copy();
                                prev.addAll(results);
                                prev.sort();
                                editor.load(() -> state.data.load(prev));
                                if(state.data.getContent().size > 0){
                                    //TODO: packs twice (bad)
                                    state.data.regenerateContentSprites(false);
                                }
                                rebuild();
                            }

                            var idiag = new BaseDialog("@asset.image.imports");
                            if(results.size > 0) idiag.cont.add(Core.bundle.format("asset.imported", results.size)).row();
                            if(!errors.isEmpty()){
                                idiag.cont.add("@asset.image.error").padBottom(10f).row();
                                idiag.cont.pane(ep -> {
                                    ep.add(Seq.with(errors).toString("\n", s -> "[gray]- []" + s)).labelAlign(Align.left, Align.left).grow();
                                });
                            }else if(results.size == 0){
                                idiag.cont.add("@asset.import.none");
                            }
                            idiag.buttons.button("@ok", Icon.ok, idiag::hide).size(200f, 64f);
                            idiag.show();

                        }catch(Throwable e){
                            ui.showException(e);
                        }
                    });
                })).marginLeft(12f).row();
                t.button("@asset.exportzip", Icon.upload, style, () -> FileChooser.export("assets", "zip", file -> {
                    dialog.hide();
                    try(OutputStream fos = file.write(false, 8192); ZipOutputStream zos = new ZipOutputStream(fos)){
                        for(var asset : state.data.getAllAssets()){
                            String path = asset.getFullPath();
                            if(asset.isAlwaysEmbedded()){
                                zos.putNextEntry(new ZipEntry(path));
                                zos.write(asset.getData());
                                zos.closeEntry();
                            }else{
                                Fi cacheFile = asset.getCacheFile();
                                if(cacheFile == null) continue;

                                zos.putNextEntry(new ZipEntry(path));
                                zos.write(cacheFile.readBytes());
                                zos.closeEntry();
                            }
                        }
                    }
                })).marginLeft(12f).row();
                t.button("@asset.clearall", Icon.trash, style, () -> {
                    dialog.hide();
                    ui.showConfirm("@asset.clearall.confirm", () -> {
                        state.data.unload();
                        rebuild();
                    });
                }).marginLeft(12f).row();
            });
        });

        dialog.addCloseButton();
        dialog.show();
    }

}
