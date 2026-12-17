# BAC-Architektur

| Komponente | Zuständigkeit |
|---|---|
| Launcher | Öffentliche Sperrliste, Auswahl des angemeldeten Minecraft-Kontos und Einsprüche |
| Client | Hintergrundprüfung der eigenen Spielinstallation und optionale lokale Windows-Messung |
| Velocity | Minecraft-Anmeldung, Freigabe geschützter Backends, Wiederholungsprüfungen, globale Sperrliste |
| Paper | Befristete Anzeige und Berechtigung, optionale lokale Beobachtungen, Replay-Aufnahme |
| Zentraldienst | Globale Fallentscheidungen, private Historie, verifizierte Einsprüche |
| Discord | Bedienoberfläche für Staff mit aktuell geprüftem Launcher-Rang und private Fallabfragen |
| Release | Ed25519-Profile pro Spielinstallation und Plugin-Builds |

```mermaid
flowchart LR
  Client -->|Minecraft-Anmeldung und Bericht| Velocity
  Velocity -->|befristete Freigabe| Paper
  Paper -->|Speicherbestätigung| Velocity
  Velocity -->|öffentliche Sperrliste via HTTPS| Service[Zentraldienst]
  Launcher -->|Sperrliste und Einspruch| Service
  Discord -->|interne Moderation| Service
  Profiles[Signierte Referenzprofile] --> Client
  Profiles --> Velocity
```

Der lokale Serverkandidat 0.2.2-rc.1 verwendet die vorhandenen Clientberichte. Die vier Paper-Beobachtungen laufen lokal. Die globale Moderation nutzt ausschließlich den Zentraldienst. [Sicherheitsregeln](BAC-SECURITY.md) · [Testbericht](BAC-TEST-REPORT.md)


## Ergänzungen in 0.3.0-rc.1

Velocity ordnet den Trust Level anhand des Startprofils und der laufenden Freigabe ein. Paper hält bis zu 1.024 Spielerzustände und bis zu 32 Bewegungs- oder Kampfmesspunkte pro Historie. Der Zentraldienst stellt das Staff-Dashboard für Sperren, Fallhistorie, Notizen und Einspruchsentscheidungen bereit.
