package org.oneclient.unified.runtime;

import com.google.gson.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.loader.api.*;
import net.fabricmc.loader.api.entrypoint.EntrypointContainer;
import net.fabricmc.loader.api.metadata.*;

/** Component-aware API for source-integrated features. The real loader loads one mod. */
public final class UnifiedPlatform {
    public static final String MOD_ID = "oneclient_unified";
    private UnifiedPlatform() {}

    private static final class Holder {
        static final FabricLoader LOADER = load();
        private static FabricLoader load() {
            FabricLoader actual = FabricLoader.getInstance();
            try (InputStream in = UnifiedPlatform.class.getResourceAsStream("/META-INF/oneclient-unified/components.json")) {
                // Individual upstream development runs retain their normal loader behavior.
                if (in == null) return actual;
                return wrap(actual, new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
            } catch (IOException e) { throw new IllegalStateException("Cannot read integrated component registry", e); }
        }
    }

    public static FabricLoader loader() { return Holder.LOADER; }

    static FabricLoader wrap(FabricLoader actual, JsonObject registry) {
        ModContainer combined = actual.getModContainer(MOD_ID)
                .orElseThrow(() -> new IllegalStateException("Integrated component registry has no unified mod container"));
        Map<String, ModContainer> components = new LinkedHashMap<>();
        for (JsonElement entry : registry.getAsJsonArray("components")) {
            JsonObject metadata = entry.getAsJsonObject();
            ModContainer view = component(combined, metadata);
            components.put(metadata.get("id").getAsString(), view);
            if (metadata.has("provides")) for (JsonElement alias : metadata.getAsJsonArray("provides")) components.put(alias.getAsString(), view);
        }
        Map<String, JsonObject> entrypoints = entries(registry);
        return proxy(FabricLoader.class, (self, method, args) -> {
            String name = method.getName();
            if (name.equals("getModContainer") && components.containsKey(args[0])) return Optional.of(components.get(args[0]));
            if (name.equals("isModLoaded") && components.containsKey(args[0])) return true;
            if (name.equals("getAllMods")) {
                Collection<ModContainer> all = new ArrayList<>(actual.getAllMods());
                all.addAll(new LinkedHashSet<>(components.values()));
                return Collections.unmodifiableCollection(all);
            }
            if (name.equals("getEntrypointContainers")) {
                List<EntrypointContainer<?>> result = new ArrayList<>();
                for (EntrypointContainer<?> container : actual.getEntrypointContainers((String) args[0], (Class<?>) args[1])) {
                    JsonObject definition = entrypoints.get(container.getDefinition());
                    if (definition == null || !container.getProvider().getMetadata().getId().equals(MOD_ID)) { result.add(container); continue; }
                    ModContainer owner = components.get(definition.get("component").getAsString());
                    result.add(new EntrypointContainer<Object>() {
                        public Object getEntrypoint() { return container.getEntrypoint(); }
                        public ModContainer getProvider() { return owner; }
                        public String getDefinition() { return definition.get("value").getAsString(); }
                    });
                }
                return Collections.unmodifiableList(result);
            }
            return invoke(actual, method, args);
        });
    }

    static JsonObject registry() {
        try (InputStream in = UnifiedPlatform.class.getResourceAsStream("/META-INF/oneclient-unified/components.json")) {
            if (in == null) throw new IllegalStateException("No integrated component registry");
            return new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) { throw new IllegalStateException(e); }
    }

    static Map<String, JsonObject> entries(JsonObject registry) {
        Map<String, JsonObject> result = new LinkedHashMap<>();
        registry.getAsJsonObject("entrypoints").entrySet().forEach(e -> result.put(e.getKey(), e.getValue().getAsJsonObject()));
        return result;
    }

    static ModContainer component(ModContainer combined, JsonObject data) {
        ModMetadata metadata = metadata(combined.getMetadata(), data);
        return proxy(ModContainer.class, (self, method, args) -> {
            switch (method.getName()) {
                case "getMetadata": return metadata;
                case "getContainingMod": return Optional.empty();
                case "getContainedMods": return Collections.emptyList();
                case "equals": return self == args[0];
                case "hashCode": return System.identityHashCode(self);
                case "toString": return "IntegratedComponent[" + metadata.getId() + "]";
                default: return invoke(combined, method, args);
            }
        });
    }

