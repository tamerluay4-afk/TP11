# TP11 - Connectivity and Networks (Android, Kotlin)

Android app that lists Wi-Fi networks, connects to one, shows the connection
parameters (SSID, IP, signal, link speed) and has a TCP chat screen.
A Python server (`server/chat_server.py`) relays messages between several devices.

## Build
The APK is built automatically by GitHub Actions (`.github/workflows/build.yml`):
open the Actions tab -> latest run -> download the artifact `TP11-debug-apk`.
(It can also be opened and built with Android Studio.)

## Chat server
```
cd server
python chat_server.py
```
Enter the IP printed by the server in the chat screen (port 5000).
All devices must be on the same Wi-Fi network.
A second computer can join with `python chat_client.py SERVER_IP 5000 Nickname`.
