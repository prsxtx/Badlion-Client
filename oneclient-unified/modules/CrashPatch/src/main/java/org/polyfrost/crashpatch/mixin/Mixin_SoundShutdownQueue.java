package org.polyfrost.crashpatch.mixin;

//? if >= 26.3 {
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.sounds.SoundEngineExecutor;
import net.minecraft.util.thread.BlockableEventLoop;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import java.util.Queue;

/** A reload's sound shutdown can clear the queue after pollTask's peek and before remove. */
@Mixin(BlockableEventLoop.class)
public class Mixin_SoundShutdownQueue {
    @Unique private static final Runnable crashpatch$clearedSoundTask = () -> {};

    @WrapOperation(method = "pollTask", at = @At(value = "INVOKE", target = "Ljava/util/Queue;remove()Ljava/lang/Object;"))
    private Object crashpatch$pollSoundTask(Queue<?> tasks, Operation<Object> original) {
        if ((Object) this instanceof SoundEngineExecutor) {
            Object task = tasks.poll();
            return task == null ? crashpatch$clearedSoundTask : task;
        }
        return original.call(tasks);
    }
}
//?}
