# BAC-Änderungen

## 0.2.2-rc.1

- Velocity befristet Freigaben bis zum tatsächlichen Sitzungs- und Profilablauf. HTTPS-Abrufe haben Fristen und Größenlimits für den vollständigen Antwortkörper.
- Paper bietet einen optionalen Beobachtungsmodus mit vier konfigurierbaren Prüfungen für Kampf, Bodenbewegung und Blockinteraktionen. `/bacreview` zeigt die zeitlich begrenzten Befunde.
- Paper-Replays enthalten TPS, Ping und die letzten Beobachtungen des ausgewählten Spielers. Der lokale Viewer zeigt Positionen isometrisch und prüft auf Wunsch die SHA-256-Datei. Der Proxy verarbeitet eine getrennte Speicherbestätigung.
- Der zentrale Dienst behält Sperren und Aufhebungen in einer Fallhistorie und nimmt pro aktivem Fall einen authentifizierten Einspruch an.
- Der Launcher enthält die Einspruchsmaske. Der Discord-Bot ergänzt Status, Fallabfrage, Verlauf und einen Hinweis auf den verifizierten Einspruch im Launcher.

## 0.2.1

Veröffentlichtes Serverpaket mit Velocity, Paper und sieben signierten Startprofilen. [Vorheriger Stand und Rollout](BAC-PLAN.md)


## 0.3.0-rc.1

- Acht lokale Checks mit Violations, Datenqualität und Staff-Modi.
- Trust Levels auf Velocity, widerrufbare Profile und strengere Anforderungen pro ausgewähltem Backend.
- Staff-Dashboard mit Launcher-Einmalcode, aktuellen Rollen, Fallnotizen und Einspruchsentscheidungen.
- Reparatur der verwalteten Client-JAR vor dem Start.
- Drehbare Replay-Ansicht mit interpolierten Positionen, Check-Filter, Ping und TPS.
