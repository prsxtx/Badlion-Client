package badlion.test.esp;
import badlion.test.guard.VisualBenchmark;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="org.polyfrost.polyplus.client.admin.visual.NativeVisualRenderer",remap=false)
public class VisualBenchmarkMixin {
    @Inject(method="render",at=@At("HEAD"),remap=false)
    private static void badlion$begin(CallbackInfo ci){VisualBenchmark.begin();}
    @Inject(method="render",at=@At("RETURN"),remap=false)
    private static void badlion$end(CallbackInfo ci){VisualBenchmark.end();}
}
