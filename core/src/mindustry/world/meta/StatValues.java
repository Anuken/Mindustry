package mindustry.world.meta;

import arc.*;
import arc.func.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.scene.*;
import arc.scene.event.*;
import arc.scene.ui.*;
import arc.scene.ui.Tooltip.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.core.*;
import mindustry.entities.*;
import mindustry.entities.Units.*;
import mindustry.entities.abilities.*;
import mindustry.entities.bullet.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.maps.*;
import mindustry.type.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.blocks.defense.turrets.*;
import mindustry.world.blocks.environment.*;

import static mindustry.Vars.*;

/** Utilities for displaying certain stats in a table. */
public class StatValues{

    public static StatValue string(String value, Object... args){
        String result = Strings.format(value, args);
        return table -> table.add(result);
    }

    public static StatValue bool(boolean value){
        return table -> table.add(!value ? "@no" : "@yes");
    }

    public static String fixValue(float value){
        return Strings.autoFixed(value, 3);
    }

    public static StatValue squared(float value, StatUnit unit){
        return table -> {
            String fixed = fixValue(value);
            table.add(fixed + "x" + fixed);
            table.add((unit.space ? " " : "") + unit.localized());
        };
    }

    public static StatValue number(float value, StatUnit unit, boolean merge){
        return table -> {
            String l1 = (unit.icon == null ? "" : unit.icon + " ") + fixValue(value), l2 = (unit.space ? " " : "") + unit.localized();

            if(merge){
                table.add(l1 + l2).left();
            }else{
                table.add(l1).left();
                table.add(l2).left();
            }
        };
    }

    public static StatValue number(float value, StatUnit unit){
        return number(value, unit, false);
    }

    public static StatValue multiplierModifier(float value, StatUnit unit, boolean merge){
        return table -> {
            String l1 = (unit.icon == null ? "" : unit.icon + " ") + Strings.multStat(value), l2 = (unit.space ? " " : "") + unit.localized();

            if(merge){
                table.add(l1 + l2).left();
            }else{
                table.add(l1).left();
                table.add(l2).left();
            }
        };
    }

    public static StatValue multiplierModifier(float value, StatUnit unit){
        return multiplierModifier(value, unit, true);
    }

    public static StatValue multiplierModifier(float value){
        return multiplierModifier(value, StatUnit.multiplier);
    }

    public static StatValue percentModifier(float value, StatUnit unit, boolean merge){
        return table -> {
            String l1 = (unit.icon == null ? "" : unit.icon + " ") + Strings.ammoStat((value - 1) * 100), l2 = (unit.space ? " " : "") + unit.localized();

            if(merge){
                table.add(l1 + l2).left();
            }else{
                table.add(l1).left();
                table.add(l2).left();
            }
        };
    }

    public static StatValue percentModifier(float value, StatUnit unit){
        return percentModifier(value, unit, true);
    }

    public static StatValue percentModifier(float value){
        return percentModifier(value, StatUnit.percent);
    }

    public static StatValue liquid(Liquid liquid, float amount, boolean perSecond){
        return table -> table.add(displayLiquid(liquid, amount, perSecond)).left();
    }

    public static StatValue liquids(Boolf<Liquid> filter, float amount, boolean perSecond){
        return table -> {
            Seq<Liquid> list = content.liquids().select(i -> filter.get(i) && i.unlockedNow() && !i.isHidden());

            for(int i = 0; i < list.size; i++){
                table.add(displayLiquid(list.get(i), amount, perSecond)).padRight(5);

                if(i != list.size - 1){
                    table.add("/");
                }
            }
        };
    }

    public static StatValue liquids(float timePeriod, LiquidStack... stacks){
        return liquids(timePeriod, true, stacks);
    }

    public static StatValue liquids(float timePeriod, boolean perSecond, LiquidStack... stacks){
        return table -> {
            for(var stack : stacks){
                table.add(displayLiquid(stack.liquid, stack.amount * (60f / timePeriod), perSecond)).padRight(5);
            }
        };
    }

    public static StatValue items(ItemStack... stacks){
        return items(true, stacks);
    }

    public static StatValue items(boolean displayName, ItemStack... stacks){
        return table -> {
            for(ItemStack stack : stacks){
                table.add(displayItem(stack.item, stack.amount, displayName)).padRight(5);
            }
        };
    }

    public static StatValue items(float timePeriod, ItemStack... stacks){
        return table -> {
            for(ItemStack stack : stacks){
                table.add(displayItem(stack.item, stack.amount, timePeriod, true)).padRight(5);
            }
        };
    }

    public static StatValue items(Boolf<Item> filter){
        return items(-1, filter);
    }

    public static StatValue items(float timePeriod, Boolf<Item> filter){
        return table -> {
            Seq<Item> list = content.items().select(i -> filter.get(i) && i.unlockedNow() && !i.isHidden());

            for(int i = 0; i < list.size; i++){
                Item item = list.get(i);

                table.add(timePeriod <= 0 ? displayItem(item) : displayItem(item, 1, timePeriod, true)).padRight(5);

                if(i != list.size - 1){
                    table.add("/");
                }
            }
        };
    }

    public static String unitSort(Sortf value){
        String name = null;
        for(var field : UnitSorts.class.getFields()){  //should probably be cached
            try{
                if(field.get(null) == value){
                    name = field.getName().toLowerCase();
                    break;
                }
            }catch(Exception ignored){
            }
        }
        return name != null ? Core.bundle.get("sort." + name) : "unknown";
    }

