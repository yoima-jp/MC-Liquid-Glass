package dev.liquidglass;

import dev.liquidglass.api.GlassButton;
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class FusionScreen extends Screen {
    public FusionScreen() { super(Component.literal("Cohesion")); }

    public boolean samples;

    @Override public void extractRenderState(GuiGraphicsExtractor gui) {
        if (!samples) {
            super.extractRenderState(gui);
            return;
        }
        gui.fill(0,0,width,height,0xff8090aa);
        for (int x=0;x<width;x+=16) gui.fill(x,0,x+4,height,0xff30639f);
        gui.nextStratum();
        var before=Glass.style();
        try {
            Glass.withStyle(GlassStyle.DARK,()->{throw new IllegalStateException("draw");});
            throw new AssertionError("Draw exception lost");
        } catch (IllegalStateException expected) {
            if (Glass.style()!=before) throw new AssertionError("Style leaked after failure");
        }
        Glass.withStyle(GlassStyle.LIGHT,()->{
            Glass.button(gui,24,100,120,24);
            Glass.withStyle(GlassStyle.DARK,()->Glass.button(gui,176,100,120,24));
            Glass.button(gui,328,100,120,24);
        });
        if (Glass.style()!=before) throw new AssertionError("Style override leaked");
        Glass.button(gui,480,100,120,24);
        Glass.withStyle(GlassStyle.CLEAR.withTint(0).withRefraction(0).withShadow(0),
            ()->Glass.button(gui,24,170,120,24));
        Glass.withStyle(GlassStyle.CLEAR.withTint(0.8f).withRefraction(2).withShadow(2),
            ()->Glass.button(gui,176,170,120,24));
    }

    @Override protected void init() {
        addRenderableWidget(new GlassButton(211,170,110,20,Component.literal("A"),()->{}));
        addRenderableWidget(new GlassButton(320,170,110,20,Component.literal("B"),()->{}));
    }
}
