package org.oneclient.unified.runtime;

import com.google.gson.JsonObject;
import net.fabricmc.loader.api.*;

/** Instantiates the integrated feature's original entrypoint with its component metadata. */
public final class UnifiedLanguageAdapter implements LanguageAdapter {
    @Override
    public <T> T create(ModContainer mod, String value, Class<T> type) throws LanguageAdapterException {
        try {
            JsonObject registry = UnifiedPlatform.registry();
            JsonObject entry = registry.getAsJsonObject("entrypoints").getAsJsonObject(value);
            if (entry == null) throw new IllegalArgumentException("Unknown unified entrypoint " + value);
            String component = entry.get("component").getAsString();
            ModContainer owner = UnifiedPlatform.loader().getModContainer(component).orElseThrow();
            String adapterId = entry.get("adapter").getAsString();
            LanguageAdapter adapter;
            if (adapterId.equals("default")) adapter = LanguageAdapter.getDefault();
            else {
                String className = adapterId.equals("kotlin") ? "net.fabricmc.language.kotlin.KotlinAdapter"
                        : registry.getAsJsonObject("languageAdapters").get(adapterId).getAsString();
                Class<?> implementation = Class.forName(className);
                try { adapter = (LanguageAdapter) implementation.getDeclaredConstructor().newInstance(); }
                catch (NoSuchMethodException e) { adapter = (LanguageAdapter) implementation.getField("INSTANCE").get(null); }
            }
            return adapter.create(owner, entry.get("value").getAsString(), type);
        } catch (LanguageAdapterException e) { throw e; }
        catch (Throwable e) { throw new LanguageAdapterException("Cannot initialize integrated entrypoint " + value, e); }
    }
}