    public static Table displayLiquid(Liquid liquid, float amount, boolean perSecond){
        Table t = new Table();

        t.add(new Stack(){{
            add(new Image(liquid.uiIcon).setScaling(Scaling.fit));

            if(amount != 0){
                Table t = new Table().left().bottom();
                t.add(Strings.autoFixed(amount, 3)).style(Styles.outlineLabel);
                add(t);
            }
        }}).size(iconMed).padRight(3  + (amount != 0 ? (Strings.autoFixed(amount, 3).length() - 1) * 10 : 0)).with(s -> withTooltip(s, liquid, false));

        if(perSecond && amount != 0){
            t.add(StatUnit.perSecond.localized()).padLeft(2).padRight(5).color(Color.lightGray).style(Styles.outlineLabel);
        }

        t.add(liquid.localizedName);

        return t;
    }

    public static <T extends Element> T withTooltip(T element, UnlockableContent content, boolean tooltip){
        if(content != null){
            if(!mobile){
                if(tooltip){
                    element.addListener(Tooltips.getInstance().create(content.localizedName, mobile));
                }
                element.addListener(new HandCursorListener(() -> !content.isHidden(), true));
            }
            element.clicked(() -> {
                if(!content.isHidden()){
                    ui.content.show(content);
                }
            });
        }
        return element;
    }

    public static <T extends Element> T withTooltip(T element, UnlockableContent content){
        return withTooltip(element, content, false);
    }

    /** Displays the chance for status effects */
    public static String statusText(StatusEffect status, float duration, float chance){
        return (chance < 1f ? Core.bundle.format("stat.chance", Strings.autoFixed(chance * 100f, 4)) : "") +
        (status.hasEmoji() ? status.emoji() + " " : "") +
        "[stat]" + status.localizedName +
        (status.reactive ? "" :
        "[lightgray] ~ [stat]" + Strings.autoFixed(duration / 60f, 1) +
        "[lightgray] " + Core.bundle.get("unit.seconds"));
    }
    public static String statusText(StatusEffect status, float duration){
        return statusText(status, duration, 1f);
    }

    /** Displays an item with a specified amount. */
    private static Stack stack(TextureRegion region, int amount, @Nullable UnlockableContent content, boolean tooltip){
        return stack(region, (float)amount, content, tooltip);
    }

    /** Displays an item with a specified amount. */
    private static Stack stack(TextureRegion region, float amount, @Nullable UnlockableContent content, boolean tooltip){
        Stack stack = new Stack();

        stack.add(new Table(o -> {
            o.left();
            o.add(new Image(region)).size(32f).scaling(Scaling.fit);
        }));

        if(amount != 0){
            stack.add(new Table(t -> {
                t.left().bottom();
                t.add(amount >= 1000 || Mathf.equal(amount, (int)amount) ? UI.formatAmount((int)amount) : amount + "").name("stack amount").style(Styles.outlineLabel);
                t.pack();
            }));
        }

        withTooltip(stack, content, tooltip);

        return stack;
    }

    /** Displays an item with a specified amount. */
    private static Stack stack(TextureRegion region, int amount, @Nullable UnlockableContent content){
        return stack(region, amount, content, true);
    }

    public static Stack stack(ItemStack stack){
        return stack(stack.item.uiIcon, stack.amount, stack.item);
    }

    public static Stack stack(UnlockableContent item, int amount){
        return stack(item.uiIcon, amount, item);
    }

    public static Stack stack(UnlockableContent item, int amount, boolean tooltip){
        return stack(item.uiIcon, amount, item, tooltip);
    }

    public static Stack stack(UnlockableContent item, float amount, boolean tooltip){
        return stack(item.uiIcon, amount, item, tooltip);
    }

    public static Stack stack(Item item){
        return stack(item.uiIcon, 0, item);
    }

    public static Stack stack(PayloadStack stack){
        return stack(stack.item.uiIcon, stack.amount, stack.item);
    }

    public static Table displayItem(Item item){
        return displayItem(item, 0);
    }

    public static Table displayItem(Item item, int amount, boolean showName){
        Table t = new Table();
        t.add(stack(item, amount, !showName));
        if(showName) t.add(item.localizedName).padLeft(4 + amount > 99 ? 4 : 0);
        return t;
    }

    public static Table displayItem(Item item, int amount){
        return displayItem(item, amount, true);
    }

    /** Displays the item with a "/sec" qualifier based on the time period, in ticks. */
    public static Table displayItem(Item item, int amount, float timePeriod, boolean showName){
        Table t = new Table();
        t.add(stack(item, amount, !showName));
        t.add((showName ? item.localizedName + "\n" : "") + "[lightgray]" + Strings.autoFixed(amount / (timePeriod / 60f), 3) + StatUnit.perSecond.localized()).padLeft(2).padRight(5).style(Styles.outlineLabel);
        return t;
    }

    public static Table displayItem(Item item, float amount, float timePeriod, boolean showName){
        Table t = new Table();
        t.add(stack(item, amount, !showName));
        t.add((showName ? item.localizedName + "\n" : "") + "[lightgray]" + Strings.autoFixed(amount / (timePeriod / 60f), 3) + StatUnit.perSecond.localized()).padLeft(8).padRight(5).style(Styles.outlineLabel);
        return t;
    }

    /** Displays the item with a "/sec" qualifier based on the time period, in ticks. */
    public static Table displayItemPercent(Item item, int percent, boolean showName){
        Table t = new Table();
        t.add(stack(item, 0, !showName));
        t.add((showName ? item.localizedName + "\n" : "") + "[lightgray]" +  percent + "%").padLeft(2).padRight(5).style(Styles.outlineLabel);
        return t;
    }

    public static StatValue content(UnlockableContent content){
        return table -> {
            table.add(new Image(content.uiIcon)).size(iconSmall).padRight(3);
            table.add(content.localizedName).padRight(3);
        };
    }

