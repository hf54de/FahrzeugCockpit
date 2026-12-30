# FahrzeugCockpit – Hilfe

## 1. Anmeldung und erste Schritte

FahrzeugCockpit zeigt die vom Hersteller bereitgestellten Fahrzeugdaten und bietet unterstützte Fernbefehle. Die App arbeitet unabhängig von Home Assistant.

### Bei MyOpel anmelden

1. Wähle das Land deines MyOpel-Kontos. Deutschland ist vorausgewählt.
2. Tippe auf „Bei MyOpel anmelden“.
3. Melde dich auf der offiziellen Opel-Seite im Browser an.
4. Erlaube die Rückleitung zu FahrzeugCockpit. Wenn Android nach einer App fragt, wähle „FahrzeugCockpit“.

![Land auswählen, in dem dein MyOpel-Konto geführt wird](images/country.png)

![MyOpel-Anmeldung im Browser mit E-Mail-Adresse und Kontopasswort](images/opel-login.png)

Dein MyOpel-Passwort wird von FahrzeugCockpit weder gelesen noch gespeichert. Die benötigten Zugangstokens werden verschlüsselt auf dem Handy gespeichert.

### Fernsteuerung optional einrichten

Für Fernbefehle ist eine zusätzliche Freigabe erforderlich. Gib den aktuellen SMS-Code und deine bestehende MyOpel-Fernsteuerungs-PIN ein. Diese PIN ist weder dein Kontopasswort noch die Entsperr-PIN des Handys.

Du kannst die Einrichtung überspringen und später unter „Einstellungen → Fernsteuerung einrichten“ nachholen.

Anmeldung und Fernsteuerungsfreigabe bleiben normalerweise nach einem Neustart und einem App-Update erhalten.

## 2. Hauptansicht, LEDs und Fahrzeugwerte

Beim Start erscheinen zunächst gespeicherte Werte. Anschließend versucht die App, neue Daten abzurufen. Sichtbare Werte sind deshalb nicht automatisch gerade neu gemessen.

![Hauptansicht – Beispiel während eines Ladevorgangs](images/main.png)

### Die Statusanzeigen links oben

- **Linke LED:** Grün bedeutet, dass der Fahrzeugdatenabruf erfolgreich war. Grau bedeutet, dass die Verbindung noch nicht bestätigt oder ein Abruf fehlgeschlagen ist. Bei einer angezeigten Serverstörung wird sie rot.
- **Rechte LED:** Grün bedeutet, dass die Fernsteuerungsfreigabe eingerichtet ist. Während Datenabrufen und Fernbefehlen blinkt sie synchron zur Aktivitätsanzeige. Das Blinken bestätigt noch keine Befehlsausführung.
- **Zahl:** Heute von FahrzeugCockpit gesendete Fahrzeugbefehle. Wiederholungen und automatische Ladestopps zählen mit. Befehle anderer Apps werden nicht erfasst. Datenabrufe zählen nicht als Fahrzeugbefehle.

Stellantis empfiehlt, durchschnittlich höchstens 15 Fahrzeugbefehle pro Tag zu senden. Ab 15 gezählten Befehlen erscheint ein Hinweis unter der Ladestandanzeige. Am nächsten Tag beginnt die Tageszählung wieder bei null und der Hinweis verschwindet. Die Anzeige ist keine Auskunft über ein verbindliches serverseitiges Limit.

Tippe auf den Bereich mit LEDs und Zahl, um die kurze Erklärung zu öffnen.

### Gelbe Symbole

Gelb kennzeichnet den zuletzt gemeldeten Zustand. Beispielsweise bedeutet „Schließen“ in Gelb: Fahrzeug verriegelt. „Klima Stopp“ in Gelb bedeutet: Klimatisierung ausgeschaltet.

Die Farbe zeigt einen Fahrzeugzustand an, unabhängig davon, ob dieser durch die App ausgelöst wurde. Graue Symbole können auch einen unbekannten Zustand bedeuten.

### Die Fahrzeugwerte

- **Ladestand:** Gemeldeter Ladezustand der Antriebsbatterie.
- **Reichweite:** Schätzung des Fahrzeugs; sie kann sich auch ohne Fahrt verändern.
- **Außentemperatur:** Vom Hersteller gelieferter Temperaturwert, keine Innenraumtemperatur.
- **Km-Stand:** Gesamtkilometerstand des Fahrzeugs.
- **Letzte Fahrt:** Vom Hersteller bereitgestellte Fahrtstrecke. Sie muss nicht mit Trip 1 oder Trip 2 im Fahrzeug übereinstimmen.
- **SOH:** Vom Hersteller gemeldeter Gesundheitszustand der Antriebsbatterie. Ohne auswertbaren Wert steht „SOH nicht verfügbar“. Die App berechnet keinen eigenen SOH.
- **12-V-Starterbatterie:** Prozentwert aus den Herstellerdaten. Er ist kein Nachweis für die Lebensdauer oder den Gesundheitszustand der Batterie.

