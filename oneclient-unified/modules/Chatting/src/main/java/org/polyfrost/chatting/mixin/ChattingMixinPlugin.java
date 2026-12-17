package org.polyfrost.chatting.mixin;

import org.oneclient.unified.runtime.UnifiedPlatform;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class ChattingMixinPlugin implements IMixinConfigPlugin {

    @Override
    public List<String> getMixins() {
        List<String> mixins = new ArrayList<>();
        //? if >=1.21.11 {
        mixins.add("GraphicsAccessMixin");
        mixins.add("FocusedAccessMixin");
        mixins.add("BackgroundAccessMixin");
        mixins.add("GuiTextRenderStateMixin");
        //?}
        //? if >=1.21.6 {
        mixins.add("GuiRendererMixin");
        //?}
        //? if = 1.8.9
        //mixins.add("MinecraftMixin");
        //? if > 1.8.9
        mixins.add("MainMixin");
        if (UnifiedPlatform.loader().isModLoaded("text_tunnels")) {
            mixins.add("MessageReceiveHandlerMixin");
            mixins.add("ButtonsHandlerMixin");
            mixins.add("TextTunnelsMixin");
        }
        return mixins;
    }

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
