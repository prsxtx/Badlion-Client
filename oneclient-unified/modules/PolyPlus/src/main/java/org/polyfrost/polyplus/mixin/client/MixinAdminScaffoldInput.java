/* MovementInputEvent binding for the Scaffold port. CCBlueX, GPL-3.0-or-later. */
package org.polyfrost.polyplus.mixin.client;
import org.polyfrost.polyplus.client.admin.AdminScaffold;
import org.polyfrost.polyplus.client.admin.scaffold.ScaffoldKeys;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//? if >= 1.21.10 {
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;
@Mixin(KeyboardInput.class)
public abstract class MixinAdminScaffoldInput extends ClientInput {
    @Inject(method="tick",at=@At("TAIL"))
    private void badlion$input(CallbackInfo ci) {
        if(!AdminScaffold.inputAllowed())return;
        Input k=keyPresses;
        ScaffoldKeys next=AdminScaffold.input(new ScaffoldKeys(k.forward(),k.backward(),k.left(),k.right(),k.jump(),k.shift(),k.sprint()));
        keyPresses=new Input(next.getForward(),next.getBack(),next.getLeft(),next.getRight(),next.getJump(),next.getSneak(),next.getSprint());
        moveVector=new Vec2(next.getStrafe(),next.getAhead()).normalized();
    }
}
//?} else if > 1.8.9 {
/*import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.Input;
@Mixin(KeyboardInput.class)
public abstract class MixinAdminScaffoldInput extends Input {
    @Inject(method="tick",at=@At("TAIL"))
    private void badlion$input(boolean slow,float scale,CallbackInfo ci) {
        if(!AdminScaffold.inputAllowed())return;
        ScaffoldKeys next=AdminScaffold.input(new ScaffoldKeys(up,down,left,right,jumping,shiftKeyDown,false));
        up=next.getForward();down=next.getBack();left=next.getLeft();right=next.getRight();jumping=next.getJump();shiftKeyDown=next.getSneak();
        leftImpulse=next.getStrafe()*(slow?scale:1f);forwardImpulse=next.getAhead()*(slow?scale:1f);
    }
}
*///?} else {
/*import net.minecraft.client.entity.living.player.KeyboardInput;
import net.minecraft.client.entity.living.player.Input;
@Mixin(KeyboardInput.class)
public abstract class MixinAdminScaffoldInput extends Input {
    @Inject(method="tick",at=@At("TAIL"))
    private void badlion$input(CallbackInfo ci) {
        if(!AdminScaffold.inputAllowed())return;
        ScaffoldKeys next=AdminScaffold.input(new ScaffoldKeys(movementForward>0,movementForward<0,movementSideways>0,movementSideways<0,jumping,sneaking,false));
        jumping=next.getJump();sneaking=next.getSneak();
        movementSideways=next.getStrafe()*(sneaking?.3f:1f);movementForward=next.getAhead()*(sneaking?.3f:1f);
    }
}
*///?}
