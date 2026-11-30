# PROJECT NODE — Android source project

**Version:** 0.3.0 (expanded development build)  
**Application ID:** `com.projectnode.app`  
**Platform:** Android 8.0+ (API 26+)  
**Language/UI:** Kotlin, Jetpack Compose  
**Theme:** monochrome pixel terminal / retro system interface

## Open and run

1. Extract the archive.
2. Open the `project_node_android` directory in Android Studio.
3. Use JDK 17 and install Android SDK Platform 35 (or a compatible SDK platform).
4. Allow Gradle sync, then run the `app` configuration on an emulator or device.

This archive contains source code, not a prebuilt APK. A successful Android Studio/Gradle build and on-device playtest are still required before release.

## Included gameplay

- Four core stats: energy, pollution, virus load and planetary integrity.
- Foreground-only passive simulation with fractional-rate accumulation, hunger/disease damage, recovery and a 12-hour offline simulation cap.
- Feed, clean, antivirus, energy purchase, emergency reboot and manual orbit rotation.
- Random events: micrometeorites, data blooms, unknown packets and solar wind.
- Credits, XP, level-ups, lifetime economy counters and affinity.
- Daily login streak, one-day freeze token, and three randomly selected JSON quests per local calendar day.
- Planet profiles: Luna, Glacier and Volcano, each with a gameplay modifier.
- Upgrades: Auto-Clean, Efficiency and Firewall (five levels; Firewall reduces infection chance by up to 30%).
- Planet debris cosmetics: Dust, Scrap and Static.

## Terminal commands

- `/help`, `/stat`, `/feed`, `/clean`, `/flip`
- `/code NODE2026`, `/code HELLOOPERATOR`, `/code PIXELPLANET`
- `/ping`, `/lag`, `/bsod`, `/about`, `/clear`
- `/sudo rm -rf /*` returns the intended access-denied easter egg.
- Hidden commands: `/whoami`, `/orbit`, `/dance`

`/lag` and `/bsod` are simulated visual diagnostics. They do not freeze or crash Android itself.

## Interface and device integration

- Boot sequence, pixel-style planet, orbit animation and monochrome terminal UI.
- CRT scanlines and vignette, with a setting to disable them.
- Inverted interface at critical integrity and a separate death/reboot screen.
- Lifecycle-aware accelerometer tilt/shake and gyroscope-assisted rotation, registered only while the Activity is resumed; background simulation pauses and offline time is processed on return.
- Settings, About, log clearing and a confirmation-protected local reset.
- Optional WorkManager reminder after 24 hours away. Android 13+ notification permission is requested only when the reminder is enabled.
- Local SharedPreferences save with a schema version and normalization for older saves. No account or network service is required.

## Verification

Run the offline project/resource checks from the project root:

```bash
python tools/verify_project.py
```

The game model/ViewModel, repository and WorkManager code were also type-checked separately with local API stubs, and smoke/logic tests cover streak protection, promo-code uniqueness, terminal commands, timed effects, reboot recovery, credit quest accounting and fractional stat drain.

## Current limitations / QA status

- A full Gradle/Android SDK build could not be run in the creation environment because Gradle, Android SDK Platform 35 and external package access are unavailable.
- The current build is therefore a development source drop, not a verified release APK. Android Studio compilation and device testing remain necessary.
- Game balance values are first-pass tuning values and should be adjusted through playtesting.
- Notifications depend on Android scheduling, device battery policy and the user granting notification permission.
