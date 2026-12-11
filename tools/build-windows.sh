#!/bin/sh
# Builds the Windows client (HotShare.exe) and the installer (HotShare-Setup.exe). Needs Go >= 1.22 only.
# Output: dist/HotShare.exe, dist/HotShare-Setup.exe, and a copy of the installer in the Android assets
# (app/src/main/assets/HotShare-Setup.exe) so the phone app can hand it to the PC.
set -e
cd "$(dirname "$0")/../windows"
export GOOS=windows GOARCH=amd64 CGO_ENABLED=0
mkdir -p ../dist installer/payload
go build -trimpath -ldflags "-s -w -H=windowsgui" -o ../dist/HotShare.exe .
gzip -9 -n -c ../dist/HotShare.exe > installer/payload/HotShare.exe.gz
( cd installer && go build -trimpath -ldflags "-s -w -H=windowsgui" -o ../../dist/HotShare-Setup.exe . )
mkdir -p ../app/src/main/assets
cp ../dist/HotShare-Setup.exe ../app/src/main/assets/HotShare-Setup.exe
ls -l ../dist
