//go:build windows

package main

import (
	"fmt"
	"io"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

const uninstallKey = `Software\Microsoft\Windows\CurrentVersion\Uninstall\HotShare`

var pRegDeleteKey = advapi.NewProc("RegDeleteKeyW")
var pMessageBox = syscall.NewLazyDLL("user32.dll").NewProc("MessageBoxW")
var pUILang = kernel32.NewProc("GetUserDefaultUILanguage")

func isFarsi() bool { r, _, _ := pUILang.Call(); return r&0x3ff == 0x29 }

func msgBox(title, text string, flags uintptr) uintptr {
	if isFarsi() {
		flags |= 0x00100000 | 0x00080000 // right-to-left reading + right aligned
	}
	t, _ := syscall.UTF16PtrFromString(text)
	c, _ := syscall.UTF16PtrFromString(title)
	r, _, _ := pMessageBox.Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(c)), flags|0x10000)
	return r
}

// runUninstall is started by Settings -> Apps -> Uninstall ("HotShare.exe --uninstall"). A running exe cannot delete
// itself, so it copies itself to %TEMP% and lets that copy do the cleanup.
func runUninstall(silent bool) {
	self, err := os.Executable()
	if err != nil {
		return
	}
	dir := filepath.Dir(self)
	tmp := filepath.Join(os.TempDir(), fmt.Sprintf("HotShare-uninstall-%d.exe", os.Getpid()))
	if copyFile(self, tmp) != nil {
		return
	}
	args := []string{"--do-uninstall", dir}
	if silent {
		args = append(args, "/S")
	}
	exec.Command(tmp, args...).Start()
}

func copyFile(src, dst string) error {
	in, err := os.Open(src)
	if err != nil {
		return err
	}
	defer in.Close()
	out, err := os.OpenFile(dst, os.O_CREATE|os.O_TRUNC|os.O_WRONLY, 0o755)
	if err != nil {
		return err
	}
	defer out.Close()
	_, err = io.Copy(out, in)
	return err
}

func doUninstall(dir string, silent bool) {
	// never delete anything that is not clearly our own folder
	if !strings.EqualFold(filepath.Base(dir), "HotShare") || !fileExists(filepath.Join(dir, "HotShare.exe")) {
		return
	}
	fa := isFarsi()
	if !silent {
		q := "HotShare removed from this computer?\n\nNetwork (proxy) settings will be restored first."
		title := "Uninstall HotShare"
		if fa {
			q, title = "HotShare از این کامپیوتر حذف شود؟\n\nابتدا تنظیمات شبکه (پروکسی) به حالت قبل برمی‌گردد.", "حذف HotShare"
		}
		if msgBox(title, q, 0x4|0x20) != 6 {
			return
		}
	}
	// 1) network settings back to normal, 2) stop any running copy
	loadSettings()
	restoreProxy(true)
	k := exec.Command("taskkill", "/F", "/IM", "HotShare.exe")
	hideCmd(k)
	k.Run()
	time.Sleep(700 * time.Millisecond)

	// 3) shortcuts, 4) registry entry, 5) program folder, 6) our data (settings, logs, browser profile)
	if ad := os.Getenv("APPDATA"); ad != "" {
		os.Remove(filepath.Join(ad, `Microsoft\Windows\Start Menu\Programs\HotShare.lnk`))
	}
	if up := os.Getenv("USERPROFILE"); up != "" {
		os.Remove(filepath.Join(up, `Desktop\HotShare.lnk`))
	}
	kp, _ := syscall.UTF16PtrFromString(uninstallKey)
	pRegDeleteKey.Call(uintptr(syscall.HKEY_CURRENT_USER), uintptr(unsafe.Pointer(kp)))
	for i := 0; i < 8; i++ {
		if os.RemoveAll(dir) == nil {
			break
		}
		time.Sleep(500 * time.Millisecond)
	}
	os.RemoveAll(filepath.Join(baseDir(), "HotShare"))

	// 7) this temporary copy deletes itself a moment after exit
	self, _ := os.Executable()
	c := exec.Command("cmd", "/c", "ping -n 3 127.0.0.1 >nul & del /f /q \""+self+"\"")
	hideCmd(c)
	c.Start()
	if !silent {
		if fa {
			msgBox("HotShare", "HotShare حذف شد و تنظیمات شبکه به حالت قبل برگشت.", 0x40)
		} else {
			msgBox("HotShare", "HotShare was removed and your network settings were restored.", 0x40)
		}
	}
}

func fileExists(p string) bool { _, err := os.Stat(p); return err == nil }