## 3. Aktualisieren und Hintergrundaufzeichnung

### Bei geöffneter App

Die App versucht ungefähr jede Minute einen Datenabruf. Herunterziehen stößt zusätzlich eine Aktualisierung an.

Dabei werden Fahrzeugdaten vom Herstellerdienst abgerufen. **Das ist kein Aufweckbefehl an das Fahrzeug.**

### Bei geschlossener App

Die normale Hintergrundaufzeichnung ist optional und standardmäßig ausgeschaltet. Unter „Einstellungen“ kannst du sie aktivieren und ein Intervall von **15, 30 oder 60 Minuten** wählen. Übernimm Änderungen mit „Speichern“.

![Einstellungen – Hintergrundaufzeichnung und Abrufintervall](images/settings.png)

![Abrufintervall wählen: 15, 30 oder 60 Minuten](images/interval.png)

Android kann diese Abrufe verzögern. Das eingestellte Intervall ist kein garantierter Takt.

### Während der Ladeüberwachung

Eine separat laufende Minutenüberwachung versucht ungefähr jede Minute einen Abruf. Eine dauerhafte Android-Benachrichtigung zeigt an, dass dieser Dienst aktiv ist.

### Datenstand beachten

Ein erfolgreicher Serverabruf garantiert keine neue Messung aus dem Fahrzeug. Unten in der Hauptansicht stehen die Zeitpunkte der Fahrzeugdaten und des letzten Abrufs.

Unter „Android-Energieeinstellungen“ kannst du Hintergrundaktivität und Akkuoptimierung prüfen. Auch bei erlaubter Hintergrundaktivität sind Verzögerungen möglich.

![Hintergrundaktivität und Akkuoptimierung prüfen](images/power.png)

## 4. Fernbefehle verwenden

Tippe auf den gewünschten Befehl, prüfe die Sicherheitsabfrage und bestätige das Senden.

- **„Aufwecken“** sendet eine Anfrage zur Fahrzeugkommunikation. Motor und Klimatisierung werden dadurch nicht eingeschaltet. Neue Fahrzeugdaten können verzögert eintreffen.
- **„Klima Start“ und „Klima Stopp“** steuern die unterstützte Vorklimatisierung.
- **„Öffnen“ und „Schließen“** senden einen Entriegelungs- beziehungsweise Verriegelungsbefehl.
- **„Laden Start“ und „Laden Stopp“** steuern den Ladevorgang, soweit Fahrzeug und Herstellerdienste dies unterstützen.
- **Hupe und Finder-Licht** helfen beim Auffinden des Fahrzeugs.

„Gesendet“, „angenommen“ oder „weitergeleitet“ bedeutet noch nicht, dass das Fahrzeug den Befehl ausgeführt hat. Die Rückmeldung erscheint unter „Letzter Befehlsstatus“.

Bei wiederholbaren Befehlen sind unter geeigneten Bedingungen insgesamt höchstens drei Versuche mit mindestens ungefähr einer Minute Abstand vorgesehen. Vor einer Wiederholung wird der Fahrzeugstatus geprüft. Nach einer eindeutigen Ablehnung oder fehlgeschlagenen Statusprüfung wird nicht erneut gesendet. Hupe und Finder-Licht werden nicht automatisch wiederholt.

## 5. Ladegrenzen und automatischer Ladestopp

### 80-%-Ladegrenze im Fahrzeug

Dieser Schalter aktiviert oder deaktiviert eine vom Fahrzeug unterstützte Funktion. Wenn sie unterstützt und bestätigt wird, überwacht das Fahrzeug seine Ladegrenze selbst.

Die App kann diese Fahrzeugfunktion bei älteren oder entsprechend ausgestatteten Fahrzeugen nicht nachrüsten.

### Variables Ladelimit der App

Stelle mit Plus und Minus den Zielwert ein und aktiviere „Automatischer Ladestopp“.

Die App prüft den gemeldeten Ladestand und kann beim Erreichen des Zielwerts einen Ladestopp senden. Dafür benötigt sie eine funktionierende Fernsteuerungsfreigabe und erreichbare Herstellerdienste.

