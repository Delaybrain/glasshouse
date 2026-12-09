# Cleaning your TV safely

> **At your own risk, with no warranty or liability.** Turning off system apps can always leave a
> TV stuck at the logo, restarting, or needing a factory reset that erases everything on it. The
> rules below lower that risk; they can't remove it. See the README's Disclaimer.

Glasshouse does two jobs. The home screen is automatic. Turning off the junk is a judgement
call for every app, so it is left to whoever is driving the setup. This page is that
judgement, plus the rules that keep it reversible.

Start with `sh candidates.sh <TV_IP>`. It lists every app on the TV with a verdict, and
changes nothing:

| verdict | meaning |
| --- | --- |
| `never` | the TV needs it, or Android keeps it running whatever you do. Leave it on. |
| `keep` | it carries a feature you may use, casting or search or Live TV. Off only if unused. |
| `safe` | commonly preinstalled junk: ads, sponsored rows, unused vendor and Google apps. |
| `review` | nothing known about it. Leave it on unless you know what it is. |

Work down the list from the top. Turn off, wait, check the TV still works.

## The four rules

### 1. Turn apps off, never uninstall them

`pm disable-user --user 0 <package>` hides an app and `pm enable <package>` brings it back.
`pm uninstall` on a system app cannot be undone from the TV. Everything on the TV should be
reversible from the TV, so disable, and keep every package you touch in the undo list.

**One exception: an app that keeps coming back.** Google's voice search
(`com.google.android.katniss`) turned itself back on again and again on the tested PEAQ: the Play
Store updates it, and something of Google's switches it on. For an app like that, take the update
off and remove it for your user only:

    adb shell pm uninstall-system-updates com.google.android.katniss
    adb shell pm uninstall --user 0 com.google.android.katniss

The factory copy stays in the system, unused, so this is still reversible from the TV:
`adb shell cmd package install-existing com.google.android.katniss` (`restore-stock.sh` does that
too). The Play Store no longer updates it and nothing can switch it on. `check.sh` lists it as
"gone". Only do this with apps that keep coming back, never with anything the TV needs to start.

### 2. Never turn off what starts the TV

The screen, the remote, the keyboard, the settings app and the package installer are load
bearing. If you turn one off you can end up with a TV that boots to a black screen, and ADB
is your only way back. `candidates.sh` marks these `never` for you.

### 3. Apps Android marks PERSISTENT cannot be turned off

Some apps restart themselves the moment the system comes up. `pm disable-user` will report
success and the app is back after a reboot:

```
adb shell dumpsys package com.tcl.guard | grep -m1 pkgFlags
# pkgFlags=[ SYSTEM HAS_CODE PERSISTENT ALLOW_CLEAR_USER_DATA ... ]
```

If you see `PERSISTENT`, leave it alone. Turning it off does not stick, and on a few TVs it
upsets the system instead. `candidates.sh` marks these `never` too.

### 4. Test casting if you cast

Casting is not one app you can spot by name. On Google TV the receiver is
`com.google.android.apps.mediashell`, and it is easy to disable while sweeping up
"media"-looking names. Keep it on, and after a batch that touched anything Google, cast a
video from your phone and confirm the TV still shows up. If it does not, `pm enable
com.google.android.apps.mediashell` and reboot. On a TV that never casts, it is safe off.

Without it the TV is simply missing when you tap the cast button in YouTube, Netflix or another
app on your phone. Keeping it costs little: on the tested PEAQ (1.9 GB RAM) its one process takes
about 25 MB of memory (PSS; 90 MB counting shared libraries) and, while nothing is cast, under 0.1 %
of one CPU core. It starts when the TV starts, so after turning it back on, restart the TV once.
For YouTube alone there is a way without it: in YouTube on the TV, *Settings → Link with TV code*,
and on the phone *Settings → Watch on TV → Enter TV code*.

**The TV shows up but won't connect, or stopped showing up after a while?** Two things broke it on
the tested PEAQ, neither of them the cleanup:

- **Android 14 froze it.** Apps that sit in the background get frozen to save power, and the cast
  receiver was one of them: frozen, it can't answer the phone. Turn that off with Developer options
  → *Suspend execution for cached apps* → *Disabled*, or `adb shell settings put global
  cached_apps_freezer disabled`, then restart the TV. On the PEAQ that cost nothing measurable
  (Glasshouse stayed at 0.1 % janky frames). Undo: `adb shell settings delete global
  cached_apps_freezer` and restart.
- **It missed a switch between Wi-Fi and the network cable.** Each one gives the TV its own address,
  and the receiver kept announcing the old one. Restart the TV after plugging the cable in or out.
  adb works over the cable too (`adb connect <the cable's address>:5555`), so there's no need to
  switch to Wi-Fi for it.