    public static StatValue blockEfficiency(Block floor, float multiplier, boolean startZero){
        return table -> table.stack(
            new Image(floor.uiIcon).setScaling(Scaling.fit),
            new Table(t -> t.top().right().add((multiplier < 0 ? "[scarlet]" : startZero ? "[accent]" : "[accent]+") + (int)((multiplier) * 100) + "%").style(Styles.outlineLabel))
        ).maxSize(64f);
    }

    public static StatValue blocks(Attribute attr, boolean floating, float scale, boolean startZero){
        return blocks(attr, floating, scale, startZero, true);
    }

    public static StatValue blocks(Attribute attr, boolean floating, float scale1, float scale2, @Nullable Seq<ItemStack> outputs, float timePeriod, boolean startZero){
        return blocks(attr, floating, scale1, scale2, outputs, timePeriod, startZero, true);
    }

    public static StatValue blocks(Attribute attr, boolean floating, float scale, boolean startZero, boolean checkFloors){
        return table -> table.table(c -> {
            Runnable[] rebuild = {null};
            Map[] lastMap = {null};

            rebuild[0] = () -> {
                c.clearChildren();
                c.left();

                if(state.isGame()){
                    var blocks = content.blocks()
                    .select(block -> (!checkFloors || block instanceof Floor) && state.indexer.isBlockPresent(block) && block.attributes.get(attr) != 0 && !((block instanceof Floor f && f.isDeep()) && !floating))
                    .with(s -> s.sort(f -> f.attributes.get(attr)));

                    if(blocks.any()){
                        int i = 0;
                        for(var block : blocks){

                            blockEfficiency(block, block.attributes.get(attr) * scale, startZero).display(c);
                            if(++i % 5 == 0){
                                c.row();
                            }
                        }
                    }else{
                        c.add("@none.inmap");
                    }
                }else{
                    c.add("@stat.showinmap");
                }
            };

            rebuild[0].run();

            //rebuild when map changes.
            c.update(() -> {
                Map current = state.isGame() ? state.map : null;

                if(current != lastMap[0]){
                    rebuild[0].run();
                    lastMap[0] = current;
                }
            });
        });
    }

    public static StatValue blocks(Attribute attr, boolean floating, float scaleEff, float scaleAmount, @Nullable Seq<ItemStack> outputs, float timePeriod, boolean startZero, boolean checkFloors){
        return table -> {
            if(table.getCells().size > 0) table.getCells().peek().growX();
            table.row();

            table.table(c -> {
                Runnable[] rebuild = {null};
                Map[] lastMap = {null};

                rebuild[0] = () -> {
                    c.clearChildren();
                    c.left();

                    if(state.isGame()){
                        var blocks = content.blocks()
                        .select(block -> (!checkFloors || block instanceof Floor) && state.indexer.isBlockPresent(block) && block.attributes.get(attr) != 0 && !((block instanceof Floor f && f.isDeep()) && !floating))
                        .with(s -> s.sort(f -> f.attributes.get(attr)));

                        if(blocks.any()){
                            for(var block : blocks){
                                c.table(Styles.grayPanel, b -> {
                                    float efficiency = 1f + block.attributes.get(attr) * scaleEff;

                                    b.image(block.uiIcon).size(40f).pad(10f).left().scaling(Scaling.fit);
                                    b.table(center -> {
                                        center.left();

                                        if(outputs != null && outputs.any()){
                                            for(ItemStack output : outputs){
                                                float scaled = output.amount * (1f + block.attributes.get(attr) * scaleAmount);

                                                center.table(it -> {
                                                it.left();
                                                it.add(displayItem(output.item, scaled, timePeriod / efficiency , true)).left().padLeft(6f);
                                                }).padRight(8f);
                                            }
                                        }else{
                                            center.add("@none");
                                        }
                                    }).left().grow();
                                    b.add((efficiency < 1f ? "[negstat]" : "[stat]") + Core.bundle.format("stat.efficiency", fixValue(efficiency * 100f))).right().pad(10f).padRight(15f);

                                }).growX().pad(5).row();
                            }
                        }else{
                            c.add("@none.inmap");
                        }
                    }else{
                        c.add("@stat.showinmap");
                    }
                };

                rebuild[0].run();

                //rebuild when map changes.
                c.update(() -> {
                    Map current = state.isGame() ? state.map : null;

                    if(current != lastMap[0]){
                        rebuild[0].run();
                        lastMap[0] = current;
                    }
                });
            }).growX().colspan(table.getColumns()).row();
        };
    }

    public static StatValue content(Seq<UnlockableContent> list){
        return content(list, i -> true);
    }

    public static <T extends UnlockableContent> StatValue content(Seq<T> list, Boolf<T> check){
        return content(list, check, "@none.inmap");
    }

    public static <T extends UnlockableContent> StatValue content(Seq<T> list, Boolf<T> check, String noneText){
        return table -> table.table(l -> {
            l.left();

            boolean any = false;
            for(int i = 0; i < list.size; i++){
                var item = list.get(i);

                if(!check.get(item)) continue;
                any = true;

                if(item.uiIcon.found()) l.image(item.uiIcon).size(iconSmall).scaling(Scaling.fit).padRight(2).padLeft(2).padTop(3).padBottom(3).with(img -> withTooltip(img, item, false));
                l.add(item.localizedName).left().padLeft(1).padRight(4).colspan(item.uiIcon.found() ? 1 : 2);
                if(i % 5 == 4){
                    l.row();
                }
            }

            if(!any){
                l.add(noneText);
            }
        });
    }

    public static StatValue blocks(Boolf<Block> pred){
        return content(content.blocks(), pred);
    }

    public static StatValue blocks(Seq<Block> list){
        return content(list.as());
    }

    public static StatValue statusEffects(Seq<StatusEffect> list){
        return content(list.as(), t -> true, "@none");
    }

