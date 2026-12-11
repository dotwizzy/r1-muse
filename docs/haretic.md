# haretic (LineageOS 24)

[haretic](https://github.com/haretic) is an Android 17 system made for the Rabbit R1, with a mainline kernel.
This page covers only what this app needs on it. Installing haretic erases the R1: follow haretic's own guide and make a backup first.

**Status: tested on one R1 with the `haretic-20261122-0716-release` image, on 2026-12-11.**

| | |
|---|---|
| Voice, side button, wheel, volume, both cameras | Work |
| Reconnecting after a restart | Works |
| Phone link | Connects. Finds the phone again only with a fixed Bluetooth address, see below. Spoken replies work |
| Live call | Works: picture and Muse's sound arrive. A spoken exchange was not tested |
| Screen off, deep idle (forced, 6 minutes, on USB power) | Muse stays connected |
| Battery life and long-term stability | Not measured |

## What differs from the LineageOS GSI

| | LineageOS GSI | haretic |
|---|---|---|
| Side button | `mtk-kpd` | `mt6779-keypad` or `mtk-pmic-keys`; the script finds out which |
| Key map | `/data/system/devices/keylayout/mtk-kpd.kl` | The same file name would be ignored, because haretic's own map in `/vendor` comes first. An `.idc` file points to ours instead |
| Wheel | D-pad steps | Each app has a wheel mode. This app needs `app` (D-pad steps) |
| Wheel while the button is held | Reaches the app | Dropped by default. This app needs it for the volume |
| Camera | Front and back | Front and back, no change needed |

haretic's own push to talk for the side button is open only to apps signed with haretic's key, so this app does not use it.
With the key map, haretic's own side-button actions (taskbar, back) no longer work. In other apps this app makes a short press go back.

## Set up

1. `scripts/install.sh path/to/app.apk`
2. Turn on **Settings > System > Developer options > Rooted debugging**.
3. `scripts/setup-haretic.sh`, and press the side button when it asks.
4. Turn **Rooted debugging** off and restart the R1.
5. `adb shell dumpsys input | grep r1-muse-side` must print a line.

6. In haretic's settings, set **Radios in sleep > Turn radios off after** to **Never**. Out of the box, haretic switches Wi-Fi and Bluetooth off after the screen has been off for 10 minutes on battery. Muse and the phone link would stop until the screen comes on.
7. In **Performance**, keep **Balanced** and leave **Extreme battery saver** off: the saver switches Bluetooth off.

`scripts/setup-haretic.sh --remove` gives the button and the wheel back to haretic.

## Phone link

On the tested R1, a paired Galaxy Z Fold 8 did not come back after the app was updated: the R1 was advertising, and the phone made no attempt in 15 minutes.
With a fixed Bluetooth address it came back by itself within seconds, without pairing again.

Measured with the fixed address: Wi-Fi to phone in 3 to 8 seconds, phone to Wi-Fi in 4 to 6, back after a Bluetooth restart in about 4, back after an app update in 20.

To try it until the next restart, with **Rooted debugging** on:

```
adb root
adb shell setprop bluetooth.core.gap.le.privacy.enabled false
adb shell 'svc bluetooth disable; sleep 4; svc bluetooth enable'
adb unroot
```

A fixed address lets anyone nearby with a Bluetooth scanner recognise the R1 over time. See [Persistent Public BLE Address](ble-public-address.md).

To keep it after a restart, with **Rooted debugging** on (haretic reads this file at start; checked on the tested R1):

```
adb root
adb shell 'echo bluetooth.core.gap.le.privacy.enabled=false > /data/local.prop; chmod 644 /data/local.prop; restorecon /data/local.prop'
adb reboot
```

If `/data/local.prop` already exists, add the line to it instead. To undo, remove the line or the file and restart. Erasing the R1 removes it too.
