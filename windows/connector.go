package main

import (
	"context"
	"errors"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

// Error codes shown to the user (the UI turns each into a plain sentence + a fix).
const (
	ErrNoNetwork  = "NO_NETWORK"     // this PC is not on any network
	ErrNotFound   = "HOST_NOT_FOUND" // on a network, but the phone is not there
	ErrWrongCode  = "WRONG_CODE"
	ErrHostStop   = "HOST_STOPPED"
	ErrWifiLost   = "WIFI_LOST"
	ErrProxyFail  = "PROXY_FAILED" // connected, but Windows proxy settings could not be changed
	ErrBridgePort = "ENGINE"
)

type State struct {
	S         string `json:"s"` // idle | connecting | connected | reconnecting | failed
	Stage     string `json:"stage,omitempty"`
	Error     string `json:"error,omitempty"`
	Host      string `json:"host,omitempty"`
	HostIP    string `json:"hostIp,omitempty"`
	HostSub   string `json:"hostSub,omitempty"` // "P"/"F"/"" - reported by the phone itself, display only
	Since     int64  `json:"since,omitempty"`
	Port      int    `json:"port,omitempty"`
	ProxySet  bool   `json:"proxySet"`
	Up        int64  `json:"up"`
	Down      int64  `json:"down"`
	LatencyMs int    `json:"latencyMs"`
	Denied    int64  `json:"denied"`
	Attempt   int    `json:"attempt,omitempty"`
	Detail    string `json:"detail,omitempty"`
}

type Connector struct {
	mu     sync.Mutex
	st     State
	cancel context.CancelFunc
	gen    int
	bridge *Bridge
	done   chan struct{}

	// overridable for tests
	probeTimeout time.Duration
	deepEvery    time.Duration
	findBudget   time.Duration
	udpPort      int
}

func NewConnector() *Connector {
	return &Connector{st: State{S: "idle"}, probeTimeout: 2500 * time.Millisecond, deepEvery: 3 * time.Second, findBudget: 25 * time.Second, udpPort: discoveryPort}
}

func (c *Connector) set(f func(*State)) {
	c.mu.Lock()
	f(&c.st)
	c.mu.Unlock()
}

func (c *Connector) Snapshot() State {
	c.mu.Lock()
	s := c.st
	b := c.bridge
	c.mu.Unlock()
	if b != nil {
		s.Up, s.Down, s.Denied = b.Up.Load(), b.Down.Load(), b.Denied.Load()
	}
	return s
}

func (c *Connector) Busy() bool {
	s := c.Snapshot().S
	return s == "connecting" || s == "connected" || s == "reconnecting"
}

func (c *Connector) Connect(o Offer) {
	c.Disconnect()
	ctx, cancel := context.WithCancel(context.Background())
	c.mu.Lock()
	c.gen++
	gen := c.gen
	c.cancel = cancel
	c.done = make(chan struct{})
	done := c.done
	c.st = State{S: "connecting", Stage: "FIND", Host: o.Name}
	c.mu.Unlock()
	go func() {
		defer close(done)
		c.run(ctx, gen, o)
	}()
}

// Disconnect stops everything and puts the Windows proxy settings back. Safe to call at any time.
func (c *Connector) Disconnect() {
	c.mu.Lock()
	cancel, done := c.cancel, c.done
	c.cancel = nil
	c.mu.Unlock()
	if cancel != nil {
		cancel()
		if done != nil {
			select {
			case <-done:
			case <-time.After(5 * time.Second):
			}
		}
	}
	c.teardown()
	c.set(func(s *State) {
		if s.S != "failed" {
			*s = State{S: "idle"}
		}
	})
}

func (c *Connector) teardown() {
	c.mu.Lock()
	b := c.bridge
	c.bridge = nil
	c.mu.Unlock()
	if b != nil {
		b.Stop()
	}
	if restoreProxy(false) {
		logf("proxy settings restored")
	}
}

func (c *Connector) fail(gen int, code, detail string) {
	c.mu.Lock()
	if gen != c.gen {
		c.mu.Unlock()
		return
	}
	c.mu.Unlock()
	logf("connection failed: %s %s", code, detail)
	c.teardown()
	c.set(func(s *State) { *s = State{S: "failed", Error: code, Host: s.Host, Detail: detail} })
}

// find looks for the phone until the budget runs out. Order: the address we were given → the network gateways
// (a phone hotspot is the gateway) → UDP broadcast "who is sharing?" → (last resort) scan of the local /24s.
func (c *Connector) find(ctx context.Context, o Offer, port int, user string, budget time.Duration) (ip string, res ProbeResult, rtt time.Duration) {
	deadline := time.Now().Add(budget)
	lastDeep, lastScan := time.Time{}, time.Now()
	for ctx.Err() == nil {
		var cands []string
		if o.IP != "" {
			cands = append(cands, o.IP)
		}
		cands = append(cands, gateways()...)
		if time.Since(lastDeep) >= c.deepEvery {
			lastDeep = time.Now()
			for _, f := range discoverBroadcast(ctx, 900*time.Millisecond, c.udpPort) {
				cands = append(cands, f.IP)
			}
		}
		if p, r, t := c.probeAll(ctx, cands, port, o.Code, user); p != "" && r != ProbeUnreachable {
			return p, r, t
		}
		if time.Since(lastScan) > 8*time.Second && len(localNets()) > 0 {
			lastScan = time.Now()
			if p, ok := scanSubnets(ctx, port, o.Code, user); ok {
				if r, t := Probe(p, port, o.Code, user, c.probeTimeout); r != ProbeUnreachable {
					return p, r, t
				}
			}
		}
		if time.Now().After(deadline) {
			break
		}
		select {
		case <-ctx.Done():
		case <-time.After(700 * time.Millisecond):
		}
	}
	return "", ProbeUnreachable, 0
}

func (c *Connector) probeAll(ctx context.Context, cands []string, port int, code, user string) (string, ProbeResult, time.Duration) {
	seen := map[string]bool{}
	type r struct {
		ip  string
		res ProbeResult
		rtt time.Duration
	}
	ch := make(chan r, len(cands))
	n := 0
	for _, ip := range cands {
		if ip == "" || seen[ip] {
			continue
		}
		seen[ip] = true
		n++
		go func(ip string) { x, t := Probe(ip, port, code, user, c.probeTimeout); ch <- r{ip, x, t} }(ip)
	}
	var wrong *r
	for i := 0; i < n; i++ {
		x := <-ch
		if x.res == ProbeOK {
			return x.ip, x.res, x.rtt
		}
		if x.res == ProbeWrongCode {
			xx := x
			wrong = &xx
		}
	}
	if wrong != nil {
		return wrong.ip, wrong.res, wrong.rtt
	}
	return "", ProbeUnreachable, 0
}

func (c *Connector) run(ctx context.Context, gen int, o Offer) {
	port := portFor(o.Code)
	user := userFor(deviceName(), getSettings().DeviceID)
	logf("connect start (networks: %s)", describeNets())

	if len(localNets()) == 0 {
		c.fail(gen, ErrNoNetwork, "")
		return
	}
	ip, res, rtt := c.find(ctx, o, port, user, c.findBudget)
	if ctx.Err() != nil {
		return
	}
	switch res {
	case ProbeWrongCode:
		c.fail(gen, ErrWrongCode, "")
		return
	case ProbeUnreachable:
		c.fail(gen, ErrNotFound, describeNets())
		return
	}
	logf("host found (%s) rtt=%dms", maskIP(ip), rtt.Milliseconds())

	c.set(func(s *State) { s.Stage = "TUNNEL" })
	up := Upstream{Host: ip, Port: port, User: user, Pass: o.Code}
	br := NewBridge(up)
	if err := br.Start(getSettings().LocalPort); err != nil {
		c.fail(gen, ErrBridgePort, err.Error())
		return
	}
	c.mu.Lock()
	if gen != c.gen || ctx.Err() != nil {
		c.mu.Unlock()
		br.Stop()
		return
	}
	c.bridge = br
	c.mu.Unlock()

	proxySet := false
	if getSettings().SetProxy {
		if err := applyProxy(br.Port); err != nil {
			logf("apply proxy failed: %v", err)
		} else {
			proxySet = true
		}
	}
	name := o.Name
	rememberLast(Offer{Code: o.Code, Name: name}, ip)
	c.set(func(s *State) {
		*s = State{S: "connected", Host: name, HostIP: maskIP(ip), Since: time.Now().Unix(), Port: br.Port, ProxySet: proxySet, LatencyMs: int(rtt.Milliseconds())}
	})
	go c.lookupBadge(gen, ip)
	c.watch(ctx, gen, o, ip, port, user, br, rtt)
}

// lookupBadge fetches the phone's own self-reported subscription flag, display only: it is never used to allow or
// deny anything, since a modified phone app could lie about it either way.
func (c *Connector) lookupBadge(gen int, ip string) {
	for _, f := range discoverBroadcast(context.Background(), 1200*time.Millisecond, c.udpPort) {
		if f.IP == ip && f.Status != "" {
			c.mu.Lock()
			if gen == c.gen {
				c.st.HostSub = f.Status
			}
			c.mu.Unlock()
			return
		}
	}
}

// watch checks the phone every 3 s. On a network change or a restart of the phone it searches again (the phone may
// have a new IP) with growing pauses, instead of giving up or looping forever.
func (c *Connector) watch(ctx context.Context, gen int, o Offer, ip string, port int, user string, br *Bridge, rtt0 time.Duration) {
	avg := float64(rtt0.Milliseconds())
	misses := 0
	tick := time.NewTicker(3 * time.Second)
	defer tick.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-tick.C:
		}
		r, rtt := Probe(ip, port, o.Code, user, c.probeTimeout)
		switch r {
		case ProbeOK:
			misses = 0
			avg = avg*0.7 + float64(rtt.Milliseconds())*0.3
			c.set(func(s *State) { s.LatencyMs = int(avg + 0.5); s.Error = "" })
			continue
		case ProbeWrongCode:
			c.fail(gen, ErrWrongCode, "")
			return
		}
		misses++
		if misses < 3 {
			continue
		}
		if !getSettings().AutoReconnect {
			if len(localNets()) == 0 {
				c.fail(gen, ErrWifiLost, "")
			} else {
				c.fail(gen, ErrHostStop, "")
			}
			return
		}
		// lost: keep the local proxy (apps fail instead of silently leaking) and search again
		backoff := []time.Duration{2, 3, 5, 8, 13, 20, 30, 30, 30, 30}
		recovered := false
		for attempt := 1; attempt <= len(backoff) && ctx.Err() == nil; attempt++ {
			c.set(func(s *State) { s.S = "reconnecting"; s.Attempt = attempt })
			select {
			case <-ctx.Done():
				return
			case <-time.After(backoff[attempt-1] * time.Second):
			}
			if len(localNets()) == 0 {
				continue
			}
			nip, res, t := c.find(ctx, Offer{IP: ip, Code: o.Code}, port, user, 6*time.Second)
			if res == ProbeWrongCode {
				c.fail(gen, ErrWrongCode, "")
				return
			}
			if res == ProbeOK {
				ip = nip
				br.SetUpstream(Upstream{Host: ip, Port: port, User: user, Pass: o.Code})
				misses, avg, recovered = 0, float64(t.Milliseconds()), true
				logf("reconnected (attempt %d)", attempt)
				c.set(func(s *State) { s.S = "connected"; s.Attempt = 0; s.HostIP = maskIP(ip) })
				break
			}
		}
		if !recovered && ctx.Err() == nil {
			if len(localNets()) == 0 {
				c.fail(gen, ErrWifiLost, "")
			} else {
				c.fail(gen, ErrHostStop, "")
			}
			return
		}
	}
}

