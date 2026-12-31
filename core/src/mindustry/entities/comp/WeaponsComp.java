package mindustry.entities.comp;

import arc.math.geom.*;
import arc.util.*;
import mindustry.annotations.Annotations.*;
import mindustry.entities.units.*;
import mindustry.gen.*;
import mindustry.type.*;

import static mindustry.Vars.*;

@Component
abstract class WeaponsComp implements Teamc, Posc, Rotc, Velc, Statusc{
    @Import float x, y;
    @Import boolean disarmed;
    @Import UnitType type;

    /** weapon mount array, never null */
    @SyncLocal WeaponMount[] mounts = {};
    @ReadOnly transient boolean isRotate;
    @NoSerialize float aimX, aimY;
    boolean isShooting;

    void setWeaponRotation(float rotation){
        for(WeaponMount mount : mounts){
            mount.rotation = rotation;
        }
    }

    void setupWeapons(UnitType def){
        mounts = new WeaponMount[def.weapons.size];
        for(int i = 0; i < mounts.length; i++){
            mounts[i] = def.weapons.get(i).mountType.get(def.weapons.get(i));
        }

        linkSwitched();
    }

    void controlWeapons(boolean rotateShoot){
        controlWeapons(rotateShoot, rotateShoot);
    }

    void controlWeapons(boolean rotate, boolean shoot){
        for(WeaponMount mount : mounts){
            if(mount.weapon.controllable){
                mount.rotate = rotate;
                mount.shoot = shoot;
            }
        }
        isRotate = rotate;
        isShooting = shoot;
    }

    void aim(Position pos){
        aim(pos.getX(), pos.getY());
    }

    /** Aim at something. This will make all mounts point at it. */
    void aim(float x, float y){
        aim(x, y, false);
    }

    /** Aim at something. This will make all mounts point at it. */
    void aim(float x, float y, boolean clearTarget){
        Tmp.v1.set(x, y).sub(this.x, this.y);
        if(Tmp.v1.len() < type.aimDst) Tmp.v1.setLength(type.aimDst);

        x = Tmp.v1.x + this.x;
        y = Tmp.v1.y + this.y;

        for(WeaponMount mount : mounts){
            if(mount.weapon.controllable){
                if(clearTarget) mount.target = null;
                mount.aimX = x;
                mount.aimY = y;
            }
        }

        aimX = x;
        aimY = y;
    }

    boolean canShoot(){
        return !disarmed;
    }

    @Override
    public void remove(){
        for(WeaponMount mount : mounts){
            if(mount.weapon.continuous && mount.bullet != null && mount.bullet.owner == self()){
                mount.bullet.time = mount.bullet.lifetime - 10f;
                mount.bullet = null;
            }

            if(mount.sound != null){
                mount.sound.stop();
            }
        }
    }

    /** Update shooting, rotation and weapon switching for this unit. */
    @Override
    public void update(){
        Unit unit = self();

        for(WeaponMount mount : mounts){
            if(mount.firstLinked == mount) updateSwitching(unit, mount);
        }
        for(WeaponMount mount : mounts){
            if(mount.enabled()){
                mount.weapon.update(unit, mount);
            }else{
                disable(unit, mount);
            }
        }
    }

    private void linkSwitched(){
        for(WeaponMount first : mounts){
            if(first.firstLinked != null || first.weapon.flipSprite || !canSwitch(first.weapon.switchIndex)) continue;

            WeaponMount last = first.firstLinked = first;
            for(WeaponMount mount : mounts){
                if(mount != first && mount.weapon.switchIndex == first.weapon.switchIndex){
                    mount.firstLinked = first;
                    last.nextLinked = mount;
                    last = mount;
                }
            }

            select(first, first, 1f);
        }
    }

    private boolean canSwitch(int group){
        if(group < 0) return false;

        int count = 0;
        for(WeaponMount mount : mounts){
            if(!mount.weapon.flipSprite && mount.weapon.switchIndex == group) count++;
        }
        return count >= 2;
    }