Während der Minutenüberwachung erfolgt die Prüfung ungefähr jede Minute. Ohne diesen Dienst wird nur bei normalen Datenabrufen geprüft.

### Ladeüberwachung starten und beenden

Bei aktivierter Hintergrundaufzeichnung kann die Minutenüberwachung bei erkanntem Laden starten. Erkennt erst ein Hintergrundabruf den Ladevorgang, kann eine Benachrichtigung zum Öffnen der App und Starten der Überwachung auffordern.

Die Überwachung endet bei bestätigtem Ladeende, nach erfolglosen Stoppversuchen oder spätestens nach der vorgesehenen Laufzeit von fünf Stunden. Android kann den Dienst früher beenden.

Über „Überwachung beenden“ in der Android-Benachrichtigung kannst du sie selbst stoppen.

### Wenn der Ladestopp nicht bestätigt wird

Insgesamt sind höchstens drei Stoppversuche vorgesehen. Danach erscheint eine Benachrichtigung zum manuellen Prüfen und die Minutenüberwachung wird pausiert. Normale Hintergrundabrufe bleiben davon unabhängig.

Serververzögerungen, veraltete Fahrzeugwerte, fehlendes Internet oder Android-Beschränkungen können zu einer Überschreitung führen. **Der automatische Ladestopp ist keine garantierte Ladegrenze.**

Beim Ausschalten der Hintergrundaufzeichnung wird auch der automatische Ladestopp deaktiviert. Die fahrzeugseitige 80-%-Grenze bleibt davon unabhängig.

## 6. Batterieverlauf und Ladevorgänge

Der Batterieverlauf zeigt lokal auf dem Handy gespeicherte Ladestände.

Wähle über die Datumsauswahl einen Tag, einen eigenen Von–bis-Zeitraum oder einen der angebotenen Zeiträume. Mit den Pfeilen wechselst du zum vorherigen oder nächsten Zeitraum.

### Farben und Kurvendetails

- Grün kennzeichnet die übrigen Abschnitte des Batterieverlaufs.
- Rot kennzeichnet erfasste Ladeabschnitte. Diese Kennzeichnung bleibt für spätere Ansichten gespeichert.
- Berühre die Grafik und bewege den Finger waagerecht, um Datum, Uhrzeit und Ladestand anzuzeigen.
- Die Angaben erscheinen zentriert über der Grafik. Beim Loslassen verschwinden Angaben und Markierung.

Die Linie wird geglättet dargestellt. Messlücken enthalten keine zusätzlichen Messungen. Bestätigte kurze Einbrüche nach unten können für die Darstellung gefiltert werden; die Originaldaten bleiben erhalten.

### Aktuelle oder letzte Ladung

Über der Kurve steht die aktuelle oder letzte erfasste Ladung mit Anfangswert, Endwert und Zuwachs in Prozentpunkten.

Der Zuwachs beschreibt die Veränderung des Ladestands, keine gemessene Energiemenge in kWh. Fehlen Messwerte vom tatsächlichen Ladebeginn, kann nur der beobachtete Abschnitt ausgewertet werden.

### Verlauf löschen

„Batterieverlauf löschen“ entfernt nach einer Sicherheitsabfrage den gesamten gespeicherten Verlauf des ausgewählten Fahrzeugs. Dies gilt unabhängig vom gerade gewählten Zeitraum. Neue Werte werden anschließend weiter aufgezeichnet.

## 7. Parkplatz, Status und Einschränkungen

### Letzter Parkplatz

Die Karte zeigt den zuletzt vom Hersteller gemeldeten Standort. Standortzeit und Koordinaten stehen unter der Karte. „In Karten-App öffnen“ übergibt den Standort an eine installierte Karten-App.

Die Karte verwendet OpenStreetMap. Ein angezeigter Standort ist keine Zusage, dass sich das Fahrzeug weiterhin dort befindet.

### Status und Sicherheit

Türzustände, Verriegelung, Kofferraum, Alarm und weitere Angaben erscheinen nur, soweit sie vom Hersteller geliefert werden. Gespeicherte oder fehlende Werte sind kein Beweis für den aktuellen Zustand am Fahrzeug.

### Fahrzeug, Baujahr und Dienste

Der Funktionsumfang hängt unter anderem von Modellgeneration, Antrieb, Telematikmodul, Fahrzeugsoftware, Kontoland und aktivierten Diensten ab. Ein Baujahr allein ist keine verlässliche Zusage.

