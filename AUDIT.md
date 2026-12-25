# ClockWidget audit

## Implementation update · 24–25 December 2026

The numbered findings below describe the original revision. Source line references, build results and performance estimates in that section refer to `36f0f8f`.

| Findings | Changes |
|---|---|
| 1–3 | Patterns are formatted before saving. Repeated fields can have a blank skeleton. The scheduler reads unquoted fields directly and updates analog hands each minute. Calendar IDs are normalized before selection. |
| 4, 10 | Preset imports validate the entire version 1 file before merging, with confirmation for overwrites. The file size limit is 2 MiB. The editor previews drafts separately from saved settings. |
| 5–7, 11 | The service handles time and zone changes, schedules each widget independently and stops when the last widget disappears. Restore snapshots old settings before copying them to their new IDs. |
| 8–9 | Preview and widget rendering share the same code. Digital rendering uses a bounded scratch bitmap, one scanline and the output bitmap. Ink fitting includes shadows. The font catalog retains 1,935 families and occupies 174,860 bytes. |
| 12 | The app targets API 36 with minimum API 26. Its custom clock updater declares [specialUse](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use), subject to review for Google Play distribution. Tag builds require a release key and verify the APK against that key before publishing. |

**Results** — Debug and release assembly passed. Both local APKs verified with the debug certificate. All eight JVM tests and seven instrumentation tests passed, the latter on a fresh Android 16 emulator. Lint reported zero errors and 61 warnings, including 35 spelling notices in encoded font certificates. I also pinned a widget, selected Gregorian, switched to analog and saw the displayed time advance by a minute. An initial launcher error during startup prompted a fallback TextClock layout, which passed the Android RemoteViews inflation test.

**Performance** — For the same 1080 × 480 example with default effects, pixel-buffer allocation per digital redraw is now about 4.1 MiB, down from 55.4 MiB with a cached size. The calculation includes a 1096 × 496 scratch surface, a 1096-pixel scanline and the final output, all at four bytes per pixel. This is an allocation estimate. Peak memory, battery life, every launcher's behavior and older Android versions remain unmeasured.

**Reproducibility** — Run `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease` and `./gradlew connectedDebugAndroidTest` with an Android device or emulator. Tests live in [test](app/src/test/java/dev/iwsfutcmd/clockwidget) and [androidTest](app/src/androidTest/java/dev/iwsfutcmd/clockwidget). Pull requests run unit tests and lint and compile the instrumentation APK.

**Distribution** — Configure `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` in GitHub Actions for tagged versions. Manual releases without signing secrets are explicitly labeled debug-signed. An existing debug-signed installation may require uninstalling before switching to a stable signing key. Export presets before uninstalling.

## Original report · 22 December 2026 · main · `36f0f8f`

Android app, widget lifecycle, ICU formatting, rendering, presets, Gradle and release workflow

**Recommendation — fix the first four findings before distributing another build.** A single saved pattern can interrupt updates for every clock. Gregorian selection can throw, an analog face can stay still for hours, and an unrelated JSON file can replace saved presets. The largest performance opportunity is to stop rendering unchanged images.

**Build health** — Debug and release assembly succeeded. Android lint reported 0 errors and 95 warnings. Gradle found no automated tests. Both local APKs verified with the same Android Debug certificate.

| Priority | Finding | Evidence |
|---|---|---|
| High | 1. A format that ICU can display can break the updater and editor | Android ICU and preference probe |
| High | 2. Selecting Gregorian can crash configuration | Android ICU probe |
| High | 3. A hidden digital pattern controls analog hands | Scheduler probe |
| High | 4. Import can silently replace saved presets with unusable settings | Preset store probe |
| Medium | 5. Time changes can leave a stale display and schedule | Receiver bytecode and source |
| Medium | 6. A reboot can start an idle foreground service with zero clocks | Lifecycle trace |
| Medium | 7. One clock showing seconds forces work for all widgets | Scheduling and update trace |
| Medium | 8. Oversized bitmaps and main-thread work amplify rendering costs | Allocation model and source |
| Medium | 9. Preview size ignores the slider and the saved size can clip later text | Argument and cache trace |
| Medium | 10. Cancel can preserve live edits | Compose state trace |
| Medium | 11. Restored widgets can lose their settings | Storage and receiver trace |
| Conditional | 12. Release signing and the next target SDK need explicit decisions | CI and platform review |

