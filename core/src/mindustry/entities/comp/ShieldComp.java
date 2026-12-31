package mindustry.entities.comp;

import arc.util.*;
import mindustry.*;
import mindustry.annotations.Annotations.*;
import mindustry.content.*;
import mindustry.entities.*;
import mindustry.game.*;
import mindustry.gen.*;
import mindustry.type.*;

@Component
abstract class ShieldComp implements Healthc, Posc{
    @Import float health, hitTime, x, y, healthMultiplier, armorOverride, armorMultiplier, lastDamageTime;
    @Import boolean dead;
    @Import Team team;
    @Import UnitType type;

    /** Absorbs health damage. */
    float shield;
    /** Subtracts an amount from damage. No need to save. */
    transient float armor;
    /** Shield opacity. */
    transient float shieldAlpha = 0f;

    @Replace
    @Override
    public void damage(float amount){
        //apply armor and scaling effects
        rawDamage(applyArmor(amount));
    }

    /** Damage for the given side; top, right, bottom, left. */
    public void damage(float amount, int side){
        rawDamage(applyArmor(amount, 1f, side));
    }

    @Replace
    @Override
    public void damagePierce(float amount, boolean withEffect){
        float pre = hitTime;

        rawDamage(amount / healthMultiplier / Vars.state.rules.unitHealth(team));

        if(!withEffect){
            hitTime = pre;
        }
    }

    @Replace
    @Override
    public void damageArmorMult(float amount, float armorMult, boolean withEffect){
        float pre = hitTime;

        rawDamage(applyArmor(amount, armorMult));
        if(!withEffect){
            hitTime = pre;
        }
    }

    /** Damage for the given side; top, right, bottom, left. */
    public void damageArmorMult(float amount, float armorMult, int side){
        rawDamage(applyArmor(amount, armorMult, side));
    }

    protected float applyArmor(float amount){
        return applyArmor(amount, 1f);
    }

    protected float applyArmor(float amount, float armorMult){
        return applyArmor(amount, armorMult, -1);
    }

    protected float applyArmor(float amount, float armorMult, int side){
        return Damage.applyArmor(amount, ((armorOverride >= 0f ? armorOverride : armor) + (type.sideArmor != null && side >= 0 && side < type.sideArmor.length ? type.sideArmor[side] : 0f))
            * armorMultiplier * armorMult) / healthMultiplier / Vars.state.rules.unitHealth(team);
    }

    protected void rawDamage(float amount){
        boolean hadShields = shield > 0.0001f;
        lastDamageTime = Vars.state.time;

        if(Float.isNaN(health)) health = 0f;

        if(hadShields){
            shieldAlpha = 1f;
        }

        float shieldDamage = Math.min(Math.max(shield, 0), amount);
        shield -= shieldDamage;
        hitTime = 1f;
        amount -= shieldDamage;

        if(amount > 0 && type.killable){
            health -= amount;
            if(health <= 0 && !dead){
                kill();
            }

            if(hadShields && shield <= 0.0001f){
                Fx.unitShieldBreak.at(x, y, 0, type.shieldColor(self()), this);
            }
        }
    }

    @Override
    public void update(){
        shieldAlpha -= Time.delta / 15f;
        if(shieldAlpha < 0) shieldAlpha = 0f;
    }
}
