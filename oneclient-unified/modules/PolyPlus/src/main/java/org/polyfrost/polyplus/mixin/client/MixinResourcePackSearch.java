package org.polyfrost.polyplus.mixin.client;

//? if = 1.21.1 {
/*import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.client.gui.screens.packs.TransferableSelectionList;
import net.minecraft.network.chat.Component;
import org.polyfrost.polyplus.client.resourcepack.ResourcePackSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.stream.Stream;

@Mixin(PackSelectionScreen.class)
public abstract class MixinResourcePackSearch extends Screen {
    @Shadow private TransferableSelectionList availablePackList;
    @Shadow private TransferableSelectionList selectedPackList;
    @Shadow protected abstract void repositionElements();
    @Shadow protected abstract void populateLists();
    @Unique private EditBox polyplus$search;
    @Unique private String polyplus$query = "";

    protected MixinResourcePackSearch(Component title) { super(title); }

    @Inject(method = "init", at = @At("RETURN"))
    private void polyplus$addSearch(CallbackInfo ci) {
        polyplus$search = new EditBox(font, 0, 34, 200, 20, Component.translatable("polyplus.resourcepacks.search"));
        polyplus$search.setMaxLength(128);
        polyplus$search.setHint(Component.translatable("polyplus.resourcepacks.search"));
        polyplus$search.setValue(polyplus$query);
        polyplus$search.setResponder(value -> {
            polyplus$query = value;
            populateLists();
            availablePackList.setScrollAmount(0);
        });
        addRenderableWidget(polyplus$search);
        repositionElements();
        setInitialFocus(polyplus$search);
    }

    @Inject(method = "repositionElements", at = @At("RETURN"))
    private void polyplus$positionSearch(CallbackInfo ci) {
        if (polyplus$search == null) return;
        int fieldWidth = Math.min(400, Math.max(100, width - 30));
        polyplus$search.setWidth(fieldWidth);
        polyplus$search.setX((width - fieldWidth) / 2);
        polyplus$search.setY(34);
        availablePackList.setY(60);
        availablePackList.setHeight(Math.max(32, height - 93));
        selectedPackList.setY(60);
        selectedPackList.setHeight(Math.max(32, height - 93));
    }

    @ModifyExpressionValue(method = "populateLists", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/packs/PackSelectionModel;getUnselected()Ljava/util/stream/Stream;"))
    private Stream<PackSelectionModel.Entry> polyplus$filterAvailable(Stream<PackSelectionModel.Entry> entries) {
        return entries.filter(entry -> ResourcePackSearch.matches(entry.getTitle().getString(), polyplus$query)
            || ResourcePackSearch.matches(entry.getDescription().getString(), polyplus$query)
            || ResourcePackSearch.matches(entry.getId(), polyplus$query));
    }
}
*///?} elif = 1.8.9 {
/*import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.menu.resourcepacks.AvailableResourcePackListWidget;
import net.minecraft.client.gui.screen.menu.resourcepacks.CustomResourcePackEntry;
import net.minecraft.client.gui.screen.menu.resourcepacks.ResourcePackEntry;
import net.minecraft.client.gui.screen.menu.resourcepacks.ResourcePacksScreen;
import net.minecraft.client.gui.screen.menu.resourcepacks.SelectedResourcePackListWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.resource.language.I18n;
import org.lwjgl.input.Keyboard;
import org.polyfrost.polyplus.client.resourcepack.ResourcePackSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.ArrayList;
import java.util.List;

@Mixin(ResourcePacksScreen.class)
public abstract class MixinResourcePackSearch extends Screen {
    @Shadow private List<ResourcePackEntry> availablePacks;
    @Shadow private AvailableResourcePackListWidget availablePacksWidget;
    @Shadow private SelectedResourcePackListWidget selectedPacksWidget;
    @Unique private TextFieldWidget polyplus$search;
    @Unique private final List<ResourcePackEntry> polyplus$visible = new ArrayList<>();
    @Unique private String polyplus$query = "";

    @ModifyArg(method = "init", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screen/menu/resourcepacks/AvailableResourcePackListWidget;<init>(Lnet/minecraft/client/Minecraft;IILjava/util/List;)V"), index = 3)
    private List<ResourcePackEntry> polyplus$displayList(List<ResourcePackEntry> entries) {
        polyplus$refresh();
        return polyplus$visible;
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void polyplus$addSearch(CallbackInfo ci) {
        Keyboard.enableRepeatEvents(true);
        int fieldWidth = Math.min(400, Math.max(100, width - 20));
        polyplus$search = new TextFieldWidget(9154, textRenderer, (width - fieldWidth) / 2, 34, fieldWidth, 20);
        polyplus$search.setMaxLength(128);
        polyplus$search.setText(polyplus$query);
        polyplus$search.setFocused(true);
        availablePacksWidget.setBounds(200, height, 60, height - 64);
        selectedPacksWidget.setBounds(200, height, 60, height - 64);
        availablePacksWidget.setX(width / 2 - 204);
        selectedPacksWidget.setX(width / 2 + 4);
        polyplus$refresh();
    }

    @Unique private void polyplus$refresh() {
        polyplus$visible.clear();
        if (availablePacks == null) return;
        for (ResourcePackEntry entry : availablePacks) {
            if (!(entry instanceof CustomResourcePackEntry custom)
                || ResourcePackSearch.matches(custom.getPack().getName(), polyplus$query)
                || ResourcePackSearch.matches(custom.getPack().getDescription(), polyplus$query)) polyplus$visible.add(entry);
        }
    }

    @Override public void tick() { if (polyplus$search != null) polyplus$search.tick(); }
    @Override public void removed() { Keyboard.enableRepeatEvents(false); }

    @Override protected void keyPressed(char character, int key) {
        if (polyplus$search != null && polyplus$search.keyPressed(character, key)) {
            polyplus$query = polyplus$search.getText();
            polyplus$refresh();
            availablePacksWidget.scroll(-availablePacksWidget.getScrollAmount());
            return;
        }
        super.keyPressed(character, key);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void polyplus$clickSearch(int x, int y, int button, CallbackInfo ci) {
        polyplus$search.mouseClicked(x, y, button);
        if (polyplus$search.isFocused() && y >= 34 && y < 54) ci.cancel();
    }

    @Inject(method = "mouseClicked", at = @At("RETURN"))
    private void polyplus$afterPackClick(int x, int y, int button, CallbackInfo ci) { polyplus$refresh(); }

    @Inject(method = "render", at = @At("RETURN"))
    private void polyplus$renderSearch(int x, int y, float partial, CallbackInfo ci) {
        polyplus$search.render();
        if (polyplus$search.getText().isEmpty() && !polyplus$search.isFocused()) {
            drawString(textRenderer, I18n.translate("polyplus.resourcepacks.search"), polyplus$search.x + 4, 40, 0x888888);
        }
    }
}
*///?}