Ältere Mobilfunkmodule können von Netzabschaltungen betroffen sein. Ein modernes Handy ersetzt das Mobilfunkmodul im Auto nicht. Die Ausstattung des konkreten Fahrzeugs kann Opel anhand der FIN prüfen.

Erforderliche Connected Services müssen aktiviert und gegebenenfalls abonniert sein. Maßgeblich ist das Angebot für dein Fahrzeug.

### Klimatisierung

Die Voraussetzungen unterscheiden sich je nach Fahrzeugausführung. Dazu können ausgeschaltete Zündung, verriegeltes Fahrzeug und ein ausreichender Batterieladestand gehören. Beachte die Betriebsanleitung deines Fahrzeugs; ein einheitlicher Mindestladestand gilt nicht für alle Mokka-Ausführungen.

Auch bei passenden Diensten werden SOH und andere Werte nicht von jedem Fahrzeug vollständig übertragen.

## 8. Verbindungsprobleme und Protokolle

### Wenn Werte fehlen oder veraltet erscheinen

1. Prüfe unten den Zeitpunkt der Fahrzeugdaten und des letzten Abrufs.
2. Aktualisiere einmal durch Herunterziehen und warte auf die Rückmeldung.
3. Prüfe bei Bedarf, ob die Herstellerdienste auch in myOpel gestört sind.

Mehrfaches schnelles Aktualisieren oder Senden von Fernbefehlen behebt eine Serverstörung nicht.

Zeitüberschreitungen und Serverfehler können unter der Ladestandanzeige erscheinen. Der Hinweis bleibt bis zu einem erfolgreichen Fahrzeugdatenabruf sichtbar. Bei wiederholten Serverfehlern verlängert die App die Abrufpausen; die Hintergrundaufzeichnung bleibt eingeschaltet.

**HTTP 500 oder 503 beweist keine Sperre wegen zu vieler Anfragen.** Diese Codes können auch auf andere Störungen der Herstellerdienste hinweisen.

Ein grauer Verbindungsstatus bedeutet ebenfalls nicht automatisch, dass du abgemeldet bist. Bei tatsächlich nicht mehr erneuerbarer Anmeldung fordert die App zum erneuten Anmelden auf.

### Betriebsprotokoll

Unter „Einstellungen → Betriebsprotokoll“ findest du unter anderem:

- die täglich von dieser App gesendeten Fahrzeugbefehle;
- Sendeversuche und Befehlsrückmeldungen;
- erkannte Lade- und Kabelereignisse;
- erfasste Ladevorgänge mit Beginn, Ende und Zuwachs;
- wichtige Fehler und Änderungen der Hintergrundüberwachung.

![Betriebsprotokoll mit Tageszähler, Ladeereignissen und Befehlsrückmeldungen](images/log.png)

Befehlsereignisse werden sieben Tage aufbewahrt. Die zusätzliche technische Ereignisliste ist auf 100 Einträge begrenzt; wiederkehrende Routineeinträge werden reduziert.

Über das Menü im Protokoll kannst du es teilen, als Textdatei speichern oder die Ereignisliste nach Bestätigung löschen. Tageszähler, Fahrzeugwerte, Batterieverlauf und Einstellungen bleiben beim Löschen erhalten.

### Diagnosebericht

Der Diagnosebericht ergänzt technische Informationen zum App-Zustand, zu Datenabrufen, Anmeldung und Fernsteuerung. Er dient der Fehlersuche und kann auch Informationen zu erfassten Programmfehlern enthalten.

Prüfe Berichte vor dem Weitergeben auf persönliche Angaben.

## 9. Fernsteuerung zurücksetzen – NOK:MAXNBTOOLS

### Bei der Fehlermeldung NOK:MAXNBTOOLS

Die normale Anmeldung und das Lesen der Fahrzeugdaten funktionieren, aber die Freischaltung der Fernsteuerung scheitert nach SMS-Code und PIN mit NOK:MAXNBTOOLS.

Der Code wird mit einer Begrenzung registrierter Geräte beziehungsweise Aktivierungen in Verbindung gebracht. Wiederholte SMS-Anforderungen lösen dieses Problem nicht zuverlässig.

Der folgende Ablauf wurde erfolgreich mit myOpel verwendet. Die Bezeichnungen und Dialoge können sich je nach App-Version unterscheiden.

### Wichtig vor dem Beginn

Es geht um das Zurücksetzen der **Sicherheitsfreigabe für die Fernsteuerung**, nicht um das Löschen deines Stellantis-Kontos.

