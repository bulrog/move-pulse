# MovePulse

Personal **Android** app for tracking trips, splitting the day into segments, and estimating kilometres and CO₂ emissions.

Designed as a sober, local-first personal tool that reflects what the day really looked like: no gamification, no points, no mandatory account.

Privacy: everything stays on the phone, no network access — see [PRIVACY.md](PRIVACY.md). Google Play listing material: [store/](store/).

## TODO before publishing on Google Play

Details and ready-made answers for the Play Console are in [store/PLAY-CONSOLE.md](store/PLAY-CONSOLE.md).

- [ ] Put a real contact e-mail in `PRIVACY.md` and `store/listing-*.md` (replace `<CONTACT EMAIL>` / `<EMAIL DE CONTACT>`).
- [ ] Raise `targetSdk` / `compileSdk` (currently 34; Google requires a recent level for new apps, probably 36 — check the console) and retest.
- [ ] Add a short explanation dialog before the location permission request (Play policy: clear notice before the system prompt).
- [ ] Retake 4–6 full-resolution phone screenshots (crop 1080×2340 to 1080×2160, ratio ≤ 2:1) without private comments; replace `store/screenshots/` (the current ones come from the README, 400×789).
- [ ] Review the feature graphic `store/assets/feature-graphic.png` (quick draft).
- [ ] Create an upload key (keep the keystore **outside** the repo, back it up), enable Play App Signing, build an `.aab` (`./gradlew bundleRelease`).
- [ ] Set the version (`versionCode`, `versionName`, e.g. 1.0.0).
- [ ] Choose a licence for the repository (none yet).
- [ ] Create the Play developer account (one-off fee, identity check).
- [ ] Fill in the Play Console: listing, content rating, data safety, foreground-service (location) declaration with a short demo video.
- [ ] Internal test, then closed test with 12 testers for 14 days (personal accounts created recently), then request production access.

## Screenshots

Taken on a phone with real recorded days (11 Dec 2026). The bottom bar has four views: ➕ Entry (list or timeline), 📊 Stats, 🚗 Modes and ⚙️ Settings.

**Timeline** (Entry view, landscape) — the day as coloured blocks (one colour per mode); a ✎ marks a trip that has a comment. Hatched blocks are trips that could replace the car but are *not counted* in the modal shift (here a walk done for leisure). Boundaries between trips can be dragged.

![Timeline](docs/screenshots/timeline.png)

**Debug view** (🐞, without the bottom bar to leave room) — raw speed, smoothed speed, GPS accuracy and a map of the day's path (north up, scale shown), to understand why a trip was detected the way it was.

![Debug view](docs/screenshots/debug.png)

<table>
<tr>
<th align="center" width="20%">Day list</th>
<th align="center" width="20%">Edit a trip</th>
<th align="center" width="20%">Stats</th>
<th align="center" width="20%">Transport modes</th>
<th align="center" width="20%">Settings</th>
</tr>
<tr>
<td align="center" valign="top"><img src="docs/screenshots/day-list.png" alt="Day list" width="180"></td>
<td align="center" valign="top"><img src="docs/screenshots/segment.png" alt="Edit a trip" width="180"></td>
<td align="center" valign="top"><img src="docs/screenshots/stats.png" alt="Stats" width="180"></td>
<td align="center" valign="top"><img src="docs/screenshots/modes.png" alt="Transport modes" width="180"></td>
<td align="center" valign="top"><img src="docs/screenshots/settings.png" alt="Settings" width="180"></td>
</tr>
<tr>
<td valign="top"><sub>Entry view: total km and CO₂ of the day, trips in order, comments, hatched card = not counted in modal shift, <em>Day validated</em> mark</sub></td>
<td valign="top"><sub>Change the mode, passengers, split/merge, and the <b>Count in modal shift</b> switch</sub></td>
<td valign="top"><sub>CO₂ avoided compared with a combustion car, "+X %", per-mode totals, <em>Validated days only</em> switch</sub></td>
<td valign="top"><sub>Edit, hide or add modes; every change applies from a chosen date (History)</sub></td>
<td valign="top"><sub>Recording switch, daily reminder, export and import</sub></td>
</tr>
</table>

---

## 1. Goal and philosophy

