# AltaPlay Receiver Test Lab

A lightweight, browser-based **simulation** for exercising the intended HDMI-source and remote-forwarding rules without booting an Android emulator.

## Run locally

Open `index.html` in a browser. No server, Android SDK, network access, or installation is required.

## Automated checks

From this directory:

```sh
python3 -m unittest -v
```

## What it models

- HDMI 1 is the configured Zen 4 input.
- HDMI 2, TV channels, and Apps are other sources.
- Only the configured HDMI source forwards supported remote keys.
- Leaving that source blocks forwarding immediately; returning restores it.
- HOME, TV INPUT, volume, power, and Settings remain local to the TV.
- There is deliberately no elapsed-time or session timeout.

## Important limits

This lab validates a deterministic acceptance model and provides a repeatable UI for discussing expected behavior. It does **not** run the Android APK, emulate Vestel firmware, create a real HDMI signal, prove Accessibility policy acceptance, or implement the Zen 4 G-MScreen protocol. Those require separate Android/Vestel and receiver-hardware tests. The simulator must not be treated as evidence that HDMI source detection works on the physical TV.
