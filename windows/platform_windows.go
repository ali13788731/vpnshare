//go:build windows

package main

import (
	"path/filepath"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"strings"
	"syscall"
	"unsafe"
)

var (
	advapi   = syscall.NewLazyDLL("advapi32.dll")
	crypt32  = syscall.NewLazyDLL("crypt32.dll")
	wininet  = syscall.NewLazyDLL("wininet.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")

	pRegSetValueEx  = advapi.NewProc("RegSetValueExW")
	pRegDeleteValue = advapi.NewProc("RegDeleteValueW")
	pCryptProtect   = crypt32.NewProc("CryptProtectData")
	pCryptUnprotect = crypt32.NewProc("CryptUnprotectData")
	pInternetSetOpt = wininet.NewProc("InternetSetOptionW")
	pLocalFree      = kernel32.NewProc("LocalFree")
)

const inetKey = `Software\Microsoft\Windows\CurrentVersion\Internet Settings`

func baseDir() string {
	// portable mode: a "portable.txt" next to the exe keeps all data in .\data
	if exe, err := os.Executable(); err == nil {
		dir := filepath.Dir(exe)
		if _, err := os.Stat(filepath.Join(dir, "portable.txt")); err == nil {
			return filepath.Join(dir, "data")
		}
	}
	if d := os.Getenv("LOCALAPPDATA"); d != "" {
		return d
	}
	d, _ := os.UserConfigDir()
	return d
}

func hideCmd(c *exec.Cmd) {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
}

func deviceName() string {
	n, _ := os.Hostname()
	if n == "" {
		n = "Windows PC"
	}
	return n
}

func openKey(path string, access uint32) (syscall.Handle, error) {
	var h syscall.Handle
	p, _ := syscall.UTF16PtrFromString(path)
	if err := syscall.RegOpenKeyEx(syscall.HKEY_CURRENT_USER, p, 0, access, &h); err != nil {
		return 0, err
	}
	return h, nil
}

func regGet(h syscall.Handle, name string) (val string, dword uint32, typ uint32, ok bool) {
	n, _ := syscall.UTF16PtrFromString(name)
	var size uint32
	if syscall.RegQueryValueEx(h, n, nil, &typ, nil, &size) != nil || size == 0 && typ != syscall.REG_DWORD {
		if syscall.RegQueryValueEx(h, n, nil, &typ, nil, &size) != nil {
			return "", 0, 0, false
		}
	}
	buf := make([]byte, size+2)
	size2 := uint32(len(buf))
	if syscall.RegQueryValueEx(h, n, nil, &typ, &buf[0], &size2) != nil {
		return "", 0, 0, false
	}
	if typ == syscall.REG_DWORD && size2 >= 4 {
		return "", *(*uint32)(unsafe.Pointer(&buf[0])), typ, true
	}
	u := make([]uint16, size2/2)
	for i := range u {
		u[i] = uint16(buf[2*i]) | uint16(buf[2*i+1])<<8
	}
	return strings.TrimRight(syscall.UTF16ToString(u), "\x00"), 0, typ, true
}

func regSetString(h syscall.Handle, name, v string) error {
	n, _ := syscall.UTF16PtrFromString(name)
	u, _ := syscall.UTF16FromString(v)
	r, _, _ := pRegSetValueEx.Call(uintptr(h), uintptr(unsafe.Pointer(n)), 0, uintptr(syscall.REG_SZ), uintptr(unsafe.Pointer(&u[0])), uintptr(len(u)*2))
	if r != 0 {
		return syscall.Errno(r)
	}
	return nil
}

func regSetDword(h syscall.Handle, name string, v uint32) error {
	n, _ := syscall.UTF16PtrFromString(name)
	r, _, _ := pRegSetValueEx.Call(uintptr(h), uintptr(unsafe.Pointer(n)), 0, uintptr(syscall.REG_DWORD), uintptr(unsafe.Pointer(&v)), 4)
	if r != 0 {
		return syscall.Errno(r)
	}
	return nil
}

func regDelete(h syscall.Handle, name string) {
	n, _ := syscall.UTF16PtrFromString(name)
	pRegDeleteValue.Call(uintptr(h), uintptr(unsafe.Pointer(n)))
}

func getProxy() (ProxyState, error) {
	var s ProxyState
	h, err := openKey(inetKey, syscall.KEY_QUERY_VALUE)
	if err != nil {
		return s, err
	}
	defer syscall.RegCloseKey(h)
	if _, d, _, ok := regGet(h, "ProxyEnable"); ok {
		s.HasEnable, s.Enable = true, d
	}
	if v, _, _, ok := regGet(h, "ProxyServer"); ok {
		s.HasServer, s.Server = true, v
	}
	if v, _, _, ok := regGet(h, "ProxyOverride"); ok {
		s.HasOverride, s.Override = true, v
	}
	if v, _, _, ok := regGet(h, "AutoConfigURL"); ok {
		s.HasAutoConfig, s.AutoConfig = true, v
	}
	return s, nil
}

