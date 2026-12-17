package badlion.test.mixin;
import badlion.test.F5FrameProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Probe-only frame clock, independent of the client version under comparison. */
@Mixin(targets="net.minecraft.client.Minecraft",remap=false)
public abstract class FrameLoopMixin {
    @Inject(method="renderFrame",at=@At("HEAD"),remap=false,require=1)
    private void badlion$frameExperiment(CallbackInfo ci){F5FrameProbe.nativeFrame();}
}
