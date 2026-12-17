# BAC-Performance

## 0.3.0-rc.1

Lokaler Java-25-Lauf mit jeweils 2.000 simulierten Ticks nach 400 Aufwärmticks. Der Test misst die Modelle für Spielerzustand und Risiko. Er umfasst weder Minecraft-Prozesse noch Bukkit-Events, Weltabfragen, Netzverkehr oder reale Server-Ticks.

| Simulierte Spieler | Median in ms | p95 in ms | Maximum in ms |
|---:|---:|---:|---:|
| 10 | 0,0020 | 0,0329 | 0,1361 |
| 50 | 0,0025 | 0,0311 | 1,0177 |
| 100 | 0,0077 | 0,0298 | 0,1228 |
| 250 | 0,0419 | 0,0721 | 0,5829 |
| 500 | 0,0192 | 0,0407 | 0,6507 |
| 1.000 | 0,0317 | 0,0619 | 0,4359 |

Die JVM-Optimierung beeinflusst den Vergleich zwischen den aufeinanderfolgenden Laststufen. Diese Werte dienen zur Reproduktion einer synthetischen Last und erlauben keine Aussage über tatsächliche Tickdauer oder FPS.

Der separate HTTP-Test las für jede Stufe 100 Sperrlisten über Loopback. Der p95 lag zwischen 16,49 und 16,63 ms. Diese Messung enthält Netzwerk- und Laufzeitkosten des lokalen Rechners. Sie dient als Vergleichswert für den vollständigen API-Abruf und misst keine Datenbank-Abfragen. Rohdaten liegen in `http-blocklist-benchmark.csv`.

```powershell
java -cp 'integrations/badlion-anticheat/paper/target/classes;integrations/badlion-anticheat/paper/target/test-classes' org.badlion.anticheat.paper.DetectionBenchmark
node integrations/titans/src/service/cosmetics/test/bac-http-benchmark.mjs
```

## 0.2.2-rc.1

Der synthetische Benchmark erzeugte auf dem lokalen Windows-Rechner mit Node.js 26.3.1 aus 20.000 aktiven Testkonten je 100 Sperrlisten. Er verglich den bisherigen Pfad über die sortierte öffentliche Bannliste mit der direkten UUID-Ausgabe. Beide lieferten dieselben UUIDs.

| Pfad | Gesamtzeit | Durchschnitt je Aufruf |
|---|---:|---:|
| Öffentliche Bannliste sortieren und UUIDs extrahieren | 5.572,7 ms | 55,73 ms |
| UUIDs direkt ausgeben | 541,2 ms | 5,41 ms |

```powershell
node integrations/titans/src/service/cosmetics/test/bac-blocklist-benchmark.mjs
```

Die Messung betrifft den Response-Text im Dienst. Messreihen für FPS, Frametime, Paper-Tickdauer, Speicherverbrauch unter Spielserverlast und Leistung mit aktivem Windows-Monitor stehen aus.
