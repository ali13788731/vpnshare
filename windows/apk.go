package main

import (
	"embed"
	"os"
	"path/filepath"
	"sync"
)

// The Android app can travel with this program: either embedded (full build) or as HotShare.apk next to the exe
// (what the phone's "save for computer" zip contains).
//
//go:embed all:apk
var apkFS embed.FS

var (
	apkOnce sync.Once
	apkData []byte
)

func apkBytes() []byte {
	apkOnce.Do(func() { apkData = loadAPK() })
	return apkData
}

func loadAPK() []byte {
	if exe, err := os.Executable(); err == nil {
		if b, err := os.ReadFile(filepath.Join(filepath.Dir(exe), "HotShare.apk")); err == nil && len(b) > 1<<20 {
			return b
		}
	}
	if b, err := apkFS.ReadFile("apk/HotShare.apk"); err == nil && len(b) > 1<<20 {
		return b
	}
	return nil
}

func apkSize() int {
	if b := apkBytes(); b != nil {
		return len(b)
	}
	return 0
}

func tr(fa, en string) string {
	if getSettings().Lang == "en" {
		return en
	}
	return fa
}
