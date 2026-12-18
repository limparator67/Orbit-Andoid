# ORBIT • Galaxy 01 / Seed 4179

## Get an APK using GitHub

1. Extract the ZIP. Create a new GitHub repository. A private repository is sufficient.
2. Upload the extracted contents to the repository root and commit them. The root should show app, tests, web, settings.gradle, build.gradle, gradle.properties and .github. Do not upload only the ZIP.
3. If the uploader skips hidden folders, choose **Add file → Create new file**. Enter `.github/workflows/build-apk.yml` as the full filename and paste the matching file from the ZIP. Commit it.
4. Open **Actions → Build ORBIT APK**. Select the latest successful run. Under **Artifacts**, download **ORBIT-debug**. Extract the artifact and open **app-debug.apk** on your Android device.
5. A push runs another build. To retry, use **Run workflow** on the default branch. Android Studio is unnecessary.

This project builds a debug APK for testing. No APK or private key is bundled. The app ID is game.orbit. Minimum Android API 21. Use an updated Android System WebView with modern JavaScript support (Chromium 93 or later). An old factory WebView can show a blank screen. The APK loads its game locally and needs no Internet service during play.

## Keep your progress

In **Menu → Save Data**, select **Copy backup code**. Paste the entire code into a private note outside the app. Export each room separately before uninstalling or switching devices. The title screen exports the last primary pilot. Use the flight menu to export a second local pilot. Browser and Android storage are separate.

Choose **Save Data** on the title screen, paste a trusted code, choose **Restore from code**, and confirm. The code contains Base64 UTF-8 JSON for one pilot, the shared room log including structures, and both global Lockers. It is readable by anyone who has it. Restore replaces that room's primary pilot and log plus both global Lockers. Other rooms remain. Close any other tabs playing the same room first. Restore starts a local flight. To reconnect, disconnect and select the same room and transport.

A fresh GitHub runner can generate a different debug signature. Android may require uninstalling the old app, which erases local data. **Copy your backup before uninstalling.** For consistent updates, set the optional repository Actions secret ORBIT_DEBUG_KEYSTORE_BASE64 before your first build to the Base64 of a dedicated standard Android debug.keystore (alias androiddebugkey, standard debug passwords). Use the same key for later builds. Keep release keys separate. The workflow uses the run number as version code.

## Fly together

Use identical 3–6 letter or digit room codes. Host first. Each pilot keeps their own progress. The Flight Menu shows connection status. The game starts at the station for a new room. The host can fly while waiting. Both players should keep the app in the foreground. To retry after a disconnect or a code mismatch, both choose **Menu → Disconnect** and host again.

- **Android to Android over Wi-Fi** — Connect both phones to the same private LAN. Select **CO-OP → WI-FI · HOST → START**. Look in Menu for the host IPv4. The second player selects **WI-FI · JOIN**, enters that address and starts. No external server required. TCP port 4179 must be reachable. Guest networks with client isolation can block this.
- **Android to Android offline** — Pair the phones in Android Bluetooth settings and turn on Bluetooth. Select **BLUETOOTH · HOST** on the first phone and **BLUETOOTH · JOIN** on the second. Grant Nearby devices permission when prompted. List paired devices, select the host and start. This requires Classic Bluetooth RFCOMM. The app does not scan for new devices.
- **Local** — Fly solo or open the same page in two tabs of one browser profile. Select Local with the same code. BroadcastChannel and storage events synchronize the tabs.
- **Browser to browser over Wi-Fi** — Only this option requires the included Python relay on one computer. With Python 3.10+ in the project directory, run the following commands.

```sh
python -m pip install -r web/requirements.txt
python web/relay.py
```

Open http://COMPUTER-IP:4179/ on both browsers, substituting the computer's LAN IPv4. Select WEB LAN · HOST and WEB LAN · JOIN respectively. Stop the relay with Ctrl+C. The relay serves the exact HTML in app/src/main/assets. Browser WebSockets and APK raw sockets are separate transports. Use trusted private networks only. The room code coordinates a session, and LAN traffic is unencrypted. Do not expose the port to the Internet.

## Controls and checks

The D-pad turns, thrusts and brakes. A thrusts, X brakes, B locks orbit, Y toggles RCS, Start opens Menu. Use left and right together to lift during EVA. Android Back closes a dialog, recalls the astronaut, opens the flight menu or minimizes from the title screen. Use touch for menus.

The Android bridge accepts HOST, CONNECT_LAN, LIST_PAIRED_DEVICES, CONNECT_BT, SEND_PACKET and CLOSE via window.AndroidNative.command. The CoopBridge adapter sends pilot updates at a nominal 15 Hz. It streams existing records when the peer connects and sends new placements immediately. Native sockets exchange ORBIT/1 plus the room code, then READY, then newline-delimited JSON. An app pause or network timeout can interrupt the link.

For local verification, run `node tests/game.cjs` with Node 20+ and `python tests/relay.py` with the relay dependency installed and port 4179 free. The first test uses simulated native bridge callbacks. The second connects actual WebSocket clients on loopback. GitHub uses JDK 17, Gradle 8.11.1 via setup-gradle and Android SDK 35 to run `gradle :app:assembleDebug`.

Before distributing a build, test two phones on Wi-Fi and again with Wi-Fi off over paired Bluetooth. Check that turning, EVA, a new outpost and a fuel satellite appear on the peer. Test reconnecting, screen rotation, controller input and restoring an exported code on another phone.