- **Personal and local-first**: location data, segments, presets and validation state are stored locally on the phone (Room / SQLite database).
- **End-of-day validation**: the app gathers the day's trips and offers a **consolidated view to validate**, rather than interrupting the user during their journeys.
- **Human control over segmentation**: auto-splitting proposes a first segmentation with distance, duration and average speed, and the user can **adjust the start and end times of a trip with a slider** (opened from the trip, with Apply / Cancel).
- **Simple manual catch-up**: when there is a GPS gap or something was forgotten, the user can add a segment manually with start time, end time, preset and distance.
- **Presets and fine-grained parameters**: each segment is attached to a preset (*My car*, *Someone else's car*, *TGV*, *Diesel train*, *Bus*, *Metro / tram*, *Bike*, *Walking*, *Plane*) with contextual parameters such as the **number of passengers**.

---

## 2. Main user flow

1. **Collecting trips during the day**
   - The app collects timestamped points (and possibly Android motion signals) while a trip is happening.
2. **Day view and auto-splitting**
   - The user opens the view of a day (today or a previous day).
   - The app shows the **segments** detected during the day with: time range, distance (km), duration and **average speed (km/h)**.
3. **Adjusting segments with sliders**
   - The user opens a trip and taps its start or end time to move it with a **slider** (and can split or merge a segment if needed). A time shared with the neighbouring trip moves for both.
   - Distance, duration and average speed of the affected segments are recomputed in real time.
4. **Manually adding a segment (catch-up / GPS gap)**
   - The user can create a new segment manually by entering:
     - **Start time** and **end time** (with a `start < end` consistency check and handling of overlaps with existing segments).
     - **Preset** at creation time (*My car*, *Someone else's car*, *TGV*, *Diesel train*, *Bus*, *Metro / tram*, *Bike*, *Walking*, *Plane*) and its associated parameters (e.g. *number of passengers*).
     - **Distance in km**: computed if usable GPS points exist in the range, or **entered manually** (with an optional quick estimate based on duration and the typical average speed of the chosen preset) when GPS data is missing.
5. **Assigning the preset and parameters**
   - For each segment (automatic or manual), the user checks or chooses the **preset** and fills in contextual parameters (e.g. the **number of passengers**, `1` by default, for *My car* or *Someone else's car*).
6. **Validation, kilometres and CO₂ computation**
   - Once the day is validated, the app computes kilometres and CO₂ emissions per segment, per preset and for the whole day.
7. **Automatic end-of-day reminder notification**
   - A scheduled local notification (at a configurable time, **20:30** by default) reminds the user to review and validate the day's trips.
   - Tapping the notification opens the view of the day to validate directly.
8. **History and summary**
   - View totals (km and CO₂) per day, week or month, and the breakdown by preset.

---

## 3. Presets and CO₂ calculation rules

The emission factors below are a configurable baseline, meant to reflect the user's actual usage as closely as possible.

| Preset | Contextual parameter | Indicative calculation |
| :--- | :--- | :--- |
| **My car** | Number of passengers (`>= 1`) | `(distance_km * vehicle_factor_g_per_km) / passengers` |
| **Someone else's car** | Number of passengers (`>= 1`) | `(distance_km * third_party_car_factor_g_per_km) / passengers` |
| **TGV** | Optional (e.g. passengers = `1`) | `distance_km * tgv_factor_g_per_km` |
| **Diesel train** | Optional (e.g. passengers = `1`) | `distance_km * diesel_train_factor_g_per_km` |
| **Bike** | None | `0 g CO₂` (`distance_km` is still counted) |
| **Walking** | None | `0 g CO₂` (`distance_km` is still counted) |
| **Plane** | Optional | `distance_km * plane_factor_g_per_km` |

> Note: the emission-factor convention (emission **per vehicle** divided by the number of passengers vs emission **per passenger**) must be explicit in the data model and in the settings UI.

---

## 4. Architecture and planned tech stack

- **Platform**: Android only (developed in **Android Studio**).
- **Language and UI**: Kotlin + **Jetpack Compose** (starting from an *Empty Activity*).
- **Local persistence**: **Room** (SQLite) for points, segments, presets, validated days and settings.
- **Location and activity**: *Fused Location Provider* and/or *Activity Recognition*, with runtime permission handling and Android battery optimisation handling.
- **Scheduled reminders**: local scheduling (e.g. *WorkManager* / *AlarmManager*) with a dedicated notification channel and handling of the `POST_NOTIFICATIONS` permission (Android 13+).

---

## 5. Step-by-step action plan

Status legend: ✅ done · 🚧 in progress · ⬜ not started

1. ✅ **Step 1 — Scoping and data model**
   - Create the Room entities (`DayRecord`, `LocationPoint`, `TripSegment`, `TransportPreset`, `AppSettings`), the distance / speed / CO₂ calculation logic and the default presets.
   - ✅ Entities, default presets, calculations and unit tests. ✅ Room is wired in: segments, GPS points and the day validation are persisted (write-through from the `DayViewModel`). The mock data only seeds a day on its first launch.
2. ✅ **Step 2 — Day screen with mock data, sliders and manual entry**
   - Build the day view in Compose with segments, average speed, boundary-adjustment *sliders* and a manual segment form (start/end time, preset, distance).
   - ✅ List view with boundary sliders, split / merge / delete and a manual-add form with a time picker.
   - ✅ Landscape **timeline view**: colour per preset, pinch-zoom and pan, draggable boundary handles (also on edges next to no-data zones), tap on an empty spot to create an entry at the zoom step.
3. ✅ **Step 3 — Preset selector, passengers and day validation**
   - Finalise per-segment preset selection, the conditional *number of passengers* field, day validation and the display of km and CO₂ totals.
   - ✅ Preset selector, passengers, manual distance, CO₂ per segment, day summary (km, CO₂, per-preset breakdown), validation (gaps, overlaps, missing distances) with a *Validate day* button.
   - ✅ Per-segment preset selector and passengers stepper (edit sheet), manual distance when there is no GPS data.
4. 🚧 **Step 4 — Real collection on Android and daily notification**
   - Hook up location/activity collection, handle Android permissions, and add the automatic end-of-day notification (configurable time + deep link to the day).
   - ✅ Foreground location service (Fused Location, one point every ~30 s / 10 m) writing to Room, with runtime permission handling.
   - ✅ Automatic trip detection from GPS (`AutoSegmenter`: walking vs vehicle from smoothed speed) that only fills free time, so manual edits are kept (⚙ → *Detect trips from GPS*).
   - ✅ Daily reminder notification (default 20:30, configurable in ⚙, rescheduled after reboot); tapping it opens the app. It uses an inexact alarm, so it can arrive up to about an hour late.
   - ✅ The reminder notification was seen firing on a real phone.
   - ✅ First real trips recorded. Car detection works very well; walking detection is **too sensitive** (see section 6).
   - ✅ Mode detection rules (walking / running / cycling / car, filters against GPS drift and indoor wandering, short stops merged) — see section 6.3. Implemented and covered by unit tests on **synthetic recordings**; thresholds are **provisional** until real outings are available.
   - ✅ Gaps between segments are shown as *not moving* (the *no data* / *stationary* distinction was removed) and never block day validation (see section 6.1). New *Running* preset.
   - ✅ **Debug view**: the *Debug* button of the timeline shows, on the same time axis, the speed between GPS points (raw dots and the smoothed line used by the detector, with the 1.5 and 7 km/h thresholds), the accuracy of each point (with the 100 m limit), and a position cloud of the visible time window (relative metres, colour = accuracy, red ring = ignored). Pinch to zoom on a period to inspect it.
   - ⬜ **Validation on real outings** (needs recorded data, to be done when available — then tune the thresholds):
     - ⬜ a walking trip with a real purpose (e.g. to a shop, 500 m – 1 km), and a short round trip
     - ⬜ a run (jogging, > 7 km/h)
     - ⬜ a bike ride, including stops at traffic lights
     - ⬜ a car trip in dense traffic (slow, stop-and-go), to check it is not taken for running or cycling
     - ⬜ a day with long stationary periods (office, home) to check the *stationary* gaps
   - ✅ **Detection documented in the app** (transparency for anyone using it, and a reference for debugging without the conversation or the artifacts): ⚙ → *How detection works* lists the steps and the current thresholds (read from the code, so the page cannot go stale) and shows worked examples with charts (walk with a stop, wandering at home, coarse position fix, jog, car in a traffic jam). The examples use synthetic points but are run through the real detector, and unit tests (`MethodExamplesTest`) keep their outcomes true.
   - ⬜ Add examples from real outings to the in-app documentation (cycling, a walk) once recorded, and a chart for a real day (times and speeds only, no coordinates).
   - ⬜ Measure battery use (not measured yet).
5. 🚧 **Step 5 — History, summaries, preset editing and export** (split into small deliverables)
   - ✅ **5a. Browse the days** (needed to compare detection over several days of real outings):
     - ✅ `‹ Previous` / `Next ›` buttons above the day (never beyond today); the day shown is saved before switching.
     - ✅ Tap the date to open the **list of days** that have segments or GPS points (newest first): segments, km, CO₂, validated ✓, or "GPS points only, not analysed yet".
     - ✅ "Detect trips" / "Re-detect from GPS" / "Reset today" apply to the **day shown** (a day recorded but never opened can be analysed afterwards).
     - ✅ Checked on the phone: previous / next, the list of days and returning to today keep each day's data.
   - ✅ **5b. Summaries** (*Stats* button): week, month or all-time totals (km, minutes and CO₂ per mode), and what **modal shift avoided**.
     - A trip counts through a **“Count in modal shift” switch in its edit sheet** (offered for walking, running, bike and trains, i.e. modes that are not car or plane and emit less than the car per km). **Default: on for walking and bike, off for running and trains**; turn it off for a leisure walk or ride, or on for a run or a train trip that replaced the car. The choice is lost when trips are re-detected from GPS (manual edits are lost).
     - Avoided CO₂ = distance of those trips × the emission of **the “My car” reference, alone** (120 g/km, a combustion car; the Stats screen words it “by combustion car”, so keep “My car” as a combustion car and add an electric car as its own mode) − what they really emitted. It is shown in grams and as "**+X %** more CO₂ than you emitted in the period if you had gone by car", plus the reduction compared with doing all of those trips by car.
     - By default all days are counted, validated or not (the screen says how many are validated); the “Validated days only” switch of 5e restricts it. The reference car (“My car”) can be edited in ⚙ → Transport modes.
   - ✅ **5c. Preset editing** (⚙ → *Transport modes*): change the name, the CO₂ per km, the typical speed, *per vehicle (÷ passengers)* and *counts in modal shift by default* of any mode, **hide** a mode (no longer offered in the selectors; trips that use it keep it; "My car", the modal-shift reference, cannot be hidden) and **add** new modes (e.g. an e-scooter).
     - **Every edit of a mode is a version that applies from a date** (picked in a calendar; today by default; an earlier date corrects a wrong value). The version holds the **name, CO₂ per km, typical speed and the two options**. A trip uses the version of its day, in the day view, the day totals, the summaries (mode names too) and the modal-shift reference (the car of that day). Each mode has a **History** button listing the versions (date of effect, values, when it was edited) with a way to remove one. The values stored in the preset itself are those from before the first version. Hiding a mode is not versioned (it is a display choice).
     - Detection still assigns only the four built-in modes (My car, Bike, Walking, Running) from fixed speed rules; the typical speed of a mode is **not** used by it (only to estimate the distance of a manual trip without GPS). All other modes, including added ones, are chosen by hand. Explained in the in-app help (*Which modes are detected*).
     - Database version 6 (migrations keep all data). Built-in modes can only be hidden; **modes you add can be deleted** (after a confirmation), but not while a trip uses them: a pop-up lists the days that have trips with the mode and how many, so you can change them first (or hide the mode).
   - ✅ **5d. Export** (⚙ → *Export data*, Android share sheet): all days, as **JSON** (one file: transport modes with their versions, days with validation, totals and trips) or **CSV** (one line per trip, plus a second file with the GPS points). Each trip has its mode and name of that day, km, CO₂ and whether it counts in the modal shift. A checkbox **“Include GPS points” is on by default** (exact positions with time and accuracy, a warning is shown); when it is off no coordinate is exported. The JSON also holds what is needed to restore the app: the added modes (hidden or not) with their versions, the validation dates, each trip's manual modal-shift choice and the reminder time. The files are written to the app's cache folder and shared through a `FileProvider`.
     - ✅ **Export self-check**: after writing, the app **reads the file back from disk** and compares it with the stored data (JSON: trips, validated days, modes and their history, reminder, GPS points to 6 decimals; CSV: one line per trip / point). If anything differs the file is deleted and nothing is shared; otherwise the dialog says what was checked and a *Share* button appears. The import also refuses a damaged file before touching anything, so a bad file can never replace good data.
     - ✅ **Import** (⚙ → *Import data (JSON)*): reads a JSON export back. The file is fully checked first (made by MovePulse, supported version, known modes, valid dates); if anything is wrong nothing is changed and a message says why. A confirmation then states what is on the phone now and what the file holds, and that the current data will be **completely replaced** (trips, days and validations, GPS points, modes and their history, reminder time); it is done in one database transaction. Not exported, so not restored: the *Record trips (GPS)* switch (turn it on again after an import on a new phone). Only JSON can be imported (CSV is for analysis). An export made without GPS points imports without points.
   - ✅ **5e. "Validate day" and the summaries**: the *Stats* screen has a **“Validated days only” switch** (off by default, so all days are counted): on, the totals, the modal-shift figures and the mode breakdown use only the days you validated, and the screen says how many days that is. *Validate day* itself keeps its role: a confirmation mark (✓ in the list of days, included in the export and restored by the import) that is cleared by any edit of the day, so "validated" always means "unchanged since I checked it". It does **not lock** the day: editing stays possible, which simply removes the mark. Locking was considered and left out to keep the app simple.
   - ✅ **Optional comment on a trip**: a *Comment (optional)* field in the trip's edit sheet (one line of text, up to 200 characters). The list view shows it in italics under the trip; the timeline marks a commented block with ✎ (the text is too long for a block: open the trip to read it). Splitting a trip keeps the comment on the first half; merging joins both. It is part of the JSON export (restored by the import; files made before this feature import without comments) and of the trips CSV (last column). Like the modal-shift choice, it is lost when trips are re-detected from GPS. Database version 7 (the migration keeps all data).
   - ✅ **Safer time editing**: the list view no longer has sliders (they were too easy to move by accident, with no confirmation). Open a trip, tap *Start* or *End*: a dialog shows the time, a slider covering ±1 h around it, −1 / +1 min buttons and the possible range; nothing changes until **Apply** (Cancel keeps the trip as it was). The timeline's drag handles are unchanged. *Merge with next* is in the trip sheet.
   - ✅ **Navigation with a bottom bar** (same layout idea as the author's other app, Meat Pulse, but with MovePulse's purple colours): four views with emoji icons — ➕ **Entry** (day list or timeline; top bar: ➕ add a trip, 🕒/📋 timeline or list, 🐞 debug (timeline only), ❓ *How detection works* (pop-up), ⋮ menu with *Detect trips from GPS*, *Re-detect from GPS* and *Reset this day*, the three acting on the day shown), 📊 **Stats**, 🚗 **Modes** (transport modes) and ⚙️ **Settings** (*Record trips (GPS)*, daily reminder, *Export data*, *Import data*). In landscape (timeline) the bar is thinner and shows icons only. The old Stats button and ⚙ settings pop-up are gone.
   - ✅ **Languages (English / French)**: ⚙️ Settings → *Language*: **System** (follows the phone, the default), **Français** or **English**; the change is immediate. Every text of the app (screens, dialogs, notifications, the *How detection works* page with its examples, import/export messages, the names of the built-in transport modes) is in Android string resources: `res/values/strings.xml` (English, the default) and `res/values-fr/strings.xml`. Numbers and dates follow the language (decimal comma in French). **To add a language**: copy `values/strings.xml` to `values-xx/strings.xml` and translate it, add the code `xx` to `AppLanguage.supported` and its name to `AppLanguage.nativeName` (`AppLanguage.kt`); nothing else changes. Notes: a built-in mode keeps its English name in the database and is shown translated as long as its name has not been edited; names you typed, trip comments and the field names of the JSON/CSV export are not translated.
6. ⬜ **Step 6 — Reliable background recording**
   - Today the tracking service survives a swipe from the recent-apps list, but it is **not restarted after a phone reboot** (only the reminder is), and there is no way to check from the app that it is recording.
   - 🚧 Persist the "tracking enabled" setting and restart the location service automatically at boot. *Done:* the setting is stored (**ON by default**, cleared only by the user's switch) and the service is restarted at every app launch, so an update/reinstall no longer leaves recording off. *Left:* restart at boot.
   - ⬜ Ask for the *Allow all the time* location permission (needed by Android to start the service from the boot receiver) and explain why.
   - ⬜ Show the recording status in ⚙: last point recorded (HH:MM) and number of points today, plus a warning when tracking is expected but stopped.
   - ⬜ Handle being stopped by the system or by a force stop (detect it on next launch and tell the user there is a gap).
   - ⬜ **Tracking-off alerts** (event-driven; a "first unlock of the day" trigger is not possible because Android does not deliver `USER_PRESENT` to an app that is not running):
     - At **boot**: if tracking was enabled and is not running, try to restart it; if Android refuses or the permission is missing, post a notification "GPS tracking is off, tap to resume" (the tap reopens the app and restarts it).
     - **Morning watchdog** (alarm, default 07:00, configurable in ⚙): if tracking should be running but is stopped, or the phone's location setting is off, post **one notification per day** (silent when everything is fine).
     - **While recording**: notify immediately if the phone's location is switched off.
     - The 20:30 reminder can mention how long tracking was off today.
   - ⬜ Tune the detection thresholds and battery use after real-trip feedback.
7. ⬜ **Step 7 — Long-term data (several years)** *(planned, to be decided later)*
   - Measured on 11 Dec 2026: **~230 KB for 2 921 GPS points** over 4 days (~65 bytes per point, index included); 400–1 270 points per day. Estimate at ~1 000 points/day: **≈ 25 MB per year, ≈ 120 MB after 5 years**. Storage and speed are not a problem (screens read one day at a time through the timestamp index; the stats read trips, ~5 000 per year, not points). The real risks are below.
   - ⬜ **Automatic backup (most important).** Android deletes the database on uninstall or phone loss and `allowBackup` is off, so the manual export to Drive is the only copy. Add a scheduled export (weekly or monthly) to a folder chosen by the user, and a reminder when the last backup is old.
   - ⬜ **Export/import with GPS points on large data.** Both load every point in memory (`pointDao().all()`, then the whole JSON built or parsed with `org.json`): with ~1 million points this means a 100 MB+ file and a real risk of running out of memory. Stream the file (write and read point by point) or export the points one year at a time. Without GPS points there is no issue.
   - ⬜ **Privacy / retention.** Years of raw positions (home, work, habits) are very sensitive and the database is not encrypted; trips, km and CO₂ are enough for the statistics. Add a setting "keep GPS points for N months" (suggested default 12) that deletes or thins older points (trips are kept), possibly with a confirmation before the first deletion.
   - ⬜ Keep one test per database migration, and never add a "re-detect everything" action that reads all points at once.

---

## 6. Field notes from real trips

Observations from the first days of real recording (data read from the phone's database; only times and speeds are shown here).

### 6.1 Gaps without points are mostly stationary time

The location service only stores a point when the phone has moved by at least **10 m** (at most one point every 15–30 s). When the phone stays on a desk, no point is recorded at all. Over the first ~21 hours, 16 gaps longer than 10 minutes added up to about 1 065 minutes, and in about **849 of them (80 %)** the position before and after the gap was within 100 m, i.e. the phone had not really moved. A few gaps (e.g. ~380 m moved over 16–60 min with no point) can also come from Android's power saving delaying updates when the phone is idle with the screen off.

Consequence: the day view used to show every gap as **"No data"** and the validation refused to validate the day, although most of these gaps are simply time spent in one place.

Decision: a first version told *stationary* gaps (same position before and after, < 150 m) from *no data* gaps, but in practice the difference was not meaningful to the user and forced them to add a fake segment to validate a correct day. The distinction was **removed**: every gap is shown as *not moving* and does not block validation. Optionally record a low-frequency heartbeat point (every 5–10 min) so that "tracking was running" can be told apart from "tracking was off" (step 6).

### 6.2 Walking detection is too sensitive (GPS drift)

When the phone is stationary indoors the GPS position wanders by a few metres with poor accuracy (15–25 m). Those small jumps average ~2 km/h, just above the 1.5 km/h "still" threshold, so they are detected as short walking segments: 3 of the 5 walking segments in the sample were drift (path of 0.2–0.4 km but a net displacement of ~20 m). Car segments, in contrast, have a path length close to the straight-line distance.

Example below (evening of the first test day): the two long green bands in the middle are drift, the blue bands are real car trips (their points are above the chart range and drawn in red).

![Speed between consecutive GPS points, with the detected segments](docs/gps-speed-example.svg)

Candidate rule (not applied yet): accept a walking segment only if its **net displacement** is at least ~100–150 m and its path length is not much larger than that displacement; also ignore steps shorter than the reported accuracy.

### 6.3 Mode detection rules (implemented, provisional thresholds)

A first segmentation is built from movement, then each segment is classified from statistics of its smoothed speeds (median, 90th percentile, maximum). All thresholds live in one place in the code and are meant to be tuned on real recordings.

| Mode | Rule |
| :--- | :--- |
| Still | smoothed speed < 1.5 km/h |
| Walking | slow movement (< 7 km/h), mean speed ≥ 2.5 km/h |
| Running (new preset, 0 g CO₂) | median 7–13 km/h, 90th percentile ≤ 16, maximum ≤ 20 |
| Cycling | median ≥ 12 km/h and 90th percentile ≤ 35 (and not matching running) |
| Car | maximum > 35 km/h, or median > 25 km/h, or any other fast pattern |

Applied to every mode: a segment lasts at least 2 minutes and 100 m, and its positions must spread over at least **150 m** (largest distance between two points, so loops count but wandering in a house or shop does not). Stops of up to **5 minutes** do not split a trip of the same mode (a quick errand such as the bakery stays in one segment); a longer stop gives an outbound and a return segment. A slow crawl (e.g. creeping in a traffic jam, 3–5 km/h) of up to 5 minutes between two fast runs also stays inside the trip, otherwise the part after the crawl could be taken for a bike ride. The limit is `Thresholds.mergeStopMs`; GPS jitter bursts under a minute during a stop are ignored so they cannot restart the stop timer.

Known limits: a car in dense traffic (max < 20 km/h) looks like running or cycling; a fast downhill ride (> 35 km/h) looks like a car; very slow jogging (< 7 km/h) looks like walking. Android's activity recognition (accelerometer) could remove these confusions later. The mode can always be corrected by hand.

### 6.4 Coarse position fixes

The phone sometimes returns a coarse (network) fix with an accuracy of 200–600 m. It lands hundreds of metres from the real position and then jumps back at the next GPS fix, which looked like a 20–45 km/h trip while at the office (and broke the "stationary" test of the surrounding gap). Points with an accuracy of **100 m or more** (`MAX_ACCURACY_M`) are ignored for detection, distances and the stationary test; they stay stored. In the first two days 10 of 633 points had an accuracy above 100 m.

Later, a second look at 963 points showed that **an accuracy of exactly 100 m is a placeholder** for a coarse fix, not a measurement: only 5 points had that value (no other value between 100 and 110 m) and all 5 were out-and-back spikes of 167–722 m (4 on 8 Dec, 1 on 9 Dec). One of them, 427 m from home while the phone was indoors, made a fake 4-minute "walk" at 18:36, so the limit became "100 m or more" instead of "more than 100 m".

### 6.5 Long stops next to a trip

The median smoothing averages each speed with its 4 neighbours. A single interval of several minutes without movement (the phone idle) next to a fast run could therefore be averaged with fast neighbours and labelled "fast", gluing the stop to the trip: on 9 Dec a car trip started 7 minutes (and 0.4 km of jump) too early, and on 8 Dec the car seemed to leave 9 minutes before it did. Now the start and the end of a fast run are **trimmed while the raw speed between two points is below 1.5 km/h**.

Checked on the two recorded days with a copy of the algorithm: every car trip that was already right stayed identical, the shopping walk of 9 Dec stayed, the fake 18:36 walk disappeared, the 9 Dec car now starts at 18:47, and the first car of 8 Dec starts at 16:07 instead of 15:58. Options tried and rejected (accuracy limit of 50 m, smoothing that ignores long intervals, treating long still pairs as still in the smoothing, a general spike filter, a minimum number of pairs for a walk) are listed in the artifact. Unit tests `SpikeAndLongStopTest` reproduce both situations with synthetic points.
