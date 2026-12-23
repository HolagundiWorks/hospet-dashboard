# ARLU

**The Architect's Launcher**

Your day, by the sky.

A landscape Android launcher for a Samsung Galaxy M11 used as a desk dashboard. The interface follows Material 3 dark: Google Sans Flex, flat tonal surfaces, 4dp corners and Material icons, built with Material Components for Android (Material 3). It displays local time, weather including forecast daily high and low, air quality, sun path, wind rose, Panchānga, Moon phase, festivals and a Pomodoro timer.

The launcher rail switches between five screens. **Home** is the ambient dashboard. **Plan** holds a one-line briefing, the daily focus timer, a task list, follow-ups, and site visits and meetings with a next-event countdown. **Health** holds hydration, looping [music](assets/Sounds-LICENSE.md) for work, jazz and meditation (swipe the dial to choose, tap to play), individually enabled exercise and break reminders (stretch at 10:15, 14:15 and 18:15, walk at 12:15 and 17:15, and screen breaks every two hours from 9:20 to 19:20), and three animated [breathing exercises](docs/breathing-case-study.md) for focus, calming down and everyday practice. **Archi Calc** is the architect's calculator. **Notes** holds blank notes, site measurements (nos × length × breadth × height, totalled as count, running length, area or volume, in metric or imperial per note) and selection lists. Personal information is stored on the phone; no online calendar account is needed. **Backup**, in the dashboard settings, saves all of it as one file in Downloads/ARLU and restores it from such a file. **Send to PC**, offered after saving a backup or a note's PDF, sends the file over Wi-Fi to **ARLU Receive** on a Windows PC ([desktop](desktop); `Build-Receive.ps1` builds the app and its installer, `out\receive\ARLU Receive Setup.exe`, and needs [NSIS](https://nsis.sourceforge.io)); the PC has to accept each file, and its firewall has to let ARLU Receive in. Both ends speak the open [LocalSend protocol](https://github.com/localsend/protocol).

After nautical twilight, the night-sky glass theme highlights the local constellation stick figures through translucent, borderless, monochrome cards. On Android 12 and later, the sky is lightly softened beneath the cards, and text has a dark contrast halo for readability. The original theme is available from Dashboard settings and places constellation lines at 10% opacity in empty spaces around text and diagrams. Positions are calculated from J2000 catalog coordinates, the current time and Hospet's latitude and longitude. Only stars and lines above the local horizon are drawn. The view is north-up and stereographic, and the display clips the lowest sky near its edges. Actual visibility also depends on local observing conditions.

Aircraft reported near Hospet appear as moving aircraft icons on the dashboard. The projection is north-up, with equal scale for east and north. Aircraft positions are refreshed using ADS-B data, then animated from the reported ground speed and track until the observation expires. Empty or unavailable coverage leaves the dashboard clear. The keyless flight feed is polled every four minutes when idle and every 30 seconds when recent aircraft are found, with a daily request limit and rate-limit backoff.

## Archi Calc

The answer shows at the top, the entry directly below it, then the tape with the newest line first. Digits sit beside paired feet and inches, bracket and operator keys. Use × between dimensions for area or volume; bare numbers are metres. **=** saves a line to the tape, tapping a saved line brings it back, and tapping a result copies it. The rules are ported from [Archi-Calc](https://github.com/HolagundiWorks/Archi-Calc) (Apache-2.0), except that the minus key always subtracts.

## Build on Windows

The build also needs the Material Components and AndroidX libraries in `tools\libs`. `libs.txt` lists each file, its size and the address it comes from (Google's Maven repository and Maven Central; mostly Apache 2.0). `tools` is not committed, so a fresh clone has to download them first.

The project builds directly with the Android SDK and Java 17. Place a JDK 17 distribution and the Android SDK command-line build components in the following local directories:

```text
tools/jdk/<jdk distribution>/
tools/build-tools/android-14/
tools/platform/android-12/android.jar
```

The build-tools directory must contain `aapt2.exe`, `d8.bat`, `zipalign.exe` and `apksigner.bat`. These paths are used by the included PowerShell build script. Download the SDK components from the [Android developer website](https://developer.android.com/studio) and arrange them in this layout before running:

```powershell
.\Build-Dashboard.ps1
```

The build generates `ARLU.apk`, signed with a local development key. Existing installations require the original signing key for updates. The key, SDK files, build outputs, APKs and device screenshots are excluded from Git.

Install the APK using Android Debug Bridge:

```powershell
adb install -r ARLU.apk
```

Select **ARLU** as the default Home app in Android settings. The clock and weather have separate sections, a Today card shows the next appointment, priorities, focus and water and opens the Plan screen when tapped, and the Moon image and phase sit above the Panchānga column. Daily focus on the Plan screen is the circular Pomodoro timer with an eight-part ring inside it that fills as focus sessions finish, with the count under the time. Drag the outer focus ring clockwise to set a duration between zero and sixty minutes. Tap the time to start or pause, and double-tap it to reset to the selected duration. Changing the ring pauses the timer and prepares the selected duration.

The combined sun-path and wind diagram shows an illustrative architectural model, the calculated solar trajectory for Hospet, and animated three-dimensional streamlines around the walls and above the roofs. A small potential-flow solver uses the model's solid geometry and the reported incoming wind, with zero normal flow at the walls, roof and ground. A reduced-order wake model adds alternating, convecting eddies that expand and dissipate on the leeward side. This is an illustrative model of wake turbulence rather than a full viscous flow simulation. The airflow overlay is composited at 50% opacity. Arrows are blue below 25°C and red at 25°C or above, using the reported local air temperature. Drag the yellow sun across the dotted path to preview the corresponding time, azimuth, elevation and ground shadows. The model automatically uses dark materials and glowing windows after sunset, and returns to the light materials during daytime or a daytime preview. Tap the time label to return to the live sun, or the wind label to see its 24-hour wind rose. Tap the app-grid icon to open the drawer.

The timer ring is blue for focus and green for breaks. The settings icon opens dashboard preferences for the completion chime, automatic night dimming, night brightness, constellation background and aircraft display. The hydration reminder plays a gentle chime every 30 minutes from 8 AM to 8 PM IST, including both endpoints. A small "Drink water · +1 glass" prompt appears in the header for five minutes. Tapping it logs one glass and clears the reminder. Additional glasses are logged on the Health screen. The daily goal defaults to eight glasses and can be adjusted in settings. Counts are stored by Hospet date and the daily view resets at midnight IST. The reminder follows the phone's notification volume, silent mode and Do Not Disturb settings and is rescheduled after reboot. Panchānga shows the next two published events and an approximate Tithi ending when the sunrise Tithi matches the Matha's daily listing. Aircraft labels include reported altitude and heading or ground track when available.

## Data and assets

- [Open-Meteo](https://open-meteo.com/) supplies weather and modeled air quality.
- [Sri Raghavendra Swamy Matha](https://srsmatha.org/panchanga.php) supplies the daily Panchānga and [festival calendar](https://srsmatha.org/panchangadays.php).
- [NASA/JPL Horizons](https://ssd-api.jpl.nasa.gov/doc/horizons.html) supplies geocentric Sun and Moon longitude samples for the approximate Tithi ending, calculated by interpolating the next 12-degree lunar elongation boundary.
- [NASA Scientific Visualization Studio](https://svs.gsfc.nasa.gov/) supplies Moon imagery and metadata. The bundled metadata covers 2026 and 2027.
- [D3-Celestial](https://github.com/ofrohn/d3-celestial) by Olaf Frohn supplies the J2000 constellation line catalog. Its license is included in `assets/D3-Celestial-LICENSE.txt`.
- [adsb.lol](https://www.adsb.lol/docs/open-data/api) supplies reported aircraft positions under the [ODbL 1.0](https://opendatacommons.org/licenses/odbl/1-0/) data license. Coverage varies by receiver availability. The dashboard is intended for ambient viewing.
- [Material Symbols](https://github.com/google/material-design-icons) icons (Apache 2.0). IBM Plex fonts and Carbon licenses remain in `assets/`.

## Calculation checks

The included Java checks verify cardinal flight bearings, speed extrapolation, geographic offset, expiration, the local sky's day/night visibility and Orion projection, and the timer dial's full range and seam. They need no network connection or Android runtime:

```powershell
$jdk = (Get-ChildItem tools/jdk -Directory | Select-Object -First 1).FullName
New-Item -ItemType Directory -Force out/flight-test | Out-Null
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/FlightMotion.java tests/FlightMotionTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.FlightMotionTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/SkyProjection.java tests/SkyProjectionTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.SkyProjectionTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/TimerDial.java tests/TimerDialTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.TimerDialTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/BreathingPattern.java tests/BreathingPatternTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.BreathingPatternTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/BuildingWindFlow.java tests/BuildingWindFlowTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.BuildingWindFlowTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/HydrationSchedule.java tests/HydrationScheduleTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.HydrationScheduleTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/HydrationSchedule.java src/local/dashboard/WellnessSchedule.java tests/WellnessScheduleTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.WellnessScheduleTest
& "$jdk/bin/javac.exe" -d out/flight-test src/local/dashboard/ArchiCalc.java src/local/dashboard/Measurement.java tests/MeasurementTest.java
& "$jdk/bin/java.exe" -cp out/flight-test local.dashboard.MeasurementTest
```

## Developer

HolagundiWorks: https://github.com/HolagundiWorks
