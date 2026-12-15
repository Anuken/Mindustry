package mindustry.core;

import arc.*;
import arc.files.*;
import arc.func.*;
import arc.math.*;
import arc.struct.*;
import arc.util.serialization.*;
import mindustry.mod.*;
import mindustry.net.*;
import mindustry.net.Net.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.ui.FileChooser.*;
import rhino.*;

import java.net.*;

public interface Platform{

    /** Dynamically creates a class loader for a jar file. This loader must be child-first. */
    default ClassLoader loadJar(Fi jar, ClassLoader parent) throws Exception{
        return new URLClassLoader(new URL[]{jar.file().toURI().toURL()}, parent){
            static{
                registerAsParallelCapable();
            }

            @Override
            protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException{
                //check for loaded state
                Class<?> loadedClass;
                //lock per class name
                synchronized(getClassLoadingLock(name)){
                    //check for loaded state
                    loadedClass = findLoadedClass(name);
                    if(loadedClass == null){
                        try{
                            //try to load own class first
                            loadedClass = findClass(name);
                        }catch(ClassNotFoundException ignored){
                        }
                    }
                }

                //use parent if not found
                if(loadedClass == null){
                    return parent.loadClass(name);
                }

                if(resolve){
                    resolveClass(loadedClass);
                }
                return loadedClass;
            }
        };
    }

    /** Steam: Update lobby visibility.*/
    default void updateLobby(){}

    /** Steam: Show multiplayer friend invite dialog.*/
    default void inviteFriends(){}

    /** Steam: Share a map on the workshop.*/
    default void publish(Publishable pub){}

    /** Steam: View a listing on the workshop.*/
    default void viewListing(Publishable pub){}

    /** Steam: View a listing on the workshop by an ID.*/
    default void viewListingID(String mapid){}

    /** Steam: Return external workshop maps to be loaded.*/
    default Seq<Fi> getWorkshopContent(Class<? extends Publishable> type){
        return new Seq<>(0);
    }

    /** Steam: Open workshop for maps.*/
    default void openWorkshop(){}

    /** Get the networking implementation.*/
    default NetProvider getNet(){
        return new ArcNetProvider();
    }

    /** Gets the scripting implementation. */
    default Scripts createScripts(){
        return new Scripts();
    }

    default Context getScriptContext(){
        Context context = Context.getCurrentContext();
        if(context == null) context = Context.enter();
        context.setOptimizationLevel(9);
        return context;
    }

    /** Update discord RPC. */
    default void updateRPC(){
    }

    /** Must be a base64 string 8 bytes in length. */
    default String getUUID(){
        String uuid = Core.settings.getString("uuid", "");
        if(uuid.isEmpty()){
            byte[] result = new byte[8];
            new Rand().nextBytes(result);
            uuid = new String(Base64Coder.encode(result));
            Core.settings.put("uuid", uuid);
            return uuid;
        }
        return uuid;
    }

    /** Only used for iOS: open the share menu for a map or save. */
    default void shareFile(Fi file){
    }

    /** Do not call directly; use the builder pattern in {@link mindustry.ui.FileChooser}. */
    default void showFileChooser(FileChooserParams params){
        throw new IllegalArgumentException("Not implemented on this platform!");
    }

    //region legacy mod-compatibility file chooser API; delegates to the new FileChooser builder

    /** @deprecated kept for mod compatibility; use {@link mindustry.ui.FileChooser}. */
    @Deprecated
    default void showFileChooser(boolean open, String title, String extension, Cons<Fi> cons){
        (open ? FileChooser.open(extension) : FileChooser.save(extension)).title(title).submit(cons);
    }

    /** @deprecated kept for mod compatibility; use {@link mindustry.ui.FileChooser}. */
    @Deprecated
    default void showFileChooser(boolean open, String extension, Cons<Fi> cons){
        showFileChooser(open, open ? "@open" : "@save", extension, cons);
    }

    /** @deprecated kept for mod compatibility; use {@link mindustry.ui.FileChooser}. */
    @Deprecated
    default void showMultiFileChooser(Cons<Fi> cons, String... extensions){
        FileChooser.open(extensions).submitMulti(files -> {
            for(Fi file : files){
                cons.get(file);
            }
        });
    }

    /** @deprecated kept for mod compatibility; use {@link mindustry.ui.FileChooser#export}. */
    @Deprecated
    default void export(String name, String extension, FileWriter writer){
        FileChooser.export(name, extension, writer);
    }

    //endregion

    /** Hide the app. Android only. */
    default void hide(){
    }

    /** Forces the app into landscape mode.*/
    default void beginForceLandscape(){
    }

    /** Stops forcing the app into landscape orientation.*/
    default void endForceLandscape(){
    }

    interface FileWriter{
        void write(Fi file) throws Throwable;
    }
}
