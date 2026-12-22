package dev.liquidglass.mixin;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EditBox.class)
public interface EditBoxAccess {
    @Accessor("font")
    Font liquidglass$font();

    @Mutable
    @Accessor("font")
    void liquidglass$setFont(Font font);

    @Accessor("displayPos")
    int liquidglass$displayPos();

    @Accessor("displayPos")
    void liquidglass$setDisplayPos(int pos);

    @Invoker("updateTextPosition")
    void liquidglass$updateTextPosition();

    @Invoker("scrollTo")
    void liquidglass$scrollTo(int pos);
}