func maskIP(ip string) string {
	p := net.ParseIP(ip)
	if v4 := p.To4(); v4 != nil {
		return itoa(int(v4[0])) + "." + itoa(int(v4[1])) + "." + itoa(int(v4[2])) + ".x"
	}
	return "?"
}

func itoa(n int) string {
	if n == 0 {
		return "0"
	}
	var b []byte
	for n > 0 {
		b = append([]byte{byte('0' + n%10)}, b...)
		n /= 10
	}
	return string(b)
}

/* ── internet test through the phone: is there REAL internet, how fast, what is the secure connection exit? ── */

type TestResult struct {
	OK       bool    `json:"ok"`
	PingMs   int     `json:"pingMs"`
	ExitIP   string  `json:"exitIp"`
	Country  string  `json:"country"`
	Mbps     float64 `json:"mbps"`
	Error    string  `json:"error,omitempty"`
	Approval bool    `json:"approval,omitempty"`
}

func (c *Connector) Test() TestResult {
	c.mu.Lock()
	b := c.bridge
	c.mu.Unlock()
	if b == nil {
		return TestResult{Error: "NOT_CONNECTED"}
	}
	tr := &http.Transport{DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
		h, p, _ := net.SplitHostPort(addr)
		pn := 0
		for _, ch := range p {
			pn = pn*10 + int(ch-'0')
		}
		return b.upstream().Dial(ctx, h, pn, approvalWait)
	}, DisableKeepAlives: true}
	cl := &http.Client{Transport: tr, Timeout: 40 * time.Second}
	var res TestResult
	t0 := time.Now()
	resp, err := cl.Get("http://1.1.1.1/cdn-cgi/trace")
	if err != nil {
		res.Error = "NO_INTERNET"
		res.Approval = errors.Is(err, errDenied) || strings.Contains(err.Error(), "denied")
		return res
	}
	res.PingMs = int(time.Since(t0).Milliseconds())
	buf := make([]byte, 2048)
	n, _ := resp.Body.Read(buf)
	resp.Body.Close()
	for _, l := range strings.Split(string(buf[:n]), "\n") {
		if k, v, ok := strings.Cut(strings.TrimSpace(l), "="); ok {
			switch k {
			case "ip":
				res.ExitIP = v
			case "loc":
				res.Country = v
			}
		}
	}
	res.OK = true
	t1 := time.Now()
	resp, err = cl.Get("https://speed.cloudflare.com/__down?bytes=3000000")
	if err == nil {
		var total int64
		b2 := make([]byte, 32*1024)
		for {
			k, e := resp.Body.Read(b2)
			total += int64(k)
			if e != nil {
				break
			}
		}
		resp.Body.Close()
		if d := time.Since(t1).Seconds(); d > 0 && total > 100000 {
			res.Mbps = float64(total) * 8 / d / 1e6
		}
	}
	return res
}
