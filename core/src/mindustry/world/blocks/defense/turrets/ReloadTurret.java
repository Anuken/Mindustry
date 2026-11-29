package mindustry.world.blocks.defense.turrets;

import arc.math.*;
import arc.util.*;
import mindustry.world.consumers.*;
import mindustry.world.meta.*;

import static mindustry.Vars.*;

public class ReloadTurret extends BaseTurret{
    public float reload = 10f;

    public ReloadTurret(String name){
        super(name);
    }

    @Override
    public void setStats(){
        super.setStats();

        if(coolant != null){
            stats.replace(Stat.booster, StatValues.boosters(reload, coolant.amount, coolantMultiplier, true, coolant::consumes));
        }
    }

    public class ReloadTurretBuild extends BaseTurretBuild{
        public float reloadCounter;

        protected void updateCooling(){
            if(coolant != null && coolant.efficiency(this) > 0 && efficiency > 0){
                coolant.update(this);
                reloadCounter += reloadMultiplier() * Time.delta;

                if(Mathf.chance(0.06 * coolant.amount * coolant.efficiency(this))){
                    coolEffect.at(x + Mathf.range(size * tilesize / 2f), y + Mathf.range(size * tilesize / 2f));
                }
            }
        }

        protected float reloadMultiplier(){
            if(efficiency <= 0) return 0;

            float amount = 1f;
            if(coolant != null && coolant.efficiency(this) > 0){
                amount = (coolant instanceof ConsumeLiquidFilter filter ?
                    filter.getConsumed(this).heatCapacity : (coolant.consumes(liquids.current()) ? liquids.current().heatCapacity : 0.4f))
                    * coolant.amount * coolant.efficiency(this) * coolantMultiplier;
            }
            return amount * ammoReloadMultiplier() * efficiency * timeScale;
        }

        protected float ammoReloadMultiplier(){
            return 1f;
        }

        protected float baseReloadSpeed(){
            return efficiency;
        }
    }
}
