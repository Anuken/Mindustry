package mindustry.world.blocks.logic;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.graphics.gl.*;
import arc.math.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.annotations.Annotations.*;
import mindustry.ctype.*;
import mindustry.game.EventType.*;
import mindustry.gen.*;
import mindustry.graphics.*;
import mindustry.logic.*;
import mindustry.ui.*;
import mindustry.world.*;
import mindustry.world.meta.*;

public class LogicDisplay extends Block{
    public static final byte
        commandClear = 0,
        commandColor = 1,
        //virtual command, unpacked in instruction
        commandColorPack = 2,
        commandStroke = 3,
        commandLine = 4,
        commandRect = 5,
        commandLineRect = 6,
        commandPoly = 7,
        commandLinePoly = 8,
        commandTriangle = 9,
        commandImage = 10,
        //note that this command actually only draws 1 character, unpacked in instruction
        commandPrint = 11,

        commandTranslate = 12,
        commandScale = 13,
        commandRotate = 14,
        commandResetTransform = 15
    ;

    public static final Seq<LogicDisplayBuild> displays = new Seq<>(false);
    /** When the content type of a draw command is this number, it counts as a display. */
    public static final int displayDrawType = 30;

    public static final float scaleStep = 0.05f;
    /** How deep a chain of displays drawing each other is processed in one go, to bound recursion. */
    static final int maxSourceDepth = 32;
    static int sourceDepth;

    public int maxSides = 25;

    public int displaySize = 64;
    public float scaleFactor = 1f;
    public Color backgroundColor = Pal.darkerMetal;

    static{
        Events.on(ResetEvent.class, e -> displays.clear());
    }

    public LogicDisplay(String name){
        super(name);
        update = true;
        solid = true;
        canOverdrive = false;
        group = BlockGroup.logic;
        drawDisabled = false;
        envEnabled = Env.any;
    }

    @Override
    public void setStats(){
        super.setStats();

        stats.add(Stat.displaySize, "@x@", displaySize, displaySize);
    }

    @Override
    public void init(){
        super.init();

        clipSize = Math.max(clipSize, scaleFactor * Draw.scl * displaySize);
    }

    public class LogicDisplayBuild extends Building implements LDrawable{
        //The root display (bottom left corner of display for tileable displays)
        public LogicDisplayBuild rootDisplay = this;
        public @Nullable FrameBuffer buffer;
        public float color = Color.whiteFloatBits;
        public float stroke = 1f;
        public LongQueue commands = new LongQueue(256);
        public @Nullable Mat transform;
        public long operations;
        public int index = -1;
        /** Last frame commands were queued in. They are only drained when the queued draw runs, so they must not be queued twice. */
        long processedFrame = -1;

        @Override
        public void draw(){
            super.draw();

            //don't even bother processing anything when displays are off.
            if(!Vars.renderer.drawDisplays) return;

            Draw.draw(Draw.z(), this::ensureBuffer);
            processCommands();

            Draw.blend(Blending.disabled);
            Draw.draw(Draw.z(), () -> {
                if(buffer != null){
                    Draw.rect(Draw.wrap(buffer.getTexture()), x, y, buffer.getWidth() * scaleFactor * Draw.scl, -buffer.getHeight() * scaleFactor * Draw.scl);
                }
            });
            Draw.blend();
        }

        @Override
        public double sense(LAccess sensor){
            return switch(sensor){
                case displayWidth, displayHeight -> displaySize;
                case bufferSize -> rootDisplay.commands.size;
                case operations -> rootDisplay.operations;
                default -> super.sense(sensor);
            };
        }

        @Override
        public boolean drawable(LExecutor exec){
            return isValid() && (exec.privileged || (team == exec.team && !privileged));
        }

        @Override
        public void draw(LongSeq graphicsBuffer){
            int added = Math.min(graphicsBuffer.size, LExecutor.maxDisplayBuffer - commands.size);

            for(int i = 0; i < added; i++){
                commands.addLast(graphicsBuffer.items[i]);
            }

            operations++;
        }

        public void ensureBuffer() {
            if(buffer == null){
                buffer = new FrameBuffer(displaySize, displaySize);
                //clear the buffer - some OSs leave garbage in it
                buffer.begin(backgroundColor);
                buffer.end();
            }
        }

        public void getBufferRegion(TextureRegion region){
            if(rootDisplay.buffer != null){
                region.set(rootDisplay.buffer.getTexture(), 0, rootDisplay.buffer.getTexture().height,
                rootDisplay.buffer.getTexture().width, -rootDisplay.buffer.getTexture().height);
            }
        }

