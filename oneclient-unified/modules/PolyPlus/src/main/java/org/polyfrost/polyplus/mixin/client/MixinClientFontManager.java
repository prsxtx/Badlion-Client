package org.polyfrost.polyplus.mixin.client;

//? if > 1.8.9 {
//? if = 1.21.1 {
/*import net.minecraft.client.gui.font.FontManager;
*///?} else {
import net.minecraft.network.chat.FontDescription;
//?}
//? if >= 1.21.11 {
import net.minecraft.resources.Identifier;
//?} else {
/*import net.minecraft.resources.ResourceLocation;
*///?}
import org.badlion.client.fonts.ClientFonts;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

//? if = 1.21.1 {
/*@Mixin(FontManager.class)
*///?} else {
@Mixin(targets = "net.minecraft.client.gui.font.FontManager$CachedFontProvider")
//?}
public abstract class MixinClientFontManager {
    // Apply before the 1.21.1 cache lookup so switching fonts cannot reuse the old default set.
    //? if = 1.21.1 {
    /*@ModifyVariable(method = "getFontSetCached", at = @At("HEAD"), argsOnly = true)
    private ResourceLocation badlion$font(ResourceLocation original) {
        String selected = ClientFonts.nativeFont(original.getNamespace(), original.getPath());
        return selected == null ? original : ResourceLocation.fromNamespaceAndPath("badlion_client", selected);
    }
    *///?} else {
    @ModifyVariable(method = "glyphs", at = @At("HEAD"), argsOnly = true)
    private FontDescription badlion$font(FontDescription original) {
        if (!(original instanceof FontDescription.Resource resource)) return original;
        var id = resource.id();
        String selected = ClientFonts.nativeFont(id.getNamespace(), id.getPath());
        //? if >= 1.21.11 {
        return selected == null ? original : new FontDescription.Resource(Identifier.fromNamespaceAndPath("badlion_client", selected));
        //?} else {
        /*return selected == null ? original : new FontDescription.Resource(ResourceLocation.fromNamespaceAndPath("badlion_client", selected));
        *///?}
    }
    //?}
}
//?}
