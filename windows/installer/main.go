//go:build windows

// HotShare-Setup.exe: a tiny per-user installer (no Administrator rights, no extra runtime).
// It contains the gzip-compressed HotShare.exe, installs it into %LOCALAPPDATA%\Programs\HotShare, adds a Start Menu
// shortcut and an "Apps & features" entry whose Uninstall runs "HotShare.exe --uninstall".
package main

import (
	"bytes"
	"compress/gzip"
	_ "embed"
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

//go:embed payload/HotShare.exe.gz
var payload []byte

const (
	version = "4.0.0"
	regPath = `Software\Microsoft\Windows\CurrentVersion\Uninstall\HotShare`
)

var (
	advapi      = syscall.NewLazyDLL("advapi32.dll")
	user32      = syscall.NewLazyDLL("user32.dll")
	kernel32    = syscall.NewLazyDLL("kernel32.dll")
	pCreateKey  = advapi.NewProc("RegCreateKeyExW")
	pSetValue   = advapi.NewProc("RegSetValueExW")
	pMessageBox = user32.NewProc("MessageBoxW")
	pUILang     = kernel32.NewProc("GetUserDefaultUILanguage")
)

func isFarsi() bool { r, _, _ := pUILang.Call(); return r&0x3ff == 0x29 }

func msgBox(title, text string, flags uintptr) uintptr {
	if isFarsi() {
		flags |= 0x00100000 | 0x00080000
	}
	t, _ := syscall.UTF16PtrFromString(text)
	c, _ := syscall.UTF16PtrFromString(title)
	r, _, _ := pMessageBox.Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(c)), flags|0x10000)
	return r
}

func tr(fa, en string) string {
	if isFarsi() {
		return fa
	}
	return en
}

func hidden(c *exec.Cmd) *exec.Cmd {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
	return c
}

func regSet(h syscall.Handle, name string, v any) {
	n, _ := syscall.UTF16PtrFromString(name)
	switch x := v.(type) {
	case string:
		u, _ := syscall.UTF16FromString(x)
		pSetValue.Call(uintptr(h), uintptr(unsafe.Pointer(n)), 0, uintptr(syscall.REG_SZ), uintptr(unsafe.Pointer(&u[0])), uintptr(len(u)*2))
	case uint32:
		pSetValue.Call(uintptr(h), uintptr(unsafe.Pointer(n)), 0, uintptr(syscall.REG_DWORD), uintptr(unsafe.Pointer(&x)), 4)
	}
}

func fail(err error) {
	msgBox("HotShare", tr("نصب انجام نشد:\n", "Installation failed:\n")+err.Error(), 0x10)
	os.Exit(1)
}

func main() {
	silent := false
	for _, a := range os.Args[1:] {
		if strings.EqualFold(a, "/S") {
			silent = true
		}
	}
	local := os.Getenv("LOCALAPPDATA")
	if local == "" {
		fail(fmt.Errorf("LOCALAPPDATA is not set"))
	}
	dir := filepath.Join(local, "Programs", "HotShare")
	exe := filepath.Join(dir, "HotShare.exe")
	_, upgrading := os.Stat(exe)

	if !silent {
		q := tr("HotShare نصب شود؟\n\nنصب فقط برای همین کاربر است و به دسترسی مدیر (Administrator) نیاز ندارد.", "Install HotShare?\n\nIt installs for this Windows user only and needs no Administrator rights.")
		if upgrading == nil {
			q = tr("HotShare به‌روزرسانی شود؟ تنظیمات شما حفظ می‌شود.", "Update HotShare? Your settings are kept.")
		}
		if msgBox("HotShare "+version, q, 0x4|0x20) != 6 {
			return
		}
	}

	if upgrading == nil { // a running old copy must put the network settings back first, then stop
		hidden(exec.Command(exe, "--restore-proxy")).Run()
		hidden(exec.Command("taskkill", "/F", "/IM", "HotShare.exe")).Run()
		time.Sleep(600 * time.Millisecond)
	}
	if err := os.MkdirAll(dir, 0o755); err != nil {
		fail(err)
	}
	zr, err := gzip.NewReader(bytes.NewReader(payload))
	if err != nil {
		fail(err)
	}
	data, err := io.ReadAll(zr)
	if err != nil || len(data) < 1<<20 {
		fail(fmt.Errorf("the installer file is damaged, download it again"))
	}
	tmp := exe + ".new"
	if err := os.WriteFile(tmp, data, 0o755); err != nil {
		fail(err)
	}
	var rerr error
	for i := 0; i < 6; i++ {
		if rerr = os.Rename(tmp, exe); rerr == nil {
			break
		}
		time.Sleep(500 * time.Millisecond)
	}
	if rerr != nil {
		os.Remove(tmp)
		fail(rerr)
	}

	// the phone's "save for computer" package carries the Android app next to this installer: keep it with the program
	if self, err := os.Executable(); err == nil {
		if b, err := os.ReadFile(filepath.Join(filepath.Dir(self), "HotShare.apk")); err == nil && len(b) > 1<<20 {
			os.WriteFile(filepath.Join(dir, "HotShare.apk"), b, 0o644)
		}
	}

	// Start Menu shortcut (PowerShell's WScript.Shell is present on every Windows 10/11)
	lnk := filepath.Join(os.Getenv("APPDATA"), `Microsoft\Windows\Start Menu\Programs\HotShare.lnk`)
	ps := fmt.Sprintf(`$s=(New-Object -ComObject WScript.Shell).CreateShortcut('%s');$s.TargetPath='%s';$s.WorkingDirectory='%s';$s.IconLocation='%s,0';$s.Description='HotShare';$s.Save()`,
		strings.ReplaceAll(lnk, "'", "''"), strings.ReplaceAll(exe, "'", "''"), strings.ReplaceAll(dir, "'", "''"), strings.ReplaceAll(exe, "'", "''"))
	hidden(exec.Command("powershell", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", ps)).Run()

	// "Apps & features" entry
	var h syscall.Handle
	kp, _ := syscall.UTF16PtrFromString(regPath)
	var disp uint32
	r, _, _ := pCreateKey.Call(uintptr(syscall.HKEY_CURRENT_USER), uintptr(unsafe.Pointer(kp)), 0, 0, 0, uintptr(0xF003F|0), 0, uintptr(unsafe.Pointer(&h)), uintptr(unsafe.Pointer(&disp)))
	if r == 0 {
		regSet(h, "DisplayName", "HotShare")
		regSet(h, "DisplayVersion", version)
		regSet(h, "Publisher", "Mr.PC")
		regSet(h, "InstallLocation", dir)
		regSet(h, "DisplayIcon", exe)
		regSet(h, "UninstallString", `"`+exe+`" --uninstall`)
		regSet(h, "QuietUninstallString", `"`+exe+`" --uninstall /S`)
		regSet(h, "InstallDate", time.Now().Format("20060102"))
		regSet(h, "NoModify", uint32(1))
		regSet(h, "NoRepair", uint32(1))
		regSet(h, "EstimatedSize", uint32(len(data)/1024))
		syscall.RegCloseKey(h)
	}

	if !silent {
		if msgBox("HotShare", tr("نصب کامل شد. HotShare اجرا شود؟", "Installed. Start HotShare now?"), 0x4|0x40) == 6 {
			exec.Command(exe).Start()
		}
	}
}
