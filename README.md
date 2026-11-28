# Key2 Toolbox

A root app for the BlackBerry Key2 'Athena' (FolkPatch/APatch/Magisk, LineageOS 22.2, 4.4 and 4.19
kernels) that bundles a set of previously-separate tweaks into one UI,
organized into bottom-bar sections (Info / Keyboard / Display / System /
Network / Settings). Localized into English, Catalan, German, Spanish,
French, Italian, Dutch and Portuguese.

**Info**
- **Device status landing page**: build (model, Android, LineageOS,
security patch, kernel), battery (level, health, temperature, voltage,
technology, capacity-health % and charge cycles from sysfs), and root +
accessibility-service status
- **Battery Usage** - per-app battery estimate from the platform's native
  power model

**Keyboard**
- **Adaptive keyboard backlight** daemon 
- **Keyboard Nav Lock** - stops accidental Back/Home/Recents while typing
- **Lockscreen PIN on Keyboard** - type your PIN on the physical keyboard
- **Per-App Keyboard Block** - in chosen apps, route physical keys straight
  to the app (for games) by switching to a passthrough IME
- **Physical Keyboard Fixes** - remap Convenience key to Ctrl (key 110) and
  fix the SYM key (key 100), auto-detected per device/kernel. May prompt user to install a Magisk/Apatch module
- **Calculator Keys** - route physical keys to the AOSP/Google Calculator
  buttons (accessibility service, no root)
- **IME Suggestion Shortcuts** - Ctrl+W/E/R pick candidate 1/2/3 from the
  keyboard's candidate strip; needs a key remapped to Ctrl
- **Chat Enter-to-Send** - Enter sends / Alt+Enter newline in ~15 messaging
  apps (accessibility service, no root)
- **Call Shortcuts** - mute, speaker and dialpad DTMF from the physical
  keyboard on the Google Phone call screen
- **Auto-Focus** - in chosen apps, focus and type into the first text field
  on the first printable keypress

**Display**
- **Double-Tap to Wake** - (DT2W) Primarily needed for the 4.19 kernel. Setting in Gestures must also be toggled on
- **Extra Dim** - dim below the system minimum brightness, with an optional
  night schedule
- **Recents Layout** - Grid, Masonry (standalone snapshot quilt) or Slim List
  Overview, with background colour / opacity / blur and animation controls.
  Masonry and Slim List are drawn by the accessibility service with no LSPosed;
  Grid uses the LSPosed launcher hook when it is injected in the launcher and a
  standalone overlay otherwise
- **Toolbelt** - a BlackBerry Q20-style bar of five customizable icons that
  replaces the on-screen navigation. Per-slot icon + single/double/long-tap
  actions, adjustable height / icon size / haptics, Fixed / Material You /
  Transparent colour, optional pull-to-grab collapse (drag the belt away with
  the finger, spring settle). Keeps the edge back-gesture; disables the bottom
  swipe-up (LSPosed hook + accessibility service)
- **Edge Gestures** - thin invisible strips on the left and right screen edges;
  swipe or hold, straight or diagonal, to run Back, Home, Recents, Notifications,
  Quick settings, Screenshot and more (accessibility service)

**System**
- **AdBlock** - systemless-hosts ad/tracker blocking, with search, add/remove,
  whitelist, and remote source list management. Prompts user to install a Magisk/Apatch module
- **GMS Sensor Guard** - stop Google Play services hammering the accelerometer
  (50 Hz bursts) and ambient-light sensor in the background: UID-level
  activity-recognition block (the package-level appops form silently never
  applies on this ROM), re-asserted at boot, plus background Wi-Fi/Bluetooth
  scanning toggles and guidance for the manual Location Accuracy settings
- **Ticker Notifications** - scrolling status-bar banner instead of heads-up
  popups, with per-app / per-category blocklist
