package org.badlion.client;

import java.lang.reflect.Method;
import java.util.UUID;
import org.badlion.titans.ServerAccount;

/** Live service authority for optional administrator features. No disk cache or launch flag grants access. */
public final class AdminFeatures {
    private AdminFeatures() {}

    private static final class Binding {
        static final Binding VALUE = load();
        final Object service, platform;
        final Method confirmed, identity, name, privacy;
        Binding() throws ReflectiveOperationException {
            Class<?> serviceClass = Class.forName("org.polyfrost.polyplus.client.titans.TitansService");
            Class<?> platformClass = Class.forName("org.polyfrost.polyplus.client.utils.ClientPlatform");
            service = serviceClass.getField("INSTANCE").get(null);
            platform = platformClass.getField("INSTANCE").get(null);
            confirmed = serviceClass.getMethod("getConfirmed");
            identity = platformClass.getMethod("localPlayerUuid");
            name = platformClass.getMethod("localPlayerName");
            privacy = Class.forName("org.polyfrost.polyplus.privacy.PrivacyConsent").getMethod("allowsOnlineServices");
        }
        static Binding load() {
            try { return new Binding(); }
            catch (ReflectiveOperationException | LinkageError unavailable) { return null; }
        }
    }

    public static boolean enabled() {
        return enabled(null);
    }

    public static boolean enabled(String module) {
        Binding binding = Binding.VALUE;
        if (binding == null) return false;
        try {
            if (!Boolean.TRUE.equals(binding.privacy.invoke(null))) return false;
            ServerAccount account = (ServerAccount) binding.confirmed.invoke(binding.service);
            return account != null && account.fresh() && account.rank().isAdministrator()
                && (module == null || account.moduleAllowed(module))
                && account.uuid().equals((UUID) binding.identity.invoke(binding.platform))
                && account.name().equalsIgnoreCase((String) binding.name.invoke(binding.platform));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return false;
        }
    }
}
