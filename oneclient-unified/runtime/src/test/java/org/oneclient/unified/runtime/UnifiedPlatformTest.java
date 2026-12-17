package org.oneclient.unified.runtime;

import com.google.gson.*;
import java.lang.reflect.*;
import java.nio.file.Path;
import java.util.*;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.*;

public final class UnifiedPlatformTest {
    @SuppressWarnings("unchecked") private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }
    private static void check(boolean condition, String description) { if (!condition) throw new AssertionError(description); }
    public static void main(String[] args) throws Exception {
        ModMetadata combinedMetadata = proxy(ModMetadata.class, (self, method, a) -> {
            switch (method.getName()) {
                case "getId": return UnifiedPlatform.MOD_ID;
                case "getName": return "Combined";
                case "getVersion": return Version.parse("1.6.2");
                case "getEnvironment": return ModEnvironment.CLIENT;
                case "getDependencies": return Collections.emptyList();
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
        ModContainer combined = proxy(ModContainer.class, (self, method, a) -> {
            switch (method.getName()) {
                case "getMetadata": return combinedMetadata;
                case "getRootPaths": return List.of(Path.of("/combined"));
                case "getContainedMods": return Collections.emptyList();
                case "equals": return self == a[0];
                case "hashCode": return System.identityHashCode(self);
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
        EntrypointContainer<Runnable> entry = new EntrypointContainer<>() {
            public Runnable getEntrypoint() { return () -> {}; }
            public ModContainer getProvider() { return combined; }
            public String getDefinition() { return "entry-0"; }
        };
        FabricLoader actual = proxy(FabricLoader.class, (self, method, a) -> {
            switch (method.getName()) {
                case "getModContainer": return UnifiedPlatform.MOD_ID.equals(a[0]) ? Optional.of(combined) : Optional.empty();
                case "getAllMods": return List.of(combined);
                case "isModLoaded": return UnifiedPlatform.MOD_ID.equals(a[0]);
                case "getEntrypointContainers": return List.of(entry);
                case "isDevelopmentEnvironment": return false;
                default: throw new UnsupportedOperationException(method.getName());
            }
        });
        JsonObject registry = new JsonParser().parse("""
            {"components":[
                {"id":"oneconfig","name":"OneConfig","version":"1.6.2","provides":["oneconfigv1"]},
                {"id":"feature","name":"Feature","version":"2.8.1","authors":["Author"],"license":"MIT","icon":"assets/feature/icon.png",
                 "custom":{"settings":{"enabled":true,"names":["A","B"]}}}
             ],"entrypoints":{"entry-0":{"component":"feature","value":"original.Feature"}}}
            """).getAsJsonObject();
        FabricLoader integrated = UnifiedPlatform.wrap(actual, registry);
        check(integrated.getModContainer("oneconfig").orElseThrow().getMetadata().getName().equals("Badlion Config"), "Brand the display name while keeping the OneConfig ID");
        check(DisplayBranding.text("Welcome to OneConfig!").equals("Welcome to Badlion Config!"), "Brand the first-launch notification");
        check(DisplayBranding.text("Enable PolyWeather; PolySprint State; Polyfrosted Dark; PolyGlass Light").equals("Enable Badlion Weather; Badlion Sprint State; Badlion Dark; Badlion Glass Light"), "Brand module labels and themes");
        check(DisplayBranding.text("Poly+ (PolyPlus)").equals("Badlion Client"), "Handle the old subscription label");
        String technical = "https://github.com/Polyfrost/OneConfig org.polyfrost.oneconfig.OneConfig C:\\OneConfig\\config.json /assets/oneconfig/logo.svg PolyPlus.json";
        check(DisplayBranding.text(technical).equals(technical), "Preserve URLs, class names, paths and persisted filenames");
        check(DisplayBranding.text("Someone has one polygon and PolyMC").equals("Someone has one polygon and PolyMC"), "Preserve ordinary words and unrelated products");
        check(DisplayBranding.text(DisplayBranding.text("PolyBlur and OneClient")).equals("Badlion Blur and Badlion Client"), "Branding is idempotent");
        check(DisplayBranding.text("Polydium, PolyFullBright and PolyCompose").equals("Badlion Performance, Badlion FullBright and Badlion UI"), "Brand nested performance and UI components");
        check(integrated.isModLoaded("feature"), "Original component IDs must be visible to integrated sources");
        check(integrated.isModLoaded("oneconfigv1"), "Original aliases must be visible");
        check(!actual.isModLoaded("feature"), "The actual loader must still contain only the combined mod");
        ModContainer feature = integrated.getModContainer("feature").orElseThrow();
        check(feature.getMetadata().getId().equals("feature"), "Preserve component identity");
        check(feature.getMetadata().getVersion().getFriendlyString().equals("2.8.1"), "Preserve component version");
        check(feature.getMetadata().getAuthors().iterator().next().getName().equals("Author"), "Preserve authors");
        check(feature.getMetadata().getIconPath(32).orElseThrow().equals("assets/feature/icon.png"), "Preserve icon path");
        check(feature.getRootPaths().equals(combined.getRootPaths()), "Use combined physical resources");
        check(feature.getContainedMods().isEmpty(), "Components are not nested mods");
        CustomValue.CvObject settings = feature.getMetadata().getCustomValue("settings").getAsObject();
        check(settings.get("enabled").getAsBoolean(), "Preserve custom settings");
        check(settings.get("names").getAsArray().get(1).getAsString().equals("B"), "Preserve nested custom arrays");
        check(integrated.getAllMods().size() == 3, "Config UI must see distinct feature metadata");
        EntrypointContainer<Runnable> adapted = integrated.getEntrypointContainers("client", Runnable.class).get(0);
        check(adapted.getProvider().getMetadata().getId().equals("feature"), "Config entrypoints need their original owner");
        check(adapted.getDefinition().equals("original.Feature"), "Preserve original entrypoint definition");
        check(!integrated.isDevelopmentEnvironment(), "Unmodified API methods must delegate");
        System.out.println("UnifiedPlatform: component and display branding integration assertions passed");
    }
}
