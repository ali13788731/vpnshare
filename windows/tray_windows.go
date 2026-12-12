//go:build windows

package main

// A tray icon (next to the clock) for "minimize": the window is closed, sharing / the connection keeps running,
// a click on the icon opens the window again. Plain Win32 through syscall, no extra libraries.

import (
	"os"
	"runtime"
	"sync"
	"syscall"
	"unsafe"
)

var (
	trayUser32  = syscall.NewLazyDLL("user32.dll")
	trayShell32 = syscall.NewLazyDLL("shell32.dll")

	pRegisterClassEx  = trayUser32.NewProc("RegisterClassExW")
	pCreateWindowEx   = trayUser32.NewProc("CreateWindowExW")
	pDefWindowProc    = trayUser32.NewProc("DefWindowProcW")
	pGetMessage       = trayUser32.NewProc("GetMessageW")
	pTranslateMessage = trayUser32.NewProc("TranslateMessage")
	pDispatchMessage  = trayUser32.NewProc("DispatchMessageW")
	pPostMessage      = trayUser32.NewProc("PostMessageW")
	pLoadIcon         = trayUser32.NewProc("LoadIconW")
	pRegisterWinMsg   = trayUser32.NewProc("RegisterWindowMessageW")
	pCreatePopupMenu  = trayUser32.NewProc("CreatePopupMenu")
	pAppendMenu       = trayUser32.NewProc("AppendMenuW")
	pTrackPopupMenu   = trayUser32.NewProc("TrackPopupMenu")
	pDestroyMenu      = trayUser32.NewProc("DestroyMenu")
	pGetCursorPos     = trayUser32.NewProc("GetCursorPos")
	pSetForeground    = trayUser32.NewProc("SetForegroundWindow")
	pShellNotifyIcon  = trayShell32.NewProc("Shell_NotifyIconW")
	pGetModuleHandle  = kernel32.NewProc("GetModuleHandleW")
)

const (
	wmShow     = 0x8001 // WM_APP+1
	wmHide     = 0x8002
	wmTrayCB   = 0x8003
	nimAdd     = 0
	nimDelete  = 2
	nifMessage = 1
	nifIcon    = 2
	nifTip     = 4
)

type notifyIconData struct {
	cbSize           uint32
	hWnd             uintptr
	uID              uint32
	uFlags           uint32
	uCallbackMessage uint32
	hIcon            uintptr
	szTip            [128]uint16
	dwState          uint32
	dwStateMask      uint32
	szInfo           [256]uint16
	uTimeout         uint32
	szInfoTitle      [64]uint16
	dwInfoFlags      uint32
	guidItem         [16]byte
	hBalloonIcon     uintptr
}

type wndClassEx struct {
	cbSize        uint32
	style         uint32
	lpfnWndProc   uintptr
	cbClsExtra    int32
	cbWndExtra    int32
	hInstance     uintptr
	hIcon         uintptr
	hCursor       uintptr
	hbrBackground uintptr
	lpszMenuName  *uint16
	lpszClassName *uint16
	hIconSm       uintptr
}

type winMsg struct {
	hwnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	ptX     int32
	ptY     int32
}

var tray struct {
	mu                  sync.Mutex
	hwnd                uintptr
	ready               chan struct{}
	icon                uintptr
	visible             bool
	taskbarCreated      uint32
	onOpen, onExit      func()
	openLabel, exitText string
}

func u16(s string) *uint16 { p, _ := syscall.UTF16PtrFromString(s); return p }

func trayData() *notifyIconData {
	d := &notifyIconData{hWnd: tray.hwnd, uID: 1, uFlags: nifMessage | nifIcon | nifTip, uCallbackMessage: wmTrayCB, hIcon: tray.icon}
	d.cbSize = uint32(unsafe.Sizeof(*d))
	copy(d.szTip[:], syscall.StringToUTF16("HotShare"))
	return d
}

