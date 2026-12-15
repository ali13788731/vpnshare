package main

// Host side for Windows: share this computer's connection (and therefore its secure connection) with phones and other computers.
// Same wire contract as the Android host (Socks5Server.kt): SOCKS5, user "hs:<name>[:<id>]", password = 8-digit code,
// port derived from the code, and a UDP "who is sharing?" responder.

import (
	"bufio"
	"context"
	"crypto/rand"
	"crypto/subtle"
	"encoding/base64"
	"errors"
	"fmt"
	"io"
	"math/big"
	"net"
	"net/http"
	"sort"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

const (
	maxHostDevices = 16
	maxHostConns   = 768
	askTimeout     = 60 * time.Second
)

type hostDevice struct {
	id, name, ip string
	since, last  time.Time
	up, down     atomic.Int64
	active       int
	approved     bool
	blocked      bool
	deniedUntil  time.Time
	ask          chan struct{} // closed when the owner answered
	conns        map[net.Conn]bool
}

type DeviceView struct {
	ID      string `json:"id"`
	Name    string `json:"name"`
	IP      string `json:"ip"`
	Up      int64  `json:"up"`
	Down    int64  `json:"down"`
	Pending bool   `json:"pending"`
	Blocked bool   `json:"blocked"`
}

type ShareAddr struct {
	IP   string `json:"ip"`
	Name string `json:"name"`
}

type ShareView struct {
	On      bool         `json:"on"`
	Code    string       `json:"code,omitempty"`
	URI     string       `json:"uri,omitempty"`
	Addrs   []ShareAddr  `json:"addrs"`
	Devices []DeviceView `json:"devices"`
	Via     string       `json:"via"` // adapter | proxy | direct
	Error   string       `json:"error,omitempty"`
}

type Host struct {
	mu       sync.Mutex
	ln       net.Listener
	udp      *net.UDPConn
	code     string
	preferIP string
	devs     map[string]*hostDevice
	fails    map[string]*failRec
	conns    atomic.Int32
	err      string

	// overridable for tests
	udpPort      int
	allowPrivate bool
	allowLocal   bool
}

type failRec struct {
	n, strikes int
	until      time.Time
}

func NewHost() *Host { return &Host{udpPort: discoveryPort, devs: map[string]*hostDevice{}} }

func newCode() string {
	var b strings.Builder
	for i := 0; i < 8; i++ {
		n, err := rand.Int(rand.Reader, big.NewInt(10))
		if err != nil {
			panic(err)
		}
		b.WriteByte(byte('0' + n.Int64()))
	}
	return b.String()
}

func (h *Host) On() bool {
	h.mu.Lock()
	defer h.mu.Unlock()
	return h.ln != nil
}

func (h *Host) Start(code string) error {
	h.Stop()
	ln, err := net.Listen("tcp4", ":"+strconv.Itoa(portFor(code)))
	if err != nil {
		h.mu.Lock()
		h.err = "PORT_BUSY"
		h.mu.Unlock()
		return err
	}
	h.mu.Lock()
	h.ln, h.code, h.err = ln, code, ""
	h.devs = map[string]*hostDevice{}
	h.fails = map[string]*failRec{}
	if u, err := net.ListenUDP("udp4", &net.UDPAddr{Port: h.udpPort}); err == nil {
		h.udp = u
		go respond(u, portFor(code))
	} else {
		logf("discovery responder unavailable: %v", err)
	}
	h.mu.Unlock()
	go func() {
		for {
			c, err := ln.Accept()
			if err != nil {
				return
			}
			if h.conns.Load() >= maxHostConns {
				c.Close()
				continue
			}
			h.conns.Add(1)
			go func() {
				defer h.conns.Add(-1)
				defer c.Close()
				h.serve(c, code)
			}()
		}
	}()
	logf("sharing started")
	return nil
}

// Stop closes the listener, the discovery responder and every open connection of every device.
func (h *Host) Stop() {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.ln == nil {
		return
	}
	h.ln.Close()
	h.ln = nil
	if h.udp != nil {
		h.udp.Close()
		h.udp = nil
	}
	for _, d := range h.devs {
		for c := range d.conns {
			c.Close()
		}
		if d.ask != nil {
			close(d.ask)
			d.ask = nil
		}
	}
	h.devs = map[string]*hostDevice{}
	logf("sharing stopped")
}

func respond(u *net.UDPConn, port int) {
	buf := make([]byte, 64)
	window, count := time.Now(), 0
	for {
		n, from, err := u.ReadFromUDP(buf)
		if err != nil {
			return
		}
		if time.Since(window) > time.Second {
			window, count = time.Now(), 0
		}
		if count++; count > 20 { // never become a traffic amplifier
			continue
		}
		if n >= 4 && string(buf[:4]) == "HS1?" {
			name := []rune(deviceName())
			if len(name) > 24 {
				name = name[:24]
			}
			u.WriteToUDP([]byte(fmt.Sprintf("HS1!%d|%s", port, string(name))), from)
		}
	}
}

func parseUser(u string) (name, id string) {
	if !strings.HasPrefix(u, "hs:") {
		return "", ""
	}
	p := strings.Split(u[3:], ":")
	if b, err := base64.RawURLEncoding.DecodeString(p[0]); err == nil {
		name = strings.TrimSpace(strings.Map(func(r rune) rune {
			if r < ' ' || r == 127 {
				return -1
			}
			return r
		}, string(b)))
	}
	if len(p) > 1 && idRe.MatchString(p[1]) {
		id = p[1]
	}
	return
}

func (h *Host) locked(ip string) bool {
	h.mu.Lock()
	defer h.mu.Unlock()
	f := h.fails[ip]
	return f != nil && time.Now().Before(f.until)
}

func (h *Host) failed(ip string) {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.fails == nil || len(h.fails) > 1024 {
		h.fails = map[string]*failRec{}
	}
	f := h.fails[ip]
	if f == nil {
		f = &failRec{}
		h.fails[ip] = f
	}
	if f.n++; f.n >= 5 {
		f.n = 0
		f.strikes++
		d := time.Minute << min(f.strikes-1, 6)
		f.until = time.Now().Add(min(d, time.Hour))
		logf("too many wrong codes: address locked")
	}
}

func readStr(r io.Reader) (string, error) {
	var l [1]byte
	if _, err := io.ReadFull(r, l[:]); err != nil {
		return "", err
	}
	b := make([]byte, l[0])
	_, err := io.ReadFull(r, b)
	return string(b), err
}

// device registers (or finds) the caller; nil when blocked or the device limit is reached.
func (h *Host) device(id, name, ip string, c net.Conn) *hostDevice {
	h.mu.Lock()
	defer h.mu.Unlock()
	if h.ln == nil {
		return nil
	}
	d := h.devs[id]
	if d == nil {
		if len(h.devs) >= maxHostDevices {
			return nil
		}
		d = &hostDevice{id: id, since: time.Now(), conns: map[net.Conn]bool{}}
		h.devs[id] = d
	}
	if d.blocked {
		return nil
	}
	d.name, d.ip, d.last = name, ip, time.Now()
	d.active++
	d.conns[c] = true
	return d
}

func (h *Host) release(d *hostDevice, c net.Conn) {
	h.mu.Lock()
	d.active--
	delete(d.conns, c)
	d.last = time.Now()
	h.mu.Unlock()
}

// authorized blocks until the owner has decided about a new device (one question per device).
func (h *Host) authorized(d *hostDevice) bool {
	h.mu.Lock()
	if d.blocked || time.Now().Before(d.deniedUntil) {
		h.mu.Unlock()
		return false
	}
	if d.approved || getSettings().AutoApprove {
		d.approved = true
		h.mu.Unlock()
		return true
	}
	if d.ask == nil {
		d.ask = make(chan struct{})
	}
	ch := d.ask
	h.mu.Unlock()
	select {
	case <-ch:
	case <-time.After(askTimeout):
		h.Decide(d.id, false)
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	return d.approved && !d.blocked
}

// Decide answers a pending request (allow = false refuses for five minutes).
func (h *Host) Decide(id string, allow bool) {
	h.mu.Lock()
	defer h.mu.Unlock()
	d := h.devs[id]
	if d == nil {
		return
	}
	d.approved = allow
	if !allow {
		d.deniedUntil = time.Now().Add(5 * time.Minute)
	}
	if d.ask != nil {
		close(d.ask)
		d.ask = nil
	}
}

func (h *Host) Block(id string, on bool) {
	h.mu.Lock()
	defer h.mu.Unlock()
	d := h.devs[id]
	if d == nil {
		return
	}
	d.blocked = on
	if on {
		for c := range d.conns {
			c.Close()
		}
	}
}

func sockReply(w io.Writer, code byte, ip net.IP, port int) {
	v4 := ip.To4()
	if v4 == nil {
		v4 = net.IPv4zero.To4()
	}
	w.Write(append(append([]byte{5, code, 0, 1}, v4...), byte(port>>8), byte(port)))
}

func (h *Host) serve(c net.Conn, code string) {
	ip, _, _ := net.SplitHostPort(c.RemoteAddr().String())
	if h.locked(ip) {
		return
	}
	c.SetDeadline(time.Now().Add(8 * time.Second))
	r := bufio.NewReader(c)
	var two [2]byte
	if _, err := io.ReadFull(r, two[:]); err != nil || two[0] != 5 {
		return
	}
	methods := make([]byte, two[1])
	if _, err := io.ReadFull(r, methods); err != nil {
		return
	}
	if !strings.Contains(string(methods), "\x02") {
		c.Write([]byte{5, 0xff})
		return
	}
	c.Write([]byte{5, 2})
	if v, err := r.ReadByte(); err != nil || v != 1 {
		return
	}
	user, err := readStr(r)
	if err != nil {
		return
	}
	pass, err := readStr(r)
	if err != nil {
		return
	}
	if subtle.ConstantTimeCompare([]byte(pass), []byte(code)) != 1 {
		c.Write([]byte{1, 1})
		h.failed(ip)
		return
	}
	name, id := parseUser(user)
	if name == "" {
		name = ip
	}
	if id == "" {
		id = ip
	}
	d := h.device(id, name, ip, c)
	if d == nil {
		c.Write([]byte{1, 1})
		return
	}
	defer h.release(d, c)
	c.Write([]byte{1, 0})

	var head [3]byte
	if _, err := io.ReadFull(r, head[:]); err != nil {
		return
	}
	host, port, err := readTarget(r)
	if err != nil {
		return
	}
	c.SetDeadline(time.Time{})
	if !h.authorized(d) {
		sockReply(c, 2, nil, 0)
		return
	}
	switch head[1] {
	case 1:
		h.tcp(c, r, d, host, port)
	case 3:
		h.udpRelay(c, r, d, ip)
	default:
		sockReply(c, 7, nil, 0)
	}
}

func readTarget(r *bufio.Reader) (string, int, error) {
	t, err := r.ReadByte()
	if err != nil {
		return "", 0, err
	}
	var host string
	switch t {
	case 1, 4:
		n := 4
		if t == 4 {
			n = 16
		}
		b := make([]byte, n)
		if _, err := io.ReadFull(r, b); err != nil {
			return "", 0, err
		}
		host = net.IP(b).String()
	case 3:
		if host, err = readStr(r); err != nil {
			return "", 0, err
		}
	default:
		return "", 0, errors.New("bad address type")
	}
	var p [2]byte
	_, err = io.ReadFull(r, p[:])
	return host, int(p[0])<<8 | int(p[1]), err
}

// allowed refuses this computer itself and (by default) the local network behind it.
func (h *Host) allowed(ip net.IP) bool {
	if ip.IsUnspecified() || ip.IsMulticast() {
		return false
	}
	if !h.allowLocal {
		if ip.IsLoopback() || ip.IsLinkLocalUnicast() {
			return false
		}
		if addrs, err := net.InterfaceAddrs(); err == nil {
			for _, a := range addrs {
				if n, ok := a.(*net.IPNet); ok && n.IP.Equal(ip) {
					return false
				}
			}
		}
	}
	if !h.allowPrivate && ip.IsPrivate() {
		return false
	}
	return true
}

// localProxy returns the "host:port" of a secure connection program that only works as a Windows system proxy
// (v2rayN, Clash... in "system proxy" mode), or "" when there is none.
func localProxy() string {
	p, err := getProxy()
	if err != nil || p.Enable != 1 {
		return ""
	}
	return pickProxy(p.Server)
}

func pickProxy(server string) string {
	byKey := map[string]string{}
	for _, part := range strings.Split(server, ";") {
		k, v, ok := strings.Cut(strings.TrimSpace(part), "=")
		if !ok {
			k, v = "", k
		}
		byKey[strings.ToLower(k)] = strings.TrimPrefix(v, "http://")
	}
	for _, k := range []string{"https", "http", ""} {
		host, port, err := net.SplitHostPort(byKey[k])
		if err != nil || (host != "127.0.0.1" && host != "localhost") || port == strconv.Itoa(getSettings().LocalPort) {
			continue
		}
		return byKey[k]
	}
	return ""
}

func vpnAdapter() bool {
	ifs, _ := net.Interfaces()
	for _, i := range ifs {
		if i.Flags&net.FlagUp == 0 {
			continue
		}
		n := strings.ToLower(i.Name)
		for _, k := range []string{"vpn", "tap", "tun", "wintun", "wireguard", "warp", "ppp", "singbox", "sing-box", "mihomo", "nekoray"} {
			if strings.Contains(n, k) {
				if a, _ := i.Addrs(); len(a) > 0 {
					return true
				}
			}
		}
	}
	return false
}

// dialOut opens the connection for a device. The address that was checked is the address that is dialled.
func (h *Host) dialOut(host string, port int) (net.Conn, byte) {
	proxy := ""
	if !vpnAdapter() {
		proxy = localProxy()
	}
	ctx, cancel := context.WithTimeout(context.Background(), 12*time.Second)
	defer cancel()
	ips, err := net.DefaultResolver.LookupIPAddr(ctx, host)
	if proxy != "" {
		if strings.EqualFold(host, "localhost") {
			return nil, 2
		}
		for _, a := range ips {
			// 10.10.34.x is a well-known DNS-poisoning answer: let the secure connection program resolve the name itself
			poisoned := net.ParseIP(host) == nil && strings.HasPrefix(a.IP.String(), "10.10.34.")
			if !poisoned && !h.allowed(a.IP) {
				return nil, 2
			}
		}
		c, err := viaProxy(ctx, proxy, net.JoinHostPort(host, strconv.Itoa(port)))
		if err != nil {
			return nil, 4
		}
		return c, 0
	}
	if err != nil {
		return nil, 4
	}
	var d net.Dialer
	code := byte(2)
	for _, a := range ips {
		if !h.allowed(a.IP) {
			continue
		}
		c, err := d.DialContext(ctx, "tcp", net.JoinHostPort(a.IP.String(), strconv.Itoa(port)))
		if err == nil {
			return c, 0
		}
		code = 5
	}
	return nil, code
}

func viaProxy(ctx context.Context, proxy, target string) (net.Conn, error) {
	var d net.Dialer
	c, err := d.DialContext(ctx, "tcp", proxy)
	if err != nil {
		return nil, err
	}
	c.SetDeadline(time.Now().Add(12 * time.Second))
	fmt.Fprintf(c, "CONNECT %s HTTP/1.1\r\nHost: %s\r\n\r\n", target, target)
	br := bufio.NewReader(c)
	res, err := http.ReadResponse(br, &http.Request{Method: "CONNECT"})
	if err != nil || res.StatusCode != 200 {
		c.Close()
		return nil, errors.New("proxy refused")
	}
	c.SetDeadline(time.Time{})
	return &bufferedConn{c, br}, nil
}

type bufferedConn struct {
	net.Conn
	r io.Reader
}

func (b *bufferedConn) Read(p []byte) (int, error) { return b.r.Read(p) }

type counter struct {
	w io.Writer
	n *atomic.Int64
	f *flow // optional: feeds the usage monitor
}

func (c counter) Write(p []byte) (int, error) {
	n, err := c.w.Write(p)
	c.n.Add(int64(n))
	if c.f != nil {
		c.f.add(n)
	}
	return n, err
}

func (h *Host) tcp(c net.Conn, r io.Reader, d *hostDevice, host string, port int) {
	out, code := h.dialOut(host, port)
	if out == nil {
		sockReply(c, code, nil, 0)
		return
	}
	defer out.Close()
	sockReply(c, 0, nil, 0)
	done := make(chan struct{})
	fl := newFlow(host, port)
	go func() {
		io.Copy(counter{c, &d.down, fl}, out)
		c.Close()
		out.Close()
		close(done)
	}()
	io.Copy(counter{out, &d.up, fl}, r)
	out.Close()
	c.Close()
	<-done
}

func (h *Host) udpRelay(c net.Conn, r io.Reader, d *hostDevice, clientIP string) {
	// A system proxy cannot carry UDP: refusing is better than letting it go around the secure connection.
	if !vpnAdapter() && localProxy() != "" {
		sockReply(c, 7, nil, 0)
		return
	}
	lip, _, _ := net.SplitHostPort(c.LocalAddr().String())
	relay, err := net.ListenUDP("udp4", &net.UDPAddr{})
	if err != nil {
		sockReply(c, 1, nil, 0)
		return
	}
	defer relay.Close()
	sockReply(c, 0, net.ParseIP(lip), relay.LocalAddr().(*net.UDPAddr).Port)
	go func() {
		buf := make([]byte, 65535)
		var client *net.UDPAddr
		for {
			n, from, err := relay.ReadFromUDP(buf)
			if err != nil {
				return
			}
			if from.IP.String() == clientIP && (client == nil || client.Port == from.Port) {
				client = from
				dst, off, ok := parseDatagram(buf[:n])
				if !ok || !h.allowed(dst.IP) {
					continue
				}
				if _, err := relay.WriteToUDP(buf[off:n], dst); err == nil {
					d.up.Add(int64(n - off))
				}
			} else if client != nil {
				v4 := from.IP.To4()
				if v4 == nil {
					continue
				}
				pkt := append(append([]byte{0, 0, 0, 1}, v4...), byte(from.Port>>8), byte(from.Port))
				if _, err := relay.WriteToUDP(append(pkt, buf[:n]...), client); err == nil {
					d.down.Add(int64(n))
				}
			}
		}
	}()
	io.Copy(io.Discard, r) // the association lives as long as the control connection
}

func parseDatagram(b []byte) (*net.UDPAddr, int, bool) {
	if len(b) < 10 || b[2] != 0 {
		return nil, 0, false
	}
	off := 4
	var ip net.IP
	switch b[3] {
	case 1:
		ip, off = net.IP(append([]byte(nil), b[4:8]...)), 8
	case 3:
		l := int(b[4])
		if len(b) < 7+l {
			return nil, 0, false
		}
		a, err := net.ResolveIPAddr("ip4", string(b[5:5+l]))
		if err != nil {
			return nil, 0, false
		}
		ip, off = a.IP, 5+l
	default:
		return nil, 0, false
	}
	if len(b) < off+2 {
		return nil, 0, false
	}
	return &net.UDPAddr{IP: ip, Port: int(b[off])<<8 | int(b[off+1])}, off + 2, true
}

// shareAddrs lists the addresses others can use, the Windows mobile hotspot first.
func shareAddrs() []ShareAddr {
	out := []ShareAddr{}
	for _, n := range localNets() {
		out = append(out, ShareAddr{n.IP.String(), n.Name})
	}
	rank := func(ip string) int {
		switch {
		case ip == "192.168.137.1":
			return 0
		case net.ParseIP(ip).IsPrivate():
			return 1
		}
		return 2
	}
	sort.SliceStable(out, func(i, j int) bool { return rank(out[i].IP) < rank(out[j].IP) })
	return out
}

func (h *Host) Prefer(ip string) {
	h.mu.Lock()
	h.preferIP = ip
	h.mu.Unlock()
}

func (h *Host) Snapshot() ShareView {
	v := ShareView{Addrs: shareAddrs(), Devices: []DeviceView{}, Via: "direct"}
	if vpnAdapter() {
		v.Via = "adapter"
	} else if localProxy() != "" {
		v.Via = "proxy"
	}
	h.mu.Lock()
	defer h.mu.Unlock()
	v.Error = h.err
	if h.ln == nil {
		return v
	}
	v.On, v.Code = true, h.code
	if len(v.Addrs) > 0 {
		ip := v.Addrs[0].IP
		for _, a := range v.Addrs {
			if a.IP == h.preferIP {
				ip = a.IP
			}
		}
		v.URI = offerURI(ip, h.code, deviceName())
	}
	for _, d := range h.devs {
		pending := d.ask != nil
		if d.active == 0 && !pending && !d.blocked && time.Since(d.last) > 15*time.Second {
			continue
		}
		v.Devices = append(v.Devices, DeviceView{d.id, d.name, d.ip, d.up.Load(), d.down.Load(), pending, d.blocked})
	}
	sort.Slice(v.Devices, func(i, j int) bool { return v.Devices[i].ID < v.Devices[j].ID })
	return v
}
