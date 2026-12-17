package badlion.test.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Physical input stays outside this isolated benchmark instance. */
@Mixin(targets="net.minecraft.client.KeyboardHandler",remap=false)
public abstract class FrameKeyboardMixin {
    @Inject(method={"keyPress","charTyped"},at=@At("HEAD"),cancellable=true,remap=false,require=1)
    private void badlion$ignorePhysicalKeys(CallbackInfo ci){ci.cancel();}
}
