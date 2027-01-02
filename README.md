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

Made for phones that didn't get HyperIsland. It's light: on a Redmi Note 12 4G (Snapdragon 685) it
uses about 31 MB of memory, next to no CPU when idle, and 7 to 8% of one core while music plays.

It needs **Android 13 or newer** and is at the beta stage: see which
[phones it has been tested on](#tested-phones), and please report yours.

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

## Tested phones

| Phone | System | Camera | Works? | Notes |
|---|---|---|---|---|
| Redmi Note 12 4G | HyperOS 2, Android 15 | Centre | Yes | Main test phone. Set the height by hand once |

Tried it on another phone? [Tell me how it went](https://github.com/exa1t/punchline/issues/new/choose),
good or bad. In the app, **Copy phone info** collects the technical details for you.

## Privacy

- No internet permission, analytics or ads
- Notification text is only held in memory. It is never logged or saved.
- The accessibility service is used only to draw above the status bar. It asks for no events and no
  screen content.

## Install

**Testing it on another phone?** Use the newest beta from the
[releases page](https://github.com/exa1t/punchline/releases). It has fixes that 1.0.0 doesn't, including
support for corner cameras.

1. Download the APK from the [latest release](https://github.com/exa1t/punchline/releases/latest)
   and open it on your phone. Android will ask you to allow installs from your browser or file
   manager.
2. Open Punchline and follow its checklist. On HyperOS, don't skip the last steps: they stop the
   phone from closing it.

If a switch is greyed out or says "Restricted setting", the checklist explains how to allow it.

## The pill disappeared

The phone closed Punchline. On HyperOS this usually happens when you clear recent apps.

- **Bring it back:** in Accessibility settings, turn Punchline off and on again. Android doesn't let an
  app do this for you.
- **Keep it:** open the Security app, then **Boost speed**, the gear at the top, and **Lock apps**, and
  turn on Punchline. Also turn on Autostart and set its battery use to No restrictions.

## Build it yourself

You need JDK 17 and the Android SDK with platform 36 and build-tools 36.1.0.

```
gradlew :app:assembleRelease
adb install app/build/outputs/apk/release/app-release.apk
```

Your build is signed with your own debug key, so it can't be installed over the released one.
Uninstall that first.

## Known limits

- The pill's widths were chosen for one phone's status bar. On others it may cover part of an icon.
- Corner cameras and teardrop notches are supported in theory but haven't been tested on real phones.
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
