# ARLU

**The Architect's Launcher**

Your day, by the sky.

A landscape Android launcher for a Samsung Galaxy M11 used as a desk dashboard. The interface follows Material 3 dark: Google Sans Flex, flat surfaces in Carbon's Gray 100 colours, 4dp corners and Material icons, built with Material Components for Android (Material 3). It displays local time, weather including forecast daily high and low, air quality, sun path, wind rose, Panchānga, Moon phase, festivals and a Pomodoro timer.

**ARTO** has the same tools as an ordinary app for an upright phone. See [ARTO](#arto).

The launcher rail switches between six screens and opens the calculator, which is an app of its own, as is the billing tool COBIT. **Backup**, **About** and the preferences are behind the settings icon at its foot.

- **Home** is the ambient dashboard: time, air quality, weather, sun path and wind, Panchānga, and the daily focus timer.
- **Plan** holds tasks, follow-ups, and site visits and meetings with a next-event countdown.
- **Health** holds hydration, looping [music](assets/Sounds-LICENSE.md) for work, jazz and meditation (swipe the dial to choose, tap to play), three animated [breathing exercises](docs/breathing-case-study.md) for focus, calming down and everyday practice, and individually enabled reminders: stretch at 10:15, 14:15 and 18:15, walk at 12:15 and 17:15, and screen breaks every two hours from 9:20 to 19:20.
- **Notes** holds blank notes, site measurements and selection lists, each of which can be saved as a PDF. A site measurement multiplies nos × length × breadth × height and totals the rows as count, running length, area or volume, in metric or imperial per note.
- **Site** measures work against the rate list of a contractor. See [Site measurements](#site-measurements).
- **Apps** lists the other apps on the phone.

Personal information is stored on the phone; no online calendar account is needed.

## ARTO

ARTO, Architectural Tools ([apps/arto](apps/arto)), is a separate Android app, `ARTO.apk`. It is not a launcher: it opens from its icon beside the phone's other apps and is laid out for an upright screen. Plan, Notes and Site are ARLU's, and Archi Calc is built in. There is no Health screen, no night sky and no aircraft.

- **Home** has the time with the tithi, which opens to show the whole Panchānga; one picture of the sun path with the weather, air quality and wind around it; and the daily focus timer.
- **City**, in its settings, sets the place for the weather, air quality, sun path and Panchānga. 95 Indian cities are on the phone, and any other place in India can be searched for online.
- **Panchānga** can be switched off. It is calculated on the phone for the chosen city (`Panchanga.java`: positions of the sun and moon after Meeus, Lahiri ayanamsa, values at sunrise), with months ending at the new moon or at the full moon. The Matha's published one for Karnataka can be chosen instead. The settings also link to the official [Rashtriya Panchang](https://packolkata.imd.gov.in/) of the Positional Astronomy Centre, India Meteorological Department, in 14 languages.

The calculation is checked against NASA/JPL Horizons for 2026 and 2027: tithis change within about 1.3 minutes of it. It has not been compared with the printed Rashtriya Panchang, and does not give the solar day numbers of the Tamil, Malayalam, Bengali or Odia calendars.

ARTO keeps its own data. A backup made by ARLU can be restored in ARTO, and the other way round.

## Security

- **On the phone** notes, site measurements, plans, the calculator tape, and COBIT's bills, clients and rates are encrypted with AES-256-GCM. The key is sealed by one in Android's key store that cannot leave the phone (`Vault.java`). Data from earlier versions is taken over once, after it was read back and compared. If the phone loses its key, as a reset of its security can cause, only a backup brings the data back.
- **On the network** the PC page is HTTPS only, TLS 1.2 or 1.3, with a self-signed certificate made on the phone (`Tls.java`, `SelfSigned.java`). No authority vouches for an address inside a home or office, so the browser warns once; the phone shows the certificate's SHA-256 fingerprint to compare. The page still needs the six-digit code.
- **Backups** are encrypted once a password is set under Backup (PBKDF2 with 200,000 rounds, AES-256-GCM). Without a password, whoever has the file can read it. A forgotten password cannot be recovered.
- PDFs, rate lists and measurement files that are sent to others are not encrypted.

## Keyboard

Text is typed on ARLU's own keyboard, which parts into two halves in landscape, one under each thumb. Android can also offer it to other apps as **ARLU keyboard**, once it is turned on in the phone's keyboard settings. It stores nothing.

## Voice

Press the **ARLU button** at the foot of the rail, then say a command. The microphone is on only while the panel is open. Speech is turned into words on the phone by [Vosk](https://alphacephei.com/vosk/) with its small Indian English model; no sound is stored or sent.

- Screens: "open Plan", "open Notes", "open site measurements", "open calculator", "go home"
- Entries: "add task call the plumber", "add follow-up tile samples", "add site visit at the temple", "new note the slab is wet", "new site measurement". A plan entry opens for checking and is stored by **Save**. A note opens already stored.
- Actions: "start focus", "pause focus", "add a glass of water", "start breathing", "play jazz", "stop music"

**Dictate**, in a blank note, adds any number of spoken sentences. The commands are listed in `VoiceCommand.java`.

## Site measurements

A contractor who uses COBIT sends the rate list of a finalised contract as a `.json` file.

1. Open the file with ARLU, share it to ARLU, or use **Open rate list** on the Site screen.
2. Tap **New measurement**, choose the list if there are several, and enter the project code the contractor gave.
3. Add items of work from the list and measure them on the calculator screen, in metric or imperial.
4. Tap **Send**. The same file, now with the measurements, goes to the contractor through WhatsApp, another app or the browser of a PC. COBIT checks it and makes the bill.

ARLU checks the code against the list. Whether the work belongs to the contractor is decided by COBIT, as two contractors can have the same code. The site measurement template in Notes is separate and unchanged.

Only the sizes an item needs are asked for, and a size the contractor fixed, such as a wall's thickness, is filled in. With **GPS** switched on, each measurement is sealed with its place and time; changing a size removes the tag. **Correction copy** keeps the original and highlights what was added, changed or taken out.

In Site and in Notes, a size box takes a calculation such as `2+3+(4×3)−6`. The result becomes the size, and the calculation is noted in the description.

## Use on PC

**Use on PC**, in the dashboard settings, serves ARLU to a browser on the same Wi-Fi, at the address and with the six-digit code the phone shows. Nothing is installed on the PC. **Home** is the dashboard with the Archi Calc calculator, **Notes** edits the notes and saves their PDFs, and **Files** downloads what ARLU has saved in Downloads/ARLU. A note being typed in on the phone cannot be changed from the PC at that moment.

The page follows the [Carbon Design System](https://carbondesignsystem.com/) and is one file, `assets/web.html`. It is served over HTTPS; see [Security](#security). It switches itself off after two hours without use.

## Backup

**Daily backup** is on from the start. On each day with changes it saves `ARLU daily` and the date in Downloads/ARLU, and keeps the last 30. **Connect**, beside Google Drive in the Backup popup, also keeps one file there up to date, `ARLU backup.json`. This needs the Google Drive app on the phone. Set a **Password** there to encrypt the files.

**Backup**, in the dashboard settings, saves notes, site measurements, plans, calculator tape, preferences, and COBIT's bills and item lists as one JSON file in Downloads/ARLU, and restores them from such a file. The running timer, focus counts and glasses of water are not included.

The Windows app ARLU Receive ([desktop](desktop)) is no longer needed. Its source is kept, but the phone no longer sends to it.

## Night sky

After nautical twilight Home can draw the local constellation stick figures behind its cards; turn on **Constellation background** in the dashboard settings. With **Night sky glass theme** on, the figures are brighter and show faintly through the cards. With it off they are fainter and the cards are solid. Positions are calculated from J2000 catalog coordinates, the current time and Hospet's latitude and longitude. Only stars and lines above the local horizon are drawn. The view is north-up and stereographic, and the display clips the lowest sky near its edges. Actual visibility also depends on local observing conditions.

## Aircraft

Aircraft reported near Hospet appear as moving aircraft icons on the dashboard. The projection is north-up, with equal scale for east and north. Aircraft positions are refreshed using ADS-B data, then animated from the reported ground speed and track until the observation expires. Empty or unavailable coverage leaves the dashboard clear. The keyless flight feed is polled every four minutes when idle and every 30 seconds when recent aircraft are found, with a daily request limit and rate-limit backoff.

## Archi Calc

Archi Calc ([apps/calculator](apps/calculator)) is a separate Android app, `ArchiCalc.apk`, that shares ARLU's look, calculation rules and signing key. The calculator button on the rail, its tile in Apps and "open calculator" all open it; its home button or Back returns to ARLU. ARLU includes its tape in backups, and hands over the tape kept from when the calculator was a part of ARLU. The two apps recognise each other by their signing key, so both have to be built with the same one.

The result, in metric and imperial, sits at the left above the tape, which keeps the newest line first. The entry sits at the right above the keys: digits, then paired feet and inches, bracket and operator keys. Use × between dimensions for area or volume; bare numbers are metres. **=** saves a line to the tape, tapping a saved line brings it back, and tapping a result copies it. The rules are ported from [Archi-Calc](https://github.com/HolagundiWorks/Archi-Calc) (Apache-2.0), except that the minus key always subtracts.

## COBIT

COBIT, the Contractor Billing Tool, is a separate Android app with a brand and a repository of its own: [HolagundiWorks/COBIT](https://github.com/HolagundiWorks/COBIT). It opens from its tile in Apps. ARLU's Backup includes its bills, item lists and contractor details if both apps are signed with the same key. Restoring puts those in the file in place of the ones on the phone; a backup made without COBIT leaves them alone.

## Build on Windows

The build also needs the Material Components and AndroidX libraries in `tools\libs`. `libs.txt` lists each file, its size and the address it comes from (Google's Maven repository and Maven Central; mostly Apache 2.0). `tools` is not committed, so a fresh clone has to download them first. Voice also needs [vosk-model-small-en-in-0.4.zip](https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip) (Apache 2.0), with the contents of its folder unpacked into `tools\voice\assets\voice-model`.

The project builds directly with the Android SDK and Java 17. Place a JDK 17 distribution and the Android SDK command-line build components in the following local directories:

```text
tools/jdk/<jdk distribution>/
tools/build-tools/android-14/
tools/platform/android-12/android.jar
```

The build-tools directory must contain `aapt2.exe`, `d8.bat`, `zipalign.exe` and `apksigner.bat`. These paths are used by the included PowerShell build script. Download the SDK components from the [Android developer website](https://developer.android.com/studio) and arrange them in this layout before running:

```powershell
.\Build-Dashboard.ps1
.\Build-Calculator.ps1
.\Build-Arto.ps1
```

The builds generate `ARLU.apk`, `ArchiCalc.apk` and `ARTO.apk`, signed with a local development key. Existing installations require the original signing key for updates. The key, SDK files, build outputs, APKs and device screenshots are excluded from Git.

Install the APKs using Android Debug Bridge:

```powershell
adb install -r ARLU.apk
adb install -r ArchiCalc.apk
adb install -r ARTO.apk
```

Select **ARLU** as the default Home app in Android settings. Daily focus on the Home screen is the circular Pomodoro timer with an eight-part ring inside it that fills as focus sessions finish, with the count under the time. Drag the outer focus ring clockwise to set a duration between zero and sixty minutes. Tap the time to start or pause, and double-tap it to reset to the selected duration. Changing the ring pauses the timer and prepares the selected duration.

The combined sun-path and wind diagram shows an illustrative architectural model, the calculated solar trajectory for Hospet, and animated three-dimensional streamlines around the walls and above the roofs. A small potential-flow solver uses the model's solid geometry and the reported incoming wind, with zero normal flow at the walls, roof and ground. A reduced-order wake model adds alternating, convecting eddies that expand and dissipate on the leeward side. This is an illustrative model of wake turbulence rather than a full viscous flow simulation. The airflow overlay is composited at 50% opacity. Arrows are blue below 25°C and red at 25°C or above, using the reported local air temperature. Drag the yellow sun across the dotted path to preview the corresponding time, azimuth, elevation and ground shadows. The model automatically uses dark materials and glowing windows after sunset, and returns to the light materials during daytime or a daytime preview. Tap the time label to return to the live sun, or the wind label to see its 24-hour wind rose. Tap the app-grid icon to open the drawer.

The timer ring is blue for focus and green for breaks. The settings icon opens dashboard preferences for the completion chime, automatic night dimming, night brightness, hydration, the night sky and aircraft display. The hydration reminder plays a gentle chime every 30 minutes from 8 AM to 8 PM IST, including both endpoints. A small "Drink water · +1 glass" prompt appears in the title bar of every screen for five minutes. Tapping it logs one glass and clears the reminder. Additional glasses are logged on the Health screen. The daily goal defaults to eight glasses and can be adjusted in settings. Counts are stored by Hospet date and the daily view resets at midnight IST. The reminder follows the phone's notification volume, silent mode and Do Not Disturb settings and is rescheduled after reboot. Panchānga shows the next two published events and an approximate Tithi ending when the sunrise Tithi matches the Matha's daily listing. Aircraft labels include reported altitude and heading or ground track when available.

## Data and assets

- [Open-Meteo](https://open-meteo.com/) supplies weather, modeled air quality and ARTO's city search, whose places are from [GeoNames](https://www.geonames.org/) (CC BY 4.0).
- [Sri Raghavendra Swamy Matha](https://srsmatha.org/panchanga.php) supplies the daily Panchānga and [festival calendar](https://srsmatha.org/panchangadays.php).
- [NASA/JPL Horizons](https://ssd-api.jpl.nasa.gov/doc/horizons.html) supplies geocentric Sun and Moon longitude samples for the approximate Tithi ending, calculated by interpolating the next 12-degree lunar elongation boundary.
- [NASA Scientific Visualization Studio](https://svs.gsfc.nasa.gov/) supplies Moon imagery and metadata. The bundled metadata covers 2026 and 2027.
- [D3-Celestial](https://github.com/ofrohn/d3-celestial) by Olaf Frohn supplies the J2000 constellation line catalog. Its license is included in `assets/D3-Celestial-LICENSE.txt`.
- [adsb.lol](https://www.adsb.lol/docs/open-data/api) supplies reported aircraft positions under the [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) data license. Coverage varies by receiver availability. The dashboard is intended for ambient viewing.
- [Vosk](https://github.com/alphacep/vosk-api) (Apache 2.0) and [JNA](https://github.com/java-native-access/jna) (Apache 2.0 or LGPL 2.1) turn speech into words.
- [Material Symbols](https://github.com/google/material-design-icons) icons (Apache 2.0) and [Google Sans Flex](assets/GoogleSansFlex-LICENSE.txt). Unused earlier fonts, such as IBM Plex, and Carbon licenses remain in `assets/`.

## Calculation checks

The Java checks in [tests](tests) cover the calculator, measurements, spoken commands, briefing, calculator tape, encryption and certificates, timer dial, breathing patterns, hydration and wellness schedules, flight motion, sky projection and building airflow. They need no network connection or phone. Run all three build scripts first, then:

```powershell
$jdk = (Get-ChildItem tools/jdk -Directory | Select-Object -First 1).FullName
$classes = 'out/dashboard/classes;out/calculator/classes;tools/platform/android-12/android.jar'
New-Item -ItemType Directory -Force out/tests | Out-Null
& "$jdk/bin/javac.exe" -encoding UTF-8 -cp $classes -d out/tests (Get-ChildItem tests/*.java).FullName
foreach ($test in Get-ChildItem tests/*.java) {
    & "$jdk/bin/java.exe" -cp "out/tests;$classes" "local.dashboard.$($test.BaseName)"
    if ($LASTEXITCODE -ne 0) { Write-Error "$($test.BaseName) failed" }
}
```

The Panchānga check is apart, as ARTO has classes of its own:

```powershell
New-Item -ItemType Directory -Force out/arto-test | Out-Null
& "$jdk/bin/javac.exe" -encoding UTF-8 -d out/arto-test apps/arto/src/local/dashboard/Panchanga.java tests/arto/PanchangaTest.java
& "$jdk/bin/java.exe" -cp out/arto-test local.dashboard.PanchangaTest tests/arto
```

## Developer

HolagundiWorks: https://github.com/HolagundiWorks
