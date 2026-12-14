# HotShare User Guide

## 1. About the app

- HotShare shares the secure internet of an Android phone with another phone or a Windows computer. You turn the secure connection on yourself on the host phone; HotShare only passes it on.
- Two parts: “Share secure internet” (host) and “Get secure connection” (receiver).

## 2. Host and receiver

- Host: the phone that has the secure connection and gives its internet.
- Receiver: the phone or Windows computer that uses the host's secure internet.
- A phone cannot be host and receiver at once.

## 3. Turn on secure connection and start sharing (host)

1. Turn on your secure connection on the phone and make sure it has internet.
2. HotShare → “Share secure internet” → “Start sharing”.
3. If a permission is needed the app explains it and asks only then. If the automatic hotspot is not created, turn on the phone's hotspot yourself.
4. After starting you see a QR and an 8-digit code, and a permanent notification with the device count and a stop button.

## 4. Connect a second phone

1. On the second phone tap “Get secure connection”.
2. Pick one of three ways: Bluetooth radar (tap the host's name), scan the QR, or type the 8-digit code.
3. If you are not on the host's hotspot the app shows its Wi-Fi name and opens Wi-Fi settings; come back after joining.
4. Accept Android's secure connection prompt. At “Connected” your internet goes through the host's secure connection.

## 5. Connect a Windows computer

1. In this app: Menu → “Windows version”. Save HotShare-Setup.exe or send it to the PC by Bluetooth / Nearby Share / USB. This phone cannot install it itself.
2. On the PC run it (no Administrator needed) and open HotShare from the Start Menu.
3. In the Windows app read the host's QR with the webcam, or type the 8-digit code (and the phone's IP if needed) and press Connect.
4. While connected the Windows proxy is set automatically and goes back to normal when you disconnect or close the window.

## 6. Connect with QR

- Keep the “Share secure internet” page open on the host so the QR is visible.
- On the receiver (phone: scan button; Windows: QR tab → “Open camera”) read it. Connecting starts by itself.

## 7. Connect with code and IP

- Read the 8-digit code on the host and type it (Persian digits are accepted too).
- In the Windows app the IP is optional; when empty it finds the host by gateway address, broadcast and finally a network scan. If that fails type the host phone's IP.
- The first four digits of the code select the port; a mistyped code can show “host not found”.

## 8. Connect with USB

1. Connect the host phone to the computer with a cable.
2. On the phone: Settings → Network → Hotspot & tethering → turn on “USB tethering” (the name differs per brand).
3. Then in the Windows app enter the code; leave IP empty or type the phone's IP.
4. Note: please verify this on your own real phone; it has not been tested on many devices yet.

## 9. Permissions explained

- Notifications: to show status and a stop button in the permanent notification (Android 13+).
- Bluetooth / nearby devices: only for the radar and approvals; QR and code work without it.
- Camera: only to scan a QR.
- Location: Android asks for it on some versions to create a hotspot or scan Bluetooth; your location is never stored or sent.
- If you refuse one the app keeps running; only that feature stays off and the way to enable it is shown.

## 10. Managing connected devices

- On the sharing page the Devices tab lists each device with name, IP, time, speed, data used and latency.
- “Disconnect” cuts its connections now (it may reconnect). “Block” keeps it out until unblocked.
- A new device must be approved before it can use the internet (unless “auto approve” is on or you chose “always allow” before).

## 11. Speed and data usage

- At the top of the Devices tab you see total sent/received and a live speed chart.
- Every device has its own card with live speed and total usage.

## 12. Limiting speed and data

- On a device card tap “Speed” to cycle: unlimited, 256 KB/s, 1 MB/s, 3 MB/s.
- Tap “Data” to cycle: unlimited, 500 MB, 1 GB, 5 GB. A warning appears near the limit and the device is cut when it is reached.
- “High priority” exempts a device from the total speed cap. The total cap and the maximum number of devices are in Menu → Sharing settings.

## 13. Disconnect and reconnect

- Host: “Stop sharing” in the app or the notification. All connections close and resources are freed.
- Receiver: “Disconnect” in the app or the notification button.
- If the link drops briefly (Wi-Fi, IP change) the receiver retries after 2, 4, 8, 16 and 30 seconds, up to 6 times, then shows the reason.

## 14. Common errors

- Wrong code: read the code again on the host. After several wrong tries that device is locked for a while.
- Not found: both must be on the same network and sharing must be on.
- Connected but no internet: the host's secure connection must be connected and have internet; on Windows press “Test internet”.
- “Host refused”: the host must approve the device, or its data limit / block must be lifted.

## 15. DNS, proxy, SOCKS5 and UDP

- Traffic reaches the host over SOCKS5 and the host resolves site names itself (inside its secure connection), so the Android receiver's DNS does not leak outside the secure connection.
- On Windows, programs that follow the Windows proxy (browsers) use the secure connection. Programs that ignore it need SOCKS5 set manually to 127.0.0.1 and the app's port. The Windows version has no system-wide network driver, to stay light.
- UDP is supported on the receiving phone; on Windows only for programs that speak SOCKS5 UDP themselves.
- By default the host does not let a receiver reach the phone itself or local networks (10.x, 192.168.x); change it in Menu → Sharing settings.

## 16. Hotspot and Wi-Fi problems

- Some hotspots isolate clients; turn off “AP isolation” or similar in the hotspot settings.
- The app's automatic (local-only) hotspot is not created on some phones; turn on the phone's own hotspot instead.
- If the receiver prefers another Wi-Fi, forget it or join the host's hotspot manually.

## 17. Recovering after a drop

- The app retries by itself (see “Disconnect and reconnect”). If the host changed the code you see “wrong code”; enter the new one.
- On Windows “Reconnect to last phone” uses the saved code (encrypted by Windows).

## 18. Install and remove the Windows version

- Install: run HotShare-Setup.exe; it installs into your user folder and adds a Start Menu shortcut. If SmartScreen warns (no paid digital signature), choose “More info → Run anyway”.
- Remove: Settings → Apps → HotShare → Uninstall. Proxy settings are restored and everything is deleted.

## 19. Updating the app

- Android: install the new APK over the old one; settings are kept.
- Windows: get the new installer from Menu → Windows version and run it over the old one.

## 20. Troubleshooting and technical report

- Menu → “Troubleshooting” checks secure connection, battery, permissions and sharing and gives a fix for each.
- “Share report” sends a technical report to support. It contains no codes, passwords, device names or traffic.

## FAQ

**Is the traffic encrypted?**  
The link between the two devices runs inside the local network (e.g. a WPA hotspot) and has no separate encryption layer; don't use an open, password-less network. Codes and passwords are stored on the phone encrypted with the Android Keystore.

**Why does my device need approval?**  
For safety, every new device must be approved by the phone's owner before it can use the host's internet.

**Does sharing stop when the screen turns off?**  
No. It runs as a foreground service with a permanent notification. On some brands (Xiaomi, Samsung, Huawei…) turn off battery optimization for HotShare (Menu → General → Battery).

**How many devices can connect at once?**  
Up to the limit you set in Sharing settings (default 8); more are refused so the phone does not overheat or slow down.

**Why do only some programs use the secure connection on Windows?**  
Windows connects through a proxy. Programs that ignore the Windows proxy need SOCKS5 set manually to 127.0.0.1.

**If the Windows app closes suddenly, does my internet stay cut?**  
No. On its next start the proxy returns to its previous state; or switch it off in Windows Settings → Network → Proxy.

**The phone got hot.**  
The app warns you. Reduce the number of devices or the speed cap, turn on low-power mode and let it cool.