    public static StatValue drillables(float drillTime, float drillMultiplier, float size, ObjectFloatMap<Item> multipliers, Boolf<Block> filter){
        return table -> {
            table.row();
            table.table(c -> {
                int i = 0;
                for(Block block : content.blocks()){
                    if(!filter.get(block)) continue;

                    c.table(Styles.grayPanel, b -> {
                        b.image(block.uiIcon).size(40).pad(10f).left().scaling(Scaling.fit);
                        b.table(info -> {
                            info.left();
                            info.add(block.localizedName).left().row();
                            info.add(block.itemDrop.emoji()).with(l -> withTooltip(l, block.itemDrop)).left();
                        }).grow();
                        if(multipliers != null){
                            b.add(Strings.autoFixed(60f / (Math.max(drillTime + drillMultiplier * block.itemDrop.hardness, drillTime) / multipliers.get(block.itemDrop, 1f)) * size, 2) + StatUnit.perSecond.localized())
                            .right().pad(10f).padRight(15f).color(Color.lightGray);
                        }
                    }).growX().pad(5);
                    if(++i % 2 == 0) c.row();
                }
            }).growX().colspan(table.getColumns());
        };
    }

    public static StatValue boosters(float reload, float maxUsed, float multiplier, boolean baseReload, Boolf<Liquid> filter){
        return table -> {
            table.row();
            table.table(c -> {
                for(Liquid liquid : content.liquids()){
                    if(!filter.get(liquid)) continue;

                    c.table(Styles.grayPanel, b -> {
                        b.image(liquid.uiIcon).size(40).pad(10f).left().scaling(Scaling.fit).with(i -> withTooltip(i, liquid, false));
                        b.table(info -> {
                            info.add(liquid.localizedName).left().row();
                            info.add(Strings.autoFixed(maxUsed * 60f, 2) + StatUnit.perSecond.localized()).left().color(Color.lightGray);
                        });

                        b.table(bt -> {
                            bt.right().defaults().padRight(3).left();

                            float reloadRate = (baseReload ? 1f : 0f) + maxUsed * multiplier * liquid.heatCapacity;
                            float standardReload = baseReload ? reload : reload / (maxUsed * multiplier * 0.4f);
                            float result = standardReload / (reload / reloadRate);
                            bt.add(Core.bundle.format("bullet.reload", Strings.autoFixed(result * 100, 2))).pad(5);
                        }).right().grow().pad(10f).padRight(15f);
                    }).growX().pad(5).row();
                }
            }).growX().colspan(table.getColumns());
            table.row();
        };
    }

    public static StatValue itemEffMultiplier(Floatf<Item> efficiency, float timePeriod, Boolf<Item> filter){
        return itemEffMultiplier(efficiency, timePeriod, filter, null);
    }

    public static StatValue itemEffMultiplier(Floatf<Item> efficiency, float timePeriod, Boolf<Item> filter, @Nullable ObjectFloatMap<Item> itemDurationMultipliers){
        return table -> {
            if(table.getCells().size > 0) table.getCells().peek().growX(); //Expand the spacer on the row above to push everything to the left
            table.row();
            table.table(c -> {
                for(Item item : content.items().select(i -> filter.get(i) && i.unlockedNow() && !i.isHidden())){
                    float timeMultiplier = itemDurationMultipliers == null ? 1f : itemDurationMultipliers.get(item, 1f);
                    float time = 1f / (timePeriod * timeMultiplier / 60f);

                    c.table(Styles.grayPanel, b -> {
                        b.image(item.uiIcon).size(40).pad(10f).left().scaling(Scaling.fit);
                        b.add(item.localizedName + (timePeriod > 0 ? "\n[lightgray]" + Strings.autoFixed(time, time < 0.01f ? 4 : 2) + StatUnit.perSecond.localized() : "")).left().grow();
                        b.add("[stat]" + Core.bundle.format("stat.efficiency", fixValue(efficiency.get(item) * 100f))).right().pad(10f).padRight(15f);
                    }).growX().pad(5).row();
                }
            }).growX().colspan(table.getColumns()).row();
        };
    }

    public static StatValue liquidEffMultiplier(Floatf<Liquid> efficiency, float amount, Boolf<Liquid> filter){
        return table -> {
            if(table.getCells().size > 0) table.getCells().peek().growX(); //Expand the spacer on the row above to push everything to the left
            table.row();
            table.table(c -> {
                for(Liquid liquid : content.liquids().select(l -> filter.get(l) && l.unlockedNow() && !l.isHidden())){
                    c.table(Styles.grayPanel, b -> {
                        b.add(displayLiquid(liquid, amount, true)).pad(10f).left().grow();
                        b.add("[stat]" + Core.bundle.format("stat.efficiency", fixValue(efficiency.get(liquid) * 100f))).right().pad(10f).padRight(15f);
                    }).growX().pad(5).row();
                }
            }).growX().colspan(table.getColumns()).row();
        };
    }

    public static StatValue speedBoosters(String unit, float amount, float speed, boolean strength, Boolf<Liquid> filter){
        return table -> {
            table.row();
            table.table(c -> {
                for(Liquid liquid : content.liquids()){
                    if(!filter.get(liquid)) continue;

                    c.table(Styles.grayPanel, b -> {
                        b.image(liquid.uiIcon).size(40).pad(10f).left().scaling(Scaling.fit).with(i -> withTooltip(i, liquid, false));
                        b.table(info -> {
                            info.add(liquid.localizedName).left().row();
                            info.add(Strings.autoFixed(amount * 60f, 2) + StatUnit.perSecond.localized()).left().color(Color.lightGray);
                        });

                        b.table(bt -> {
                            bt.right().defaults().padRight(3).left();
                            if(speed != Float.MAX_VALUE) bt.add(unit.replace("{0}", "[stat]" + Strings.autoFixed(speed * (strength ? liquid.heatCapacity : 1f) + (strength ? 1f : 0f), 2) + "[lightgray]")).pad(5);
                        }).right().grow().pad(10f).padRight(15f);
                    }).growX().pad(5).row();
                }
            }).growX().colspan(table.getColumns());
            table.row();
        };
    }

