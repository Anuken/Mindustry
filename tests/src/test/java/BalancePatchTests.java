import arc.struct.*;
import arc.util.*;
import mindustry.*;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.io.*;
import mindustry.mod.balance.*;
import mindustry.mod.data.*;
import mindustry.net.*;
import org.junit.jupiter.api.*;

import java.io.*;

import static org.junit.jupiter.api.Assertions.*;

public class BalancePatchTests{
    float health;

    @BeforeAll
    static void init(){
        ApplicationTests.launchApplication(false);
    }

    @BeforeEach
    void resetBefore(){
        Vars.logic.reset();
        Vars.balance.set(new Seq<>(), true);
        health = UnitTypes.flare.health;
    }

    @AfterEach
    void resetAfter(){
        Vars.net = new Net(null);
        Vars.balance.set(new Seq<>(), true);
        Vars.logic.reset();
        assertEquals(health, UnitTypes.flare.health, "Patches must be reverted.");
    }

    static BalancePatch patch(String name, float priority, String data){
        BalancePatch patch = new BalancePatch();
        patch.id = "patches/" + name + ".json";
        patch.name = name;
        patch.priority = priority;
        patch.hash = "";
        patch.file = ApplicationTests.testDataFolder.child("balance-test").child(name + ".json");
        patch.file.writeString(data);
        return patch;
    }

    static void enable(BalancePatch... patches){
        Vars.balance.set(Seq.with(patches), true);
        for(var patch : patches) Vars.balance.toggle(patch);
    }

    static Seq<DataAsset> map(String... patches){
        return Seq.with(patches).map(PatchAsset::new);
    }

    @Test
    void appliedWithoutMapAssets(){
        enable(patch("a", 0, "unit.flare.health: 11"));
        Vars.state.data.load(new Seq<>());
        assertEquals(11, UnitTypes.flare.health);

        Vars.logic.reset();
        assertEquals(health, UnitTypes.flare.health);
    }

    @Test
    void disabledPatchesDoNothing(){
        Vars.balance.set(Seq.with(patch("a", 0, "unit.flare.health: 11")), true);
        Vars.state.data.load(new Seq<>());
        assertEquals(health, UnitTypes.flare.health);
    }

    @Test
    void mapPatchesOverrideBalancePatches(){
        float speed = UnitTypes.flare.speed;
        enable(patch("a", 100, "unit.flare: {health: 11, speed: 9}"));
        Vars.state.data.load(map("unit.flare.health: 22"));
        assertEquals(22, UnitTypes.flare.health);
        assertEquals(9, UnitTypes.flare.speed);

        //the editor calls this when patches change
        Vars.state.data.reloadPatches(Vars.state.data.getPatches());
        assertEquals(22, UnitTypes.flare.health);
        assertEquals(1, Vars.state.data.getPatches().size);

        Vars.logic.reset();
        assertEquals(speed, UnitTypes.flare.speed);
    }

    @Test
    void conflictOrder(){
        enable(patch("Modify silicon", 8.3f, "unit.flare.health: 3"), patch("Apply Misc Patches", 2f, "unit.flare.health: 2"), patch("Edit silicon", 2f, "unit.flare.health: 1"));
        assertEquals("Edit silicon, Apply Misc Patches, Modify silicon", Vars.balance.active().toString(", ", p -> p.name));
        Vars.state.data.load(new Seq<>());
        assertEquals(3, UnitTypes.flare.health);

        Vars.balance.toggle(Vars.balance.all().find(p -> p.name.equals("Modify silicon")));
        Vars.state.data.load(new Seq<>());
        assertEquals(2, UnitTypes.flare.health);
    }

    @Test
    void metadataIsNotPatched(){
        enable(patch("a", 0, "name: Test\nauthor: me\ndescription: text\ncategory: air\npriority: 2\nunit.flare.health: 11"));
        Vars.state.data.load(new Seq<>());
        assertEquals(new Seq<>(), Vars.state.data.getAllPatches().first().warnings);
        assertEquals(11, UnitTypes.flare.health);
    }

    @Test
    void onlySentToClientsAndNotSaved() throws Exception{
        enable(patch("a", 0, "unit.flare.health: 11"));
        Vars.state.data.load(map("unit.dagger.health: 22"));
        assertEquals(1, Vars.state.data.getAllAssets().size);

        var writer = SaveIO.getSaveWriter();
        var saved = new ByteArrayOutputStream();
        writer.writeDataPatches(new DataOutputStream(saved), true);
        var sent = new ByteArrayOutputStream();
        writer.writeDataPatches(new DataOutputStream(sent), false, Vars.state.data.getNetworkAssets());

        //a client with its own selection must end up with exactly what the server sent
        Vars.logic.reset();
        enable(patch("b", 0, "unit.flare.speed: 50"));
        float speed = UnitTypes.flare.speed;
        Reflect.set(Net.class, Vars.net, "active", true);
        assertTrue(Vars.net.client());
        writer.readDataPatches(new DataInputStream(new ByteArrayInputStream(sent.toByteArray())), new SaveReadState(Vars.world.context));
        assertEquals(11, UnitTypes.flare.health);
        assertEquals(22, UnitTypes.dagger.health);
        assertEquals(speed, UnitTypes.flare.speed);
        assertEquals("balance/patches/a.json", Vars.state.data.getPatches().first().path);

        //the save only has the patch of the map
        Vars.net = new Net(null);
        Vars.logic.reset();
        Vars.balance.disableAll();
        writer.readDataPatches(new DataInputStream(new ByteArrayInputStream(saved.toByteArray())), new SaveReadState(Vars.world.context));
        assertEquals(health, UnitTypes.flare.health);
        assertEquals(22, UnitTypes.dagger.health);
    }

    @Test
    void incompleteDownloadKeepsOldPatches(){
        var a = patch("a", 0, "unit.flare.health: 11");
        var b = patch("b", 0, "unit.flare.health: 12");
        enable(a, b);
        Vars.balance.set(Seq.with(b), false);
        assertEquals(2, Vars.balance.active().size);
        Vars.balance.set(Seq.with(b), true);
        assertEquals(1, Vars.balance.active().size);
    }
}
