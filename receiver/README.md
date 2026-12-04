# AltaPlay Receiver

Standalone Android TV HDMI bridge for the Echolink Forever Zen 4 receiver.

## Safe baseline
- Starting source: the successful AltaPlay Receiver 0.3.1 preview line.
- Internal application ID remains `com.satnova.tvhome.tvbridge` for the tested Vestel Accessibility compatibility path.
- User-facing name and artwork remain AltaPlay Receiver.
- Development happens on `feature/altaplay-receiver-clean-bridge`; the earlier feature branch and the 0.3.1 APK are retained unchanged.
- No HOME default, Secreto package, or TV-local key configuration is changed.

## Runtime
- No channel list, channel groups, picons, or channel-logo assets/UI.
- After one-time setup, the app runs as a foreground connection service without a persistent screen.
- The authenticated Zen 4 session is rediscovered after disconnects across available local Wi-Fi, Ethernet, USB-tethered, Bluetooth-LAN and supported local interfaces.
- A stale socket is discarded and the connection loop retries.
- The configured service is restored after TV boot or app replacement when the user has already enabled the Accessibility service.
- There is no two-hour forwarding timeout.

## Remote mapping
- Red: open AltaPlay Receiver and route to the saved Zen 4 HDMI input.
- Green: launch the installed Shahid TV app.
- Blue: send the G-MScreen audio command (KeyValue 54).
- Yellow: send receiver Menu (KeyValue 6).
- PAGE+: receiver volume up (KeyValue 69).
- PAGE−: receiver volume down (KeyValue 70).
- EXIT: receiver Exit (KeyValue 7).
- Arrows: receiver navigation (KeyValues 1–4).
- OK/Enter: receiver confirm (KeyValue 5).
- HOME, SOURCE/TV INPUT, TV volume/mute, Power and Settings remain local to the television.
- Receiver commands are forwarded only while the confirmed HDMI viewer is foreground.

## Validation
- CI must pass before any APK is offered.
- Red/green/yellow/PAGE/EXIT/navigation keys require testing with the actual TV remote.
- Blue uses KeyValue 54, previously identified for AUDIO on another receiver model; it still requires confirmation on the Zen 4 before being described as verified.


This branch is built by the isolated clean-bridge workflow.
