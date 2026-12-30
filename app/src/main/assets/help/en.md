# FahrzeugCockpit – Help

## 1. Sign-in and first steps

FahrzeugCockpit displays vehicle data provided by the manufacturer and offers supported remote commands. The app works independently of Home Assistant.

### Sign in to MyOpel

1. Select the country of your MyOpel account. Germany is selected by default.
2. Tap “Sign in to MyOpel”.
3. Sign in on the official Opel website in your browser.
4. Allow the return to FahrzeugCockpit. If Android asks which app to open, select “FahrzeugCockpit”.

![Select the country in which your MyOpel account is registered](images/country.png)

![MyOpel browser sign-in with email address and account password](images/opel-login.png)

FahrzeugCockpit neither reads nor stores your MyOpel password. The access tokens needed for the connection are stored encrypted on your phone.

### Optional remote-control setup

Remote commands require additional authorization. Enter the current SMS code and your existing MyOpel remote-control PIN. This PIN is neither your account password nor your phone's unlock PIN.

You can skip setup and complete it later under “Settings → Set up remote control”.

Sign-in and remote-control authorization normally remain saved after restarting or updating the app.

## 2. Dashboard, LEDs and vehicle readings

Saved readings appear first at startup. The app then attempts to fetch new data. A visible reading therefore is not necessarily a new measurement.

![Dashboard – example during charging](images/main.png)

### Status indicators at the top left

- **Left LED:** Green means that vehicle data was fetched successfully. Grey means that the connection has not yet been confirmed or a fetch failed. It turns red when a server warning is displayed.
- **Right LED:** Green means that remote-control authorization has been set up. During data fetches and remote commands it flashes in sync with the activity indicator. Flashing does not confirm that a command has been executed.
- **Number:** Vehicle commands sent by FahrzeugCockpit today. Retries and automatic charge stops are included. Commands from other apps are not counted. Data fetches do not count as vehicle commands.

Stellantis recommends sending no more than 15 vehicle commands per day on average. A notice appears below the charge level after 15 counted commands. The daily count returns to zero the next day and the notice disappears. This display does not indicate a binding server-side limit.

Tap the area containing the LEDs and number to open a brief explanation.

### Yellow icons

Yellow indicates the last reported state. For example, a yellow “Lock” means that the vehicle is locked. A yellow “Climate stop” means that climate control is off.

The colour indicates a vehicle state regardless of whether the app caused it. Grey icons can also mean that the state is unknown.

### Vehicle readings

- **Charge level:** Reported state of charge of the traction battery.
- **Range:** The vehicle's estimate; it can change even without driving.
- **Outside temperature:** Temperature provided by the manufacturer, not cabin temperature.
- **Mileage:** Total vehicle mileage.
- **Last trip:** Distance supplied by the manufacturer. It need not match Trip 1 or Trip 2 in the vehicle.
- **SOH:** Traction battery health reported by the manufacturer. “SOH not available” appears if no usable value is supplied. The app does not calculate its own SOH.
- **12 V starter battery:** Percentage provided by the manufacturer. It does not establish battery lifespan or health.

## 3. Refreshing and background recording

### While the app is open

The app attempts a data fetch approximately every minute. Pulling down triggers an additional refresh.

This retrieves vehicle data from the manufacturer's service. **It does not send a wake-up command to the vehicle.**

### While the app is closed

Normal background recording is optional and disabled by default. Enable it under “Settings” and choose **15, 30 or 60 minutes**. Apply changes with “Save”.

![Settings – background recording and fetch interval](images/settings.png)

![Choose a fetch interval: 15, 30 or 60 minutes](images/interval.png)

Android may delay these requests. The selected interval is not a guaranteed schedule.

### During charge monitoring

A separate minute-monitoring service attempts a fetch approximately every minute. A persistent Android notification indicates that the service is active.

### Check the data timestamps

A successful server fetch does not guarantee a new measurement from the vehicle. The bottom of the dashboard shows the vehicle-data time and the last-fetch time.

Under “Android energy settings”, check background activity and battery optimization. Delays remain possible even when background activity is allowed.

![Check background activity and battery optimization](images/power.png)

## 4. Using remote commands

Tap the required command, review the confirmation dialog and confirm sending.

