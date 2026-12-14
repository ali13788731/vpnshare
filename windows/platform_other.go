//go:build !windows

package main

// Stand-ins so the protocol core can be built and tested on Linux/macOS. The product is Windows-only.

import (
	"os"
	"os/exec"
	"sync"
)

var fakeProxy struct {
	sync.Mutex
	s ProxyState
}

func baseDir() string {
	if d := os.Getenv("HS_DATA"); d != "" {
		return d
	}
	d, _ := os.UserConfigDir()
	return d
}
func hideCmd(*exec.Cmd)  {}
func deviceName() string { n, _ := os.Hostname(); return n }
func getProxy() (ProxyState, error) {
	fakeProxy.Lock()
	defer fakeProxy.Unlock()
	return fakeProxy.s, nil
}
func setProxy(s ProxyState) error {
	fakeProxy.Lock()
	defer fakeProxy.Unlock()
	fakeProxy.s = s
	return nil
}
func notifyProxy()                             {}
func protect(b []byte) []byte                  { return b }
func unprotect(b []byte) ([]byte, error)       { return b, nil }
func gateways() []string                       { return nil }
func windowsVersion() string                   { return "non-windows test build" }
func openUI(url string)                        {}
func openSettings(string)                      {}
func trayStart(string, string, func(), func()) {}
func trayShow()                                {}
func trayHide()                                {}
func trayTest()                                {}
func openUISized(url string, w, h int)         {}
func trayWorks() bool                          { return true }
