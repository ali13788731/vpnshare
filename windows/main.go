package main

import (
	"fmt"
	"net"
	"net/http"
	"os"
	"strconv"
	"strings"
	"time"
)

func main() {
	for _, a := range os.Args[1:] {
		switch a {
		case "--version":
			fmt.Println("HotShare", version)
			return
		case "--restore-proxy": // used by the installer when it upgrades a running copy
			loadSettings()
			restoreProxy(true)
			return
		case "--tray-test":
			trayTest()
			time.Sleep(2 * time.Second)
			return
		case "--uninstall": // Settings -> Apps -> Uninstall
			runUninstall(hasArg("/S"))
			return
		case "--do-uninstall":
			if len(os.Args) > 2 {
				doUninstall(os.Args[2], hasArg("/S"))
			}
			return
		}
	}
	loadSettings()
	logf("start v%s", version)
	// crash recovery: a previous run may have died while the Windows proxy still pointed at us
	if restoreProxy(false) {
		logf("recovered proxy settings left by a previous run")
	}

	// one instance: if another HotShare is running, just show its window
	if openExisting() {
		return
	}

	cn := NewConnector()
	ln, err := net.Listen("tcp", "127.0.0.1:"+strconv.Itoa(uiPort))
	if err != nil {
		ln, err = net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			logf("cannot open interface port: %v", err)
			os.Exit(1)
		}
	}
	port := ln.Addr().(*net.TCPAddr).Port
	srv := newServer(cn, port)
	writeTokenFile(srv.token, port)
	hs := &http.Server{Handler: srv.handler(), ReadHeaderTimeout: 10 * time.Second}
	go hs.Serve(ln)
	srv.url = fmt.Sprintf("http://127.0.0.1:%d/?t=%s", port, srv.token)
	trayStart(tr("باز کردن هات‌شیر", "Open HotShare"), tr("خروج", "Exit"), func() { openUI(srv.url) }, srv.shutdown)
	go srv.watchWindow(time.Now())
	openUI(srv.url)

	<-srv.quit
	srv.host.Stop()
	cn.Disconnect() // stops the bridge and puts the network settings back
	os.Remove(instanceLockFile())
	hs.Close()
	logf("exit clean")
}

// openExisting: if a HotShare is already running, open its window and report true.
func openExisting() bool {
	b, err := os.ReadFile(instanceLockFile())
	if err != nil {
		return false
	}
	p := strings.SplitN(string(b), "\n", 2)
	if len(p) != 2 {
		return false
	}
	cl := http.Client{Timeout: 1500 * time.Millisecond}
	r, err := cl.Get("http://127.0.0.1:" + p[0] + "/api/ping")
	if err != nil {
		return false
	}
	defer r.Body.Close()
	buf := make([]byte, 32)
	n, _ := r.Body.Read(buf)
	if !strings.HasPrefix(string(buf[:n]), "hotshare") {
		return false
	}
	openUI("http://127.0.0.1:" + p[0] + "/?t=" + strings.TrimSpace(p[1]))
	return true
}

func hasArg(a string) bool {
	for _, x := range os.Args[1:] {
		if strings.EqualFold(x, a) {
			return true
		}
	}
	return false
}