    public static StatValue itemBoosters(String unit, float timePeriod, float speedBoost, float rangeBoost, ItemStack[] items){
        return table -> {
            table.row();
            table.table(c -> c.table(Styles.grayPanel, b -> {
                b.table(it -> {
                    for(ItemStack stack : items){
                        if(timePeriod < 0){
                            it.add(displayItem(stack.item, stack.amount, true)).pad(10f).padLeft(15f).left();
                        }else{
                            it.add(displayItem(stack.item, stack.amount, timePeriod, true)).pad(10f).padLeft(15f).left();
                        }
                        it.row();
                    }
                }).left();

                b.table(bt -> {
                    bt.right().defaults().padRight(3).left();
                    if(rangeBoost != 0) bt.add("[lightgray]+[stat]" + Strings.autoFixed(rangeBoost / tilesize, 2) + "[lightgray] " + StatUnit.blocks.localized()).row();
                    if(speedBoost != 0) bt.add("[lightgray]" + unit.replace("{0}", "[stat]" + Strings.autoFixed(speedBoost, 2) + "[lightgray]"));
                }).right().top().grow().pad(10f).padRight(15f);
            }).growX().pad(5).padBottom(-5).row()).growX().colspan(table.getColumns());
            table.row();
        };
    }

    public static StatValue weapons(UnitType unit, Seq<Weapon> weapons){
        return table -> {
            table.row();

            Table linkedCards = new Table(), unlinkedCards = new Table();
            Seq<WeaponLink> links = new Seq<>();
            IntMap<Table> lastInGroup = new IntMap<>();

            for(int i = 0; i < weapons.size; i++){
                int index = i;
                Weapon weapon = weapons.get(i);

                if(weapon.flipSprite || !weapon.hasStats(unit)){
                    //flipped weapons are not given stats
                    continue;
                }
                int switchCount = 0;
                if(weapon.switchIndex >= 0){
                    for(Weapon other : weapons){
                        if(!other.flipSprite && other.switchIndex == weapon.switchIndex){
                            switchCount++;
                        }
                    }
                }
                int switchSize = switchCount;
                Table cards = switchSize > 1 ? linkedCards : unlinkedCards;

                TextureRegion region = !weapon.name.isEmpty() ? Core.atlas.find(weapon.name + "-preview", weapon.region) : null;

                Cell<Table> cell = cards.table(Styles.grayPanel, w -> {
                    w.left().top().defaults().padRight(3).left();

                    w.table(hb -> {
                        if(region != null && region.found() && weapon.showStatSprite) hb.image(region).size(60).scaling(Scaling.bounded).left().top().padRight(7);
                        if(switchSize > 1){
                            hb.table(tb -> {
                                tb.left();
                                tb.add("[stat]" + Core.bundle.get("stat.weapons.switchable")).left().padRight(20);
                                tb.table(tg -> {
                                    tg.left().top().defaults().left();
                                    tg.add(Core.bundle.format("stat.weapons.linked", switchSize)).row();
                                    tg.add("[white]" + (weapon.minSwitchRange <= 0f ? "0" : Strings.autoFixed(weapon.minSwitchRange / tilesize, 2)) + "[lightgray] - []" +
                                    (weapon.maxSwitchRange <= 0f ? Core.bundle.get("name.token.unlimited") : Strings.autoFixed(weapon.maxSwitchRange / tilesize, 2)) + " [lightgray]" + StatUnit.blocks.localized());
                                });
                            }).left().top();
                        }
                        hb.add().expandX();
                    }).growX().left().row();

                    tableInfo(w, "unit." + unit.name + ".weapon." + index + ".info");

                    weapon.addStats(unit, w);
                });
                cell.growX().pad(5).margin(10);

                if(switchSize > 1){
                    Table previous = lastInGroup.get(weapon.switchIndex);
                    if(previous != null) links.add(new WeaponLink(previous, cell.get()));
                    lastInGroup.put(weapon.switchIndex, cell.get());
                }
                cards.row();
            }

            if(linkedCards.getChildren().size > 0){
                if(links.size > 0) linkedCards.marginLeft(26f);
                table.add(new Stack(linkedCards, new WeaponLinkElement(linkedCards, links))).growX().row();
            }

            if(unlinkedCards.getChildren().size > 0){
                table.add(unlinkedCards).growX().row();
            }
        };
    }

    private record WeaponLink(Table from, Table to){}

    /** Draws arrows between linked weapon cards. */
    private static class WeaponLinkElement extends Element{
        final Table cards;
        final Seq<WeaponLink> links;

        WeaponLinkElement(Table cards, Seq<WeaponLink> links){
            this.cards = cards;
            this.links = links;
            touchable = Touchable.disabled;
        }