## A package name is not always the app

A package name doesn't always say what the app is. Prime Video, for example, installs as
`com.amazon.amazonvideo.livingroom`, and Netflix as `com.netflix.ninja`. Before turning
something off, look at what is actually inside:

```
adb shell cmd package resolve-activity --brief <package>
```

If it is an app you installed and use, it belongs with your apps whatever it is called.

## Do it in batches

Turn off five or ten apps, then check the TV: change the input, open the settings, play
something, cast something. When a batch is clean, do the next one. If the TV misbehaves you
then know which batch to undo, instead of guessing across forty changes.

A reboot after each batch is worth it. Disabling an app looks instant but its processes and
services can linger until the system restarts, so the TV is only really tested on a fresh
boot.

## If something goes wrong

- Bring one app back: `adb shell pm enable <package>`, or for one removed for your user
  `adb shell cmd package install-existing <package>`
- Bring back the launchers `install.sh` turned off: `sh undo.sh <TV_IP>`. It only knows about
  what `install.sh` turned off. Apps you turn off by hand from this guide aren't on its list,
  so write each one down as you go, and turn them back on with `pm enable`.
- Screen is black but the TV answers ADB: re-enable `com.google.android.tvlauncher`, boot to
  it, and run `undo.sh`.

## What is not a package

Some annoyances are the TV's own behaviour, not an app. A TV that opens Live TV or an input
at boot is set up that way in its own settings, usually under the system or power menu. No
package to disable. Set it on the remote instead.

## Reference

### Never turn off

| package | what it is |
| --- | --- |
| `com.google.android.gms`, `com.google.android.gsf` | Google Play services and framework |
| `com.android.vending` | Google Play Store |
| `com.android.tv.settings`, `com.android.settings` | Settings |
| `com.android.systemui` | System UI |
| `com.android.providers.*` | settings, media, contacts, downloads storage |
| `com.android.bluetooth` | Bluetooth and the remote |
| `com.android.packageinstaller`, `com.google.android.packageinstaller` | installing apps |
| `com.dolby.android.audio.service` | audio processing, no sound without it on some TVs |
| keyboards | `com.google.android.inputmethod.latin` (Gboard), `com.android.inputmethod.latin`, `com.tcl.inputmethod.international` |
| setup apps | `com.google.android.tungsten.setupwraith`, `com.google.android.partnersetup`, `com.google.android.onetimeinitializer` |
| TCL basics | `com.tcl.tvinput` (HDMI and tuner), `com.tcl.suspension` (input picker), `com.tcl.providers.config`, `com.tcl.useragreement` |
| `com.google.android.apps.mediashell` | casting, if you cast |
| anything flagged `PERSISTENT` | it will not stay off |

### Commonly safe to turn off

Ads and sponsored rows, unused Google apps, vendor filler and serial port relics:

| package | what it is |
| --- | --- |
| `com.google.android.tvrecommendations` | Google TV sponsored row |
| `com.google.android.backdrop` | Google TV backdrop ads |
| `com.google.android.videos`, `com.google.android.youtube.tvmusic`, `com.google.android.play.games` | Google apps few TVs use |
| `com.google.android.feedback` | Google feedback |
| `com.tcl.waterfall.overseas`, `com.tcl.esticker` | TCL content feed and stickers |
| `com.tcl.dashboard`, `com.tcl.messagebox` | TCL panels and popups |
| `com.tcl.copydatatotv`, `com.tcl.audioplayer`, `com.tcl.imageplayer`, `com.tcl.videoplayer` | TCL media helpers |
| `com.tcl.usercenter`, `com.tcl.keyhelp` | TCL account and help |
| `com.android.printspooler`, `com.android.htmlviewer` | Android spare parts |

### Depends on you

Turn these off only if you do not use the feature:

| package | feature |
| --- | --- |
| `com.google.android.apps.mediashell` | casting from your phone (about 25 MB of memory, no CPU while idle) |
| `com.google.android.katniss` | Google TV search and voice |
| `com.google.android.tv.assistant` | Google Assistant |
| `com.google.android.marvin.talkback` | TalkBack screen reader |
| `com.google.android.tv.remote.service` | remote control from your phone |
| `com.google.android.tts` | text to speech |
| `com.tcl.tv` | Live TV, antenna and cable channels |
| `com.android.dreams.basic`, `com.google.android.apps.tv.dreamx` | the screensaver. Keep it on an OLED TV, it prevents burn-in |

Vendors rename and add to these lists, so treat them as strong hints, not gospel. When in
doubt, leave it on: a slow TV is better than a TV you cannot use.