    private static ModMetadata metadata(ModMetadata fallback, JsonObject data) {
        return proxy(ModMetadata.class, (self, method, args) -> {
            switch (method.getName()) {
                case "getId": return text(data, "id", fallback.getId());
                case "getName": return DisplayBranding.text(text(data, "name", text(data, "id", fallback.getName())));
                case "getDescription": return DisplayBranding.text(text(data, "description", ""));
                case "getVersion": return Version.parse(text(data, "version", "0.0.0"));
                case "getProvides": return strings(data.get("provides"));
                case "getLicense": return strings(data.get("license"));
                case "getAuthors": return people(data.get("authors"));
                case "getContributors": return people(data.get("contributors"));
                case "getContact": return contact(data.getAsJsonObject("contact"));
                case "getIconPath": {
                    JsonElement icon = data.get("icon");
                    if (icon == null) return Optional.empty();
                    if (icon.isJsonPrimitive()) return Optional.of(icon.getAsString());
                    return icon.getAsJsonObject().entrySet().stream().findFirst().map(e -> e.getValue().getAsString());
                }
                case "containsCustomValue": case "containsCustomElement":
                    return data.has("custom") && data.getAsJsonObject("custom").has((String) args[0]);
                case "getCustomValue": {
                    JsonObject custom = data.getAsJsonObject("custom");
                    return custom != null && custom.has((String) args[0]) ? custom(custom.get((String) args[0])) : null;
                }
                case "getCustomValues": {
                    Map<String, CustomValue> values = new LinkedHashMap<>();
                    if (data.has("custom")) data.getAsJsonObject("custom").entrySet().forEach(e -> values.put(e.getKey(), custom(e.getValue())));
                    return Collections.unmodifiableMap(values);
                }
                case "toString": return "IntegratedMetadata[" + text(data, "id", "unknown") + "]";
                default: return invoke(fallback, method, args);
            }
        });
    }

    private static Collection<Person> people(JsonElement values) {
        List<Person> result = new ArrayList<>();
        if (values == null) return result;
        for (JsonElement person : values.getAsJsonArray()) {
            String name = person.isJsonPrimitive() ? person.getAsString() : text(person.getAsJsonObject(), "name", "");
            ContactInformation contact = contact(person.isJsonObject() ? person.getAsJsonObject().getAsJsonObject("contact") : null);
            result.add(proxy(Person.class, (self, method, args) -> method.getName().equals("getName") ? name : contact));
        }
        return Collections.unmodifiableList(result);
    }

    private static ContactInformation contact(JsonObject values) {
        Map<String, String> contacts = new LinkedHashMap<>();
        if (values != null) values.entrySet().forEach(e -> contacts.put(e.getKey(), e.getValue().getAsString()));
        return proxy(ContactInformation.class, (self, method, args) -> method.getName().equals("get")
                ? Optional.ofNullable(contacts.get((String) args[0])) : Collections.unmodifiableMap(contacts));
    }

    private static CustomValue custom(JsonElement value) {
        return proxy(CustomValue.class, (self, method, args) -> {
            switch (method.getName()) {
                case "getType": return value.isJsonNull() ? CustomValue.CvType.NULL : value.isJsonObject() ? CustomValue.CvType.OBJECT
                        : value.isJsonArray() ? CustomValue.CvType.ARRAY : value.getAsJsonPrimitive().isBoolean() ? CustomValue.CvType.BOOLEAN
                        : value.getAsJsonPrimitive().isNumber() ? CustomValue.CvType.NUMBER : CustomValue.CvType.STRING;
                case "getAsString": return value.getAsString();
                case "getAsBoolean": return value.getAsBoolean();
                case "getAsNumber": return value.getAsNumber();
                case "getAsObject": {
                    Map<String, CustomValue> map = new LinkedHashMap<>();
                    value.getAsJsonObject().entrySet().forEach(e -> map.put(e.getKey(), custom(e.getValue())));
                    return proxy(CustomValue.CvObject.class, (obj, m, a) -> {
                        switch (m.getName()) {
                            case "size": return map.size();
                            case "containsKey": return map.containsKey(a[0]);
                            case "get": return map.get(a[0]);
                            case "iterator": return Collections.unmodifiableMap(map).entrySet().iterator();
                            default: throw new UnsupportedOperationException(m.toString());
                        }
                    });
                }
                case "getAsArray": {
                    List<CustomValue> list = new ArrayList<>(); value.getAsJsonArray().forEach(e -> list.add(custom(e)));
                    return proxy(CustomValue.CvArray.class, (array, m, a) -> {
                        switch (m.getName()) {
                            case "size": return list.size();
                            case "get": return list.get((Integer) a[0]);
                            case "iterator": return Collections.unmodifiableList(list).iterator();
                            default: throw new UnsupportedOperationException(m.toString());
                        }
                    });
                }
                default: throw new UnsupportedOperationException(method.toString());
            }
        });
    }

    private static List<String> strings(JsonElement value) {
        if (value == null) return Collections.emptyList();
        if (value.isJsonPrimitive()) return Collections.singletonList(value.getAsString());
        List<String> result = new ArrayList<>(); value.getAsJsonArray().forEach(e -> result.add(e.getAsString())); return result;
    }
    private static String text(JsonObject object, String key, String fallback) { return object.has(key) ? object.get(key).getAsString() : fallback; }
    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, InvocationHandler handler) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (self, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                switch (method.getName()) {
                    case "equals": return self == args[0];
                    case "hashCode": return System.identityHashCode(self);
                    case "toString": return "UnifiedView[" + type.getSimpleName() + "]";
                    default: throw new UnsupportedOperationException(method.toString());
                }
            }
            return handler.invoke(self, method, args);
        });
    }
    private static Object invoke(Object target, Method method, Object[] args) throws Throwable {
        try { return method.invoke(target, args); } catch (InvocationTargetException e) { throw e.getCause(); }
    }
}