- **“Wake up”** sends a request for vehicle communication. It does not start the motor or climate control. New vehicle data may arrive with a delay.
- **“Climate start” and “Climate stop”** control supported preconditioning.
- **“Unlock” and “Lock”** send unlocking and locking commands respectively.
- **“Charge start” and “Charge stop”** control charging where supported by the vehicle and manufacturer services.
- **Horn and finder light** help you locate the vehicle.

“Sent”, “accepted” or “forwarded” does not yet mean that the vehicle has executed the command. Feedback appears under “Last command status”.

Repeatable commands allow up to three attempts in total under suitable conditions, spaced at least approximately one minute apart. Vehicle status is checked before a retry. Commands are not resent after an explicit rejection or a failed status check. Horn and finder light are not repeated automatically.

## 5. Charge limits and automatic charge stop

### Vehicle-side 80% charge limit

This switch enables or disables a function supported by the vehicle. If supported and confirmed, the vehicle monitors its own charge limit.

The app cannot retrofit this vehicle function to older vehicles or vehicles without the necessary equipment.

### The app's variable charge limit

Set the target using plus and minus, then enable “Automatic charge stop”.

The app checks the reported charge level and can send a stop command when the target is reached. This requires working remote-control authorization and available manufacturer services.

During minute monitoring, checks run approximately every minute. Without that service, checks only occur during normal data fetches.

### Starting and ending charge monitoring

With background recording enabled, minute monitoring can start when charging is detected. If charging is first detected by a background fetch, a notification may ask you to open the app and start monitoring.

Monitoring ends when charging is confirmed to have stopped, after unsuccessful stop attempts, or at the planned maximum runtime of five hours. Android may end the service earlier.

You can stop it yourself using “Stop monitoring” in the Android notification.

### If the charge stop is not confirmed

Up to three stop attempts are allowed in total. A notification then asks you to check manually and minute monitoring is paused. Normal background fetches remain independent.

Server delays, outdated readings, missing internet access or Android restrictions can cause the target to be exceeded. **Automatic charge stop is not a guaranteed charge limit.**

Disabling background recording also disables automatic charge stop. The vehicle-side 80% limit remains independent.

## 6. Battery history and charging sessions

Battery history shows charge levels stored locally on your phone.

Use the date selector to choose a day, a custom From–to range or one of the offered periods. Use the arrows to move to the previous or next period.

### Colours and chart details

- Green indicates the other sections of battery history.
- Red indicates recorded charging sections. This marking is retained for later viewing.
- Touch the chart and move your finger horizontally to display the date, time and charge level.
- Details appear centred above the plot. Releasing your finger hides the details and marker.

The line is smoothed. Gaps do not contain additional measurements. Confirmed brief downward spikes may be filtered for display; the original data is retained.

### Current or last charge

Above the plot, the current or last recorded charge shows its starting value, ending value and increase in percentage points.

The increase describes the change in charge level, not a measured energy quantity in kWh. If readings from the actual charging start are missing, only the observed section can be evaluated.

### Clear history

After confirmation, “Clear battery history” removes the selected vehicle's entire saved history, regardless of the period currently displayed. New readings continue to be recorded afterwards.

## 7. Parking, status and limitations

### Last parking location

The map displays the last location reported by the manufacturer. Its timestamp and coordinates appear below the map. “Open in map app” passes the location to an installed map app.

The map uses OpenStreetMap. A displayed location does not guarantee that the vehicle is still there.

### Status and security

Door states, locking, boot, alarm and other information appear only where supplied by the manufacturer. Saved or missing readings do not establish the vehicle's current state.

### Vehicle, model year and services

Available functions depend on model generation, powertrain, telematics module, vehicle software, account country and enabled services, among other factors. Model year alone is not a reliable guarantee.

Older cellular modules may be affected by network shutdowns. A modern phone does not replace the vehicle's modem. Opel can check a particular vehicle's equipment using its VIN.

Required Connected Services must be enabled and subscribed to where applicable. The offer for your vehicle is what matters.

### Climate control

Requirements differ by vehicle specification. They may include ignition off, a locked vehicle and sufficient battery charge. Consult your vehicle's manual; there is no single minimum charge level for every Mokka variant.

Even with the appropriate services, not every vehicle supplies SOH and other readings in full.

## 8. Connection problems and logs

### If readings are missing or outdated

1. Check the vehicle-data time and last-fetch time at the bottom.
2. Pull down once to refresh and wait for feedback.
3. If needed, check whether manufacturer services are also affected in myOpel.