I tested individual operations with Android Studio's API 36 Layoutlib on the host. The UI, launcher, and process-level consequences below are code-review findings. File references in the numbered findings use the [Kotlin source directory](app/src/main/java/dev/iwsfutcmd/clockwidget/) unless otherwise indicated.

## Fix before release

### 1. A valid display pattern can break future updates

**Try** `HH:mm / h:mm a` in an English locale. Android ICU formatted the input successfully, then `getSkeleton` threw `IllegalArgumentException` for conflicting hour fields. The same problem occurs with `yyyy yyyy`.

The focus handler assigns `currentPattern` **before** deriving the skeleton. The catch block restores the field from the already changed value. On pause the app saves it. Reopening the editor derives the skeleton without a guard, as does the service on the main thread while computing the next tick. A failure there occurs before the next callback is posted. The fallback dash in the renderer does not cover either path. Loading a preset also calls the failing operation directly.

**Fix** — Validate formatting and scheduling together before changing live state. If repeated fields are supported, use a safe scheduling fallback when a skeleton cannot be derived. Keep the previous value on error. Make the editor recover existing bad entries and isolate failures per widget. Test both manual entry and preset load with a second, healthy clock running.

**Trace** — [Config](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L619) lines 149–154, 211–240, 324–326 and 619–633 · [ClockPrefs](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockPrefs.kt#L126) 126–129 · [Service](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L100) 31–37, 100–106 and 125–131.

### 2. Gregorian selection passes the wrong identifier

The calendar picker obtains ICU calendar IDs and passes them directly to the Unicode locale builder. In the probe, the list included `gregorian`. Calling `setUnicodeLocaleKeyword("ca", "gregorian")` threw `IllformedLocaleException`. The corresponding BCP 47 value is `gregory`. The picker also compares the unconverted ID with the canonical value, so an existing selection can appear unchecked.

**Fix** — Keep the ICU ID for display names. Convert it with [ULocale.toUnicodeLocaleType](https://developer.android.com/reference/android/icu/util/ULocale#toUnicodeLocaleType(java.lang.String,%20java.lang.String)) for both comparison and assignment. Skip unmappable values and handle [builder errors](https://developer.android.com/reference/android/icu/util/ULocale.Builder). Round-trip every offered calendar, including `ethiopic-amete-alem` → `ethioaa`.

**Trace** — [Config](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L1227) 1227–1236 and 1292–1309.

### 3. Analog hands can stop for hours

Set a digital pattern, switch to Analog, then leave the screen on with only that widget. The app hides the pattern but keeps it in preferences. The service still uses it to choose the next wake-up. The analog renderer reads local time independently.

| Retained pattern | Next scheduled update from noon UTC on January 1 |
|---|---:|
| `HH:mm:ss` | 1 second |
| `HH:mm` | 1 minute |
| `yyyy-MM-dd` | 12 hours |
| `MMMM` | 24 hours |

Screen-on events or another faster widget can mask the fault. **Fix** — Choose the cadence from the clock type first. For a face with only hour and minute hands, update on the minute unless continuous movement is an explicit feature. Skip digital skeleton extraction and day probing for analog faces. Test each row both alone and alongside another widget.

**Trace** — [Config](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L487) 487–489 and 570–572 · [Service](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L90) 90–145 · [Analog renderer](app/src/main/java/dev/iwsfutcmd/clockwidget/AnalogClockRenderer.kt#L168) 168–170.

### 4. Import can overwrite a library without recognizing its format

I saved a preset named `Home` with pattern `HH:mm`, then passed this file to the real import method using in-memory preferences.

```json
{"type":"other","version":99,"presets":{"Home":{}}}
```

The method returned **1**. The next export contained `"Home":{}`. The importer ignores the envelope type and version, accepts arbitrary objects, skips non-object entries and overwrites matching names. A malformed pattern can also reach finding 1 when loaded. The local Save dialog warns of conflicts, while Import gives no warning.

**Fix** — Read a bounded stream off the main thread. Check type and supported version, validate nonempty names and recognized fields, enforce finite numeric ranges, and validate patterns and locales. Preserve compatibility with older partial presets through an explicit migration. Stage the entire import and resolve name conflicts before writing. Test that invalid files and canceled merges leave the original export unchanged.

**Trace** — [PresetStore](app/src/main/java/dev/iwsfutcmd/clockwidget/PresetStore.kt#L32) 32–56 · [Config](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L211) 211–263, 460–462, 840–845 and 2378–2397.

## Correctness and performance

### 5. Changing the time or time zone can leave yesterday's date on screen

The [manifest](app/src/main/AndroidManifest.xml#L15) registers `TIME_SET` and `TIMEZONE_CHANGED`. The [receiver](app/src/main/java/dev/iwsfutcmd/clockwidget/GlanceClockWidgetReceiver.kt#L8) inherits dispatch from Glance 1.1.1. I checked its compiled `onReceive` and the SDK's `AppWidgetProvider` dispatch. Neither routes those two actions to a clock refresh. The [service](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L40) only listens for screen on/off.

With a date-only widget, change zones across midnight without turning the screen off. The existing delay still targets the old boundary until something else refreshes it. Handle both actions explicitly, refresh affected clocks and replace the pending callback using the new wall time. Verify the next midnight too.

There is a separate boundary error even without a zone change. [The day scheduler](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L132) rounds the transition up and enforces a 60-second minimum. If the only clock shows the date and the screen turns on at 23:59:59, its next scheduled redraw is at 00:00:59. Use the actual transition for known boundaries and a finer search for others.

### 6. Reboot can leave an idle foreground service running indefinitely

[BootReceiver](app/src/main/java/dev/iwsfutcmd/clockwidget/BootReceiver.kt#L11) always starts the service on boot. The [service](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L49) posts its notification, returns `START_STICKY` and chooses a 60-second retry for an empty widget list (lines 49–76 and 100–103). While the screen is off, callbacks stop but the service stays foreground. With no widgets there may never be another last-widget removal to trigger `onDisabled`.

Check for bound IDs before starting at boot. Stop the service if a later start or refresh finds none. Verify after reboot with zero widgets, after removing the last one, and after a sticky restart. Correct the stale AlarmManager comments in BootReceiver and [widget metadata](app/src/main/res/xml/clock_widget_info.xml#L3).

### 7. The fastest clock drives every clock

[Service](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockUpdateService.kt#L29) lines 29–37 and 100–107 recompute all skeletons on the main thread, choose the shortest interval and launch a coroutine without waiting for the previous pass. [GlanceClockWidget](app/src/main/java/dev/iwsfutcmd/clockwidget/GlanceClockWidget.kt#L118) lines 118–127 write a timestamp to every widget's preferences state and request every update.

For three widgets showing seconds, minutes and the date, one uninterrupted interactive hour at the intended rate makes **10,800 update requests**. Only about 3,660 are due away from midnight. Actual rendering depends on Glance scheduling. A slow pass can overlap the next one.

Keep a next-due time per ID and wake for the earliest. Refresh only due or invalidated IDs. Cache parsed scheduling information until settings change. Serialize refreshes and coalesce overdue ticks. Verify that a date widget receives no ordinary second ticks and a slow update never creates a backlog.

### 8. Digital rendering allocates large buffers and blocks the editor

[ComposeClockRenderer](app/src/main/java/dev/iwsfutcmd/clockwidget/ComposeClockRenderer.kt#L210) lines 210–227, 266–277, 299–330 and 368 allocate two temporary bitmaps at three times each dimension, scan one using a full-size integer array and create a final bitmap. For `N = width × height` output pixels, that is `(9 + 9 + 9 + 1) × 4N = 112N` bytes. Recomputing font size adds another `72N` bytes.

| Output pixels | Cached size, total allocated | Recompute and render, total allocated |
|---|---:|---:|
| 600 × 300 | 19.2 MiB | 31.6 MiB |
| 1080 × 480 | 55.4 MiB | 91.0 MiB |
| 1080 × 1920 | 221.5 MiB | 363.9 MiB |

These are calculated pixel-buffer totals per size. Recycling lowers the simultaneous live set. The figures exclude text layouts and framework overhead. Only final images count against the separate [RemoteViews bitmap limit](https://developer.android.com/reference/android/appwidget/AppWidgetManager#updateAppWidget(int,%20android.widget.RemoteViews)).

The [editor](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L275) redraws every second and on slider changes on the UI thread, even for a static digital date. On pause, including when opening a document picker, it writes settings in separate edits and computes a digital size even for analog clocks (lines 324–380). Full-document I/O also runs in the picker callbacks.

**Fix** — Skip unchanged frames and the analog size pass. Draw once when shadows are off, bound scratch space using measured text extents, and scan rows or use text bounds. Batch preference changes. Move CPU work and file I/O off the UI thread, discard stale previews and cap input and output sizes. Profile allocations, frame times and pause latency on a large widget while dragging a slider.

### 9. The preview ignores digital text size and later text can clip

The [editor](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L310) passes padding to the preview but no font size. [Both rendering passes](app/src/main/java/dev/iwsfutcmd/clockwidget/ComposeClockRenderer.kt#L302) pass a hard-coded `0f` for padding. The saved widget computes size with the real padding. Moving the slider from 90% to 50% can therefore leave the preview unchanged and shrink the saved display.

The [widget cache](app/src/main/java/dev/iwsfutcmd/clockwidget/GlanceClockWidget.kt#L75) checks only pixel dimensions. A size fitted to “May” can clip “September” in a narrow widget. A downloaded font replacing a fallback can change the measured width too. One stored width/height pair also causes remeasurement when exact sizes alternate.

Use the same sizing path for both outputs. Keep a small per-size and style cache, rechecking fit when text or resolved font metrics change. Test the slider at both extremes, short and long month names, rotation, and delayed font loading.

### 10. Cancel can keep a dialog's preview value

[Config](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L712) lines 684–774 pass the current live value as the dialog's initial value, then preview callbacks update that same parent state. After recomposition, Cancel can restore the edited value. In the nested shadow and stroke pickers, Cancel and OK both just close the picker (1648–1656 and 1728–1736).

Open Hand length, move the slider, wait for the preview, cancel, then reopen it. The original value should remain. Capture a stable snapshot at open, keep previews separate from committed settings, and commit only on OK. Cover Back, outside taps and pausing with a draft open.

### 11. Backups can restore preferences under obsolete widget IDs

[ClockPrefs](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockPrefs.kt#L9) uses a file per numeric ID. [Backup is enabled](app/src/main/AndroidManifest.xml#L10), but the [receiver](app/src/main/java/dev/iwsfutcmd/clockwidget/GlanceClockWidgetReceiver.kt#L8) has no [onRestored mapping](https://developer.android.com/reference/android/appwidget/AppWidgetProvider#onRestored(android.content.Context,%20int%5B%5D,%20int%5B%5D)). A new ID can read defaults or settings left by another clock. The named preset library is independent.

Snapshot all old entries before copying to the corresponding new IDs so overlapping mappings are safe. Drop derived size values and refresh the new widgets. Test two differently styled clocks with swapped IDs.

## Release and maintenance

### 12. Two conditional release risks

- **Signing.** [Gradle](app/build.gradle#L28) deliberately falls back to the debug key. The [tag workflow](.github/workflows/build.yml#L61) can publish this artifact with a normal release filename. If secrets are absent and runners generate different keys, an existing install cannot upgrade in place. Require stable signing for public tags, label disposable builds clearly, and check the expected signing certificate before publishing. [Android signing guidance](https://developer.android.com/studio/publish/app-signing) explains the update requirement. The repository does not establish which secrets are configured.
- **Target SDK.** The app [targets 34](app/build.gradle#L14) and declares an ongoing [dataSync service](app/src/main/AndroidManifest.xml#L36). When targeting 35 or higher on Android 15+, [boot launch restrictions](https://developer.android.com/develop/background-work/services/fgs/service-types#data-sync) and a [six-hour background allowance per 24 hours](https://developer.android.com/develop/background-work/services/fgs/timeout) conflict with the current design. Review the service type and update strategy before raising the target. Evaluate a launcher-rendered clock for compatible formats and test the custom bitmap path separately. The target-35 restrictions are a migration risk.

### Smaller improvements

- **Accessibility.** [The image description](app/src/main/java/dev/iwsfutcmd/clockwidget/GlanceClockWidget.kt#L107) is always “Clock”. Expose the displayed date or time in the selected locale and verify with TalkBack.
- **Font picker.** [Opening the picker](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt#L2104) synchronously reads and parses a 1,833,710-byte catalog. Keeping just family, category and subsets in compact JSON reduced it to 174,860 bytes locally, retaining all 1,935 unique families. The picker produced identical entries and median thread allocation fell by 79% in a host benchmark. Validate and trim the response in [generate_fonts.py](generate_fonts.py#L14) before replacing the asset. Load it once off the main thread and close the reader.
- **Vertical text.** [Vertical paint](app/src/main/java/dev/iwsfutcmd/clockwidget/ComposeClockRenderer.kt#L373) uses a native family name lookup instead of the downloadable font resolver. Share the resolved typeface. Hide unsupported settings such as line height for analog faces.
- **Maintenance.** [The editor](app/src/main/java/dev/iwsfutcmd/clockwidget/ClockWidgetConfigActivity.kt) contains 2,397 of 3,684 Kotlin lines. A typed settings model could centralize defaults, validation, preset conversion and a single preference transaction. Gradle also warns that seven [compatibility flags](gradle.properties#L4) will be removed in Android Gradle Plugin 10. Migrate them separately from behavior fixes.

## Verification and next steps

### Build and lint

I ran an incremental build with the Gradle 9.3.1 wrapper and Android Studio's JetBrains Runtime 21.0.9.

```sh
./gradlew --no-daemon --continue :app:testDebugUnitTest :app:assembleDebug :app:lintDebug :app:assembleRelease
```

Gradle executed 19 tasks and reused 75 up-to-date results, including release packaging. Release vital lint passed. Android SDK `apksigner` verified both local artifacts. The release APK used the debug certificate as described in finding 12.

Of the 95 debug lint warnings, 35 are spelling suggestions inside encoded font certificates and 32 suggest Kotlin extensions. Keep the certificate data intact. Three additional “unused” arrays are [looked up by name](app/src/main/java/dev/iwsfutcmd/clockwidget/ComposeClockRenderer.kt#L59) and were present in the release APK. Reference `R.array.com_google_android_gms_fonts_certs` directly to make the dependency visible. The five date-format warnings already have an explicit ICU locale. Actionable cleanup includes an app icon, pluralized import counts and a localized widget preview. The generated details are in `app/build/reports/lint-results-debug.html`.

### What was tested

- Reviewed all 11 Kotlin files, Android resources and manifest, font generator, Gradle configuration and GitHub Actions workflow. Checked the Glance 1.1.1 receiver bytecode against Android SDK dispatch.
- Compiled the repository's `ClockPrefs` and `PresetStore` with Kotlin and used an in-memory implementation of the preference operations they call. Ran the calendar and formatting cases against Android ICU 76.1 in Layoutlib and independently against ICU4J 77.1.
- For the scheduler table, ran the service's granularity and delay code with widget enumeration replaced by one ID, preference access directed to the test context, and time fixed at 1970-01-01 12:00 UTC.
- For the font benchmark, ran the picker's read, parse and mapping steps on JetBrains Runtime 21 with Layoutlib's `JSONObject`. Alternated the original file and a compact projection, checked equality every iteration, discarded four warmups and measured 21 reads per file. Median per-thread allocation was 12,253,360 versus 2,615,248 bytes in both runs. This measures host parsing and excludes Compose UI work.
- No device or emulator was used. Launcher delivery, process recovery, frame pacing, battery drain and peak memory still need device verification. No changes were made to application code, settings or CI.

### Automated coverage

Gradle reported `testDebugUnitTest NO-SOURCE`. There are no tracked unit tests or instrumentation tests. The [build workflow](.github/workflows/build.yml#L3) runs on branch pushes, version tags and manual dispatches. It has no pull request trigger or explicit unit test or full lint step. Add a pull request job for `testDebugUnitTest lintDebug assembleDebug` with regression cases for findings 1–4. Keep publishing in a separate job for version tags.

### Regression plan

| Order | Test | Pass condition |
|---|---|---|
| 1 | Save and reload a repeated-field pattern, then reopen configuration. Repeat with a bad preset and another widget running. | The editor remains usable and the other widget continues updating. |
| 2 | Cycle every calendar and switch between digital and analog with the four patterns above. | Every selection round-trips and analog refreshes consistently. |
| 3 | Import an unrelated file, an unsupported version, a mixed-validity file, a large file and a valid name collision. | Invalid input changes nothing. A valid overwrite requires a deliberate choice. |
| 4 | On a launcher, exercise reboot, screen off/on, zone change, manual time change, resize, backup restore and final removal. | Clocks show correct local values and retain styling. Zero widgets leave no foreground service. |
| 5 | Profile a minute-only widget, then add seconds and date widgets. Repeat while resizing and dragging a style slider. | Unchanged widgets skip redraws, updates do not overlap, and peak memory stays within the device budget. |