        @Override
        public void draw(){
            if(links.size == 0) return;
            TextureRegion arrowRegion = Core.atlas.find("logic-node");
            if(arrowRegion == null || !arrowRegion.found()) return;

            cards.validate();

            float box = Scl.scl(20f);
            float tipOffset = box * 0.375f;
            float depth = Scl.scl(26f) * 0.75f;

            Lines.stroke(Scl.scl(4f), Pal.accent);
            Draw.alpha(parentAlpha);

            for(WeaponLink link : links){
                if(link.from.parent == null || link.to.parent == null) continue;

                link.from.localToAscendantCoordinates(cards, Tmp.v1.setZero());
                float fx = x + Tmp.v1.x, fy = y + Tmp.v1.y + link.from.getHeight() / 2f;
                link.to.localToAscendantCoordinates(cards, Tmp.v1.setZero());
                float tx = x + Tmp.v1.x, ty = y + Tmp.v1.y + link.to.getHeight() / 2f;
                float dy = (ty == fy ? 0f : ty > fy ? 1f : -1f) * depth * 0.5f;

                Lines.beginLine();
                Lines.linePoint(fx - tipOffset / 2, fy);
                Lines.linePoint(fx - depth, fy + dy);
                Lines.linePoint(fx - depth, ty - dy);
                Lines.linePoint(tx - tipOffset / 2, ty);
                Lines.endLine();

                Draw.rect(arrowRegion, fx - tipOffset, fy - 4f, box, box, 0f);
                Draw.rect(arrowRegion, tx - tipOffset, ty + 4f, box, box, 0f);
            }
            Draw.reset();
        }
    }

    public static StatValue abilities(Seq<Ability> abilities){
        return table -> {
            table.row();
            table.table(t -> {
                int count = 0;
                for(Ability ability : abilities){
                    if(ability.display){
                        ability.display(t);

                        if((++count) == 2){
                            count = 0;
                            t.row();
                        }
                    }
                }
            });
        };
    }

    public static <T extends UnlockableContent> StatValue ammo(ObjectMap<T, BulletType> map){
        return ammo(map, false, false, null, null);
    }

    public static <T extends UnlockableContent> StatValue ammo(ObjectMap<T, BulletType> map, boolean nested, boolean showUnit){
        return ammo(map, nested, showUnit, null, null);
    }

    public static <T extends UnlockableContent> StatValue ammo(ObjectMap<T, BulletType> map, Turret turret){
        return ammo(map, turret, false);
    }

    public static <T extends UnlockableContent> StatValue ammo(ObjectMap<T, BulletType> map, Turret turret, boolean showUnit){
        return ammo(map, false, showUnit, turret != null ? turret.name : null, turret);
    }

