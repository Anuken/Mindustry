import arc.files.*;
import com.sun.net.httpserver.*;
import arc.struct.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.editor.*;
import mindustry.entities.bullet.*;
import mindustry.io.*;
import mindustry.mod.balance.*;
import mindustry.mod.data.*;
import mindustry.net.*;
import mindustry.type.*;
import mindustry.world.blocks.defense.turrets.*;
import org.junit.jupiter.api.*;

import java.io.*;
import java.net.*;
import java.util.zip.*;

import static org.junit.jupiter.api.Assertions.*;

public class BalancePatchTests{

    static void enable(String... patches){
        for(String data : patches){
            var patch = new BalancePatch("test/" + Vars.balance.all().size + ".json", data);
            Vars.balance.add(patch);
            Vars.balance.toggle(patch);
        }
    }

    static void loadMap(String... patches){
        Vars.state.data.load(Seq.with(patches).map(PatchAsset::new));
    }

    static void assertNoWarnings(){
        for(var patch : Vars.state.data.getAllPatches()){
            assertEquals(new Seq<>(), patch.warnings);
        }
    }

    /** The order patches are added in should not matter. */
    static void assertSameOrder(String firstId, String secondId){
        var first = new BalancePatch(firstId, "name: Flare\nunit.flare.health: 1000");
        var second = new BalancePatch(secondId, "name: Flare\nunit.flare.health: 500");

        for(var patches : new BalancePatch[][]{{first, second}, {second, first}}){
            Vars.balance = new BalancePatches();
            for(var patch : patches){
                Vars.balance.add(patch);
                if(!Vars.balance.isEnabled(patch)) Vars.balance.toggle(patch);
            }
            loadMap();

            assertNoWarnings();
            assertEquals(1000f, UnitTypes.flare.health);
        }
    }

    @BeforeAll
    static void init(){
        ApplicationTests.launchApplication(false);
    }

    @AfterEach
    void resetAfter(){
        Vars.logic.reset();
        Vars.balance.disableAll();
    }

    @BeforeEach
    void resetBefore(){
        Vars.logic.reset();
        Vars.balance = new BalancePatches();
    }

    @Test
    void scatterRework(){
        var scatter = (ItemTurret)Blocks.scatter;
        var requirements = scatter.requirements;
        BulletType scrap = scatter.ammoTypes.get(Items.scrap);
        float damage = scrap.splashDamage;

        enable("""
        name: Scatter Rework
        author: Someone
        description: Cheaper, but deals less damage.
        category: turrets
        priority: 2
        block.scatter: {
            requirements: [copper/75, lead/35]
            ammoTypes.scrap.splashDamage: 12
        }
        """);
        loadMap();

        assertNoWarnings();
        assertArrayEquals(ItemStack.with(Items.copper, 75, Items.lead, 35), scatter.requirements);
        assertEquals(12f, scatter.ammoTypes.get(Items.scrap).splashDamage);

        Vars.logic.reset();

        assertArrayEquals(requirements, scatter.requirements);
        assertEquals(damage, scatter.ammoTypes.get(Items.scrap).splashDamage);
    }

    @Test
    void disabled(){
        float health = UnitTypes.flare.health;

        enable("unit.flare.health: 1000");
        Vars.balance.disableAll();
        loadMap();

        assertEquals(health, UnitTypes.flare.health);
    }

    @Test
    void priority(){
        enable("""
        priority: 2
        unit.flare: {
            health: 1000
            speed: 5
        }
        """,
        """
        priority: 1
        unit.flare: {
            health: 500
            armor: 3
        }
        """);
        loadMap();

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
        assertEquals(5f, UnitTypes.flare.speed);
        assertEquals(3f, UnitTypes.flare.armor);
    }

    @Test
    void alphabeticalTies(){
        enable("""
        name: A
        unit.flare.health: 1000
        """,
        """
        name: z
        unit.flare: {
            health: 500
            armor: 3
        }
        """);
        loadMap();

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
        assertEquals(3f, UnitTypes.flare.armor);
    }

    @Test
    void sameNameTies(){
        assertSameOrder("a.json", "b.json");
        assertSameOrder("C.json", "c.json");
    }

    //java mods can add anything
    @Test
    void sameIdTies(){
        assertSameOrder("bingus/flare.json", "bingus/flare.json");
    }

    @Test
    void mapPatchMetadata(){
        loadMap("""
        name: Flare Buff
        author: Someone
        description: Makes flares stronger.
        category: units
        priority: 2
        unit.flare.health: 1000
        """);

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
        assertEquals("Flare Buff", Vars.state.data.getPatches().first().name);
    }

