# Admin Combat

Die Optionen stehen bei aktueller Admin-Freigabe in PolyPlus unter Admin Combat sowie den Untergruppen Reach Filters, Velocity Filters, Combat Keybinds, Combat HUD und Combat Profiles bereit.

Reach bietet eine auswählbare Waffenliste mit Schwert, Axt und Stock, Sprint- und Bewegungsbedingungen, Spieler- und Mob-Ziele sowie Ausschlüsse für Teammitglieder und Freunde. Through Blocks und die bisherige Reichweiteneinstellung bleiben verfügbar.

Combo Mode startet nach einer Schadensmeldung für ein gerade angegriffenes Ziel. Das Zeitfenster ist von 100 bis 3000 ms einstellbar und beträgt anfangs 750 ms. Weitere bestätigte Treffer erneuern das Fenster. Ein Angriffsversuch allein startet es nicht. Nach Ablauf ist wieder ein normaler Treffer erforderlich. Neuere Minecraft-Versionen prüfen zusätzlich die Angreifer-ID der Schadensmeldung. Minecraft 1.8.9 übermittelt im Hurt-Ereignis keine Angreifer-ID, daher ordnet der Client es einem kürzlich angegriffenen Ziel zu. Ein gleichzeitiger fremder Treffer kann dort nicht sicher unterschieden werden.

Velocity bietet einzelne Waffenschalter, Ground Only und Air Only, einen Mindestimpuls in Blöcken pro Tick sowie eigene horizontale und vertikale Prozentwerte für Explosionen. Kleine Impulse unter der Schwelle bleiben vollständig erhalten. Die Prozentwerte skalieren die zusätzliche Bewegung und erhalten die Bewegung vor dem Impuls. Die bisherigen Eingabefilter Only Clicking und Only Target bleiben verfügbar.

Reach und Velocity besitzen jeweils die Tastenmodi Always, Hold und Toggle. Hold wirkt während des Tastendrucks, Toggle bis zum nächsten Tastendruck. Die Aktivierungstasten sind zunächst ungebunden. Der Status-HUD zeigt Aktivität oder den blockierenden Filter. Der Distanz-HUD zeigt ein anvisiertes, für Reach erlaubtes Ziel. Der Diagnose-HUD zeigt den letzten eingehenden und angewendeten Bewegungsimpuls. Texte werden pro Tick vorbereitet. Bei deaktivierten HUDs entfällt die zusätzliche Zielsuche.

Benannte Profile speichern Combat-Einstellungen einschließlich Tasten und HUD-Schaltern lokal. Save, Load, Delete, Next und Show verwalten bis zu 32 Profile. Ein Profilwechsel setzt laufende Combo-Fenster und Tastenzustände zurück. Welt-, Spieler- und Kontowechsel sowie Tod oder verlorene Admin-Freigabe setzen diese Zustände ebenfalls zurück.

Neue Filter und HUDs sind zunächst ausgeschaltet. Der Spielserver entscheidet weiterhin, ob ein gesendeter Treffer gültig ist.