Bisherige vertrauenswürdige Geräte werden dabei entfernt. Anschließend kann die Fernsteuerung in anderen verwendeten Anwendungen erneut eingerichtet werden müssen.

Halte Kontopasswort, Zugriff auf deine hinterlegte Telefonnummer und die bisherige Sicherheits-PIN bereit.

### 1. Lokale Daten von myOpel zurücksetzen

Öffne auf dem Android-Handy:

„Einstellungen → Apps → myOpel → Speicher“ beziehungsweise „Speicher und Cache“.

Wähle „Speicherinhalt löschen“ oder „App-Daten löschen“. Dabei werden lokal in myOpel gespeicherte App-Daten und Einstellungen entfernt.

**Lösche dafür nicht die Daten von FahrzeugCockpit.**

Die Fahrzeugzuordnung und gebuchten Dienste sind im Herstellerkonto hinterlegt. Wähle keine Funktion zum Löschen des Kontos oder Entfernen des Fahrzeugs.

### 2. Wieder bei myOpel anmelden

Öffne myOpel und melde dich mit deiner E-Mail-Adresse und deinem Kontopasswort an.

Öffne den angezeigten Hinweis zur Sicherheitsfreigabe und tippe dort auf „Anmelden“.

### 3. Sicherheitsfreigabe zurücksetzen

Gib die bisherige vierstellige Sicherheits-PIN ein.

Prüfe den folgenden Dialog. Wenn er das Entfernen der bisherigen vertrauenswürdigen Geräte ankündigt, bestätige mit „Zurücksetzen“.

Erscheint ein anderer Dialog, brich den Vorgang ab und kläre die angezeigte Meldung.

### 4. SMS bestätigen und PIN festlegen

Gib den neu empfangenen SMS-Code ein. Lege anschließend die vierstellige Sicherheits-PIN fest und bestätige sie durch erneute Eingabe. Im erfolgreich erprobten Ablauf konnte die bisherige PIN wieder verwendet werden.

Schließe die erfolgreiche Einrichtung ab und warte, bis myOpel die Dienste geladen hat.

### 5. FahrzeugCockpit erneut freischalten

Öffne in FahrzeugCockpit:

„Einstellungen → Fernsteuerung einrichten“ beziehungsweise „Fernsteuerung erneuern“.

![Fernsteuerung erneut einrichten – neuen SMS-Code anfordern](images/remote-renew.png)

Verwende den dafür neu angeforderten SMS-Code und die jetzt gültige Sicherheits-PIN.

Falls du weitere Anwendungen mit Fernsteuerung verwendest, richte deren Freigabe bei Bedarf ebenfalls erneut ein.

Bleibt NOK:MAXNBTOOLS bestehen, vermeide weitere wiederholte Registrierungsversuche und wende dich an den Opel-Support.

## 10. Einstellungen, Updates und gespeicherte Daten

Unter „Einstellungen“ kannst du unter anderem Sprache, Fahrzeugauswahl, Fahrzeugname und Hintergrundaufzeichnung ändern. Deutsch und Englisch stehen zur Verfügung.

![Anzeigenamen des Fahrzeugs ändern](images/name.png)

![Fahrzeug auswählen](images/vehicle.png)

### Updates

„⋮ → Nach Updates suchen“ prüft die veröffentlichte Version und zeigt die Änderungshinweise.

![Ergebnis der Updateprüfung – Versionsnummer als Beispiel](images/update.png)

Der APK-Download erfolgt im Browser. Öffne anschließend die heruntergeladene Datei und bestätige die Installation.

**Installiere Updates über die vorhandene App. Deinstalliere FahrzeugCockpit dafür nicht**, damit Anmeldung, Einstellungen und gespeicherte Daten erhalten bleiben.

Eine laufende Ladeüberwachung kann nach einem Update fortgesetzt werden, soweit Android dies erlaubt. Während der Installation entsteht eine Unterbrechung.

### Abmelden und Daten löschen

„Abmelden“ entfernt die gespeicherte Anmeldung und Fernsteuerungsfreigabe und beendet die Hintergrundfunktionen. Verwende dies nicht als ersten Schritt bei einer vorübergehenden Serverstörung.

Das Löschen aller App-Daten oder eine Deinstallation kann auch lokale Einstellungen und gespeicherte Verläufe entfernen.

Fahrzeugwerte und Batterieverlauf werden lokal auf deinem Handy gespeichert. FahrzeugCockpit betreibt keinen eigenen Fahrzeugdatenserver. Für Datenabrufe und Fernbefehle benötigt die App die Herstellerdienste.
