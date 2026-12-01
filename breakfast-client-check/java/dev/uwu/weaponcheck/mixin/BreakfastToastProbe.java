package dev.uwu.weaponcheck.mixin;
import dev.uwu.weaponcheck.BreakfastRoom;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.toasts.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(AdvancementToast.class)
abstract class BreakfastToastProbe {
    @Shadow @Final private AdvancementHolder advancement;
    @Inject(method="render",at=@At("RETURN"))
    private void breakfast$frame(GuiGraphics gui, ToastComponent component,long age,CallbackInfoReturnable<Toast.Visibility> ci){
        BreakfastRoom.drawn(advancement,this,age);
    }
}