func setProxy(s ProxyState) error {
	h, err := openKey(inetKey, syscall.KEY_SET_VALUE|syscall.KEY_QUERY_VALUE)
	if err != nil {
		return err
	}
	defer syscall.RegCloseKey(h)
	var first error
	keep := func(e error) {
		if first == nil {
			first = e
		}
	}
	if s.HasServer {
		keep(regSetString(h, "ProxyServer", s.Server))
	} else {
		regDelete(h, "ProxyServer")
	}
	if s.HasOverride {
		keep(regSetString(h, "ProxyOverride", s.Override))
	} else {
		regDelete(h, "ProxyOverride")
	}
	if s.HasAutoConfig {
		keep(regSetString(h, "AutoConfigURL", s.AutoConfig))
	} else {
		regDelete(h, "AutoConfigURL")
	}
	en := uint32(0)
	if s.HasEnable {
		en = s.Enable
	}
	keep(regSetDword(h, "ProxyEnable", en))
	return first
}

// notifyProxy makes running programs (browsers, ...) re-read the proxy settings immediately.
func notifyProxy() {
	pInternetSetOpt.Call(0, 39, 0, 0) // INTERNET_OPTION_SETTINGS_CHANGED
	pInternetSetOpt.Call(0, 37, 0, 0) // INTERNET_OPTION_REFRESH
}

type dataBlob struct {
	cb uint32
	pb *byte
}

func blob(b []byte) dataBlob {
	if len(b) == 0 {
		return dataBlob{}
	}
	return dataBlob{uint32(len(b)), &b[0]}
}

// protect / unprotect: Windows DPAPI - only this Windows user on this PC can read it.
func protect(b []byte) []byte {
	in, out := blob(b), dataBlob{}
	r, _, _ := pCryptProtect.Call(uintptr(unsafe.Pointer(&in)), 0, 0, 0, 0, 1 /*UI forbidden*/, uintptr(unsafe.Pointer(&out)))
	if r == 0 {
		return nil
	}
	defer pLocalFree.Call(uintptr(unsafe.Pointer(out.pb)))
	return append([]byte(nil), unsafe.Slice(out.pb, out.cb)...)
}

func unprotect(b []byte) ([]byte, error) {
	if len(b) == 0 {
		return nil, errors.New("empty")
	}
	in, out := blob(b), dataBlob{}
	r, _, _ := pCryptUnprotect.Call(uintptr(unsafe.Pointer(&in)), 0, 0, 0, 0, 1, uintptr(unsafe.Pointer(&out)))
	if r == 0 {
		return nil, errors.New("cannot decrypt")
	}
	defer pLocalFree.Call(uintptr(unsafe.Pointer(out.pb)))
	return append([]byte(nil), unsafe.Slice(out.pb, out.cb)...), nil
}

func gateways() []string {
	c := exec.Command("route", "print", "-4", "0.0.0.0")
	hideCmd(c)
	out, _ := c.Output()
	var gw []string
	for _, l := range strings.Split(string(out), "\n") {
		f := strings.Fields(l)
		if len(f) >= 5 && f[0] == "0.0.0.0" && f[1] == "0.0.0.0" {
			gw = append(gw, f[2])
		}
	}
	return gw
}

func windowsVersion() string {
	h, err := openKey(`SOFTWARE\Microsoft\Windows NT\CurrentVersion`, syscall.KEY_QUERY_VALUE)
	if err != nil {
		return "Windows"
	}
	defer syscall.RegCloseKey(h)
	p, _, _, _ := regGet(h, "ProductName")
	b, _, _, _ := regGet(h, "CurrentBuild")
	return strings.TrimSpace(p + " build " + b)
}

// openUI opens the interface as an app window of Edge/Chrome (own profile => closing the window ends the process),
// or in the default browser as a fallback.
func openUI(url string) { openUISized(url, 1100, 760) }

func openUISized(url string, w, h int) {
	profile := dataDir() + `\profile`
	var cands []string
	for _, env := range []string{"ProgramFiles(x86)", "ProgramFiles", "LOCALAPPDATA"} {
		d := os.Getenv(env)
		if d == "" {
			continue
		}
		cands = append(cands, d+`\Microsoft\Edge\Application\msedge.exe`, d+`\Google\Chrome\Application\chrome.exe`)
	}
	for _, exe := range cands {
		if _, err := os.Stat(exe); err == nil {
			c := exec.Command(exe, "--app="+url, "--user-data-dir="+profile, fmt.Sprintf("--window-size=%d,%d", w, h), "--no-first-run", "--no-default-browser-check", "--disable-extensions")
			if c.Start() == nil {
				return
			}
		}
	}
	exec.Command("rundll32", "url.dll,FileProtocolHandler", url).Start()
}

func openSettings(page string) { exec.Command("rundll32", "url.dll,FileProtocolHandler", page).Start() }
