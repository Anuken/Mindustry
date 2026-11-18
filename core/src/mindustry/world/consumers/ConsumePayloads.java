package mindustry.world.consumers;

import arc.scene.ui.layout.*;
import arc.struct.*;
import mindustry.gen.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.meta.*;

public class ConsumePayloads extends Consume{
    public Seq<PayloadStack> payloads;

    public ConsumePayloads(Seq<PayloadStack> payloads){
        this.payloads = payloads;
    }

    @Override
    public float efficiency(Building build){
        float mult = multiplier.get(build);
        //prevent multithreading crash due to shared iterators
        for(int i = 0; i < payloads.size; i++){
            var stack = payloads.get(i);
            if(!build.getPayloads().contains(stack.item, Math.round(stack.amount * mult))){
                return 0f;
            }
        }
        return 1f;
    }

    @Override
    public void trigger(Building build){
        float mult = multiplier.get(build);
        for(int i = 0; i < payloads.size; i++){
            var stack = payloads.get(i);
            build.getPayloads().remove(stack.item, Math.round(stack.amount * mult));
        }
    }

    @Override
    public void display(Stats stats){

        for(int i = 0; i < payloads.size; i++){
            var stack = payloads.get(i);
            stats.add(Stat.input, t -> {
                t.add(StatValues.stack(stack));
                t.add(stack.item.localizedName).padLeft(4).padRight(4);
            });
        }
    }

    @Override
    public void build(Building build, Table table){
        var inv = build.getPayloads();

        table.table(c -> {
            for(int i = 0; i < payloads.size; i++){
                var stack = payloads.get(i);
                c.add(new ReqImage(StatValues.stack(stack.item, Math.round(stack.amount * multiplier.get(build))),
                () -> inv.contains(stack.item, Math.round(stack.amount * multiplier.get(build))))).padRight(8);
                if((i + 1) % 4 == 0) c.row();
            }
        }).left();
    }
}