        public void processCommands(){
            //don't bother processing commands if displays are off
            if(!commands.isEmpty() && buffer != null && processedFrame != Core.graphics.getFrameId()){
                processedFrame = Core.graphics.getFrameId();

                //force update of off-screen displays used as a source in commandImage
                for (int i = 0; i < commands.size; i++){
                    long c = commands.get(i);
                    if(DisplayCmd.type(c) != commandImage) continue;
                    int packed = (DisplayCmd.p4(c) << 10) | DisplayCmd.p1(c);
                    int ctype = packed & 0x1F;
                    if(ctype != displayDrawType) continue;

                    int id = packed >> 5;
                    if(id != index && id < displays.size && id >= 0 && displays.get(id).buffer != null){
                        LogicDisplayBuild source = displays.get(id).rootDisplay;
                        if(source.isAdded() && sourceDepth < maxSourceDepth){
                            sourceDepth++;
                            try{
                                source.processCommands();
                            }finally{
                                sourceDepth--;
                            }
                        }
                    }
                }

                Draw.draw(Draw.z(), () -> {
                    if(buffer == null || commands.isEmpty()) return;

                    Tmp.m1.set(Draw.proj());
                    Tmp.m2.set(Draw.trans());
                    Draw.proj(0, 0, buffer.getWidth(), buffer.getHeight());
                    if(transform != null){
                        Draw.trans(transform);
                    }
                    buffer.begin();
                    Draw.color(color);
                    Lines.stroke(stroke);

                    while(!commands.isEmpty()){
                        long c = commands.removeFirst();
                        int type = DisplayCmd.type(c);
                        int x = unpackSign(DisplayCmd.x(c)), y = unpackSign(DisplayCmd.y(c)),
                        p1 = unpackSign(DisplayCmd.p1(c)), p2 = unpackSign(DisplayCmd.p2(c)), p3 = unpackSign(DisplayCmd.p3(c)), p4 = unpackSign(DisplayCmd.p4(c));

                        switch(type){
                            case commandClear -> {
                                //discard any pending batched sprites, so they don't get drawn over the cleared screen later
                                Draw.discard();
                                Core.graphics.clear(x / 255f, y / 255f, p1 / 255f, 1f);
                            }
                            case commandLine -> Lines.line(x, y, p1, p2);
                            case commandRect -> Fill.crect(x, y, p1, p2);
                            case commandLineRect -> Lines.rect(x, y, p1, p2);
                            case commandPoly -> Fill.poly(x, y, Math.min(p1, maxSides), p2, p3);
                            case commandLinePoly -> Lines.poly(x, y, Math.min(p1, maxSides), p2, p3);
                            case commandTriangle -> Fill.tri(x, y, p1, p2, p3, p4);
                            case commandColor -> Draw.color(this.color = Color.toFloatBits(x, y, p1, p2));
                            case commandStroke -> Lines.stroke(this.stroke = x);
                            case commandImage -> {
                                int packed = (DisplayCmd.p4(c) << 10) | DisplayCmd.p1(c);
                                int ctype = packed & 0x1F;
                                int id = packed >> 5;
                                if(ctype == displayDrawType){
                                    if(id != index && id < displays.size && id >= 0 && displays.get(id).buffer != null){
                                        displays.get(id).rootDisplay.getBufferRegion(Tmp.tr1);
                                        Draw.rect(Tmp.tr1, x, y, p2, p2 / Tmp.tr1.ratio(), p3);
                                    }
                                }else if(ctype < ContentType.all.length && Vars.content.getByID(ContentType.all[ctype], id) instanceof UnlockableContent u){
                                    var icon = u.fullIcon;
                                    Draw.rect(icon, x, y, p2, p2 / icon.ratio(), p3);
                                }
                            }
                            case commandPrint -> {
                                var glyph = Fonts.logic.getData().getGlyph((char)p1);
                                if(glyph != null){
                                    Tmp.tr1.set(Fonts.logic.getRegion().texture);
                                    Tmp.tr1.set(glyph.u, glyph.v2, glyph.u2, glyph.v);

                                    Draw.rect(Tmp.tr1, x + Tmp.tr1.width/2f + glyph.xoffset, y + Tmp.tr1.height/2f + glyph.yoffset + Fonts.logic.getData().capHeight + Fonts.logic.getData().ascent, Tmp.tr1.width, Tmp.tr1.height);
                                }
                            }
                            case commandTranslate -> Draw.trans((transform == null ? (transform = new Mat()) : transform).translate(x, y));
                            case commandScale -> Draw.trans((transform == null ? (transform = new Mat()) : transform).scale(x * scaleStep, y * scaleStep));
                            case commandRotate-> Draw.trans((transform == null ? (transform = new Mat()) : transform).rotate(p1));
                            case commandResetTransform -> Draw.trans((transform == null ? (transform = new Mat()) : transform).idt());
                        }
                    }

                    buffer.end();
                    Draw.proj(Tmp.m1);
                    Draw.trans(Tmp.m2);
                    Draw.reset();
                });
            }
        }

        @Override
        public byte version(){
            return 1;
        }

        @Override
        public void write(Writes write){
            super.write(write);

            if(transform != null){
                write.bool(true);
                for(int i = 0; i < transform.val.length; i++){
                    write.f(transform.val[i]);
                }
            }else{
                write.bool(false);
            }
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);

            if(revision >= 1){
                boolean hasTransform = read.bool();
                if(hasTransform){
                    transform = new Mat();

                    for(int i = 0; i < transform.val.length; i++){
                        transform.val[i] = read.f();
                    }
                }
            }
        }

        @Override
        public void add(){
            super.add();

            index = displays.size;
            displays.add(this);
        }

        @Override
        public void remove(){
            super.remove();

            if(index != -1){
                LogicDisplayBuild last = displays.get(displays.size - 1);
                last.index = index;
                displays.set(index, last);
                displays.remove(displays.size - 1);
                index = -1;
            }

            if(buffer != null){
                buffer.dispose();
                buffer = null;
            }
        }
    }

    static int unpackSign(int value){
        return (value & 0b0111111111) * ((value & (0b1000000000)) != 0 ? -1 : 1);
    }

    public enum GraphicsType{
        clear,
        color,
        //virtual
        col,
        stroke,
        line,
        rect,
        lineRect,
        poly,
        linePoly,
        triangle,
        image,
        //note that this command actually only draws 1 character, unpacked in instruction
        print,
        translate,
        scale,
        rotate,
        reset
        ;

        public static final GraphicsType[] all = values();
    }

    @Struct
    static class DisplayCmdStruct{
        @StructField(4)
        public int type;

        //at least 9 bits are required for full 360 degrees
        @StructField(10)
        public int x, y, p1, p2, p3, p4;
    }
}