    @Test
    void mapPatchesOverride(){
        enable("""
        priority: 100
        unit.flare: {
            health: 1000
            speed: 5
        }
        """);
        loadMap("unit.flare.health: 2000");

        assertNoWarnings();
        assertEquals(2000f, UnitTypes.flare.health);
        assertEquals(5f, UnitTypes.flare.speed);
    }

    @Test
    void saveLoad(){
        float health = UnitTypes.flare.health;
        Fi file = Vars.saveDirectory.child("balance.msav");

        enable("unit.flare.health: 1000");
        Vars.world.loadMap(Vars.maps.loadInternalMap("serpulo/groundZero"));
        assertEquals(1000f, UnitTypes.flare.health);

        SaveIO.save(file);
        Vars.logic.reset();
        SaveIO.load(file);
        assertEquals(1000f, UnitTypes.flare.health);

        Vars.logic.reset();
        Vars.balance.disableAll();
        SaveIO.load(file);
        assertEquals(health, UnitTypes.flare.health, "Balance patches must not be saved.");
    }

    @Test
    void otherPlanets(){
        float health = UnitTypes.flare.health;

        enable("""
        requiredPlanets: erekir
        unit.flare.health: 1000
        """, "unit.dagger.health: 1000");
        loadMap();

        assertNoWarnings();
        assertEquals(health, UnitTypes.flare.health);
        assertEquals(1000f, UnitTypes.dagger.health);
        assertEquals(1, Vars.state.data.getNetworkAssets().size);
    }

    @Test
    void multiplayer() throws Exception{
        float speed = UnitTypes.flare.speed;

        enable("""
        priority: 10
        unit.flare.health: 1000
        unit.dagger.health: 1000
        """);
        loadMap("""
        priority: 1
        unit.dagger.health: 2000
        """, "unit.dagger.health: 500");
        assertEquals(2000f, UnitTypes.dagger.health);

        var stream = new ByteArrayOutputStream();
        SaveIO.getSaveWriter().writeDataPatches(new DataOutputStream(stream), false, Vars.state.data.getNetworkAssets());

        resetAfter();
        enable("unit.flare.speed: 5");

        Net prev = Vars.net;
        Vars.net = new Net(null){
            @Override
            public boolean client(){
                return true;
            }
        };

        try{
            SaveIO.getSaveWriter().readDataPatches(new DataInputStream(new ByteArrayInputStream(stream.toByteArray())), new SaveReadState(Vars.world.context));

            assertEquals(1000f, UnitTypes.flare.health);
            assertEquals(2000f, UnitTypes.dagger.health);
            assertEquals(speed, UnitTypes.flare.speed, "Clients must only use the patches of the server.");
        }finally{
            Vars.net = prev;
        }
    }

    @Test
    void editor(){
        float health = UnitTypes.flare.health;

        enable("unit.flare.health: 1000");
        Vars.editor = new MapEditor();

        try{
            Vars.editor.load(() -> loadMap("unit.dagger.health: 2000"));

            assertEquals(health, UnitTypes.flare.health);
            assertEquals(2000f, UnitTypes.dagger.health);
        }finally{
            Vars.editor = null;
        }
    }

    @Test
    void cachedZip() throws Exception{
        try(var zip = new ZipOutputStream(Vars.balanceCacheFile.write())){
            zip.putNextEntry(new ZipEntry("flare.json"));
            zip.write("unit.flare.health: 1000".getBytes());
            zip.putNextEntry(new ZipEntry("silicon.json"));
            zip.write("""
            name: Silicon Edit
            category: crafting
            """.getBytes());
            zip.putNextEntry(new ZipEntry("icon.png"));
            zip.write(new byte[100]);
            zip.putNextEntry(new ZipEntry("broken.json"));
            zip.write("broken {".getBytes());
        }

        Vars.balance.load();
        Vars.balanceCacheFile.delete();

        var patches = Vars.balance.all();
        assertEquals(Seq.with("flare", "Silicon Edit"), patches.map(p -> p.name));
        assertEquals("crafting", patches.get(1).category);

        Vars.balance.toggle(patches.first());
        loadMap();

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
    }

