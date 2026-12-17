package badlion.test.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No mouse movement, attacks or item use can change the benchmark scene. */
@Mixin(targets="net.minecraft.client.MouseHandler",remap=false)
public abstract class FrameMouseMixin {
    @Inject(method={"onButton","onMove","onScroll","turnPlayer"},at=@At("HEAD"),cancellable=true,remap=false,require=1)
    private void badlion$ignorePhysicalMouse(CallbackInfo ci){ci.cancel();}
}
