# Punchline

A Dynamic Island-style pill around an Android phone's punch-hole camera. It shows notifications,
calls, timers, music and charging, and stays out of the way the rest of the time.

![The small pill showing a notification, a timer, music and charging](docs/small.jpg)

Hold it to expand:

| Notification | Music | Timer |
|---|---|---|
| ![An expanded notification with a Like button](docs/notification.jpg) | ![Artwork and playback controls](docs/music.jpg) | ![A running timer with a Stop button](docs/timer.jpg) |

It works in landscape too:

![An expanded notification at the top of a landscape screen](docs/landscape.jpg)

*Real screenshots with made-up content. The camera sits in the gap in the middle of the pill, and
doesn't show up in screenshots.*

Built for one phone, a Redmi Note 12 4G on HyperOS 2 (Android 15), and sideloaded. It may work on
other Android 13+ phones with a centred camera, but it hasn't been tried on any.

## What it does

- **Notifications:** app icon on the left, title on the right, nothing under the camera
- **Calls and timers:** running time, with the app's own buttons
- **Music:** artwork, previous/pause/next, and whatever else the player offers, such as like,
  shuffle and repeat
- **Charging:** battery level and time until full
- **Gestures:** tap to open, hold to expand, swipe to dismiss
- **Landscape:** pops out at the top centre, and is hidden when idle
- **Settings:** size and position, how long notifications stay, and a per-app on/off list

When several things happen at once, the order is: calls, new notifications, timers, music, charging.

## Privacy

- No internet permission, analytics or ads
- Notification text is only held in memory. It is never logged or saved.
- The accessibility service is used only to draw above the status bar. It asks for no events and no
  screen content.

## Install

1. Download the APK from the [latest release](https://github.com/exa1t/punchline/releases/latest)
   and open it on your phone. Android will ask you to allow installs from your browser or file
   manager.
2. Open Punchline and follow its checklist: accessibility, notification access, Autostart and
   battery.

If a switch is greyed out or says "Restricted setting", the checklist explains how to allow it.

## Build it yourself

You need JDK 17 and the Android SDK with platform 36 and build-tools 36.1.0.

```
gradlew :app:assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

Your build is signed with your own debug key, so it can't be installed over the released one.
Uninstall that first.

## Known limits

- HyperOS doesn't let apps read the Autostart switch or its battery choice, so those two steps are
  ticked off by hand.
- Android doesn't let an app block another app's pop-up banners. Turn off floating notifications in
  HyperOS to avoid seeing things twice.
- HyperOS draws its own timer in the status bar. Turn off Notification spotlight for Clock.
- The pill can't open the keyboard, so Reply buttons are left out.
- Android 15 hides one-time codes from apps like this one. The pill says so when it happens.

## Code

One module, Kotlin and Jetpack Compose, under `app/src/main/java/com/pill/island`:

| Folder | What is in it |
|---|---|
| `island` | `IslandStateManager`, which decides what the pill shows |
| `overlay` | The window, its sizes, and the animated pill |
| `notifications`, `media`, `charging` | Where the content comes from |
| `settings`, `setup`, `ui` | Saved settings, the setup checklist and the app's screens |

`scripts/keep-awake.cmd` keeps the phone's screen on while testing over USB.

## Licence

[MIT](LICENSE)
