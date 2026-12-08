# MovePulse

Personal **Android** app for tracking trips, splitting the day into segments, and estimating kilometres and CO₂ emissions.

Designed as a sober, local-first personal tool that reflects what the day really looked like: no gamification, no points, no mandatory account.

---

## 1. Goal and philosophy

- **Personal and local-first**: location data, segments, presets and validation state are stored locally on the phone (Room / SQLite database).
- **End-of-day validation**: the app gathers the day's trips and offers a **consolidated view to validate**, rather than interrupting the user during their journeys.
- **Human control over segmentation**: auto-splitting proposes a first segmentation with distance, duration and average speed, and the user can **adjust the boundaries between segments with sliders**.
- **Simple manual catch-up**: when there is a GPS gap or something was forgotten, the user can add a segment manually with start time, end time, preset and distance.
- **Presets and fine-grained parameters**: each segment is attached to a preset (*My car*, *Someone else's car*, *TGV*, *Diesel train*, *Bike*, *Walking*, *Plane*) with contextual parameters such as the **number of passengers**.

---

## 2. Main user flow

1. **Collecting trips during the day**
   - The app collects timestamped points (and possibly Android motion signals) while a trip is happening.
2. **Day view and auto-splitting**
   - The user opens the view of a day (today or a previous day).
   - The app shows the **segments** detected during the day with: time range, distance (km), duration and **average speed (km/h)**.
3. **Adjusting segments with sliders**
   - The user can move the boundaries between adjacent segments with **sliders** (and split or merge a segment if needed).
   - Distance, duration and average speed of the affected segments are recomputed in real time.
4. **Manually adding a segment (catch-up / GPS gap)**
   - The user can create a new segment manually by entering:
     - **Start time** and **end time** (with a `start < end` consistency check and handling of overlaps with existing segments).
     - **Preset** at creation time (*My car*, *Someone else's car*, *TGV*, *Diesel train*, *Bike*, *Walking*, *Plane*) and its associated parameters (e.g. *number of passengers*).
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
4. ✅ **Step 4 — Real collection on Android and daily notification**
   - Hook up location/activity collection, handle Android permissions, and add the automatic end-of-day notification (configurable time + deep link to the day).
   - ✅ Foreground location service (Fused Location, one point every ~30 s / 10 m) writing to Room, with runtime permission handling.
   - ✅ Automatic trip detection from GPS (`AutoSegmenter`: walking vs vehicle from smoothed speed) that only fills free time, so manual edits are kept (⚙ → *Detect trips from GPS*).
   - ✅ Daily reminder notification (default 20:30, configurable in ⚙, rescheduled after reboot); tapping it opens the app. It uses an inexact alarm, so it can arrive up to about an hour late.
   - ✅ The reminder notification was seen firing on a real phone.
   - ⚠️ Not verified on a real trip yet: speed thresholds and battery use.
5. ⬜ **Step 5 — Summary, preset editing and export**
   - Add history and summaries (km and CO₂), editing of presets / CO₂ factors, and data export (JSON / CSV).
6. ⬜ **Step 6 — Reliable background recording**
   - Today the tracking service survives a swipe from the recent-apps list, but it is **not restarted after a phone reboot** (only the reminder is), and there is no way to check from the app that it is recording.
   - ⬜ Persist the "tracking enabled" setting and restart the location service automatically at boot.
   - ⬜ Ask for the *Allow all the time* location permission (needed by Android to start the service from the boot receiver) and explain why.
   - ⬜ Show the recording status in ⚙: last point recorded (HH:MM) and number of points today, plus a warning when tracking is expected but stopped.
   - ⬜ Handle being stopped by the system or by a force stop (detect it on next launch and tell the user there is a gap).
   - ⬜ **Tracking-off alerts** (event-driven; a "first unlock of the day" trigger is not possible because Android does not deliver `USER_PRESENT` to an app that is not running):
     - At **boot**: if tracking was enabled and is not running, try to restart it; if Android refuses or the permission is missing, post a notification "GPS tracking is off, tap to resume" (the tap reopens the app and restarts it).
     - **Morning watchdog** (alarm, default 07:00, configurable in ⚙): if tracking should be running but is stopped, or the phone's location setting is off, post **one notification per day** (silent when everything is fine).
     - **While recording**: notify immediately if the phone's location is switched off.
     - The 20:30 reminder can mention how long tracking was off today.
   - ⬜ Tune the detection thresholds and battery use after real-trip feedback.
