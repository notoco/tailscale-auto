# Tailscale Auto

**English** | [Polski](README.pl.md)

A tiny Android app that **turns Tailscale off on your home Wi-Fi** and **turns it on everywhere else** (another network, mobile data). No root, no third-party libraries.

Unofficial project, not affiliated with Tailscale Inc.

The app's interface is in Polish.

## Features

- Choose the Wi-Fi networks on which Tailscale should be off.
- Acts only when "home / away" changes, so a manual toggle stays until the next change.
- One-hour pause ("Pauza na godzinę").
- Starts again after the phone reboots.
- The list shows networks the app has seen you connect to (it starts collecting them once you have selected the first one).

## Requirements

- Android 12 or newer (tested only on Android 16, Nothing phone).
- The Tailscale app, installed, signed in and already allowed to set up a VPN.

## Installation

1. Download the APK from [Releases](../../releases/latest) and install it.
2. Open the app, allow location access, then choose **"Allow all the time"** (without it Android does not reveal the Wi-Fi name in the background).
3. Allow the app to run without battery restrictions.
4. Turn on the switch next to your home network. If the list is empty, you can import the saved networks from a computer (below).

You can turn off the service notification in Android settings; the app keeps working.

### Importing saved networks (optional)

Android does not let apps read the list of saved networks. You can pass it over adb (USB debugging enabled):

    ./sync-wifi.py

## Limitations

- Networks are recognised by name only. A foreign network with the same name as yours will also turn Tailscale off.
- Location must be enabled on the phone. If the network name cannot be read, the app turns Tailscale on.
- After "Force stop" the app will not start again until you open it.

## How it works

A foreground service watches Wi-Fi and, 2 seconds after a change, sends the Tailscale app a `com.tailscale.ipn.CONNECT_VPN` or `DISCONNECT_VPN` broadcast.

## Building

No Gradle. You need JDK 17+ (`javac` on `PATH`) and the Android SDK with `build-tools;35.0.0` and `platforms;android-36`.

    ./build.sh            # builds tailscale-auto.apk
    ./build.sh install    # builds and installs over adb

The first build creates a local `debug.keystore`. An APK signed with a different key cannot update the version from Releases; uninstall that one first.

## Credits

Icons: [Tabler Icons](https://tabler.io/icons) (MIT, Copyright (c) 2020-2026 Paweł Kuna). Colours and shapes follow a shared style guide; the app has System / Light / Dark themes, 18 accent colours, a text size setting and a backup (save / restore to a file) in Settings.

## License

[MIT](LICENSE)