Rapid repeated refreshes or remote commands do not fix a server outage.

Timeouts and server errors can appear below the charge level. The warning remains until vehicle data is fetched successfully. Repeated server errors lead to longer fetch pauses; background recording remains enabled.

**HTTP 500 or 503 does not prove a block caused by excessive requests.** These codes can indicate other manufacturer-service problems.

A grey connection indicator does not automatically mean that you have been signed out. The app asks you to sign in again when the sign-in can no longer be renewed.

### Operating log

Under “Settings → Operating log” you can find:

- daily vehicle commands transmitted by this app;
- send attempts and command feedback;
- detected charging and cable events;
- recorded charging sessions with start, end and increase;
- important errors and changes in background monitoring.

![Operating log with daily count, charging events and command feedback](images/log.png)

Command events are kept for seven days. The additional technical event list is limited to 100 entries; recurring routine entries are reduced.

Use the log menu to share it, save it as a text file or clear the event list after confirmation. Daily counters, vehicle readings, battery history and settings are retained when clearing it.

### Diagnostic report

The diagnostic report adds technical information about app state, data fetches, sign-in and remote control. It assists troubleshooting and may also contain information about recorded application errors.

Check reports for personal information before sharing them.

## 9. Resetting remote control – NOK:MAXNBTOOLS

### When NOK:MAXNBTOOLS is displayed

Normal sign-in and vehicle-data reading work, but remote-control activation fails after the SMS code and PIN with NOK:MAXNBTOOLS.

The code is associated with a limit on registered devices or activations. Repeated SMS requests do not reliably resolve it.

The following procedure has been used successfully with myOpel. Labels and dialogs may differ by app version.

### Important before you begin

This resets **the security authorization for remote control**, not your Stellantis account by deleting it.

Existing trusted devices are removed. Remote control in other applications you use may then need to be set up again.

Have your account password, access to the registered phone number and your existing security PIN ready.

### 1. Reset local myOpel data

On your Android phone, open:

“Settings → Apps → myOpel → Storage” or “Storage and cache”.

Choose “Clear storage” or “Clear app data”. This removes the app data and settings stored locally in myOpel.

**Do not clear FahrzeugCockpit data for this procedure.**

Your vehicle association and booked services are stored in the manufacturer account. Do not select any function to delete the account or remove the vehicle.

### 2. Sign in to myOpel again

Open myOpel and sign in with your email address and account password.

Open the displayed security-authorization notice and tap “Sign in”.

### 3. Reset security authorization

Enter your existing four-digit security PIN.

Review the next dialog. If it announces removal of the previously trusted devices, confirm with “Reset”.

If a different dialog appears, cancel the procedure and clarify the message shown.

### 4. Confirm the SMS and set a PIN

Enter the newly received SMS code. Then set the four-digit security PIN and confirm it by entering it again. The successfully tested procedure allowed the previous PIN to be reused.

Complete the successful setup and wait for myOpel to load the services.

### 5. Authorize FahrzeugCockpit again

In FahrzeugCockpit, open:

“Settings → Set up remote control” or “Renew remote control”.

![Set up remote control again – request a new SMS code](images/remote-renew.png)

Use the new SMS code requested for this setup and the security PIN that is now valid.

If you use other applications with remote control, renew their authorization as needed.

If NOK:MAXNBTOOLS persists, avoid repeated registration attempts and contact Opel support.

## 10. Settings, updates and saved data

Under “Settings” you can change the language, selected vehicle, vehicle name and background recording, among other options. German and English are available.

![Change the vehicle's display name](images/name.png)

![Select a vehicle](images/vehicle.png)

### Updates

“⋮ → Check for updates” checks the published version and displays change notes.

![Update-check result – version number shown as an example](images/update.png)

The APK download opens in your browser. Open the downloaded file and confirm installation.

**Install updates over the existing app. Do not uninstall FahrzeugCockpit for an update**, so that sign-in, settings and saved data are retained.

An active charging monitor can resume after an update where Android allows it. Installation causes an interruption.

### Signing out and clearing data

“Sign out” removes the saved sign-in and remote-control authorization and ends background functions. Do not use it as the first step for a temporary server outage.

Clearing all app data or uninstalling can also remove local settings and saved histories.

Vehicle readings and battery history are stored locally on your phone. FahrzeugCockpit does not operate its own vehicle-data server. The app needs manufacturer services for data fetches and remote commands.
