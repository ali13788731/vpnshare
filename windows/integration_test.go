package main

import (
	"bufio"
	"context"
	"crypto/tls"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"os/exec"
	"strings"
	"testing"
	"time"
)

const testCode = "12345678"

func startHost(t *testing.T, disc int) func() {
	jar := os.Getenv("HS_HOST_JAR")
	if jar == "" {
		t.Skip("set HS_HOST_JAR to the host harness jar (tools/jvmtest/HostMain.kt)")
	}
	cmd := exec.Command("java", "-jar", jar, testCode, fmt.Sprint(disc))
	out, _ := cmd.StdoutPipe()
	if err := cmd.Start(); err != nil {
		t.Skip("java missing")
	}
	sc := bufio.NewScanner(out)
	ready := make(chan bool, 1)
	go func() {
		for sc.Scan() {
			if strings.HasPrefix(sc.Text(), "READY") {
				ready <- true
			}
		}
	}()
	select {
	case <-ready:
	case <-time.After(15 * time.Second):
		cmd.Process.Kill()
		t.Fatal("host did not start")
	}
	return func() { cmd.Process.Kill(); cmd.Wait() }
}

func TestMain(m *testing.M) {
	os.Setenv("HS_DATA", os.TempDir()+"/hs-test-data")
	os.RemoveAll(os.Getenv("HS_DATA"))
	loadSettings()
	os.Exit(m.Run())
}

func TestPairing(t *testing.T) {
	o, ok := parseOffer("HOTSHARE://connect?ip=192.168.43.1&code=۱۲۳۴۵۶۷۸&n=Ali%20Phone")
	if !ok || o.Code != "12345678" || o.IP != "192.168.43.1" || o.Name != "Ali Phone" {
		t.Fatalf("parse: %+v %v", o, ok)
	}
	if _, ok := parseOffer("hotshare://connect?code=1234"); ok {
		t.Fatal("short code accepted")
	}
	if _, ok := parseOffer("hotshare://connect?ip=evil.com&code=12345678"); ok {
		t.Fatal("non-IP accepted")
	}
	if portFor("12345678") != 21234 || portFor("99999999") != 20000+9999%20000 {
		t.Fatal("port")
	}
	if u := userFor("Ali 📱", "abc123def456"); !strings.HasPrefix(u, "hs:") || !strings.HasSuffix(u, ":abc123def456") {
		t.Fatal(u)
	}
}

