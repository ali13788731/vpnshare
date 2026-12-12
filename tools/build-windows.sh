#!/bin/sh
# Builds the Windows client (HotShare.exe) and the installer (HotShare-Setup.exe). Needs Go >= 1.22 only.
# Optional argument: path of the Android APK to embed, so the computer can hand the phone app to phones.
#   (second pass in CI; set NO_ASSETS=1 there so the phone app does not get a copy that already contains an APK)
# Output: dist/HotShare.exe, dist/HotShare-Setup.exe, and a copy of the installer in the Android assets
# (app/src/main/assets/HotShare-Setup.exe) so the phone app can hand it to the PC.
set -e
cd "$(dirname "$0")/../windows"
export GOOS=windows GOARCH=amd64 CGO_ENABLED=0
mkdir -p ../dist installer/payload apk
if [ -n "$1" ] && [ -f "$1" ]; then cp "$1" apk/HotShare.apk; else rm -f apk/HotShare.apk; fi
go build -trimpath -ldflags "-s -w -H=windowsgui" -o ../dist/HotShare.exe .
gzip -9 -n -c ../dist/HotShare.exe > installer/payload/HotShare.exe.gz
( cd installer && go build -trimpath -ldflags "-s -w -H=windowsgui" -o ../../dist/HotShare-Setup.exe . )
if [ -z "$NO_ASSETS" ]; then
mkdir -p ../app/src/main/assets
cp ../dist/HotShare-Setup.exe ../app/src/main/assets/HotShare-Setup.exe
cp ../dist/HotShare.exe ../app/src/main/assets/HotShare.exe
fi
ls -l ../dist
