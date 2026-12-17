# BT Priority

Android app that keeps the phone's media on the highest checked Bluetooth speaker in range. Put your paired speakers
in order, top one first; when a better speaker comes into range the music moves to it, and when it leaves the next one
takes over. No server, no ads, no internet: everything stays on the phone. Free and open source (MIT).

Download: https://aitechdad.com (or Google Play when the listing is public).

## How it works
Android lets only the system (and adb's shell) connect a speaker or choose where media plays, so the app needs
**Shizuku** (free on Google Play, started once after each phone restart via Wireless debugging). Through it the app runs
`am instrument` for its own `Keep`, which borrows only BLUETOOTH_PRIVILEGED + BLUETOOTH_CONNECT from the shell.

Safety: A2DP profile only (never BluetoothDevice.connect(), which also asks for calls); one connect at a time, never
while any device is connecting; a speaker that doesn't answer waits 2, 4, 8, then 16 minutes; unchecked devices
(hearing aids, earbuds) are never touched, and while one plays nothing is done; call audio is never touched.

## Code
- `android/src/greenmoon/btpriority/` - `Main` screen + list, `Keep` the watcher, `Rules` what to do next,
  `Shell` starts Keep through Shizuku, `App` restarts it when Shizuku comes up
- `android/libs/` - Shizuku client library 13.1.5 (Apache 2.0) and Play app-update libraries (Maven Central)
- `android/play.sh` - builds `android/build/play/app.aab`; put your own upload key in `data/play-upload.ks` and its
  password in `data/play-upload.pass` (or edit the script)
- Test: `bash tests/test_rules.sh`