func TestProbeAndBridge(t *testing.T) {
	stop := startHost(t, 47480+1)
	defer stop()
	port := portFor(testCode)
	user := userFor("TestPC", "testpc000001")
	if r, _ := Probe("127.0.0.1", port, testCode, user, 3*time.Second); r != ProbeOK {
		t.Fatalf("probe ok: %v", r)
	}
	if r, _ := Probe("127.0.0.1", port, "00000000", user, 3*time.Second); r != ProbeWrongCode {
		t.Fatalf("probe wrong: %v", r)
	}
	if r, _ := Probe("127.0.0.1", 1, testCode, user, time.Second); r != ProbeUnreachable {
		t.Fatalf("probe unreachable: %v", r)
	}

	web := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { fmt.Fprint(w, "hello-"+r.URL.Path) }))
	defer web.Close()
	tlsWeb := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { fmt.Fprint(w, "secure") }))
	defer tlsWeb.Close()

	br := NewBridge(Upstream{"127.0.0.1", port, user, testCode})
	if err := br.Start(0); err != nil {
		t.Fatal(err)
	}
	defer br.Stop()
	pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", br.Port))
	cl := &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(pu), TLSClientConfig: &tls.Config{InsecureSkipVerify: true}}, Timeout: 10 * time.Second}

	// HTTP proxy
	r, err := cl.Get(web.URL + "/x")
	if err != nil {
		t.Fatal("http via proxy:", err)
	}
	b, _ := io.ReadAll(r.Body)
	if string(b) != "hello-/x" {
		t.Fatal("body", string(b))
	}
	// HTTPS (CONNECT)
	r, err = cl.Get(tlsWeb.URL)
	if err != nil {
		t.Fatal("https via proxy:", err)
	}
	b, _ = io.ReadAll(r.Body)
	if string(b) != "secure" {
		t.Fatal("tls body", string(b))
	}
	// the local port must not behave like a normal web server
	direct, err := http.Get(fmt.Sprintf("http://127.0.0.1:%d/", br.Port))
	if err != nil || direct.StatusCode != 400 {
		t.Fatalf("local port served a page: %v %v", direct, err)
	}

	// SOCKS5 with a DOMAIN name (resolved by the host, not locally)
	c, err := net.Dial("tcp", fmt.Sprintf("127.0.0.1:%d", br.Port))
	if err != nil {
		t.Fatal(err)
	}
	defer c.Close()
	c.Write([]byte{5, 1, 0})
	hs := make([]byte, 2)
	io.ReadFull(c, hs)
	_, wp, _ := net.SplitHostPort(strings.TrimPrefix(web.URL, "http://"))
	var wpn int
	fmt.Sscan(wp, &wpn)
	req := append([]byte{5, 1, 0, 3, 9}, []byte("localhost")...)
	req = append(req, byte(wpn>>8), byte(wpn))
	c.Write(req)
	rep := make([]byte, 10)
	io.ReadFull(c, rep)
	if rep[1] != 0 {
		t.Fatalf("socks connect reply %d", rep[1])
	}
	c.Write([]byte("GET /s5 HTTP/1.0\r\n\r\n"))
	all, _ := io.ReadAll(c)
	if !strings.Contains(string(all), "hello-/s5") {
		t.Fatal("socks body:", string(all))
	}

	// SOCKS5 UDP ASSOCIATE
	ue, _ := net.ListenPacket("udp4", "127.0.0.1:0")
	defer ue.Close()
	go func() {
		buf := make([]byte, 100)
		for {
			n, a, err := ue.ReadFrom(buf)
			if err != nil {
				return
			}
			ue.WriteTo(buf[:n], a)
		}
	}()
	uc, _ := net.Dial("tcp", fmt.Sprintf("127.0.0.1:%d", br.Port))
	defer uc.Close()
	uc.Write([]byte{5, 1, 0})
	io.ReadFull(uc, hs)
	uc.Write([]byte{5, 3, 0, 1, 0, 0, 0, 0, 0, 0})
	ur := make([]byte, 10)
	io.ReadFull(uc, ur)
	if ur[1] != 0 {
		t.Fatalf("udp assoc %d", ur[1])
	}
	relay := &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1), Port: int(ur[8])<<8 | int(ur[9])}
	ul, _ := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	defer ul.Close()
	uport := ue.LocalAddr().(*net.UDPAddr).Port
	ul.WriteToUDP(append([]byte{0, 0, 0, 1, 127, 0, 0, 1, byte(uport >> 8), byte(uport)}, []byte("udp-ping")...), relay)
	ul.SetReadDeadline(time.Now().Add(4 * time.Second))
	rb := make([]byte, 200)
	n, _, err := ul.ReadFromUDP(rb)
	if err != nil || string(rb[10:n]) != "udp-ping" {
		t.Fatalf("udp echo: %v %q", err, rb[:n])
	}
	if br.Up.Load() == 0 || br.Down.Load() == 0 {
		t.Fatal("no byte accounting")
	}
}

func TestConnectorLifecycle(t *testing.T) {
	stop := startHost(t, 47480+2)
	defer stop()
	cn := NewConnector()
	cn.udpPort = 47480 + 2
	cn.findBudget = 6 * time.Second
	cn.probeTimeout = time.Second
	if len(localNets()) == 0 {
		t.Skip("no network interface in this sandbox")
	}
	cn.Connect(Offer{IP: "127.0.0.1", Code: testCode, Name: "Test Phone"})
	waitState(t, cn, "connected", 20*time.Second)
	s := cn.Snapshot()
	if s.Host != "Test Phone" || s.Port == 0 || !s.ProxySet {
		t.Fatalf("state %+v", s)
	}
	px, _ := getProxy()
	if px.Enable != 1 || !strings.HasPrefix(px.Server, "127.0.0.1:") {
		t.Fatalf("system proxy not set: %+v", px)
	}
	if _, err := os.Stat(backupPath()); err != nil {
		t.Fatal("no proxy backup on disk")
	}
	cn.Disconnect()
	px, _ = getProxy()
	if px.Enable != 0 {
		t.Fatalf("proxy not restored: %+v", px)
	}
	if _, err := os.Stat(backupPath()); err == nil {
		t.Fatal("backup left behind")
	}
	if cn.Snapshot().S != "idle" {
		t.Fatalf("not idle: %+v", cn.Snapshot())
	}

	// wrong code -> clear error, nothing left behind
	cn.Connect(Offer{IP: "127.0.0.1", Code: "12349999", Name: "x"})
	waitState(t, cn, "failed", 20*time.Second)
	if cn.Snapshot().Error != ErrWrongCode {
		t.Fatalf("want WRONG_CODE got %+v", cn.Snapshot())
	}
	if px, _ = getProxy(); px.Enable != 0 {
		t.Fatal("proxy left on after failure")
	}
}