- **ZRAM** - compression algorithm + size (Off / 2GB / 2.5GB / 3GB / 4GB) + swappiness selector
- **Zygisk Detach** - stop the Play Store force-updating chosen apps, via a
  bundled zygisk-detach module (needs root and Zygisk)
- **Google TTS Quick Settings tile** - a shade tile that opens the Google
  Text-to-speech engine settings (needs root; add it from the Quick Settings
  edit screen)

**Network**
- **5GHz Hotspot Workaround** - force the WiFi region to US so 5GHz SoftAP
  works (EU regdomains expose no 5GHz AP channels on this build)
- **Persistent wireless ADB** - on a user-chosen static port
- **Auto-disable Bluetooth** - turn Bluetooth off after an idle period with
  nothing connected
- **Auto-disable Location** - same, for Location, ignoring passive
  low-power location checks
- **Global Telemetry Block** - disable Firebase Crashlytics system-wide

**Settings**
- **Application Updater**
- **Quick access** - Check [root], [accessibility] and [notification] status
- **Backup/Restore** - Backup and restore your application settings. Select supported modules. 

The UI follows Material You (Monet), in light or dark to match the system.
Most modules are stateless: they fire root commands on demand and persist by
installing a script to `/data/adb/service.d/`. A few (Nav Lock, PIN, Per-App
Keyboard Block - the last two ported from
[nozerorma/key2-tweaks](https://github.com/nozerorma/key2-tweaks)) instead
depend on a long-lived `Key2AccessibilityService` that watches IME/window
state and intercepts physical key events, since none of that is observable
from a one-shot root command. Their settings live in a `key2tweaks`
SharedPreferences file rather than going through `AssetInstaller`. LED
Notify Colors follows a similar but separate pattern: it depends on a
`NotificationListenerService` rather than the accessibility service, with
its own `led_notify` SharedPreferences file. AdBlock and the newer-kernel
path of Physical Keyboard Fixes are different again: since `/system` can't
be remounted RW on this build, both deploy a full Magisk-style module to
`/data/adb/modules/` instead of a `service.d` script, so their edits only
take effect once that module's mount is active (see each section below).

The accessibility-service modules only work once **Key2 Toolbox** is enabled
under Settings → Accessibility - each of their screens shows a banner with a
direct link there if it isn't. Reinstalling the app resets this, so it needs
re-enabling after every fresh install.

**Features the ROM already has.** Adaptive keyboard backlight, Lockscreen PIN on
Keyboard and Double-Tap to Wake are provided by the Key2 LineageOS build itself
(its Settings app, `com.blackberry.settings`). Toolbox looks for those strings
at runtime (`RomFeatures`) and, when present, hides its own screen, refuses to
activate its copy, and switches off whatever it had installed (boot scripts and
the PIN daemon). On a ROM build without them the Toolbox screens appear again.

## Signing with your existing keystore

`app/build.gradle.kts` has a commented-out `signingConfigs { create("release") {...} }`
block referencing `kgr_signing.keystore` / alias `kgr`. Uncomment it, point
`storeFile` at your keystore path, and wire `signingConfig = signingConfigs.getByName("release")`
into the `release` build type. Consider passing the password via
`gradle.properties` (gitignored) or an env var rather than committing it in
the build script.

## How each module works

### 5GHz Hotspot Workaround (`WifiRegdomainController`)
On this build every EU WiFi regdomain exposes **zero** 5GHz SoftAP channels
(`SupportedChannelListIn5g[]`), so 5GHz hotspot is greyed out / fails with
`NO_CHANNEL`; only the US regdomain has them. This forces the WiFi country
code to US via `cmd wifi force-country-code enabled US`, applied live and
persisted with `assets/force_us_wifi.sh` (which re-applies it after each boot
once the WiFi service is up, since the override resets on reboot). Trade-off,
surfaced on the screen: it also applies to WiFi as a client (you lose 2.4GHz
ch 12-13 and EU-only 5GHz channels) and enables the upper US channels
(149-165) that aren't EU-licensed. Also note SoftAP only starts with **WPA2**
on this build - WPA3/SAE fails with `UNSUPPORTED_CONFIGURATION`.

### AdBlock (`AdBlockController`)
Systemless-hosts ad/tracker blocking, ported from the standalone
[systemless-hosts](https://github.com/kgr-online/systemless-hosts) module
(itself based on gloeyisk/systemless-hosts) into a `k2tb_adblock`-namespaced
module driven by a bundled `hosts_ctl.sh`, with its WebUI replaced by a
native Compose screen.
- **Two path roots**: `/data/adb/modules/k2tb_adblock` is the mounted module
  itself (wiped and redeployed on every install), while
  `/data/adb/k2tb_adblock` holds the persistent sources/edits/whitelist -
  the same install-vs-persist split as `k2tb_ctrlfix`, so re-installing the
  module never loses user edits.
- **Install**: seeds the persist dir with the bundled default blacklist
  (~273k entries, `assets/adblock_default_hosts.txt`) and empty edit files
  if not already present, stages `hosts_ctl.sh` + `post-fs-data.sh` into the
  module dir, compiles once, then writes `module.prop` last so a
  half-deployed module is never picked up mid-write.
- **Reboot requirement**: like Physical Keyboard Fixes' newer-kernel path,
  the module's overlay onto `/system/etc/hosts` only activates at boot.
  Rather than trusting the mount table (some root implementations, e.g.
  APatch/FolkPatch on this device, show the overlay as a plain block-device
  mount with no reference to the module path at all), `requiresReboot()`
  checks for a content marker `hosts_ctl.sh`'s `rebuild()` writes on a
  successful mirror - a much more reliable signal across root
  implementations than parsing `mount` output.
- **Live edits, no reboot** (once installed): add/remove/whitelist domains
  and glob patterns, add/remove remote source URLs, trigger a source update,
  and enable/disable filtering all shell out to `hosts_ctl.sh`, which
  recompiles and mirrors straight onto the live `/system/etc/hosts`.
- **Source updates run in the background** on the shell side and can take
  longer than a couple of seconds with ~270k+ entries; the screen polls
  `hosts_ctl.sh update_status` in a loop rather than a single delayed check,
  since the status string doesn't change while still running.
- **Backup/Restore**: `sources.txt`, `user_added.txt`, `wildcard_added.txt`,
  `user_removed.txt`, and `whitelist.txt` round-trip as line arrays under an
  `"adblock"` key; restoring installs the module first if it isn't already
  present on the device.
- All user-supplied domains/URLs going into `hosts_ctl.sh` shell commands
  are escaped (`'` → `'\''`) before being wrapped in single quotes, since
  this module - unlike most others here - takes free-text user input.

### Double-Tap to Wake (`Dt2wController`)
- Toggles the `wake_gesture` sysfs node on the main touchscreen
  (`synaptics_dsx_2.7`, I2C 4-0070).
- Must be applied while the screen is **on** - the driver only picks up the
  gesture-mode setting as part of its normal suspend sequence, so enabling
  it with the screen already off won't take effect until the next time the
  screen turns on and back off.
- **Persist**: installs `assets/dt2w.sh` to `/data/adb/service.d/`, which
  sleeps briefly after boot (screen is assumed on) then re-applies the write,
  since the value doesn't survive reboot on its own.
- If the live state doesn't actually change after toggling, this may be the
  unresolved driver/HAL-level issue from earlier debugging (sysfs write
  appears to succeed but the gesture doesn't engage) rather than a bug in
  the app itself.

### Google TTS Quick Settings tile (`TtsTileService`)
A `TileService` registered in the manifest with the `BIND_QUICK_SETTINGS_TILE`
permission, shown as "Google TTS" with a speaker icon. Tapping it launches
`com.google.android.tts/...googletts.settings.EngineSettings` and collapses the
shade. That activity is not exported, so a plain `startActivity` from the app is
refused; the tile instead runs `am start --user 0 -n <component>` through `su`,
which means Key2 Toolbox must be granted root. If `su` is missing or denied, the
tap fails silently. The tile is declared `ACTIVE_TILE=false` and always shows as
inactive (it is a launcher, not a toggle), so it needs no state or listener beyond
`onStartListening` / `onClick`.

### Keyboard backlight (`KbdLightController`)
- This script is a persistent loop, not a one-shot config, so "enabled" =
  install `assets/kbd_light.sh` to `service.d` for next boot, **and**
  optionally launch it right now (`nohup sh ... &`) / kill it
  (`pkill -f kbd_light.sh`) so you don't need to reboot to test.

### Keyboard Nav Lock (`Key2AccessibilityService`)
Ported from nozerorma/key2-tweaks. Stops accidental Back / Home / Recents
presses while the on-screen keyboard (IME) is visible. Three independent
toggles, all stored as booleans in the `key2tweaks` SharedPreferences file:
- **Keyboard Nav Lock** (`nav_lock_enabled`): master switch for the
  disable-while-typing behavior.
- **Double-tap Back** (`nav_gesture_mode`, no root): keeps the buttons live;
  the service gates `KEYCODE_BACK` in `onKeyEvent` so a single tap is
  swallowed and only a double-tap (within 300ms, and only if the tap was
  shorter than a 350ms long-press) fires it. Home/Recents can't be gated
  this way - Android's window policy acts on them regardless of what an
  accessibility service consumes.
- **Disable nav buttons ALWAYS** (`nav_always_off`, root): permanently cuts
  all three capacitive buttons via the sysfs node
  `/sys/class/input/eventN/device/0dbutton` (`1`=on, `0`=off), resolved by
  device name (`synaptics_dsx_2`) each time rather than a fixed event
  number, so it survives reboots even if the event index shifts. The root
  write goes through `RootShell` (a `for` loop over `/sys/class/input/event*`
  in one shell invocation, matching the FolkPatch one-command-per-`-c` quirk
  already documented for the other modules).

The service recomputes the desired button state (`reconcileNav()`) whenever
an accessibility event fires or any of the three prefs change, and always
re-enables the buttons in `onUnbind`/`onDestroy` so a crash or disable never
leaves them stuck off.

### Lockscreen PIN on Keyboard (`Key2AccessibilityService`)
Ported from nozerorma/key2-tweaks. No root needed. While the keyguard is
locked, maps physical key presses to taps on SystemUI's PIN pad via
`AccessibilityNodeInfo`, so the PIN can be entered on the hardware keyboard
instead of the touchscreen. Digits map phone-dialpad style onto QWERTY:
`W E R` = `1 2 3`, `S D F` = `4 5 6`, `Z X C` = `7 8 9`, `Q` = `0` (number
row and numpad keys also work directly). Enter/D-pad-center confirms,
Delete/Backspace deletes. Button lookup tries known SystemUI view IDs first
(`key0`-`key9`, `delete_button`, `key_enter`, etc.) and falls back to a
recursive node search by visible text or content description if those IDs
don't match on this build.

### Per-App Keyboard Block (`Key2AccessibilityService` + `Key2PassthroughIme`)
In a chosen set of apps, physical key presses are routed straight to the app
instead of going through the keyboard. On the Key2 the BlackBerry IME
intercepts and translates hardware keys (it even ignores the system keymap -
`stmpe.kcm` maps the currency key to `$`, but the IME still emits `4`), which
interferes with games. The service tracks the foreground app
(`foregroundAppPackage()` from the active application window) and, when a
selected package is in front, switches the default IME to a bundled
do-nothing input method (`Key2PassthroughIme`, which inflates no view and
consumes no keys) via root `ime enable`/`ime set`, saving the previous IME to
restore on the way out. The picked packages are a `StringSet` in the
`key2tweaks` prefs; the app list uses a `<queries>` launcher intent so it can
enumerate launchable apps on Android 11+.

### Physical Keyboard Fixes (`CtrlKeyController`)
Two independent physical-key corrections for the BlackBerry keyboard, sharing
one auto-detection step (via `/proc/bus/input/devices`, matching on the
`stmpe` input device name) that determines both the device/kernel generation
and which persistence mechanism applies:
- **Ctrl remap** (key 110): `FUNCTION` → `CTRL_LEFT`. A preference - off by
  default, user's choice.
- **SYM fix** (key 100): `ALT_RIGHT` → `SYM`. A correctness fix, not a
  preference: without it the physical SYM key does nothing at all on
  devices where the ROM ships no device-specific keylayout file and falls
  back to AOSP's `Generic.kl`, which has no concept of a BlackBerry SYM key.
  `isSymFixApplicable()` hides/no-ops this toggle on devices where SYM
  already works natively (see below).

**NEW kernel** (4.19, input device name `stmpe`): the ROM ships
`/vendor/usr/keylayout/stmpe.kl` with SYM already correct natively - nothing
to fix there, so the SYM toggle is inapplicable on this generation. Ctrl
remap applies live via `setenforce 0` → `nsenter -t 1 -m -- mount -o
rw,remount /vendor` → `sed -i s/FUNCTION/CTRL_LEFT/` → `setenforce 1` (and
the reverse to disable), persisted via a `/data/adb/service.d/ctrl_key.sh`
boot script - the original working mechanism, unchanged.

**OLD kernel** (4.4, input device name `stmpe_keypad`, e.g. LOS 22.2
BBF100): the ROM ships no device-specific keylayout file at all. A pristine
`Generic.kl`-derived template (`assets/ctrl_key_layout.kl`, key 100 =
`ALT_RIGHT` / key 110 = `FUNCTION` - i.e. unpatched) is staged as a
Magisk-style module at `/data/adb/modules/k2tb_ctrlfix/`. Each toggle does a
**read-modify-write** on whatever's currently staged (falling back to the
pristine asset if nothing's staged yet), patching only its own key line -
so toggling Ctrl never disturbs SYM's state and vice versa. Magisk/APatch/
FolkPatch only magic-mount modules at **boot**, so on this kernel generation
toggling either fix stages the change and needs a reboot to take effect -
check `requiresReboot()` before showing/hiding a "reboot needed" prompt.

Status display for both toggles reads back the live keylayout file for
whichever mode/path applies, separately from whether the change is
persisted/staged.

### Wireless ADB (`WirelessAdbController`)
- User enters a port; **persist** installs `assets/adb_wireless_template.sh`
  (with `__PORT__` substituted) to `/data/adb/service.d/adb_wireless.sh`,
  which sets `adb_wifi_enabled` and pins `persist.adb.tcp.port` /
  `service.adb.tcp.port` at boot.
- **Live apply** sets the same properties immediately.
- The screen also shows the device's current WLAN IP (via `ip route get`,
  checked against a `wlan*`-named interface so it doesn't report a cellular
  IP when WiFi is down) and the live port, so you can confirm the
  `adb connect <ip>:<port>` target at a glance.
- If you previously had a separate static-port script, remove it once this
  module's persistence is confirmed working, so two boot scripts aren't
  racing to set the same property.

### ZRAM (`ZramController`)
- **Compression algorithm**: read dynamically from
  `/sys/block/zram0/comp_algorithm`, so the screen only offers algorithms
  this kernel actually supports (confirmed: `lzo`, `lz4`, `zstd`, `deflate`).
- **Size**: Off / 2GB / 3GB / 4GB.
- **Persist**: installs `assets/zram_template.sh` (with `__ALGO__` and
  `__SIZE_MB__` substituted) to `/data/adb/service.d/zram_size.sh`. Selecting
  "Off" removes the script.
- **Live apply** (behind a confirmation dialog): `swapoff` → reset → set
  `comp_algorithm` → set `disksize` → `mkswap` → `swapon`. This briefly
  disables swap and can cause background apps to be killed - the dialog
  warns about this, default is reboot-to-apply.

## ⚠ Known risk: writing to `/data/adb/service.d/` from the app

In a previous session, **every attempt to write to `/data/adb/service.d/`
from a root shell post-boot failed with "Permission denied"** - including
`su -c` over ADB using `>`, `dd`, etc. The only thing that worked was an
`install -m 755` from an **interactive Termux `su` session**. The likely
cause is a filesystem-encryption-context mismatch between the shell session
that originally created files there (the initial `adb shell` session at
setup time) and any shell spawned afterwards.

This app's root shell (via `libsu`) is yet another shell context, spawned at
app-runtime, so it **may hit the same wall**. Each module's screen shows a
"Persisted: Yes/No" status that's read back from disk after every write, so
you'll see immediately if a persist operation silently failed.

**If persistence writes fail from the app:**
1. The app's live-apply / enable-now actions still work (they don't touch
   `service.d`), so the toggles remain useful for testing.
2. For persistence, fall back to the Termux method: copy the relevant script
   from `app/src/main/assets/` (or pull it from the app's
   `filesDir` - the app writes a staging copy there before attempting the
   `install`), then from Termux:
   ```
   su
   install -m 755 /path/to/script.sh /data/adb/service.d/script.sh
   ```
3. If you find a write path that *does* work from an app-spawned root shell,
   it's worth updating `AssetInstaller.installFromAsset` here so the app can
   self-persist reliably - that's the main open question for this build.

## Extending

- For stateless root-command modules, add a `core`-style controller in
  `modules/`, following the pattern of `CtrlKeyController` /
  `ZramController` / `KbdLightController` / `WirelessAdbController` /
  `Dt2wController` (persist via `AssetInstaller`, live-apply via
  `RootShell.run`).
- For anything that needs to overlay a read-only `/system` path rather than
  just persist a `service.d` script, follow `AdBlockController` (or
  `CtrlKeyController`'s newer-kernel path) instead: deploy a full
  Magisk-style module to `/data/adb/modules/`, keep persistent state
  *outside* the module dir so reinstalls don't lose it, and detect whether
  the overlay is actually active via a content check rather than the mount
  table.
- For anything that manages another root tool's own state rather than the
  device directly, follow `DenylistController`: prefer that tool's
  documented CLI (`magisk --denylist ...`) over parsing its internal storage
  format where one exists, read/write flat on-disk config directly only when
  the format is genuinely stable (Zygisk-Hide's own `config.json`, since
  it's this project's own format), and fall back to just launching the other
  app when its config is neither documented nor stable (HMA-OSS). Gate
  anything that writes to state you don't fully control behind an
  explicit, defaulted-off master toggle.
- For features that need to observe ongoing state (window/IME visibility,
  key events) rather than just fire a command, that observation has to
  happen inside `Key2AccessibilityService` - root has no API for "tell me
  when X happens," only for executing commands. Add the logic there, store
  settings as SharedPreferences booleans/ints in the `key2tweaks` prefs file,
  and write the corresponding screen to read/write those same keys directly
  rather than going through `AssetInstaller`.
- Same idea applies to anything that needs to observe notifications
  specifically (see `LedNotifyListenerService`): use a
  `NotificationListenerService` rather than the accessibility service, with
  its own dedicated SharedPreferences file rather than reusing `key2tweaks`.
- Either way, add a corresponding screen in `ui/` (following e.g.
  `CtrlKeyScreen.kt` for the simple case or `NavLockScreen.kt` /
  `ImeBlockScreen.kt` for the prefs-based case, all built on the shared
  `ScreenScaffold`), and wire it into `DetailHost` plus the section lists in
  `ui/HomeScreen.kt` and `ui/Screen.kt`.
- Drop any new boot scripts in `app/src/main/assets/`.
