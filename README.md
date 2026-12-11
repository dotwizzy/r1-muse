# Muse on the Rabbit R1

An unofficial Android app that runs Muse on a Rabbit R1. It replaces the home screen with the Muse avatar of the signed-in account and uses the side button for voice.

Not affiliated with Meta or Rabbit.

**This is a fork** of [datasurfer82/r1-muse](https://github.com/datasurfer82/r1-muse). It contains everything in the original's 1.5, plus the changes below.

## What This Fork Changes

### New Features

| Change | Description |
|---|---|
| haretic support | Runs on [haretic](https://github.com/haretic) (LineageOS 24, Android 17), next to the LineageOS image the original uses. A script sets up the side button and the wheel. See [haretic](docs/haretic.md). |
| Italian | A fourth display and spoken language, next to Korean, Japanese and English. It covers the screens and the spoken phrases for alarms, timers and reminders. Used by itself when the R1 is set to Italian. |
| Long voice notes | A note lasts up to three hours, can be paused, and survives the app closing. Without a connection it waits and goes out later. A chime sounds before recording. |
| Dashboard | Cards Muse writes and keeps up to date. Swipe left on the avatar. |
| History | The latest messages with Muse from all your devices. Swipe down from the top. |
| Tasks | What Muse is working on, what waits for you and what is scheduled. Muse writes the list when asked, under **Settings > Agent > Tasks**. |
| Settings by voice | Muse changes volume, brightness, text size, colour correction, screen timeout and the double press when asked. |
| Reminders | A reminder asked of Muse, also on the phone, is set on the R1 too. At its time the screen lights up with the text, with one sound and a vibration. |
| Notifications | As on the Charm: a message Muse sends by itself comes with a chime and a vibration. With sound off it only vibrates. **Do not disturb** keeps it for later. |
| Find the R1 | Ask Muse from the phone: the R1 rings at full volume and shows a message. |
| Location | Muse can read the R1's position. Off until you allow it. |
| Sound effects | Small sounds when the microphone opens and closes, when Muse has news or finishes a long task, for lock, tray, pats and tumbles. Made for this app: Meta has not published the Charm's. Off under **Settings > Device > Sound effects**. |
| New settings | Brightness, text size, colour correction, screen reader, mono audio, what a double press does (live call or camera), and whether the screen turns over when the R1 is upside down. |

### Improvements and Fixes

| Area | Change |
|---|---|
| Avatar | Clips play from memory, evenly paced and faded, so the avatar no longer freezes between two clips. It keeps the same size from clip to clip. It plays by itself when left alone and uses more of its clips. It shows the clip for the kind of work Muse reports, not only the laptop. |
| Wheel | Scrolls the history, the settings and the dashboard too, not only the conversation. Does nothing while the screen is locked. |
| Phone link: voice | With Muse's voice on, a side-button question goes to Muse as a recording, so that the reply can be spoken. The original sends it through the phone app, which is faster, but the reply has no Muse voice. |
| Phone link: Bluetooth | Starts again by itself after Bluetooth is switched off and on, and keeps the phone's new connection. |
| Phone link: Wi-Fi without internet | The R1 uses the phone, for example before a hotel's sign-in page. |
| Live call | The avatar stands on black instead of in a white square. A call that loses its picture surface no longer closes the app. |
| Update notice | Looks at this fork's releases. The original's lack these changes and cannot be installed over this app. |
| Clock | The tray clock follows the device's 12-hour or 24-hour setting. |
| Status bar | Android's bars go away at once after the swipe that opens the history, and its panels cannot be pulled down while the app is in front. When the microphone opens, only a green dot shows, not the whole bar. They are under **Settings > Device > Android quick settings**. Needs the side-button service. |

### Tested

| What | Status |
|---|---|
| haretic | One R1: voice, side button, wheel, volume, both cameras, and the phone link with a Galaxy Z Fold 8, also after a restart. |
| Live call on haretic | Picture and Muse's sound arrive. A spoken exchange was not tested. |
| Battery life and long-term stability on haretic | Not measured. |
| Phone link with an iPhone | Not tested with this fork's changes. |
| Pausing a note by laying the R1 face down, reading the position | Not tested on a device. |

**This fork has no ready-made app to download.** The original's releases do not contain these changes. Build the app yourself: see [Installation](#installation).

## From the Original

### New in 1.5

| Feature | Description |
|---|---|
| Spaces | The small apps Muse builds on request (games, toys, quizzes) run on the R1. A finished Space shows as a card in the conversation with an **Open** link. A new **Spaces** button in the tray lists them. |

### New in 1.3.5

| Feature | Description |
|---|---|
| Phone link on iPhone | Experimental. Contributed by [northstar-labs-ui](https://github.com/northstar-labs-ui). The R1 needs a fixed Bluetooth address: see [Persistent Public BLE Address](docs/ble-public-address.md). |

### New in 1.3

| Feature | Description |
|---|---|
| Phone link | With no Wi-Fi or mobile data, the R1 reaches Muse through the Muse phone app over Bluetooth. Conversation, pictures, cards and photo questions work as on Wi-Fi. Live calls do not. Off by default. Experimental. |

| Platform | Phone link status |
|---|---|
| Muse app on Android | Experimental. Tested on one device, a Samsung Galaxy Z Fold 8. Other Android phones are untested. |
| Muse app on iOS | Experimental. Contributed by [northstar-labs-ui](https://github.com/northstar-labs-ui) and tested on an iPhone 16 Pro. The R1 needs a fixed Bluetooth address: see [Persistent Public BLE Address](docs/ble-public-address.md). |
| Muse app on iPadOS | Setup does not complete yet. |

Setup steps are in [Phone Link](docs/setup.md#phone-link). 1.2 added live calls and device commands. Full list in the [Release Log](CHANGELOG.md). To update, see [Updating](#updating).

## Features

| Feature | Description |
|---|---|
| Avatar | The account's own avatar, animations and theme colour, fetched from Muse. Reacts to touch. Tumbles when the device is turned over. An avatar with a light backdrop is shown in a cutout with an adjustable shape and size. |
| Voice | Hold the side button to talk. Replies are spoken in the Muse voice. |
| Phone Link | The R1's Muse session through the Muse phone app over Bluetooth when the R1 has no connection of its own. Everything but live calls. Experimental. Android was tested on one phone. iOS was tested on an iPhone 16 Pro and needs a fixed Bluetooth address on the R1. |
| Live Call | Double press the side button for a spoken conversation with Muse. Muse's live picture of the avatar is shown and its mouth moves. Experimental. |
| Conversation | Scrollable speech bubbles with pictures and tappable links. |
| Cards | Hotel results, weather, sports scores and briefings. |
| Spaces | Opens the small apps Muse builds, full screen with touch and sound. Listed under **Spaces** in the tray. |
| Task Activity | Shows the site and step Muse is working on during a task. |
| Camera | One tap sends a photo to Muse. Muse can also take a photo when asked by voice. |
| Voice Notes | Recordings of up to three hours with pause, sent to Muse for a summary and tasks. |
| Dashboard | Cards Muse writes and keeps up to date, such as a daily quote. |
| History | The latest messages with Muse from all your devices. |
| Settings by Voice | Muse changes volume, brightness, text size, colour correction and more when asked. |
| Find the R1 | Ask Muse from the phone: the R1 rings and shows a message. |
| Timers and Alarms | Set by voice through Muse, or on the device. |
| Music | Now-playing pill and controls for any media app on the R1. |
| Other | Bluetooth pairing, app launcher, four games, theme picker. Muse can read the battery level. |
| Sleep | The screen turns off on battery. The connection to Muse stays open. |

## Requirements

- Rabbit R1.
- Mac or Linux computer with a USB data cable.
- Java 17 and Android SDK platform 36, to build the app.
- `adb` and `fastboot` from [Android platform-tools](https://developer.android.com/tools/releases/platform-tools).
- Muse account with access to SDK tokens at `gadgets.muse.ai`.
- Muse phone app, for pairing.

**Warning:** Installing Android erases the R1 and can leave it unable to boot. See [Risks](docs/install-android.md#risks).

## Installation

This fork has no releases yet, so build the app and pass it to the script. Without a path, the script takes this fork's newest release or, if there is none, the last local build.

```
./gradlew :app:assembleDebug
scripts/install.sh app/build/outputs/apk/debug/app-debug.apk
```

Android does not replace an app signed with another key. To move from the original's release to this fork, the app has to be uninstalled first. That deletes the pairing, the history and the settings on the R1.

### With a Coding Agent

1. Clone this repository.
2. Open it in [Claude Code](https://claude.com/claude-code) or a similar agent.
3. Connect the R1 by USB.
4. Enter: `Build this repository and set up my Rabbit R1 with the local build, not with a downloaded release.`

The agent follows [AGENTS.md](AGENTS.md). It asks before any step that erases data. Three steps stay manual: accepting the USB debugging prompt on the R1, entering the SDK token, and pairing from the phone.

### Manual

| R1 State | Guide |
|---|---|
| rabbitOS | [Install Android](docs/install-android.md), then [Setup](docs/setup.md) |
| Android | [Setup](docs/setup.md), with the build above in place of the download |
| haretic | [Setup](docs/setup.md) for the app, then [haretic](docs/haretic.md) for the side button, the wheel and the phone link |

## Updating

Updating keeps the pairing, history and settings, as long as the app is built on the same computer with the same signing key. Keep a copy of that key: `~/.android/debug.keystore`, unless your setup puts it elsewhere. The app restarts once.

| Method | Steps |
|---|---|
| Coding agent | Connect the R1 by USB. Enter: `Pull this repository, build it and update my Rabbit R1 with the local build.` |
| Manual | Connect the R1 by USB. Run `git pull`, then the two commands under [Installation](#installation). |

The app checks once a day for a newer release **of the original** and shows it under **Settings > Version**. It does not install updates. A release shown there does not contain this fork's changes.

## Status

Tested on one R1 with one Muse account. See [Tested](#tested) for what this fork has not checked yet. See [Known Limitations](docs/setup.md#known-limitations).

## Credits

| Project | Contribution |
|---|---|
| [datasurfer82/r1-muse](https://github.com/datasurfer82/r1-muse) | The repository this one is forked from. |
| [muse-r1](https://github.com/cameronapak/muse-r1) by Cameron Pak | The original app: pairing, transport, side button. |
| [MUSE Gadget for Rabbit r1](https://github.com/youlim-bot/MUSE-Gadget-for-Rabbit-r1) by youlim-bot | The version this repository starts from. Android install research, camera, interpreting, library. |
| [northstar-labs-ui](https://github.com/northstar-labs-ui) | Experimental iOS support for the phone link: the fixed Bluetooth address method, its guide and scripts. |

Interpreting, language practice, the library and the desk clock from the youlim-bot version are available under **Settings > Show all features**.

Full list in [CREDITS.md](CREDITS.md). MIT licence.

## Developer Documentation

- [Architecture](docs/architecture.md)
- [Development](docs/development.md)
- [Privacy and Security](SECURITY.md)