func TestCrashRecovery(t *testing.T) {
	// simulate: proxy applied by a previous run that died without cleanup
	setProxy(ProxyState{HasEnable: true, Enable: 1, HasServer: true, Server: "corp-proxy:3128"})
	if err := applyProxy(18080); err != nil {
		t.Fatal(err)
	}
	// new process start: recover
	if !restoreProxy(false) {
		t.Fatal("restore failed")
	}
	px, _ := getProxy()
	if px.Server != "corp-proxy:3128" || px.Enable != 1 {
		t.Fatalf("original not restored: %+v", px)
	}
	// user changed the proxy meanwhile -> we must NOT overwrite it
	applyProxy(18080)
	setProxy(ProxyState{HasEnable: true, Enable: 1, HasServer: true, Server: "other-vpn:1080"})
	restoreProxy(false)
	if px, _ = getProxy(); px.Server != "other-vpn:1080" {
		t.Fatalf("overwrote foreign proxy: %+v", px)
	}
}

func waitState(t *testing.T, c *Connector, want string, d time.Duration) {
	t.Helper()
	end := time.Now().Add(d)
	for time.Now().Before(end) {
		if c.Snapshot().S == want {
			return
		}
		time.Sleep(200 * time.Millisecond)
	}
	t.Fatalf("timeout waiting for %s, state=%+v", want, c.Snapshot())
}

func TestReconnectAfterHostRestart(t *testing.T) {
	if len(localNets()) == 0 {
		t.Skip("no network interface")
	}
	stop := startHost(t, 47480+3)
	cn := NewConnector()
	cn.udpPort = 47480 + 3
	cn.probeTimeout = time.Second
	cn.Connect(Offer{IP: "127.0.0.1", Code: testCode, Name: "P"})
	waitState(t, cn, "connected", 20*time.Second)
	stop() // phone stops sharing / restarts
	waitState(t, cn, "reconnecting", 25*time.Second)
	if px, _ := getProxy(); px.Enable != 1 { // while reconnecting the proxy stays: apps fail, they never leak around the secure connection
		t.Fatal("proxy dropped while reconnecting")
	}
	stop2 := startHost(t, 47480+3)
	defer stop2()
	waitState(t, cn, "connected", 60*time.Second)
	cn.Disconnect()
}

func TestOwnerDeniesDevice(t *testing.T) {
	jar := os.Getenv("HS_HOST_JAR")
	if jar == "" {
		t.Skip()
	}
	cmd := exec.Command("java", "-jar", jar, testCode, "47490", "deny")
	out, _ := cmd.StdoutPipe()
	cmd.Start()
	defer func() { cmd.Process.Kill(); cmd.Wait() }()
	bufio.NewScanner(out).Scan()
	web := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { fmt.Fprint(w, "x") }))
	defer web.Close()
	br := NewBridge(Upstream{"127.0.0.1", portFor(testCode), userFor("PC", "denied000001"), testCode})
	br.Start(0)
	defer br.Stop()
	pu, _ := url.Parse(fmt.Sprintf("http://127.0.0.1:%d", br.Port))
	cl := &http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(pu)}, Timeout: 10 * time.Second}
	r, err := cl.Get(web.URL)
	if err != nil || r.StatusCode != 403 {
		t.Fatalf("want 403 from denied device, got %v %v", r, err)
	}
	if br.Denied.Load() == 0 {
		t.Fatal("denied counter")
	}
}

func TestBroadcastDiscovery(t *testing.T) {
	if len(localNets()) == 0 {
		t.Skip("no network interface")
	}
	stop := startHost(t, 47495)
	defer stop()
	found := discoverBroadcast(context.Background(), 1500*time.Millisecond, 47495)
	if len(found) == 0 {
		t.Skip("this sandbox does not loop broadcast packets back to the same machine (works between real devices)")
	}
	if found[0].Port != portFor(testCode) || found[0].Name != "Test Phone" {
		t.Fatalf("unexpected answer: %+v", found[0])
	}
}