    @Test
    void hugeDownload() throws Exception{
        long[] sent = {0};
        var urls = Vars.balancePatchURLs.clone();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            exchange.sendResponseHeaders(200, 0);
            try(var out = exchange.getResponseBody()){
                byte[] buffer = new byte[1024 * 1024];
                buffer[0] = 'P';
                buffer[1] = 'K';
                //256 MB
                for(int i = 0; i < 256; i++){
                    out.write(buffer);
                    sent[0] += buffer.length;
                }
            }
        });
        server.start();

        try{
            Vars.balanceCacheFile.delete();
            for(int i = 0; i < urls.length; i++){
                Vars.balancePatchURLs[i] = "http://127.0.0.1:" + server.getAddress().getPort() + "/patches.zip";
            }

            var error = assertThrows(IOException.class, BalancePatchLoader::download);
            assertEquals("Balance patches can't be larger than 100 MB.", error.getMessage());
            assertTrue(sent[0] < 250L * 1024 * 1024, "Downloaded " + sent[0] + " bytes.");
            assertFalse(Vars.balanceCacheFile.exists());
        }finally{
            server.stop(0);
            System.arraycopy(urls, 0, Vars.balancePatchURLs, 0, urls.length);
        }
    }

    @Test
    void hugeFileInZip() throws Exception{
        try(var zip = new ZipOutputStream(Vars.balanceCacheFile.write())){
            zip.putNextEntry(new ZipEntry("huge.json"));
            byte[] buffer = new byte[1024 * 1024];
            for(int i = 0; i < 101; i++) zip.write(buffer);
        }
        assertTrue(Vars.balanceCacheFile.length() < 1024 * 1024);

        Vars.balance.load();
        Vars.balanceCacheFile.delete();

        assertEquals(0, Vars.balance.all().size);
    }

    @Test
    void serverFiles(){
        var flare = new BalancePatch("flare.json", "category: \"units\"\nunit.flare.health: 1000");
        var dagger = new BalancePatch("dagger.json", "unit.dagger.health: 1000");
        var modPatch = new BalancePatch("bingus/mace.json", "unit.mace.health: 1000");
        Vars.balance.set(Seq.with(flare, dagger));
        Vars.balance.add(modPatch);
        Vars.balance.toggle(modPatch);

        Fi folder = Vars.dataDirectory.child("balancetest");
        try{
            //different formatting, and no category
            folder.child("a.json").writeString("//comment\r\nunit.flare.health:   1000\r\n");
            folder.child("outdated.json").writeString("unit.dagger.health: 500");
            folder.child("broken.json").writeString("broken {");
            Vars.balance.enableFiles(folder.seq());

            assertTrue(Vars.balance.isEnabled(flare));
            assertFalse(Vars.balance.isEnabled(dagger));

            float health = UnitTypes.dagger.health;
            loadMap();
            assertNoWarnings();
            assertEquals(1000f, UnitTypes.flare.health);
            assertEquals(health, UnitTypes.dagger.health);

            //removed files get disabled, patches of mods stay enabled
            Vars.balance.enableFiles(new Seq<>());
            assertEquals(Seq.with(modPatch), Vars.balance.active());
        }finally{
            folder.deleteDirectory();
        }
    }

    @Test
    void javaMod(){
        var patch = new BalancePatch("bingus/flare.json", "unit.flare.health: 1000");
        Vars.balance.add(patch);
        assertEquals("bingus", patch.category);

        Vars.balance.toggle(patch);
        //refreshing the list should not remove it
        Vars.balance.set(new Seq<>());
        loadMap();

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
    }

    @Test
    void jsonMod(){
        float health = UnitTypes.flare.health, zenithHealth = UnitTypes.zenith.health;
        Fi folder = Vars.modDirectory.child("bingus");
        folder.child("mod.json").writeString("""
        name: bingus
        displayName: Bingus Mod
        minGameVersion: 154
        """);
        folder.child("patches").child("balance").child("air").child("flare.json").writeString("""
        name: Flare Buff
        unit.flare.health: 1000
        """);

        folder.child("patches").child("a.json").writeString("""
        priority: 1
        unit.zenith.health: 1000
        """);
        folder.child("patches").child("b.json").writeString("unit.zenith.health: 500");

        Vars.mods.load();
        Vars.mods.loadModPatches();
        assertEquals(1000f, UnitTypes.zenith.health);
        UnitTypes.zenith.health = zenithHealth;
        Vars.balance.load();
        Vars.mods.removeMod(Vars.mods.getMod("bingus"));
        assertEquals(health, UnitTypes.flare.health, "Balance patches must be enabled first.");

        var patch = Vars.balance.all().find(p -> p.id.equals("bingus/air/flare.json"));
        assertNotNull(patch, "The patch must be loaded from the patches/balance folder.");
        assertEquals("Flare Buff", patch.name);
        assertEquals("Bingus Mod", patch.category);

        Vars.balance.toggle(patch);
        loadMap();

        assertNoWarnings();
        assertEquals(1000f, UnitTypes.flare.health);
    }
}