    public static <T extends UnlockableContent> StatValue ammo(ObjectMap<T, BulletType> map, boolean nested, boolean showUnit, @Nullable String blockName, @Nullable Turret turret){
        return table -> {

            table.row();

            var orderedKeys = map.keys().toSeq();
            orderedKeys.sort();

            for(T t : orderedKeys){
                BulletType ammoType = map.get(t), shown = ammoType;

                //unit-spawning ammo displays the spawned unit's bullet, but keeps the ammo's own usage
                while(shown.spawnUnit != null && shown.spawnUnit.weapons.size > 0){
                    shown = shown.spawnUnit.weapons.first().bullet;
                }
                BulletType type = shown;
                int patternShots;

                if(type.shootPattern != null){
                    patternShots = type.shootPattern.shots;
                }else if(turret != null){
                    patternShots = turret.shoot.shots;
                }else{
                    patternShots = 1;
                }

                boolean compact = t instanceof UnitType && (!showUnit || type != ammoType) || nested;

                table.table(Styles.grayPanel, bt -> {
                    bt.left().top().defaults().padRight(3).left();
                    //no point in displaying unit icon twice
                    if(!compact && !(t instanceof Turret)){
                        bt.table(title -> {
                            title.image(icon(t)).size(3 * 8).padRight(4).right().scaling(Scaling.fit).top().with(i -> withTooltip(i, t, false));

                            title.add(t.localizedName).padRight(10).left().top();

                            if(ammoType.displayAmmoUsed && turret != null){
                                float uses = !turret.consumeAmmoOnce ? patternShots : 1f;

                                if(ammoType.statLiquidConsumed > 0f){
                                    title.add("[stat]" + fixValue(ammoType.statLiquidConsumed * ammoType.ammoUsed * 60f) + "[lightgray]" + StatUnit.perSecond.localized());
                                }else{
                                    title.add("[stat]" + fixValue(uses * ammoType.ammoUsed) + "[lightgray]" + (patternShots > 1 ? StatUnit.perBurst.localized() : StatUnit.perShot.localized()));
                                }
                            }
                        });
                        bt.row().marginBottom(6f);
                    }

                    if(blockName != null && t != null){
                        tableInfo(bt, "block." + blockName + "." + t.name + ".info");
                        bt.row();
                    }

                    if(patternShots != 1 && (turret == null || turret.notBulletPatternShots())){
                        sep(bt, "[stat]" + patternShots + " [lightgray]" + StatUnit.bullets.localized());
                    }

                    // delayFrags as a workaround to show railbullettype damage and splash
                    if(type.damage > 0 && (type.collides || type.delayFrags || type.splashDamage <= 0)){
                        sep(bt, Strings.joinEntries(() -> true, () -> type.continuousDamage() > 0,
                        Core.bundle.format("bullet.damage", type.damage), Core.bundle.format("bullet.damage", type.continuousDamage()) + StatUnit.perSecond.localized()));
                    }

                    if(type.splashDamage > 0){
                        sep(bt, Core.bundle.format("bullet.splashdamage", (int)type.splashDamage, Strings.fixed(type.splashDamageRadius / tilesize, 1)));
                    }

                    if(type.maxDamageFraction > 0){
                        sep(bt, Core.bundle.format("bullet.maxdamagefraction", (int)(type.maxDamageFraction * 100)));
                    }

                    if(type.buildingDamageMultiplier != 1f){
                        sep(bt, Core.bundle.format("bullet.buildingdamage", Strings.signedMultStat(type.buildingDamageMultiplier)));
                    }

                    if(type.airDamageMultiplier != 1f){
                        sep(bt, Core.bundle.format("bullet.airdamagemultiplier", Strings.signedMultStat(type.airDamageMultiplier)));
                    }

                    if(type.missileDamageMultiplier != 1f){
                        sep(bt, Core.bundle.format("bullet.missiledamagemultiplier", Strings.signedMultStat(type.missileDamageMultiplier)));
                    }

                    sep(bt, Strings.joinEntries(() -> type.rangeChange != 0 && !compact, () -> type.rotateSpeedMultiplier != 1f && !compact,
                    Core.bundle.format("bullet.range", Strings.ammoStat(type.rangeChange / tilesize)),
                    Core.bundle.format("bullet.rotatespeedmultiplier", Strings.signedMultStat(type.rotateSpeedMultiplier))));

                    if(type.shieldDamageMultiplier != 1){
                        sep(bt, Core.bundle.format("bullet.shielddamage", Strings.signedMultStat(type.shieldDamageMultiplier)));
                    }

                    if(!compact && !Mathf.equal(type.reloadMultiplier, 1f)){
                        sep(bt, Core.bundle.format("bullet.reload", Strings.signedMultStat(type.reloadMultiplier)));
                    }

                    if(type.knockback != 0f){
                        sep(bt, Core.bundle.format("bullet.knockback", Strings.ammoStat(type.knockback, false)));
                    }

                    sep(bt, Strings.joinEntries(() -> type.healPercent > 0f, () -> type.healAmount > 0f,
                    Core.bundle.format("bullet.blockhealpercent", Strings.autoFixed(type.healPercent, 2)),
                    Core.bundle.format("bullet.blockhealamount", Strings.autoFixed(type.healAmount, 2))));

                    if(type.pierce || type.pierceCap != -1){
                        sep(bt, type.pierceCap == -1 ? "@bullet.infinitepierce" : Core.bundle.format("bullet.pierce", type.pierceCap));
                    }

                    if(type.homingArcRadius > 0f){
                        sep(bt, "@bullet.archoming");
                    }else if(type.homingPower > 0.0001f){
                        if(type.homingPower < 0.05f) sep(bt, "@bullet.weakhoming");
                        else if(type.homingPower < 0.15f) sep(bt, "@bullet.mediumhoming");
                        else sep(bt, "@bullet.stronghoming");
                    }

                    if(type.followAimSpeed > 0f){
                        sep(bt, "@bullet.followaim");
                    }

                    if(type.maxRicochetAngle > 0f){
                        if(type.maxRicochetPierce < 0 || type.maxRicochetPierce > type.minRicochetPierce){
                            if(type.maxRicochetAngle < 30f) sep(bt, "@bullet.weakricochet");
                            else if(type.maxRicochetAngle < 90f) sep(bt, "@bullet.mediumricochet");
                            else sep(bt, "@bullet.strongricochet");
                        }
                        if(type.minRicochetPierce <= 0) sep(bt, "@bullet.snapping");
                    }

                    //showing the correct value for lightning damage is annoying
                    if(type.lightning > 0){
                        sep(bt, Core.bundle.format("bullet.lightning", type.lightning, type.lightningDamage < 0 ? type.damage : type.lightningDamage));
                    }

                    if(type instanceof LaserBulletType b && b.lightningSpacing > 0){
                        int count = (int)(b.length / b.lightningSpacing) * 2 + 2;
                        float damage = b.lightningDamage < 0 ? b.damage : b.lightningDamage;
                        sep(bt, Core.bundle.format("bullet.lightning", count, damage));
                        String length = b.lightningLengthRand > 0 ?
                            Strings.format("@[]-[stat]@", Strings.autoFixed(b.lightningLength, 2), Strings.autoFixed(b.lightningLength + b.lightningLengthRand, 2))
                            : Strings.autoFixed(b.lightningLength, 2);
                        note(bt, Core.bundle.format("bullet.lightninginterval", Strings.autoFixed(b.lightningSpacing / tilesize, 2), length)).left();
                    }

                    if(type instanceof EmpBulletType b && b.radius > 0f){
                        sep(bt, Core.bundle.format("bullet.empradius", Strings.fixed(b.radius / tilesize, 1)));
                        if(b.timeDuration > 0f && b.timeIncrease > 1f){
                            sep(bt, Core.bundle.format("bullet.empboost", Strings.autoFixed(b.timeIncrease * 100f, 2),
                            Strings.autoFixed(b.timeDuration / 60f, 1)) + " " + StatUnit.seconds.localized());
                        }
                        if(b.timeDuration > 0f && b.powerSclDecrease != 1f){
                            sep(bt, Core.bundle.format("bullet.empslowdown",
                            (b.powerSclDecrease < 1f ? "[negstat]" : "") + Strings.autoFixed((b.powerSclDecrease - 1f) * 100f, 2),
                            Strings.autoFixed(b.timeDuration / 60f, 1)) + " " + StatUnit.seconds.localized());
                        }
                        if(!Mathf.equal(b.powerDamageScl, 1f)){
                            sep(bt, Core.bundle.format("bullet.empdamage", Strings.autoFixed(b.powerDamageScl * 100f, 2)));
                        }
                        if(b.hitUnits){
                            sep(bt, Core.bundle.format("bullet.empunitdamage", Strings.signedMultStat(b.unitDamageScl)));
                        }
                    }

                    if(type.pierceArmor){
                        sep(bt, "@bullet.armorpierce");
                    }

                    if(!type.pierceArmor){
                        if(type.armorMultiplier != 1f){
                            if(type.armorMultiplier > 1f) sep(bt, Core.bundle.format("bullet.armorweakness", (type.armorMultiplier)));
                            else if(Mathf.sign(type.armorMultiplier) == 1) sep(bt, Core.bundle.format("bullet.partialarmorpierce", (int)((1 - type.armorMultiplier) * 100)));
                            else sep(bt, Core.bundle.format("bullet.antiarmor", (-type.armorMultiplier)));
                        }
                        if(type.blockArmorMultiplier != 1f){
                            if(type.blockArmorMultiplier > 1f) sep(bt, Core.bundle.format("bullet.blockarmorweakness", (type.blockArmorMultiplier)));
                            else if(Mathf.sign(type.blockArmorMultiplier) == 1) sep(bt, Core.bundle.format("bullet.blockpartialarmorpierce", (int)((1 - type.blockArmorMultiplier) * 100)));
                            else sep(bt, Core.bundle.format("bullet.blockantiarmor", (-type.blockArmorMultiplier)));
                        }
                    }

                    if(type.incendAmount > 0){
                        sep(bt, "@bullet.incendiary");
                    }

                    if(type.suppressionRange > 0){
                        sep(bt, Core.bundle.format("bullet.suppression", Strings.autoFixed(type.suppressionDuration / 60f, 2), Strings.fixed(type.suppressionRange / tilesize, 1)));
                    }

                    // It is redundant to show the status effect if it can't be applied
                    if(type.status != StatusEffects.none && type.statusChance > 0f){
                        sep(bt, statusText(type.status, type.statusDuration, type.statusChance)).with(c -> withTooltip(c, type.status));
                    }

                    sep(bt, Strings.joinEntries(() -> !type.targetMissiles, () -> !type.targetBlocks, "@bullet.notargetsmissiles", "@bullet.notargetsbuildings"));

                    Sortf unitSort;
                    if(type.unitSort != null){
                        unitSort = type.unitSort;
                    }else if(turret != null){
                        unitSort = turret.unitSort;
                    }else{
                        unitSort = null;
                    }

                    if(unitSort != null && (turret == null || turret.notBulletUnitSort())){
                        sep(bt, "[stat]" + unitSort(unitSort) + " [lightgray]" + Stat.targetPriority.localized().toLowerCase());
                    }

                    if(type.intervalBullet != null){
                        bt.row();

                        Table ic = new Table();
                        ammo(ObjectMap.of(t, type.intervalBullet), true, false).display(ic);
                        Collapser coll = new Collapser(ic, true);
                        coll.setDuration(0.1f);

                        bt.table(it -> {
                            it.left().defaults().left();

                            it.add(Core.bundle.format("bullet.interval", Strings.autoFixed(type.intervalBullets / type.bulletInterval * 60, 2)));
                            it.button(Icon.downOpen, Styles.emptyi, () -> coll.toggle(false)).update(i -> i.getStyle().imageUp = (!coll.isCollapsed() ? Icon.upOpen : Icon.downOpen)).size(8).padLeft(16f).expandX();
                        });
                        bt.row();
                        bt.add(coll);
                    }

                    if(type.fragBullet != null){
                        bt.row();

                        Table fc = new Table();
                        ammo(ObjectMap.of(t, type.fragBullet), true, false).display(fc);
                        Collapser coll = new Collapser(fc, true);
                        coll.setDuration(0.1f);

                        bt.table(ft -> {
                            ft.left().defaults().left();

                            ft.add(Core.bundle.format("bullet.frags", type.fragBullets));
                            ft.button(Icon.downOpen, Styles.emptyi, () -> coll.toggle(false)).update(i -> i.getStyle().imageUp = (!coll.isCollapsed() ? Icon.upOpen : Icon.downOpen)).size(8).padLeft(16f).expandX();
                        });
                        bt.row();
                        bt.add(coll);
                    }

                    if(type.spawnBullets != null && type.spawnBullets.size > 0){
                        bt.row();

                        Table sc = new Table();
                        for(BulletType spawn : type.spawnBullets){
                            if(spawn.showStats) ammo(ObjectMap.of(t, spawn), true, false).display(sc);
                        }
                        Collapser coll = new Collapser(sc, true);
                        coll.setDuration(0.1f);

                        bt.table(st -> {
                            st.left().defaults().left();

                            st.add(Core.bundle.format("bullet.spawnBullets", type.spawnBullets.size));
                            if(sc.getChildren().size > 0) st.button(Icon.downOpen, Styles.emptyi, () -> coll.toggle(false)).update(i -> i.getStyle().imageUp = (!coll.isCollapsed() ? Icon.upOpen : Icon.downOpen)).size(8).padLeft(16f).expandX();
                        });
                        bt.row();
                        bt.add(coll);
                    }

                }).padLeft(5).padTop(5).padBottom(compact ? 0 : 5).growX().margin(compact ? 0 : 10);
                table.row();
            }
        };
    }

    /** Adds an info table with an icon and description key from the bundle */
    public static Cell<?> tableInfo(Table table, String key){
        if(!Core.bundle.has(key)) return null;
        return table.table(t -> {
            if(!headless) t.image(Icon.info.getRegion()).size(20).color(Color.lightGray).scaling(Scaling.fit).padRight(8).padLeft(12);
            t.add("[lightgray]" + Core.bundle.get(key)).padBottom(10f);
        });
    }

    /** Adds a note under a value */
    public static Cell<?> note(Table table, String text){
        return note(table, text, Pal.stat);
    }

    public static Cell<?> note(Table table, String text, Color color){
        table.row();
        return table.table(t -> {
            if(!headless) t.image(Icon.arrowNoteSmall.getRegion()).size(15).color(color).scaling(Scaling.fit).padRight(6).padLeft(12);
            t.add(text);
        });
    }

    //for AmmoListValue
    private static Cell<?> sep(Table table, String text){
        if(text == null || text.isEmpty()) return null;
        table.row();
        return table.add(text);
    }

    private static TextureRegion icon(UnlockableContent t){
        return t.uiIcon;
    }
}