func trayProc(hwnd, msg, wp, lp uintptr) uintptr {
	switch uint32(msg) {
	case wmShow:
		if !tray.visible {
			tray.visible = true
			pShellNotifyIcon.Call(nimAdd, uintptr(unsafe.Pointer(trayData())))
		}
		return 0
	case wmHide:
		if tray.visible {
			tray.visible = false
			pShellNotifyIcon.Call(nimDelete, uintptr(unsafe.Pointer(trayData())))
		}
		return 0
	case wmTrayCB:
		switch uint32(lp) {
		case 0x202, 0x203: // left click / double click
			go tray.onOpen()
		case 0x205: // right click: small menu
			menu, _, _ := pCreatePopupMenu.Call()
			pAppendMenu.Call(menu, 0, 1, uintptr(unsafe.Pointer(u16(tray.openLabel))))
			pAppendMenu.Call(menu, 0, 2, uintptr(unsafe.Pointer(u16(tray.exitText))))
			var pt struct{ x, y int32 }
			pGetCursorPos.Call(uintptr(unsafe.Pointer(&pt)))
			pSetForeground.Call(hwnd)
			cmd, _, _ := pTrackPopupMenu.Call(menu, 0x100|0x20, uintptr(pt.x), uintptr(pt.y), 0, hwnd, 0) // RETURNCMD|BOTTOMALIGN
			pDestroyMenu.Call(menu)
			switch cmd {
			case 1:
				go tray.onOpen()
			case 2:
				go tray.onExit()
			}
		}
		return 0
	}
	if uint32(msg) == tray.taskbarCreated && tray.visible { // Explorer restarted: put the icon back
		pShellNotifyIcon.Call(nimAdd, uintptr(unsafe.Pointer(trayData())))
		return 0
	}
	r, _, _ := pDefWindowProc.Call(hwnd, msg, wp, lp)
	return r
}

// trayStart creates the hidden window and its message loop (once). The icon itself appears with trayShow.
func trayStart(openLabel, exitLabel string, onOpen, onExit func()) {
	tray.mu.Lock()
	defer tray.mu.Unlock()
	tray.openLabel, tray.exitText, tray.onOpen, tray.onExit = openLabel, exitLabel, onOpen, onExit
	if tray.ready != nil {
		return
	}
	tray.ready = make(chan struct{})
	go func() {
		runtime.LockOSThread()
		hInst, _, _ := pGetModuleHandle.Call(0)
		for id := uintptr(1); id < 16 && tray.icon == 0; id++ { // the icon of HotShare.exe, whatever its resource id
			tray.icon, _, _ = pLoadIcon.Call(hInst, id)
		}
		if tray.icon == 0 {
			tray.icon, _, _ = pLoadIcon.Call(0, 32512) // generic application icon
		}
		tb, _, _ := pRegisterWinMsg.Call(uintptr(unsafe.Pointer(u16("TaskbarCreated"))))
		tray.taskbarCreated = uint32(tb)
		cls := u16("HotShareTray")
		wc := wndClassEx{lpfnWndProc: syscall.NewCallback(trayProc), hInstance: hInst, lpszClassName: cls}
		wc.cbSize = uint32(unsafe.Sizeof(wc))
		pRegisterClassEx.Call(uintptr(unsafe.Pointer(&wc)))
		h, _, _ := pCreateWindowEx.Call(0, uintptr(unsafe.Pointer(cls)), uintptr(unsafe.Pointer(u16("HotShare"))), 0, 0, 0, 0, 0, 0, 0, hInst, 0)
		if h == 0 {
			logf("tray: window not created")
			close(tray.ready)
			return
		}
		tray.hwnd = h
		close(tray.ready)
		var m winMsg
		for {
			r, _, _ := pGetMessage.Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
			if int32(r) <= 0 {
				return
			}
			pTranslateMessage.Call(uintptr(unsafe.Pointer(&m)))
			pDispatchMessage.Call(uintptr(unsafe.Pointer(&m)))
		}
	}()
}

func trayPost(msg uintptr) {
	if tray.ready == nil {
		return
	}
	<-tray.ready
	if tray.hwnd != 0 {
		pPostMessage.Call(tray.hwnd, msg, 0, 0)
	}
}

func trayShow() { trayPost(wmShow) }
func trayHide() { trayPost(wmHide) }

// trayTest (hidden flag --tray-test) shows the icon for a moment: used to check this code on a real Windows.
func trayTest() {
	trayStart("Open", "Exit", func() {}, func() {})
	trayShow()
	<-tray.ready
	logf("tray test: window=%v icon=%v", tray.hwnd != 0, tray.icon != 0)
	os.Stdout.WriteString("tray window created\n")
}

// trayWorks reports whether the icon can really be shown (the hidden window exists).
func trayWorks() bool {
	if tray.ready == nil {
		return false
	}
	<-tray.ready
	return tray.hwnd != 0
}