    private void updateSwitching(Unit unit, WeaponMount first){
        WeaponMount current = selectedMount(first);
        if(current == null){ //only possible from a partial sync
            select(first, first, 1f);
            return;
        }

        if(current.switchRetryTimer > 0f) current.switchRetryTimer -= Time.delta;
        if(current.switchProgress < 1f){
            float delay = current.weapon.switchDelay / (current.weapon.scaledSwitchDelay ? unit.rotateSpeedMultiplier : 1f);
            float progress = delay <= 0f ? 1f : current.switchProgress + Time.delta / delay;
            if(progress >= 1f){
                current.switchRetryTimer = current.weapon.switchRetryDelay;
            }
            select(first, current, progress > 0.9999f ? 1f : progress);
            return;
        }

        //remote clients follow synced state
        if(net.client() && !isLocal() || current.switchRetryTimer > 0f) return;

        float dst = targetDistance(unit, first);
        if(dst < 0f) return;

        WeaponMount best = bestWeapon(first, dst);
        if(best == null || best == current) return;

        for(WeaponMount mount = first; mount != null; mount = mount.nextLinked){
            mount.shoot = false;
            disable(unit, mount);
        }
        float bestDelay = best.weapon.switchDelay / (best.weapon.scaledSwitchDelay ? unit.rotateSpeedMultiplier : 1f);
        select(first, best, bestDelay <= 0f ? 1f : 0f);
        if(bestDelay <= 0f) best.switchRetryTimer = best.weapon.switchRetryDelay;
    }

    /** Selects a weapon and its mirror in a switch group. Progress <1 means still switching. */
    private void select(WeaponMount first, WeaponMount chosen, float progress){
        int other = chosen.weapon.otherSide;
        WeaponMount mirror = other >= 0 && other < mounts.length ? mounts[other] : null;

        //match rotation/recoil/etc with old
        WeaponMount prevFirst = selectedMount(first);
        if(prevFirst != null && prevFirst != chosen){
            int prevOther = prevFirst.weapon.otherSide;
            WeaponMount prevMirror = prevOther >= 0 && prevOther < mounts.length ? mounts[prevOther] : null;

            chosen.rotation = prevFirst.rotation;
            chosen.recoil = prevFirst.recoil;
            if(mirror != null){
                WeaponMount source = prevMirror != null ? prevMirror : prevFirst;
                mirror.rotation = source.rotation;
                mirror.recoil = source.recoil;
            }
        }

        for(WeaponMount mount = first; mount != null; mount = mount.nextLinked){
            mount.active = mount == chosen || mount == mirror;
            mount.switchProgress = progress >= 1f && !mount.active ? 0f : progress;
        }
    }

    private static WeaponMount selectedMount(WeaponMount first){
        for(WeaponMount mount = first; mount != null; mount = mount.nextLinked){
            if(mount.active && !mount.weapon.flipSprite) return mount;
        }
        return null;
    }

    /** @return Distance used to choose a weapon: the weapon target, the nearest target, or player aim. -1 if none. */
    private static float targetDistance(Unit unit, WeaponMount first){
        float nearest = -1f, aim = -1f;

        for(WeaponMount mount = first; mount != null; mount = mount.nextLinked){
            if(mount.target != null){
                float dst = unit.dst(mount.target);
                if(mount.enabled()) return dst;
                if(nearest < 0f || dst < nearest) nearest = dst;
            }
            if(unit.isPlayer() && aim < 0f && mount.weapon.controllable) aim = unit.dst(mount.aimX, mount.aimY);
        }

        return nearest >= 0f ? nearest : aim;
    }

    /** Handles maxSwitchRange, maxSwitchRange checks. */
    private static WeaponMount bestWeapon(WeaponMount first, float dst){
        WeaponMount best = null;
        float bestMin = 0f, bestMax = 0f;

        for(WeaponMount mount = first; mount != null; mount = mount.nextLinked){
            Weapon weapon = mount.weapon;
            float min = Math.max(weapon.minSwitchRange, 0f);
            float max = weapon.maxSwitchRange > 0f ? weapon.maxSwitchRange : Float.POSITIVE_INFINITY;
            if(weapon.flipSprite || dst < min || dst > max) continue;

            if(best == null || min > bestMin || (min == bestMin && max < bestMax)){
                best = mount;
                bestMin = min;
                bestMax = max;
            }
        }

        return best;
    }

    /** Disables the mount and whatever bullets it had. */
    private static void disable(Unit unit, WeaponMount mount){
        mount.charging = false;
        mount.charge = mount.warmup = 0f;
        if(mount.bullet != null && mount.bullet.owner == unit) mount.bullet = null;
        if(mount.sound != null) mount.sound.stop();
    }
}
