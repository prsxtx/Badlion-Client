# BAC 0.4.0 Staging-Nachprüfung

Stand 15. Dezember 2026. Die Prüfungen fanden in einer lokalen Windows-x64-Umgebung statt.

## Minecraft 26.3

Der Prozessabbruch `0xC0000005` trat mit dem älteren und dem aktuellen Client beim Start des Menüs auf. Ein frischer Debuggerlauf zeigte eine unbehandelte Access Violation in `jvm.dll` und einen beschädigten beziehungsweise nicht vollständig abwickelbaren Stack. Der Debugger benennt die Stelle des Abbruchs. Daraus geht die fehlerauslösende Codezeile nicht hervor.

Der Abbruch ließ sich auf OpenGL und Vulkan, ohne BAC-Profil-Export und mit Temurin 25.0.5.1 wiederholen. Die Versuche mit größerem Thread-Stack, ohne ImmediatelyFast und ohne OneConfigs Übernahme nativer GUI-Meshes verhinderten ihn ebenfalls nicht zuverlässig. Die Änderungen an OneConfigs GUI-Renderer wurden aus dem Arbeitsstand entfernt.

Für die isolierte 26.3-Staging-Instanz verwendet die geprüfte Konfiguration das Vanilla-Hauptmenü. Die ersten erfolgreichen Starts dort und der abschließende Durchlauf auf je einer frischen OpenGL- und Vulkan-Instanz blieben stabil. Beide abschließenden Läufe exportierten das Profil, initialisierten OneConfig und liefen danach noch 45 Sekunden weiter. Die individuellen Dateifingerabdrücke und die beobachteten DLL-Hashes stimmten zwischen den beiden Backends überein. Das vollständige Badlion-Hauptmenü braucht eine eigene Korrektur. Die kleinere Änderung, nur die Spielervorschau auszublenden, scheiterte auf Vulkan.

Für den Referenzstart der Performance-Variante bleibt die schon früher festgestellte Inkompatibilität mit `iris-fabric-1.11.7+mc26.3.jar` berücksichtigt. Die Iris-Datei war bei den hier ausgewerteten Starts von 26.3 ausgenommen.

## Referenzprofile

Sieben Ed25519-signierte Windows-x64-Profile wurden aus lokalen Performance-Starts erstellt und mit dem in BAC eingebauten Schlüssel geprüft. Die Prüfsummen im Profil wurden gegen die exakten Client-JARs verglichen. Alle sieben Profile enthalten den vollständigen statischen Java-Dateisatz und beziehen sich auf dieselbe Java-25-Installation. Velocity akzeptiert in der lokalen Test-Suite alle sieben unveränderten Profile und weist Berichte ohne den Modul-Image-Fingerabdruck ab.

| Versionen | Umfang |
|---|---|
| 1.8.9, 1.21.1, 1.21.10, 1.21.11, 26.1.2, 26.2 | Performance-Profil, Java 25, jeweilige exakte Client-JAR |
| 26.3 | Lokale Performance-Variante ohne die inkompatible Iris-Version, mit Vanilla-Hauptmenü |

Die Profile prüfen Dateiintegrität. Microsoft-Anmeldung und ein BAC-Sitzungsabgleich sind zusätzliche Prüfschritte.

## Multiplayer

Der lokale Velocity-Proxy startete im Online-Modus mit BAC und sieben signierten Profilen. Er lauscht auf `127.0.0.1:29443`. Seine Staging-Konfiguration sieht eine separate Legacy-Prüflobby und zwei geschützte Backends vor. Die separate HTTPS-Test-Sperrliste antwortete mit HTTP 200 über das für Staging ausgestellte Zertifikat.

Paper 26.3, ViaVersion, ViaBackwards, ViaRewind und LuckPerms liegen anhand ihrer veröffentlichten Prüfsummen geprüft für das Staging vor. Die drei Paper-Backends und authentifizierte Beitritte stehen bis zur EULA-Bestätigung und Anmeldung eines freigegebenen Minecraft-Java-Testkontos aus. Es gab in dieser Nachprüfung keine authentifizierte Spielsitzung.

Die Quellen und ausführbaren Schritte für das lokale Staging stehen in [BAC-STAGING.md](BAC-STAGING.md). Der produktive vServer blieb unverändert.
