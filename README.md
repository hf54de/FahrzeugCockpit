# FahrzeugCockpit

## Deutsch

**Eine inoffizielle Android-App für Opel-Fahrzeuge mit übersichtlichen Fahrzeugdaten, Fernsteuerung und optionalem Batterieverlauf. Ein privates, nicht kommerzielles Community-Projekt.**

FahrzeugCockpit entstand aus dem Wunsch, die wichtigsten Fahrzeugdaten und Fernfunktionen übersichtlich und bequem in einer App zu bündeln – ergänzt um einen lokalen Batterieverlauf und eine individuell einstellbare Ladebegrenzung. Die App läuft unabhängig von Home Assistant. Die aktuelle Entwicklungsversion ist **0.4.42**. Die App unterstützt Deutsch und Englisch. Aktualisieren erfolgt durch Herunterziehen. Bei Fahrzeugabrufen und manuellen Fernbefehlen blinkt die rechte Status-LED synchron zum Lichteffekt. Die linke LED zeigt den Verbindungsstatus ohne Blinken an.

Copyright © 2026 **hf54de**. Siehe [COPYRIGHT.md](COPYRIGHT.md).

[Zum englischen Teil / English documentation](#english)

### APK herunterladen und installieren

**[FahrzeugCockpit.apk herunterladen](https://github.com/hf54de/FahrzeugCockpit/raw/refs/heads/main/APK/FahrzeugCockpit.apk)**

1. Die APK auf dem Android-Handy herunterladen und unter **Downloads** öffnen.
2. Falls Android danach fragt, die Installation aus dieser Quelle für den verwendeten Browser oder Dateimanager erlauben.
3. **Installieren** wählen und die App öffnen. Die Quellenfreigabe kann anschließend wieder ausgeschaltet werden.
4. Bei einem Update über die vorhandene Version installieren, **nicht vorher deinstallieren**. Bei gleicher App-Kennung und Signatur bleiben Anmeldung, Einstellungen und gespeicherte Daten erhalten.

Die fertige Test-App liegt im Ordner [APK](APK). Zum Installieren muss der Quellcode nicht selbst gebaut werden.

Beim Start wird das zuletzt ausgewählte Fahrzeug mit gespeicherten Werten und deren Zeitstempel wiederhergestellt, bevor die Fahrzeugliste abgefragt wird. Bei vorübergehenden Listenfehlern (Netzwerk, HTTP 429 oder 5xx) wird der Status dieses bekannten Fahrzeugs weiterhin direkt abgerufen. Der Listenfehler bleibt als Hinweis sichtbar. Gespeicherte Werte bestätigen keine aktuelle Verbindung.

Wiederholte Serverfehler führen zu gemeinsamen Abrufpausen von 5, 15, 30 und höchstens 60 Minuten. HTTP 429 bewirkt mindestens 15 Minuten Pause; längere `Retry-After`-Vorgaben werden beachtet. Ein erfolgreicher Abruf setzt die Fehlerzählung zurück. Die Hintergrundaufzeichnung bleibt dabei aktiviert. Das Betriebsprotokoll trennt Serveranfragen ohne Fahrzeugbefehl, vorbereitete Sendeversuche und tatsächlich gesendete Befehle.

### Updates

Unter **⋮ → Nach Updates suchen** prüft die App auf Wunsch, ob auf GitHub eine neuere Version verfügbar ist. Es gibt keine automatische oder regelmäßige Updateprüfung. Bei einem Update werden Versionsnummer, kurze Änderungshinweise und die Schaltfläche **Download im Browser** angezeigt.

Der Download öffnet sich im Browser. Die APK anschließend unter **Downloads** öffnen und über die vorhandene App installieren, ohne vorher zu deinstallieren. Android kann dafür eine Installationsfreigabe für den Browser oder Dateimanager verlangen. FahrzeugCockpit benötigt diese Berechtigung nicht mehr und lädt oder installiert die APK nicht selbst. Die bisherige eigene Prüfsummen- und Paketprüfung des APK-Downloads entfällt; Android prüft bei der Aktualisierung die zur installierten App passende Signatur. Bei einem passenden Update bleiben Anmeldung und lokale Daten erhalten.

Kurze Änderungsinfos werden beim Fund einer neueren Version im Update-Dialog angezeigt, passend zur App-Sprache. Sie stammen aus `app/src/main/assets/update-notes.json` und werden automatisch zusammen mit den Versionsdaten übertragen.

Die kleine Datei `APK/version.json` wird beim Build und beim Aufruf von **Repository-aktualisieren.bat** automatisch zur APK passend erzeugt. Die BAT überträgt beide Dateien im selben Commit; zusätzliche Eingaben oder ein GitHub Release sind nicht erforderlich. Die Versionsdatei enthält keine Konten- oder Fahrzeugdaten. Die Updateprüfung und der Download verbinden sich direkt mit GitHub.

Bei einem App-Update kann eine bereits laufende Minutenüberwachung nach der kurzen Installationsunterbrechung fortgesetzt werden. Fahrzeug, ursprüngliche Startzeit und Stoppversuchszähler bleiben gespeichert; die Laufzeitgrenze wird nicht zurückgesetzt. Bewusst beendete oder nach Fehlern pausierte Sitzungen bleiben beendet. Falls Android die Wiederaufnahme verhindert, fordert eine Benachrichtigung zum Öffnen der App auf.

### Statusanzeigen

Links neben dem zentrierten Fahrzeugnamen stehen zwei kleine LEDs ohne Beschriftung: links die Datenverbindung, rechts die eingerichtete Fernsteuerung. Grün bedeutet letzter Fahrzeugabruf erfolgreich beziehungsweise Fernsteuerungsfreigabe eingerichtet; Grau bedeutet nicht bestätigt, Abruf fehlgeschlagen oder noch nicht eingerichtet. Antippen einer LED zeigt eine kurze Erklärung. Gespeicherte Werte allein bestätigen keine aktuelle Datenverbindung. Eine grüne Fernsteuerungs-LED garantiert keine Befehlsausführung.

Bei einem manuell gesendeten Fernbefehl blinkt die rechte LED grün bis zum Abschluss, auch während geplanter Wiederholungen. Fehlt die Bestätigung, sind höchstens drei Versuche mit etwa einer Minute Mindestabstand vorgesehen. Bei eindeutiger Ablehnung gibt es keine Wiederholung. Eine fehlgeschlagene oder nicht ausreichend aktuelle Statusprüfung beendet den Vorgang ebenfalls ohne erneutes Senden. Vor einer Wiederholung wird der Fahrzeugstatus geprüft; ein aktueller, bestätigter Zielzustand beendet die Wiederholungen. Hupe und Finder-Licht werden nicht automatisch wiederholt. Bleibt der Erfolg unbestätigt, erscheint eine Meldung zum Prüfen des Fahrzeugstatus. Beim vollständigen Beenden der App werden ausstehende Wiederholungen abgebrochen.

### Funktionen

- Ladestand, Reichweite, Innenraumtemperatur, Kilometerstand, letzte Fahrt und Batteriegesundheit (SOH), soweit vom Fahrzeug geliefert.
- Ladeanschluss und Ladestatus sowie Fernbefehle für Aufwecken, Laden, Klimatisierung, Ver- und Entriegeln, Hupe und Finder-Licht – abhängig von Fahrzeug und freigeschalteten Diensten.
- Fahrzeugseitige **80-%-Ladegrenze**, soweit unterstützt.
- Optionales **variables Ladelimit** mit automatischem Ladestopp über das Handy.
- Optionaler lokaler **Batterieverlauf** mit Tagesansicht, frei wählbarem Zeitraum und Vorgaben für Woche, Monat, Quartal und Jahr. Der zuletzt gewählte Zeitraum bleibt gespeichert.
- Sofortige Anzeige der zuletzt gespeicherten Fahrzeugwerte mit Zeitstempeln sowie eine Karte des zuletzt gemeldeten Standorts.
- Lokale Diagnoseberichte und exportierbare Betriebsprotokolle.

Das Fahrzeugbild wird anhand der FIN aus den Herstellerdiensten geladen und nicht mit der APK mitgeliefert. Nicht jedes Fahrzeug stellt sämtliche Werte und Funktionen bereit.

### Voraussetzungen und Anmeldung

Benötigt werden **Android 8.0 oder neuer**, ein unterstütztes Opel-Fahrzeug im eigenen **MyOpel-Konto**, die für die gewünschten Funktionen aktivierten Connected Services sowie eine Internetverbindung. Das Fahrzeug benötigt eine funktionierende Mobilfunkverbindung; Baujahr und Erstzulassung allein sind keine sichere Kompatibilitätsangabe. Verfügbare Dienste und Vertragslaufzeiten lassen sich im [Opel Connect Store](https://connect.opel.de/) für das jeweilige Fahrzeug prüfen.

Ohne Anmeldung zeigt FahrzeugCockpit eine Anmeldeseite mit Länderauswahl und der Schaltfläche **Bei MyOpel anmelden**. Fahrzeugbild, Fahrzeugdaten und Steuerungskacheln erscheinen nach der Anmeldung.

1. Das Land des MyOpel-Kontos auswählen und **Bei MyOpel anmelden** antippen.
2. Auf der offiziellen Opel-/Stellantis-Seite im Handy-Browser anmelden. FahrzeugCockpit erhält und speichert das MyOpel-Passwort nicht.
3. Zur App zurückkehren; bei einer Rückfrage von Android **FahrzeugCockpit** für die Rückleitung auswählen.
4. Die Fernsteuerung bei Bedarf mit SMS-Code und der bereits vorhandenen Fernsteuerungs-PIN einrichten. Über **Später fortsetzen** kann dieser Schritt verschoben werden.

Wie bei MyOpel wird die Fernsteuerung separat freigeschaltet. Sie muss bei der Anmeldung nicht aktiviert werden und kann später eingerichtet werden. Die Ladeüberwachung ist ebenfalls optional. Hintergrundabfragen lassen sich vollständig deaktivieren oder mit einem wählbaren Intervall von **15, 30 oder 60 Minuten** nutzen. Ohne Hintergrundabfragen werden Daten weiterhin beim Öffnen und während der Nutzung der App aktualisiert; Herunterziehen stößt eine zusätzliche Aktualisierung an.

Zugangs- und Erneuerungstokens sowie Freigabedaten für die Fernsteuerung werden lokal mit Android-Keystore-gestützter Verschlüsselung gespeichert. Die Anmeldung bleibt normalerweise bei Neustarts und Updates erhalten. Ist eine erneute Anmeldung erforderlich, kann die App darauf auch per Android-Benachrichtigung hinweisen, sofern Benachrichtigungen erlaubt sind.

Bildschirmfotos sind in allen App-Ansichten möglich, einschließlich Anmeldung und Fernsteuerungseinrichtung.

### Sprache auswählen

Unter **⋮ → Einstellungen → Sprache / Language** kannst du **Deutsch** oder **English** auswählen. Die Oberfläche wird direkt auf die gewählte Sprache umgestellt. Die Auswahl bleibt auch nach dem Schließen und erneuten Öffnen der App gespeichert.

Die Sprachwahl gilt für Menüs, Fahrzeuganzeigen, Dialoge, Hilfe und neue Benachrichtigungen sowie für die Zahlen- und Datumsdarstellung. Bereits gespeicherte technische Protokolle und Diagnoseberichte behalten ihren ursprünglichen Text. Individuelle Fahrzeugnamen bleiben unverändert.

Die Sprache der offiziellen Opel-Anmeldeseite wird separat vom Hersteller bestimmt. Das Land deines MyOpel-Kontos und deine Anmeldung werden durch die Sprachwahl in FahrzeugCockpit nicht verändert.

### Hintergrundaufzeichnung und Ladeüberwachung

Die Hintergrundaufzeichnung ist **standardmäßig ausgeschaltet**. Sie kann unter **Einstellungen** aktiviert werden. Android kann Abrufe verzögern oder unterbinden; ein exaktes Intervall und eine lückenlose Aufzeichnung sind nicht garantiert. Die Hilfe enthält Hinweise zu den Energieeinstellungen des Handys.

Während des Ladens kann eine Minutenüberwachung mit sichtbarer Android-Benachrichtigung laufen. Sie endet spätestens nach fünf Stunden oder früher durch Android. Erkennt erst ein normaler Hintergrundabruf einen Ladevorgang, kann eine Benachrichtigung zum Öffnen der App und Starten der Minutenüberwachung auffordern.

Das variable Ladelimit benötigt Hintergrundaufzeichnung und eingerichtete Fernsteuerung. Es ist von der fahrzeugseitigen 80-%-Grenze getrennt: Beim Erreichen des Zielwerts sendet das Handy anhand frischer Fahrzeugdaten einen Ladestopp. Bei fehlgeschlagenem oder unbestätigtem Stopp sind insgesamt bis zu drei Versuche mit mindestens einer Minute Abstand und erneuter Datenprüfung vorgesehen. Android kann auch diese Wiederholungen verzögern. Nach drei erfolglosen oder unbestätigten Versuchen erscheint eine Benachrichtigung, und die Minutenüberwachung wird beendet. Die Pause bleibt gespeichert; normale Hintergrundabrufe laufen im eingestellten Intervall weiter. Zum erneuten Starten den automatischen Ladestopp aus- und wieder einschalten.

**Der handybasierte Ladestopp ist keine garantierte Ladebegrenzung im Fahrzeug.** Verspätete Werte oder Befehle können zu einer Überschreitung führen. Bei ausgeschaltetem Handy, erzwungenem Beenden oder fehlender Verbindung kann kein rechtzeitiger Stopp erfolgen. Das Ladeergebnis sollte während der Testphase kontrolliert werden.

### Batterieverlauf, Hilfe und Diagnoseberichte

Die durchgezogene, geglättete Linie verbindet vorhandene Messwerte. Längere Messlücken werden überwiegend waagerecht überbrückt; die Linie stellt keine zusätzlichen Messungen dar. Antippen oder waagerechtes Bewegen zeigt Datum, Uhrzeit und Ladestand eines gespeicherten Werts. Datum, Uhrzeit und Ladestand stehen zentriert in einer Zeile im vorhandenen Abstand oberhalb der Zeichenfläche. Angaben und Markierung verschwinden beim Loslassen; die Grafik behält ihre Position und Höhe. Die Blätterpfeile verschieben auch Von–bis-Zeiträume um ihre gesamte Länge; der letzte angezeigte Zeitraum kann teilweise in die Zukunft reichen. Kurze Einbrüche um mindestens fünf Prozentpunkte innerhalb von höchstens 30 Minuten werden nur in der Grafik ausgeblendet, wenn der Stand binnen 60 Minuten zum vorherigen Niveau zurückkehrt und ein weiterer Messwert dies bestätigt. Originaldaten bleiben gespeichert; die Ladeüberwachung verwendet unveränderte Herstellerwerte. Die Markierung folgt dem Finger ohne Einrasten; kleine senkrechte Abweichungen unterbrechen eine begonnene horizontale Bewegung nicht. Das Infofeld nennt den tatsächlichen Messzeitpunkt des zuletzt gespeicherten Werts. Es werden nur Daten angezeigt, die FahrzeugCockpit selbst erfasst hat; ein Verlauf aus Home Assistant wird nicht importiert.

**Batterieverlauf löschen** unter der Grafik löscht nach einer Sicherheitsabfrage den gesamten gespeicherten Verlauf des ausgewählten Fahrzeugs, unabhängig vom angezeigten Zeitraum. Neue Messungen werden anschließend wieder gespeichert.

Das Drei-Punkte-Menü enthält **Einstellungen**, **Nach Updates suchen** und **Hilfe**. Unter Einstellungen befinden sich unter anderem Fahrzeugauswahl, Fahrzeugname, Anmeldung, Fernsteuerung, Hintergrundaufzeichnung, Diagnosebericht und Lizenzhinweise. Manuelle Fernbefehle erscheinen im Betriebsprotokoll mit Sendeversuchen, empfangenen Zwischenmeldungen und Ergebnis. Die Liste bleibt auf 100 Ereignisse begrenzt. Im ⋮-Menü des Betriebsprotokolls stehen Teilen, Als Datei speichern und Protokoll löschen zur Verfügung. Beim Löschen wird nachgefragt; nur die Ereignisliste wird geleert, die aktuelle Zustandsübersicht bleibt sichtbar. Der aktuelle Diagnosebericht ist auch ohne Absturz abrufbar: zuerst eine verständliche Zusammenfassung, darunter technische Details zu Abrufen, SOH, Live-Verbindung und Fernbefehlen. Es wird nur der letzte Diagnosestand je Fahrzeug ersetzt; fehlende Werte erzeugen keine neuen Fehlerereignisse. Bis zu zehn gespeicherte Fehlerereignisse bleiben separat abrufbar. Diagnoseberichte und Betriebsprotokolle können geteilt oder als Textdatei im Downloadverzeichnis gespeichert werden. Vor öffentlichem Teilen prüfen; keine Passwörter, PINs, SMS-Codes oder Tokens veröffentlichen.

### Abhängigkeit von den Herstellerdiensten

FahrzeugCockpit ist wie MyOpel auf eine funktionierende Internetverbindung und die Verfügbarkeit der Stellantis-Dienste angewiesen. Störungen oder Verzögerungen dieser Dienste können Fahrzeugdaten und Fernbefehle beeinträchtigen. Die App schaltet keine zusätzlichen Herstellerberechtigungen frei und kann eine fehlende Fahrzeugverbindung nicht ersetzen.

Fahrzeugwerte und Verlauf werden lokal auf dem Handy gespeichert. Dieses Projekt betreibt keinen eigenen Anmelde- oder Telemetrieserver. Fahrzeugdaten und Fahrzeugbilder kommen vom Hersteller, Kartenkacheln von OpenStreetMap.

### Testprojekt, Urheberrecht und Lizenzen

FahrzeugCockpit ist kein offizielles Produkt von Opel oder Stellantis und wird von diesen nicht unterstützt oder empfohlen. **Die Nutzung dieser Testversion erfolgt auf eigene Verantwortung und eigenes Risiko.**

Teile der Anbindung basieren auf [HomeAssistant – Stellantis Vehicles](https://github.com/andreadegiovine/homeassistant-stellantis-vehicles). Dessen MIT-Lizenzhinweise bleiben erhalten. Für den eigenen FahrzeugCockpit-Code wurde noch keine projektweite Lizenz festgelegt. Weitere Angaben stehen in [COPYRIGHT.md](COPYRIGHT.md), [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) und im englischen Teil unten; dort sind auch Build-Anleitung und Repository-Aktualisierung beschrieben.

---

## English

Copyright © 2026 **hf54de**. See [COPYRIGHT.md](COPYRIGHT.md).

<p align="center">
  <img src="app/src/main/res/drawable-nodpi/ic_fahrzeugcockpit_logo.png" alt="FahrzeugCockpit logo" width="180">
</p>

**An unofficial Android app for Opel vehicles, featuring vehicle status, charging history and remote controls. A personal, non-commercial project.**

FahrzeugCockpit runs independently of Home Assistant. This repository contains the native Java Android application. The current development version is **0.4.42**. The user interface supports German and English. Pull down to refresh. The right status LED flashes with the activity indicator during vehicle fetches and manual remote commands. The left LED shows connection status without flashing. Choose **Einstellungen → Sprache / Language** (Settings → Language); the selection is saved.

This is an experimental community test project. It is not affiliated with or endorsed by Opel or Stellantis. **Use of this test version is at your own responsibility and risk.**

## APK download

**[Download FahrzeugCockpit.apk](https://github.com/hf54de/FahrzeugCockpit/raw/refs/heads/main/APK/FahrzeugCockpit.apk)**

The ready-to-install Android test app is stored directly in the [APK folder](APK). No separate GitHub Release is required. While this repository is private, downloads require an account with access to it.

## Screenshot

<p align="center">
  <img src="screenshots/overview.png" alt="FahrzeugCockpit overview showing battery level, vehicle information and remote controls" width="330">
</p>

The screenshot was supplied by the project owner. Values are examples from a particular vehicle; availability varies by vehicle and connected-services subscription.

On startup, the last selected vehicle, cached readings and their timestamps are restored before fetching the vehicle list. Transient catalog failures (network, HTTP 429 or 5xx) do not prevent direct status requests for that known vehicle. The catalog failure remains visible; cached readings do not confirm a live connection.

Repeated server errors cause shared request pauses of 5, 15, 30 and at most 60 minutes. HTTP 429 pauses requests for at least 15 minutes; longer `Retry-After` values are honored. Successful requests reset the error counter without changing background-recording preferences. The operating log distinguishes server requests without vehicle commands, prepared send attempts and transmitted commands.

## In-app updates

Open **⋮ → Check for updates** to check GitHub manually. There are no scheduled or automatic update checks. An available update shows its version, a short summary of changes in the selected app language, and a **Download in browser** button.

The download opens in your browser. Open the APK from **Downloads** and install it over the existing app without uninstalling first. Android may request installation permission for the browser or file manager. FahrzeugCockpit no longer needs that permission and does not download or install APK files itself. Its previous APK checksum and package checks no longer apply to browser downloads; Android checks that an update's signing certificate matches the installed app. Compatible updates retain your sign-in and local data.

The build and **Repository-aktualisieren.bat** automatically prepare `APK/version.json` together with the APK. The BAT uploads both in the same commit, with no extra input or separate GitHub Release. The version file contains no account or vehicle data. Update checks and downloads connect directly to GitHub.

An already running minute-monitoring session can resume after the brief app-update interruption. The vehicle, original start time and stop-attempt counters are preserved; updating does not reset the runtime limit. Explicitly ended or failure-paused sessions stay stopped. If Android blocks resuming, a notification asks you to open the app.

## Status indicators

Two small unlabeled LEDs sit to the left of the centered vehicle name: data connection on the left, remote-control authorization on the right. Green means the latest vehicle-data request succeeded or remote control is set up; gray means unconfirmed, request failed, or not set up. Tap either LED for an explanation. Cached values alone do not confirm a current connection. A green remote-control LED does not guarantee command execution.

While a manually requested remote command is pending, the right LED blinks green, including between retries. Missing confirmations allow up to three attempts at least about one minute apart. An explicit rejection prevents retries. A failed or insufficiently recent status check also ends the operation without resending. Vehicle status is checked before resending; a fresh observation confirming the target state ends the operation. Horn and finder lights are never automatically repeated. If success remains unconfirmed, a message asks you to check vehicle status. Fully closing the app cancels pending retries.

## Features

- Battery level, estimated range, interior temperature, odometer, last-trip distance and battery health where supplied by the vehicle.
- Charging connection and charging status.
- Remote wake-up, charging start/stop, climate start/stop, locking/unlocking, horn and finder lights, subject to vehicle support and service entitlement.
- Vehicle-side 80% charge-limit switch where supported.
- Optional variable charge limit with an automatic stop command when fresh vehicle readings meet the selected limit.
- Battery-history chart with day, custom date range, last week, month, quarter and year views. The last selected view is restored after restarting the app.
- Continuous smoothed chart with a touch cursor and date, time and charge level centered in one line within the existing space above the plot, leaving the curve unobstructed. Longer recording gaps remain mostly horizontal. The details and marker disappear when you lift your finger; the plot keeps its position and height. Navigation arrows also shift custom ranges by their full length; the last window can partly extend into the future. Short downward excursions of at least five percentage points within 30 minutes are hidden only in the chart after a return to the previous level within 60 minutes and a further confirming observation. Original readings remain stored and charge monitoring uses unmodified manufacturer values. The cursor follows your finger without snapping; vertical drift does not interrupt an established horizontal drag. The tooltip shows the actual measurement time of the last stored value. Connecting lines are a display convention, not additional measurements.
- Optional local background recording and visible minute monitoring while charging.
- Last reported parking location on an OpenStreetMap view.
- Cached last-known vehicle values, with timestamps.
- Local crash-report history and exportable background diagnostics.
- Multiple vehicles belonging to the same MyOpel account.

## Requirements

- Android 8.0 or later (API 26+).
- A supported Opel vehicle associated with your own MyOpel account.
- Connected services enabled for the functions you want to use. Availability can differ between vehicles, countries and subscriptions.
- An internet connection for new vehicle data and remote commands.

The current application is configured for MyOpel. Support for other Stellantis brands is not claimed.

## Installing a test APK

Download the ready-to-install test APK from the link above or from the `APK` folder. This is the app supplied by the project owner; you do not need to build the source code.

1. Download `APK/FahrzeugCockpit.apk` to your phone using the download link above.
2. Open it and allow installation from that download source if Android asks.
3. Install it over the previous version to retain local data and the saved session. Updates must use the same application ID and signing key.
4. Open FahrzeugCockpit.

## Sign-in and remote-control setup

1. Choose the country of your MyOpel account and tap **Bei MyOpel anmelden**.
2. Sign in on the official Opel/Stellantis page in your phone's browser. The app does not receive or store your MyOpel password.
3. Allow the redirect back to FahrzeugCockpit. If Android asks which app to open, choose FahrzeugCockpit.
4. When prompted, complete remote-control setup with the SMS code and the remote-control PIN already configured for your account. This PIN is different from your MyOpel password.

Access and refresh tokens and remote-authorization material are stored locally using encryption backed by Android Keystore. They are renewed automatically where possible. If a background fetch establishes that a new MyOpel login is required, the app can show an Android notification; tapping it opens the sign-in screen. Notifications must be permitted for that warning to appear.

A successful sign-in normally survives app restarts and APK updates. Do not uninstall the app merely to install an update.

## Settings and help

The top menu contains **Settings**, **Check for updates** and **Help**. Settings include language selection, vehicle selection, a custom vehicle name, account and remote-control actions, background recording, diagnostics and license notices.

Screenshots are allowed on all app screens, including sign-in and remote-control setup.

### Choosing a language

Open **⋮ → Settings → Language / Sprache** (in German: **Einstellungen → Sprache / Language**) and select **Deutsch** or **English**. The interface switches immediately, and your selection is retained after closing and reopening the app.

The selection applies to menus, vehicle displays, dialogs, help, new notifications, and number and date formatting. Previously saved technical logs and error reports retain their original text. Custom vehicle names are unchanged.

The manufacturer controls the language of the official Opel sign-in page separately. Changing FahrzeugCockpit's language does not change your MyOpel account country or saved sign-in.

## Background recording and charging automation

Background recording is **off by default**. When enabled in Settings, normal background requests are scheduled at a selectable interval of 15, 30 or 60 minutes. Android controls when these requests actually run, especially while the phone is idle. Exact intervals and gap-free recording are not guaranteed.

The Android energy-settings link reports available platform restrictions and opens system settings. Allow background activity or an appropriate battery-optimization exception if needed; option names differ by device. This still does not guarantee exact scheduling.

When charging is detected in the open app, a foreground service can monitor approximately once a minute with a visible notification. If a normal background request first detects charging, a notification can ask you to open the app to start minute monitoring. The monitoring session is limited to five hours or an earlier Android timeout. Android can delay or stop it. A powered-off phone, force-stopped app or missing connectivity cannot perform a timely stop.

The **variable automatic charge limit** is separate from the vehicle's own 80% limit. It requires background recording and remote-control setup. A stop decision uses fresh, dated charging data rather than cached dashboard values. For a failed or unconfirmed automatic stop, up to three attempts in total are permitted, with at least one minute between attempts and a new vehicle-data request before a retry. The attempt counter is persisted. A confirmed stop ends retries; after the final unsuccessful attempt a notification asks you to check the vehicle manually. Minute monitoring stops and stays paused until explicitly re-enabled; normal background recording continues at the configured interval. To restart, switch automatic charge stop off and on again. Platform restrictions may delay retries.

The phone-based automatic stop is not a guaranteed vehicle-side limit. Delayed readings or commands can cause the requested level to be exceeded. During testing, check the actual vehicle and charging result.

## Battery history

Tap the date below the chart to select a period. Rolling presets end at the current day when reopened; explicitly chosen dates remain fixed. Only readings collected by this app are available. No history is imported from Home Assistant.

**Batterieverlauf löschen** below the chart deletes the entire saved battery history for the selected vehicle after confirmation, regardless of the period currently displayed. Subsequent readings continue to be recorded.

## Feedback and diagnostics

When reporting a problem, include:

- App version, phone/Android version and the affected function.
- What you expected, what happened and approximately when.
- Whether the app was open, backgrounded or the screen was off.
- If useful, an exported report from **Settings → Diagnostic report** or **Settings → Operating log** (German: **Einstellungen → Diagnosebericht / Betriebsprotokoll**).

Manual remote commands appear in the operating log with send attempts, received progress stages and the outcome. The log remains limited to 100 events. Its ⋮ menu offers Share, Save as file and Clear log. Clearing requires confirmation and only removes the event list; the current status overview remains visible. The current diagnostic report is available without a crash: a plain-language summary appears first, followed by technical details about fetches, SOH, the live connection and remote commands. Only the latest diagnostic state per vehicle is overwritten; missing fields do not create new error events. Reports can be shared or saved as text files in Downloads. Up to ten saved error events remain accessible separately. The operating log keeps up to 100 technical events. These reports are designed not to include credentials or vehicle identifiers; review any attachment before posting it publicly. Do not submit passwords, SMS codes, PINs, access tokens or account data in GitHub issues.

Vehicle readings and history are stored on the phone. This project does not operate a separate login or telemetry server. Vehicle data and vehicle images are retrieved from the manufacturer; map tiles are loaded from OpenStreetMap.

## Building from source

The project uses native Android/Java with Java 11 source compatibility, compile/target SDK 37, Android Gradle Plugin 9.5.3 and the Gradle 9.6.0 wrapper. It has been built using Android Studio's bundled JBR.

1. Clone this repository and open it in a compatible Android Studio installation.
2. Install Android SDK Platform 37 and the build tools requested by the project. Set your Android SDK location through Android Studio or an ignored `local.properties` file.
3. Copy `app/src/main/assets/opel.example.json` to `app/src/main/assets/opel.json`.
4. Replace the client-configuration placeholders with the appropriate configuration for a client you are authorized to use. The example is not a working credential set. Keep the populated `opel.json` out of Git.
5. Build the debug APK.

Windows PowerShell, with the normal Android Studio installation path:

```powershell
Copy-Item app/src/main/assets/opel.example.json app/src/main/assets/opel.json
# Edit the copied file before building.
.\build.ps1 -ApkOnly
```

The script uses Android Studio's JBR at `C:\Program Files\Android\Android Studio\jbr` and the SDK under the current user's local application-data directory. Adjust these local paths if your installation differs. For a warmed local cache, `-Offline` is available. The first dependency download requires network access.

Alternatively, with a compatible JDK and Android SDK configured:

```sh
./gradlew :app:assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`. The PowerShell script also copies a versioned APK into the ignored `dist` directory.

Debug builds signed by another developer will generally not update an APK signed by the project owner. A signing key is not included in this repository.

### Tests

```powershell
.\build.ps1 -ApkOnly -UpdateTests
.\build.ps1 -ApkOnly -LanguageTests
.\build.ps1 -ApkOnly -AuthTests
.\build.ps1 -ApkOnly -AutomationTests
.\build.ps1 -ApkOnly -HistoryTests
```

These switches run the selected local JVM tests and build an APK. Instrumentation tests are in `app/src/androidTest` and need an isolated test device or emulator. Optional test-only dependencies can be prepared with `prepare-test-dependencies.ps1`; downloaded artifacts go into the ignored `test-repository` directory.

Do not run real-account device experiments as part of unattended test automation.

## Updating this repository from Windows

Double-click **`Repository-aktualisieren.bat`** in the project folder. It uses Git for Windows and the existing GitHub sign-in, stages the listed project paths, checks for excluded local files and credential-like material, asks you to enter a commit description, commits changed files using that exact text and pushes to `main`. A blank description cancels the update. The window stays open so you can read the result. It also retries pushing an existing local commit if the previous upload failed.

This updates source files, approved screenshots, `APK/FahrzeugCockpit.apk` and its matching `APK/version.json`. When local build metadata and the matching build output are available, the script refreshes that APK before uploading. It does not build the app automatically. If there is no local build, an existing repository APK is retained. Other APK files, local diagnostics, the populated API configuration and signing keys remain excluded. It does not force-push or automatically merge remote changes. If GitHub has newer changes, it stops so they can be reviewed and integrated first. Additional root-level files must be added explicitly to the publisher's path list. A local validation-only run is available with `./tools/Publish-Repository.ps1 -CheckOnly`; it stages and checks files but creates no commit and performs no upload.

## Credits and licensing

Parts of the authentication and vehicle integration are based on [HomeAssistant – Stellantis Vehicles](https://github.com/andreadegiovine/homeassistant-stellantis-vehicles) by andreadegiovine and contributors. Its MIT notice is preserved in `licenses/stellantis-integration-MIT.txt` and bundled in the app.

Test-only JSON-java code carries the notice in `licenses/JSON-java-LICENSE.txt`. Maps use © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). Manufacturer-provided data, images and marks retain their respective rights.

See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md). A project-wide license for the original FahrzeugCockpit code has not yet been selected; the third-party notices above continue to apply to their respective components.
