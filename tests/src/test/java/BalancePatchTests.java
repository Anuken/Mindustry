import arc.files.*;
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

        enable("unit.flare.health: 100");
        Vars.balance.disableAll();
        loadMap();

        assertEquals(health, UnitTypes.flare.health);
    }

    @Test
    void priority(){
        enable("""
        priority: 2
        unit.flare: {
            health: 100
            speed: 5
        }
        """,
        """
        priority: 1
        unit.flare: {
            health: 50
            armor: 3
        }
        """);
        loadMap();

        assertNoWarnings();
        assertEquals(100f, UnitTypes.flare.health);
        assertEquals(5f, UnitTypes.flare.speed);
        assertEquals(3f, UnitTypes.flare.armor);
    }

    @Test
    void mapPatchMetadata(){
        loadMap("""
        name: Flare Buff
        author: Someone
        description: Makes flares stronger.
        category: units
        priority: 2
        unit.flare.health: 100
        """);

        assertNoWarnings();
        assertEquals(100f, UnitTypes.flare.health);
        assertEquals("Flare Buff", Vars.state.data.getPatches().first().name);
    }

    @Test
    void mapPatchesOverride(){
        enable("""
        priority: 100
        unit.flare: {
            health: 100
            speed: 5
        }
        """);
        loadMap("unit.flare.health: 200");

        assertNoWarnings();
        assertEquals(200f, UnitTypes.flare.health);
        assertEquals(5f, UnitTypes.flare.speed);
    }

    @Test
    void saveLoad(){
        float health = UnitTypes.flare.health;
        Fi file = Vars.saveDirectory.child("balance.msav");

        enable("unit.flare.health: 100");
        Vars.world.loadMap(Vars.maps.loadInternalMap("serpulo/groundZero"));
        assertEquals(100f, UnitTypes.flare.health);

        SaveIO.save(file);
        Vars.logic.reset();
        SaveIO.load(file);
        assertEquals(100f, UnitTypes.flare.health);

        Vars.logic.reset();
        Vars.balance.disableAll();
        SaveIO.load(file);
        assertEquals(health, UnitTypes.flare.health, "Balance patches must not be saved.");
    }

    @Test
    void multiplayer() throws Exception{
        float speed = UnitTypes.flare.speed;

        enable("unit.flare.health: 100");
        loadMap("unit.dagger.health: 200");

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

            assertEquals(100f, UnitTypes.flare.health);
            assertEquals(200f, UnitTypes.dagger.health);
            assertEquals(speed, UnitTypes.flare.speed, "Clients must only use the patches of the server.");
        }finally{
            Vars.net = prev;
        }
    }

    @Test
    void editor(){
        float health = UnitTypes.flare.health;

        enable("unit.flare.health: 100");
        Vars.editor = new MapEditor();

        try{
            Vars.editor.load(() -> loadMap("unit.dagger.health: 200"));

            assertEquals(health, UnitTypes.flare.health);
            assertEquals(200f, UnitTypes.dagger.health);
        }finally{
            Vars.editor = null;
        }
    }

    //old maps have their own block IDs, those should not be used after leaving the map
    @Test
    void oldMaps(){
        enable("unit.flare.health: 100");

        for(String map : new String[]{"default/fork", "serpulo/frozenForest"}){
            Vars.world.loadMap(Vars.maps.loadInternalMap(map));
            assertNoWarnings();
            assertEquals(100f, UnitTypes.flare.health);

            Vars.logic.reset();
            for(var block : Vars.content.blocks()){
                assertSame(block, Vars.content.block(block.id), map);
            }
        }
    }

    @Test
    void cachedZip() throws Exception{
        try(var zip = new ZipOutputStream(Vars.balanceCacheFile.write())){
            zip.putNextEntry(new ZipEntry("patches/flare.json"));
            zip.write("unit.flare.health: 100".getBytes());
            zip.putNextEntry(new ZipEntry("patches/silicon/edit.json"));
            zip.write("name: Silicon Edit".getBytes());
            zip.putNextEntry(new ZipEntry("patches/broken.json"));
            zip.write("broken {".getBytes());
        }

        Vars.balance.load();
        Vars.balanceCacheFile.delete();

        var patches = Vars.balance.all();
        assertEquals(Seq.with("flare", "Silicon Edit"), patches.map(p -> p.name));
        assertEquals("silicon", patches.get(1).category);

        Vars.balance.toggle(patches.first());
        loadMap();

        assertNoWarnings();
        assertEquals(100f, UnitTypes.flare.health);
    }

    @Test
    void javaMod(){
        var patch = new BalancePatch("bingus/flare.json", "unit.flare.health: 100");
        Vars.balance.add(patch);
        assertEquals("bingus", patch.category);

        Vars.balance.toggle(patch);
        //refreshing the list should not remove it
        Vars.balance.set(new Seq<>());
        loadMap();

        assertNoWarnings();
        assertEquals(100f, UnitTypes.flare.health);
    }

    @Test
    void jsonMod(){
        Fi folder = Vars.modDirectory.child("bingus");
        folder.child("mod.json").writeString("""
        name: bingus
        displayName: Bingus Mod
        minGameVersion: 154
        """);
        folder.child("balance").child("flare.json").writeString("""
        name: Flare Buff
        unit.flare.health: 100
        """);

        Vars.mods.load();
        Vars.balance.load();
        Vars.mods.removeMod(Vars.mods.getMod("bingus"));

        var patch = Vars.balance.all().find(p -> p.id.equals("bingus/flare.json"));
        assertNotNull(patch, "The patch must be loaded from the balance folder.");
        assertEquals("Flare Buff", patch.name);
        assertEquals("Bingus Mod", patch.category);

        Vars.balance.toggle(patch);
        loadMap();

        assertNoWarnings();
        assertEquals(100f, UnitTypes.flare.health);
    }
}
