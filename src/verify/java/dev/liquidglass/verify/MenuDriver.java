package dev.liquidglass.verify;

import com.mojang.blaze3d.platform.InputConstants;
import dev.liquidglass.Shots;
import net.minecraft.client.InputType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.OptionsList;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.SoundOptionsScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
abstract class MenuDriver {
    @Unique private int frames;
    @Unique private long biomeStarted;
    @Unique private MouseButtonEvent drag;
    @Unique private AbstractWidget subtitles;
    @Unique private final KeyEvent space = new KeyEvent(InputConstants.KEY_SPACE, InputConstants.KEYCODE_SPACE, 0, false);

    @Unique private MouseButtonEvent move(Minecraft mc, int x, int y) {
        var window = mc.getWindow();
        int scale = window.getGuiScale();
        mc.mouseHandler.setIgnoreFirstMove();
        mc.mouseHandler.onMove(window.handle(), x * scale, y * scale, 0, 0);
        return new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void drive(CallbackInfo ci) {
        var mc = (Minecraft)(Object)this;
        if (!mc.isGameLoadFinished() || mc.gui.overlay() != null) return;
        if (frames == 0 && !(mc.gui.screen() instanceof TitleScreen)) mc.gui.setScreen(new TitleScreen());
        if (Boolean.getBoolean("liquidglass.gallery")) {
            gallery(mc);
            return;
        }
        boolean mouse = frames >= 101 && frames < 145 || frames >= 178 && frames < 226 || frames >= 278 && frames < 480;
        mc.setLastInputType(mouse ? InputType.MOUSE : frames >= 226 ? InputType.KEYBOARD_TAB : InputType.NONE);
        ++frames;
        if (frames >= 433 && frames <= 438 || frames >= 445 && frames <= 459) Shots.frameTime += 16_666_667;
        switch (frames) {
            case 35, 54 -> mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F9,0,0,false));
            case 44 -> Shots.request = "titleStrong";
            case 60 -> Shots.request = "title";
            case 68 -> {
                mc.options.fov().set(70);
                mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
            }
            case 92 -> Shots.request = "options";
            case 102 -> {
                var screen = mc.gui.screen();
                var slider = (AbstractSliderButton)screen.children().stream().filter(AbstractSliderButton.class::isInstance).findFirst().orElseThrow();
                drag = move(mc, slider.getX() + 80, slider.getY() + 15);
                if (!screen.mouseClicked(drag, false) || mc.options.fov().get() != 70)
                    throw new AssertionError("Grabbing the thumb changed FOV");
            }
            case 107 -> Shots.request = "swell";
            case 113 -> {
                drag = move(mc, (int)drag.x() + 33, (int)drag.y());
                if (!mc.gui.screen().mouseDragged(drag, 33, 0)) throw new AssertionError("Drag failed");
                Shots.request = "moving";
            }
            case 136 -> Shots.request = "held";
            case 145 -> {
                mc.gui.screen().mouseReleased(drag);
                mc.options.fov().set(70);
                mc.gui.setScreen(new SoundOptionsScreen(mc.gui.screen(), mc.options));
            }
            case 169 -> Shots.request = "sound";
            case 179 -> {
                mc.gui.setScreen(new OptionsScreen(mc.gui.screen(), mc.options));
                var window = mc.getWindow();
                mc.mouseHandler.setIgnoreFirstMove();
                mc.mouseHandler.onMove(window.handle(), window.getWidth() / 2 - 160, 202, 0, 0);
            }
            case 218 -> Shots.request = "hover";
            case 227 -> {
                var screen = mc.gui.screen();
                screen.setFocused(screen.children().stream().filter(AbstractSliderButton.class::isInstance).findFirst().orElseThrow());
            }
            case 231 -> {
                var right = new KeyEvent(InputConstants.KEY_RIGHT, InputConstants.KEYCODE_RIGHT, 0, false);
                for (int i = 0; i < 5; i++) {
                    if (!mc.gui.screen().keyPressed(right)) throw new AssertionError("Right key ignored");
                }
            }
            case 264 -> {
                if (mc.options.fov().get() <= 70) throw new AssertionError("FOV did not increase");
                Shots.request = "focus";
            }
            case 279 -> {
                mc.options.fov().set(70);
                drag = move(mc, 240, 101);
            }
            case 305 -> {
                if (!mc.gui.screen().mouseClicked(drag, false) || !(mc.gui.screen() instanceof OptionsScreen))
                    throw new AssertionError("Button fired before release");
            }
            case 326 -> Shots.request = "pressed";
            case 332 -> {
                drag = move(mc, 240, 65);
                if (!mc.gui.screen().mouseDragged(drag, 0, -36)) throw new AssertionError("Button drag failed");
            }
            case 360 -> Shots.request = "pull";
            case 368 -> {
                mc.gui.screen().mouseReleased(drag);
                Shots.watchRebound = true;
            }
            case 410 -> {
                if (Shots.watchRebound) throw new AssertionError("Missing release bounce");
                Shots.request = "released";
            }
            case 415 -> {
                if (!(mc.gui.screen() instanceof OptionsScreen)) throw new AssertionError("Release outside fired");
                drag = move(mc, 190, 101);
            }
            case 431 -> Shots.frameTime = System.nanoTime();
            case 433 -> {
                if (!mc.gui.screen().mouseClicked(drag, false)) throw new AssertionError("Off-center press failed");
            }
            case 439 -> Shots.request = "onset";
            case 445 -> {
                drag = move(mc, 190, 65);
                mc.gui.screen().mouseReleased(drag);
            }
            case 460 -> Shots.request = "fade";
            case 467 -> {
                Shots.frameTime = 0;
                drag = move(mc, 400, 101);
                mc.gui.screen().mouseClicked(drag, false);
            }
            case 471 -> {
                mc.gui.screen().mouseReleased(drag);
                if (!(mc.gui.screen() instanceof SoundOptionsScreen)) throw new AssertionError("Release inside failed");
            }
            case 490 -> {
                var list = (OptionsList)mc.gui.screen().children().stream().filter(OptionsList.class::isInstance).findFirst().orElseThrow();
                subtitles = list.findOption(mc.options.showSubtitles());
                subtitles.setFocused(true);
                if (!subtitles.keyPressed(space)) throw new AssertionError("Space ignored");
            }
            case 530 -> Shots.request = "keyLight";
            case 537 -> subtitles.keyReleased(space);
            case 580 -> Shots.request = "keyUp";
            case 588 -> {
                subtitles.keyPressed(space);
                subtitles.keyReleased(space);
                mc.stop();
            }
        }
    }

    @Unique private void gallery(Minecraft mc) {
        mc.setLastInputType(InputType.MOUSE);
        if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup popup && popup.closing()) return;
        int tick = ++frames;
        if (tick==55) Shots.request = "plain";
        if (tick==64) mc.keyboardHandler.keyPress(mc.getWindow().handle(), 1,
            new KeyEvent(InputConstants.KEY_F8,0,0,false));
        if (tick==92) {
            if (mc.gui.screen().children().size()!=28) throw new AssertionError("Gallery did not open");
            Shots.request = "gallery";
        }
        if (tick>=93 && tick<117) {
            int t=tick-93;
            if (t==0 || t==21) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,1,false));
            if (t==5) Shots.request="mapNormal";
            if (t==10 || t==20) {
                mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,new KeyEvent(InputConstants.KEY_F9,0,0,false));
                if (dev.liquidglass.GlassQuad.strongRefraction != (t==10)) throw new AssertionError("F9 refraction");
            }
            if (t==15) Shots.request="mapStrong";
            return;
        }
        if (tick>=117 && tick<175) {
            int t=tick-117;
            if (t==0 || t==1) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false));
            if (t==3 || t==27) {
                boolean box=t==3;
                drag=move(mc,box?458:86,box?108:338);
                Shots.record(box?"darkCheck":"darkSwap",box?880:12,box?178:636,box?80:320,80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Dark control");
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==20) {
                if (!dev.liquidglass.api.Glass.dark() ||
                    !((dev.liquidglass.api.GlassToggle)mc.gui.screen().children().get(6)).checked())
                    throw new AssertionError("Dark checkbox");
                Shots.request="darkChecked";
            }
            if (t==24 || t==51) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F9,0,0,false));
            if (t==49) Shots.request="darkSwapped";
            if (t==52 || t==54) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            return;
        }
        if (tick>=175) tick-=82;
        if (tick==96 || tick==181) {
            drag=move(mc,240,62);
            boolean fail=tick==181;
            if (fail) drag=new MouseButtonEvent(240,62,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,1));
            Shots.record(fail?"actionFail":"action",320,82,328,84);
            if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Action");
        }
        if (tick==99 || tick==184) mc.gui.screen().mouseReleased(drag);
        if (tick==107 || tick==128 || tick==174 || tick==215) {
            var state=((dev.liquidglass.api.GlassActionButton)mc.gui.screen().children().get(1)).state();
            String expected=tick==107?"WORKING":tick==128?"SUCCESS":tick==174?"READY":"FAILED";
            if (!state.name().equals(expected)) throw new AssertionError(expected+" got "+state);
            if (tick==128) Shots.request="action";
            if (tick==215) Shots.request="actionFail";
        }
        if (tick==225) {
            drag=move(mc,86,200);
            Shots.record("menuOpen",0,336,350,310);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==247) {
            if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Menu");
            Shots.request="menuOpen";
        }
        if (tick==253) {
            Shots.record("menuClose",0,336,350,310);
            mc.gui.screen().mouseClicked(move(mc,300,30),false);
        }
        if (tick==260) Shots.request="menuClose";
        if (tick==262) {
            mc.setLastInputType(InputType.KEYBOARD_TAB);
            var parent=mc.gui.screen();
            var button=(AbstractWidget)parent.children().get(12);
            button.keyPressed(space);
            button.keyReleased(space);
            if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Key open");
            mc.gui.screen().onClose();
            if (mc.gui.screen()!=parent) throw new AssertionError("Key close should be immediate");
        }
        if (tick==264) {
            drag=move(mc,240,62);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==294 && ((dev.liquidglass.api.GlassActionButton)mc.gui.screen().children().get(1)).state()
                !=dev.liquidglass.api.GlassActionButton.State.SUCCESS) throw new AssertionError("Retry failed");
        if (tick>=300 && tick<420) {
            int scene=(tick-300)/24, elapsed=(tick-300)%24;
            int index=switch(scene){case 0->19;case 1->24;case 2->25;case 3->18;default->13;};
            String name=switch(scene){case 0->"counter";case 1->"swap";case 2->"reveal";case 3->"badge";default->"dropdown";};
            if (elapsed==0) {
                var widget=(AbstractWidget)mc.gui.screen().children().get(index);
                int mx=widget.getX()+widget.getWidth()/2, my=widget.getY()+10;
                drag=move(mc,mx,my);
                Shots.record(name,mx*2-161,my*2-40,322,index==13?237:80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                if (index!=18) mc.gui.screen().mouseReleased(drag);
            }
            if (index==18 && elapsed==12) mc.gui.screen().mouseReleased(drag);
            if (elapsed==19) Shots.request=name;
            if (elapsed==22 && index==13) mc.gui.screen().onClose();
        }
        if (tick<426) return;
        tick-=330;
        if (tick==96) {
            drag=move(mc,398,292);
            mc.gui.screen().mouseClicked(drag,false);
            Shots.record("gather",800,0,480,300);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==108) Shots.request="gather";
        if (tick==137) {
            drag=move(mc,600,62);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==147) mc.gui.screen().mouseReleased(move(mc,600,80));
        if (tick==161 && ((dev.liquidglass.api.GlassTabs)mc.gui.screen().children().get(3)).selected()!=0)
            throw new AssertionError("Cancelled tab changed selection");
        if (tick<210) return;
        tick-=108;
        if (tick==102) move(mc,550,292);
        if (tick==123) Shots.request = "merged";
        if (tick==135) {
            drag = move(mc,396,154);
            mc.gui.screen().mouseClicked(drag,false);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==157) move(mc,370,200);
        if (tick==173) Shots.request = "select";
        if (tick==180) mc.gui.screen().onClose();
        if (tick==181) {
            Shots.record("selectedHold",946,90,324,68);
            drag=move(mc,506,62);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==195) Shots.request="selectedHold";
        if (tick==198) mc.gui.screen().mouseReleased(drag);
        if (tick<220) return;
        tick-=39;
        if (tick==181) Shots.record("tabHold",946,90,324,68);
        if (tick==193) Shots.request="tabHold";
        // Several ticks can run before the renderer captures the held lens.
        if (tick==195 && ("tabHold".equals(Shots.request) || "tabHold".equals(Shots.name))) {
            frames--;
            return;
        }
        if (tick==195) Shots.record("tabDrag",946,90,324,68);
        if (tick>=215 && tick<231) {
            if (tick==215) {
                Shots.record("tabRelease",946,90,324,68);
                mc.gui.screen().mouseReleased(drag);
            }
            if (tick==230) Shots.request="tabRelease";
            return;
        }
        if (tick>=231) tick-=16;
        if (tick==233) Shots.record("confirmDrag",946,182,324,68);
        if (tick==269) Shots.record("search",324,274,320,126);
        if (tick==315) Shots.record("dialog",396,274,488,172);
        if (tick==181 || tick==222 || tick==268 || tick==315) {
            int index = tick==181?3:tick==222?7:tick==268?9:15;
            var widget = (AbstractWidget)mc.gui.screen().children().get(index);
            drag = move(mc,widget.getX()+(index==7?10:index==3?118:22),widget.getY()+10);
            if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Gesture "+index);
            if (index>=9) mc.gui.screen().mouseReleased(drag);
        }
        if (tick==195 || tick==233) {
            drag = move(mc,tick==195?575:565,tick==195?62:108);
            if (!mc.gui.screen().mouseDragged(drag,73,0)) throw new AssertionError("Drag");
        }
        if (tick==211) Shots.request="tabDrag";
        if (tick==254) mc.gui.screen().mouseReleased(drag);
        if (tick==219 && ((dev.liquidglass.api.GlassTabs)mc.gui.screen().children().get(3)).selected()!=1)
            throw new AssertionError("Held tabs failed");
        if (tick==250) Shots.request="confirmDrag";
        if (tick==262 && ((dev.liquidglass.api.SlideToConfirm)mc.gui.screen().children().get(7)).value()!=0)
            throw new AssertionError("Slow partial slide confirmed");
        if (tick==269) {
            var input=(dev.liquidglass.api.GlassInput)mc.gui.screen().children().getFirst();
            if (!input.isFocused() || input.getY()!=150) throw new AssertionError("Search position or focus");
            input.setValue("dia");
        }
        if (tick==307) Shots.request="search";
        if (tick==312 || tick==359) mc.gui.screen().onClose();
        if (tick==353) Shots.request="dialog";
        if (tick==361) {
            drag = move(mc,492,108);
            mc.gui.screen().mouseClicked(drag,false);
            drag = move(mc,609,108);
            mc.gui.screen().mouseDragged(drag,117,0);
        }
        if (tick==372) {
            Shots.record("confirmDone",946,182,324,68);
            mc.gui.screen().mouseReleased(drag);
        }
        if (tick==391) Shots.request="confirmDone";
        if (tick<410) return;
        tick-=225;
        if (tick>=185 && tick<185+28*12) {
            int index = (tick-185)/12, t = (tick-185)%12;
            if (t==0) {
                var widget = (AbstractWidget)mc.gui.screen().children().get(index);
                drag = move(mc,widget.getX()+widget.getWidth()/2,widget.getY()+widget.getHeight()/2);
                if (index==2 || index==4) drag=move(mc,widget.getRight()-12,widget.getY()+12);
                if (index==7) drag=move(mc,widget.getX()+7,widget.getY()+15);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Click failed: "+index);
                if (index==7) {
                    drag=move(mc,widget.getRight()-2,widget.getY()+15);
                    mc.gui.screen().mouseDragged(drag,widget.getWidth()-9,0);
                    if (!widget.getMessage().getString().equals("✓")) throw new AssertionError("End must commit before release");
                }
            }
            if (t==2) mc.gui.screen().mouseReleased(drag);
            if (t==5) {
                var screen = mc.gui.screen();
                if (index==9 || index==10 || index>=12 && index<=15 || index==17 || index==27) {
                    if (!(screen instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError("Missing popup "+index);
                    if (index==9) {
                        ((dev.liquidglass.api.GlassInput)screen.children().getFirst()).setValue("dia");
                        if (screen.children().size()!=2) throw new AssertionError("Search failed");
                        screen.keyPressed(new KeyEvent(InputConstants.KEY_TAB,0,0,false));
                        if (!((dev.liquidglass.api.GlassInput)screen.children().getFirst()).getValue().equals("diamond"))
                            throw new AssertionError("Search completion failed");
                        screen.keyPressed(new KeyEvent(InputConstants.KEY_RETURN,0,0,false));
                        if (!((dev.liquidglass.api.GlassPopup)screen).closing()) throw new AssertionError("Search selection failed");
                    }
                } else {
                    var widget = (AbstractWidget)screen.children().get(index);
                    if (index==4 && ((dev.liquidglass.api.RangeSlider)widget).value()<0.8) throw new AssertionError("Range");
                    if ((index==5 || index==6) && ((dev.liquidglass.api.GlassToggle)widget).checked()!=(index==6)) throw new AssertionError("Toggle");
                    if (index==7 && !widget.getMessage().getString().equals("✓")) throw new AssertionError("Confirm");
                }
            }
            if (t==9 && (index==10 || index==17)) {
                var row = (AbstractWidget)mc.gui.screen().children().getFirst();
                drag = move(mc,row.getX()+10,row.getY()+10);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==10 && index==10 && !((AbstractWidget)mc.gui.screen().children().get(index)).getMessage().getString().equals("Cyan"))
                throw new AssertionError("Select");
            if (t==10 && mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup) mc.gui.screen().onClose();
        }
        if (tick>=521 && tick<601) {
            int scene=(tick-521)/20, frame=(tick-521)%20;
            String name=switch(scene){case 0->"switchOn";case 1->"checkOff";case 2->"popover";default->"accordion";};
            int index=switch(scene){case 0->5;case 1->6;case 2->14;default->17;};
            if (frame==0) {
                var widget=(AbstractWidget)mc.gui.screen().children().get(index);
                int mx=scene<2?widget.getRight()-12:widget.getX()+widget.getWidth()/2;
                drag=move(mc,mx,widget.getY()+widget.getHeight()/2);
                int cx=widget.getX()*2+widget.getWidth(), cy=widget.getY()*2+widget.getHeight();
                Shots.record(name,cx-160,cy-(scene<2?40:180),320,scene<2?80:340);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                if (scene>=2) mc.gui.screen().mouseReleased(drag);
            }
            if (frame==3 && scene<2) mc.gui.screen().mouseReleased(drag);
            if (frame==15) Shots.request=name;
            if (frame==18 && scene==2) mc.gui.screen().onClose();
            return;
        }
        if (tick>=601 && tick<661) {
            int scene=(tick-601)/20, frame=(tick-601)%20;
            String name=switch(scene){case 0->"forest";case 1->"ocean";default->"snow";};
            var rows=mc.gui.screen().children();
            if (frame==0) {
                var row=(AbstractWidget)rows.get(scene);
                drag=move(mc,row.getX()+18,row.getY()+14);
                Shots.record(name,324,312,320,340);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
                mc.gui.screen().mouseReleased(drag);
            }
            if (frame==15) {
                for (int i=0;i<3;i++) {
                    var row=(AbstractWidget)rows.get(i);
                    if (row.getHeight()!=(i==scene?40:28)) throw new AssertionError(name+" height "+i);
                }
                Shots.request=name;
            }
            return;
        }
        if (tick>=661 && tick<681) {
            int frame=tick-661;
            var rows=mc.gui.screen().children();
            var forest=(AbstractWidget)rows.getFirst();
            if (frame==0 || frame==4) {
                var row=frame==0?forest:(AbstractWidget)rows.get(1);
                if (frame==0) {
                    Shots.record("biomeSwitch",324,312,320,340);
                    biomeStarted=System.nanoTime();
                } else {
                    long interval=(System.nanoTime()-biomeStarted)/1_000_000L;
                    if (interval<200) {
                        frames--;
                        return;
                    }
                    try {
                        java.nio.file.Files.writeString(Shots.DIR.resolve("biomeSwitch-ms.txt"),Long.toString(interval));
                    } catch (java.io.IOException error) { throw new java.io.UncheckedIOException(error); }
                }
                if (frame==4 && (forest.getHeight()<=28 || forest.getHeight()>=40))
                    throw new AssertionError("Forest should be moving when Ocean opens");
                drag=move(mc,row.getX()+18,row.getY()+14);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Biome switch");
                mc.gui.screen().mouseReleased(drag);
            }
            if (frame==11 && forest.getHeight()!=28) throw new AssertionError("Slow reversal");
            if (frame==16) {
                if (((AbstractWidget)rows.get(1)).getHeight()!=40) throw new AssertionError("Ocean did not open");
                Shots.request="biomeSwitch";
            }
            if (frame==18) mc.gui.screen().onClose();
            return;
        }
        if (tick>=681 && tick<691) {
            if (tick==681 || tick==683) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            return;
        }
        if (tick>=691 && tick<787) {
            int i=(tick-691)/24,t=(tick-691)%24;
            String name=new String[]{"buttonDrag","rangeDrag","carouselDrag","dateDrag"}[i];
            int x=new int[]{40,86,116,554}[i],y=new int[]{62,113,246,154}[i];
            double dx=new int[]{92,51,-67,0}[i]/10.0,dy=i==3?-3.1:0;
            if (t==0) {
                drag=move(mc,x,y);
                Shots.record(name,i==3?948:12,new int[]{84,176,452,268}[i],320,80);
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError(name);
            } else if (t<=10) {
                drag=move(mc,(int)Math.round(x+t*dx),(int)Math.round(y+t*dy));
                mc.gui.screen().mouseDragged(drag,dx,dy);
            }
            if (t==13) Shots.request=name;
            if (t==17) mc.gui.screen().mouseReleased(drag);
            return;
        }
        if (tick>=787 && tick<835) {
            int t=(tick-787)%24;
            boolean clear=tick>=811;
            String name=clear?"inputClear":"inputType";
            if (t==0) {
                drag=move(mc,86,154);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
                Shots.record(name,12,268,320,80);
                ((dev.liquidglass.api.GlassInput)mc.gui.screen().children().get(8)).setValue(clear?"":"abc");
            }
            if (t==15) Shots.request=name;
            return;
        }
        if (tick>=835 && tick<943) {
            int i=(tick-835)/36,t=(tick-835)%36;
            String name=new String[]{"dropdownClose","selectClose","popoverClose"}[i];
            if (t==0 || t==20) {
                if (t==20) {
                    if (!(mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup)) throw new AssertionError(name);
                    Shots.record(name,new int[]{323,635,636}[i],new int[]{360,268,220}[i],i==2?320:322,i==2?340:237);
                }
                drag=t==20?move(mc,300,30):move(mc,i==0?242:398,i==1?154:200);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==33) {
                if (mc.gui.screen() instanceof dev.liquidglass.api.GlassPopup) throw new AssertionError(name);
                Shots.request=name;
            }
            return;
        }
        if (tick>=943 && tick<1053) {
            int t=tick-943;
            if (t==0 || t==2) mc.keyboardHandler.keyPress(mc.getWindow().handle(),1,
                new KeyEvent(InputConstants.KEY_F8,0,0,false));
            if (t==5) {
                move(mc,300,30);
                if (!mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,0,false)))
                    throw new AssertionError("Refraction grid");
            }
            if (t==12) Shots.request="grid";
            if (t==16 || t==36 || t==58 || t==82) {
                drag=switch(t){
                    case 16 -> move(mc,506,62);
                    case 36 -> move(mc,86,113);
                    case 58 -> move(mc,554,200);
                    default -> move(mc,242,246);
                };
                if (!mc.gui.screen().mouseClicked(drag,false)) throw new AssertionError("Grid gesture "+t);
                if (t>=58) mc.gui.screen().mouseReleased(drag);
            }
            if (t==30) Shots.request="gridTabs";
            if (t==50) Shots.request="gridRange";
            if (t==33 || t==53) mc.gui.screen().mouseReleased(drag);
            if (t==75) Shots.request="gridDialog";
            if (t==102) Shots.request="gridAccordion";
            if (t==78 || t==105) mc.gui.screen().onClose();
            return;
        }
        if (tick>=1053 && tick<1133) {
            int t=tick-1053;
            if (t==0 || t==14 || t==62) {
                if (!mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F7,0,0,false)))
                    throw new AssertionError("Theme switch");
            }
            if (t==10) Shots.request="themeLight";
            if (t==24) Shots.request="themeDark";
            if (t==28 || t==56) mc.gui.screen().keyPressed(new KeyEvent(InputConstants.KEY_F6,0,0,false));
            if (t==31) {
                drag=move(mc,554,200);
                mc.gui.screen().mouseClicked(drag,false);
                mc.gui.screen().mouseReleased(drag);
            }
            if (t==48) {
                if (!dev.liquidglass.api.Glass.dark()) throw new AssertionError("Popup lost dark style");
                Shots.request="themeDialog";
            }
            if (t==52) mc.gui.screen().onClose();
            if (t==72) Shots.request="themeClear";
            return;
        }
        tick -= 662;
        if (tick==480) mc.gui.setScreen(new dev.liquidglass.FusionScreen());
        if (tick>=480 && tick<520) move(mc,550,292);
        if (tick>520 && tick<=562) move(mc,265,180);
        if (tick==512) Shots.request = "fusion";
        if (tick==520) {
            drag = move(mc,265,180);
            mc.gui.screen().mouseClicked(drag,false);
        }
        if (tick==560) Shots.request = "fusionPress";
        if (tick==570) {
            mc.gui.screen().mouseReleased(drag);
            ((dev.liquidglass.FusionScreen)mc.gui.screen()).samples=true;
        }
        if (tick==575) Shots.request="styleSamples";
        if (tick==582) mc.stop();
    }
}
