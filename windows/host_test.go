package main

import (
	"context"
	"io"
	"net"
	"strconv"
	"testing"
	"time"
)

// A computer sharing and a computer receiving, with the real client code on both ends.
func TestWindowsHostWithClient(t *testing.T) {
	echo, _ := net.Listen("tcp", "127.0.0.1:0")
	defer echo.Close()
	go func() {
		for {
			c, err := echo.Accept()
			if err != nil {
				return
			}
			go func() { io.Copy(c, c); c.Close() }()
		}
	}()
	ep := echo.Addr().(*net.TCPAddr).Port

	updateSettings(func(s *Settings) { s.AutoApprove = false })
	h := NewHost()
	h.udpPort = 47999
	if err := h.Start("31415926"); err != nil {
		t.Fatal(err)
	}
	defer h.Stop()
	port := portFor("31415926")
	user := userFor("Laptop", "abcdef123456")

	if r, _ := Probe("127.0.0.1", port, "31415926", user, time.Second); r != ProbeOK {
		t.Fatal("probe", r)
	}
	if r, _ := Probe("127.0.0.1", port, "31410000", user, time.Second); r != ProbeWrongCode {
		t.Fatal("wrong code accepted:", r)
	}

	up := Upstream{Host: "127.0.0.1", Port: port, User: user, Pass: "31415926"}
	// the owner allows the new device; this computer itself stays unreachable by default
	go func() {
		for i := 0; i < 100; i++ {
			for _, d := range h.Snapshot().Devices {
				if d.Pending {
					h.Decide(d.ID, true)
					return
				}
			}
			time.Sleep(20 * time.Millisecond)
		}
	}()
	if _, err := up.Dial(context.Background(), "127.0.0.1", ep, 5*time.Second); err != errDenied {
		t.Fatal("loopback must be refused, got", err)
	}
	h.allowLocal = true
	c, err := up.Dial(context.Background(), "127.0.0.1", ep, 5*time.Second)
	if err != nil {
		t.Fatal(err)
	}
	c.Write([]byte("hello"))
	b := make([]byte, 5)
	if _, err := io.ReadFull(c, b); err != nil || string(b) != "hello" {
		t.Fatal("tunnel", err, string(b))
	}

	// UDP relay
	pc, _ := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	defer pc.Close()
	go func() {
		x := make([]byte, 100)
		n, from, _ := pc.ReadFromUDP(x)
		pc.WriteToUDP(x[:n], from)
	}()
	if !vpnAdapter() {
		ctl, ua, err := up.UDPAssociate()
		if err != nil {
			t.Fatal(err)
		}
		defer ctl.Close()
		uc, _ := net.DialUDP("udp4", nil, &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1), Port: ua.Port})
		defer uc.Close()
		p := pc.LocalAddr().(*net.UDPAddr).Port
		uc.Write([]byte{0, 0, 0, 1, 127, 0, 0, 1, byte(p >> 8), byte(p), 'h', 'i'})
		uc.SetReadDeadline(time.Now().Add(2 * time.Second))
		x := make([]byte, 100)
		n, err := uc.Read(x)
		if err != nil || string(x[10:n]) != "hi" {
			t.Fatal("udp", err)
		}
	}

	// discovery answer
	u, _ := net.DialUDP("udp4", nil, &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1), Port: 47999})
	defer u.Close()
	u.Write([]byte("HS1?"))
	u.SetReadDeadline(time.Now().Add(2 * time.Second))
	x := make([]byte, 100)
	n, err := u.Read(x)
	if err != nil || n < 5 || string(x[:4]) != "HS1!" || string(x[4:9]) != strconv.Itoa(port) {
		t.Fatal("discovery", err, string(x[:n]))
	}

	// blocking cuts the open tunnel; stop closes everything
	h.Block("abcdef123456", true)
	c.SetReadDeadline(time.Now().Add(2 * time.Second))
	if _, err := c.Read(b); err == nil {
		t.Fatal("blocked device still connected")
	}
	h.Stop()
	if r, _ := Probe("127.0.0.1", port, "31415926", user, time.Second); r != ProbeUnreachable {
		t.Fatal("still listening after stop")
	}
}

func TestPickProxyAndURI(t *testing.T) {
	if pickProxy("127.0.0.1:10809") != "127.0.0.1:10809" || pickProxy("http=127.0.0.1:1;socks=127.0.0.1:2") != "127.0.0.1:1" || pickProxy("10.0.0.1:3128") != "" {
		t.Fatal("proxy parsing")
	}
	o, ok := parseOffer(offerURI("192.168.137.1", "12345678", "My PC & co"))
	if !ok || o.IP != "192.168.137.1" || o.Name != "My PC & co" {
		t.Fatalf("uri: %+v", o)
	}
}
