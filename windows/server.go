package main

import (
	"crypto/subtle"
	"embed"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"runtime"
	"strings"
	"sync"
	"time"
)

//go:embed ui/*
var uiFS embed.FS

const uiPort = 47480

// UI server: the interface is a local web page shown in an Edge/Chrome app window. It listens on 127.0.0.1 only,
// every API call needs a per-run secret, and the Host header is checked (protects against web pages and DNS rebinding).
type Server struct {
	cn       *Connector
	host     *Host
	token    string
	hostHdr  string
	quit     chan struct{}
	quitOnce sync.Once

	mu       sync.Mutex
	clients  int
	lastGone time.Time
	everSeen bool
	hidden   bool // window closed, kept running in the tray
	asking   bool // the "close or minimize?" window is open
	askPing  time.Time
	url      string
}

func newServer(cn *Connector, port int) *Server {
	return &Server{host: NewHost(), cn: cn, token: randomID(32), hostHdr: fmt.Sprintf("127.0.0.1:%d", port), quit: make(chan struct{})}
}

func (s *Server) shutdown() { s.quitOnce.Do(func() { close(s.quit) }) }

func (s *Server) auth(w http.ResponseWriter, r *http.Request) bool {
	if r.Host != s.hostHdr {
		http.Error(w, "forbidden", 403)
		return false
	}
	if subtle.ConstantTimeCompare([]byte(r.Header.Get("X-HS-Token")), []byte(s.token)) != 1 {
		http.Error(w, "forbidden", 403)
		return false
	}
	return true
}

func (s *Server) handler() http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		if r.Host != s.hostHdr {
			http.Error(w, "forbidden", 403)
			return
		}
		if r.URL.Path != "/" && r.URL.Path != "/index.html" && r.URL.Path != "/jsQR.js" && !asset.MatchString(r.URL.Path) {
			http.NotFound(w, r)
			return
		}
		ok := subtle.ConstantTimeCompare([]byte(r.URL.Query().Get("t")), []byte(s.token)) == 1
		if c, err := r.Cookie("hs"); err == nil && subtle.ConstantTimeCompare([]byte(c.Value), []byte(s.token)) == 1 {
			ok = true
		}
		if !ok {
			http.Error(w, "forbidden", 403)
			return
		}
		http.SetCookie(w, &http.Cookie{Name: "hs", Value: s.token, Path: "/", HttpOnly: true, SameSite: http.SameSiteStrictMode})
		w.Header().Set("Cache-Control", "no-store")
		w.Header().Set("Content-Security-Policy", "default-src 'self'; style-src 'self' 'unsafe-inline'; script-src 'self' 'unsafe-inline'; img-src 'self' data: blob:; font-src 'self'; media-src blob:; connect-src 'self'")
		w.Header().Set("X-Frame-Options", "DENY")
		if asset.MatchString(r.URL.Path) {
			b, err := uiFS.ReadFile("ui" + r.URL.Path)
			if err != nil {
				http.NotFound(w, r)
				return
			}
			switch filepath.Ext(r.URL.Path) {
			case ".js":
				w.Header().Set("Content-Type", "application/javascript")
			case ".webp":
				w.Header().Set("Content-Type", "image/webp")
			case ".ttf":
				w.Header().Set("Content-Type", "font/ttf")
			}
			w.Write(b)
			return
		}
		b, _ := uiFS.ReadFile("ui/index.html")
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		w.Write([]byte(strings.Replace(string(b), "__TOKEN__", s.token, 1)))
	})
	mux.HandleFunc("/api/ping", func(w http.ResponseWriter, r *http.Request) { io.WriteString(w, "hotshare "+version) })
	mux.HandleFunc("/api/events", s.events)
	mux.HandleFunc("/api/traffic", s.trafficAPI)
	mux.HandleFunc("/api/share", s.share)
	mux.HandleFunc("/api/apk", s.apk)
	mux.HandleFunc("/api/closechoice", s.closeChoice)
	mux.HandleFunc("/api/askping", func(w http.ResponseWriter, r *http.Request) {
		if s.auth(w, r) {
			s.mu.Lock()
			s.askPing = time.Now()
			s.mu.Unlock()
			what := ""
			if s.host.On() {
				what = "share"
			} else if s.cn.Busy() {
				what = "receive"
			}
			c := getSettings()
			json.NewEncoder(w).Encode(map[string]string{"lang": c.Lang, "theme": c.Theme, "what": what})
		}
	})
	mux.HandleFunc("/api/radar", s.radar)
	mux.HandleFunc("/api/open", s.open)
	mux.HandleFunc("/api/connect", s.connect)
	mux.HandleFunc("/api/disconnect", func(w http.ResponseWriter, r *http.Request) {
		if !s.auth(w, r) || r.Method != "POST" {
			return
		}
		s.cn.Disconnect()
		w.Write([]byte("{}"))
	})
	mux.HandleFunc("/api/settings", s.settings)
	mux.HandleFunc("/api/test", func(w http.ResponseWriter, r *http.Request) {
		if !s.auth(w, r) || r.Method != "POST" {
			return
		}
		json.NewEncoder(w).Encode(s.cn.Test())
	})
	mux.HandleFunc("/api/report", func(w http.ResponseWriter, r *http.Request) {
		if !s.auth(w, r) {
			return
		}
		w.Header().Set("Content-Type", "text/plain; charset=utf-8")
		w.Header().Set("Content-Disposition", `attachment; filename="HotShare-report.txt"`)
		io.WriteString(w, buildReport(s.cn))
	})
	mux.HandleFunc("/api/forget", func(w http.ResponseWriter, r *http.Request) {
		if !s.auth(w, r) || r.Method != "POST" {
			return
		}
		forgetLast()
		w.Write([]byte("{}"))
	})
	mux.HandleFunc("/api/quit", func(w http.ResponseWriter, r *http.Request) {
		if !s.auth(w, r) || r.Method != "POST" {
			return
		}
		w.Write([]byte("{}"))
		go s.shutdown()
	})
	return mux
}

func (s *Server) connect(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	if s.host.On() {
		http.Error(w, "sharing", 409)
		return
	}
	var in struct {
		URI, Code, IP string
		Last          bool
	}
	if err := json.NewDecoder(io.LimitReader(r.Body, 4096)).Decode(&in); err != nil {
		http.Error(w, "bad request", 400)
		return
	}
	var o Offer
	switch {
	case in.Last:
		ip, code, name, ok := loadLast()
		if !ok {
			http.Error(w, "no saved connection", 404)
			return
		}
		o = Offer{IP: ip, Code: code, Name: name}
	case in.URI != "":
		var ok bool
		if o, ok = parseOffer(in.URI); !ok {
			http.Error(w, "invalid link", 400)
			return
		}
	default:
		code := normalizeDigits(strings.TrimSpace(in.Code))
		if !codeRe.MatchString(code) {
			http.Error(w, "invalid code", 400)
			return
		}
		ip := normalizeDigits(strings.TrimSpace(in.IP))
		if ip != "" && net.ParseIP(ip) == nil {
			http.Error(w, "invalid ip", 400)
			return
		}
		o = Offer{IP: ip, Code: code}
	}
	s.cn.Connect(o)
	w.Write([]byte("{}"))
}

func (s *Server) settings(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	var in struct {
		Lang, Theme   *string
		SetProxy      *bool
		LocalPort     *int
		TutorialSeen  *bool
		AutoApprove   *bool
		AllowLan      *bool
		AutoReconnect *bool
		CloseAction   *string
	}
	if json.NewDecoder(io.LimitReader(r.Body, 4096)).Decode(&in) != nil {
		http.Error(w, "bad request", 400)
		return
	}
	updateSettings(func(c *Settings) {
		if in.Lang != nil && (*in.Lang == "fa" || *in.Lang == "en") {
			c.Lang = *in.Lang
		}
		if in.Theme != nil && (*in.Theme == "system" || *in.Theme == "light" || *in.Theme == "dark") {
			c.Theme = *in.Theme
		}
		if in.SetProxy != nil {
			c.SetProxy = *in.SetProxy
		}
		if in.LocalPort != nil && *in.LocalPort >= 1024 && *in.LocalPort <= 65535 {
			c.LocalPort = *in.LocalPort
		}
		if in.AutoApprove != nil {
			c.AutoApprove = *in.AutoApprove
		}
		if in.AllowLan != nil {
			c.AllowLAN = *in.AllowLan
		}
		if in.TutorialSeen != nil {
			c.TutorialSeen = *in.TutorialSeen
		}
		if in.CloseAction != nil && (*in.CloseAction == "ask" || *in.CloseAction == "tray" || *in.CloseAction == "exit") {
			c.CloseAction = *in.CloseAction
		}
		if in.AutoReconnect != nil {
			c.AutoReconnect = *in.AutoReconnect
		}
	})
	w.Write([]byte("{}"))
}

// events is a server-sent-events stream (state once per second). It also tells us when the window was closed:
// no page connected for 10 s => disconnect, restore the proxy and exit.
func (s *Server) events(w http.ResponseWriter, r *http.Request) {
	if r.Host != s.hostHdr {
		http.Error(w, "forbidden", 403)
		return
	}
	if subtle.ConstantTimeCompare([]byte(r.URL.Query().Get("t")), []byte(s.token)) != 1 {
		http.Error(w, "forbidden", 403)
		return
	}
	fl, ok := w.(http.Flusher)
	if !ok {
		return
	}
	w.Header().Set("Content-Type", "text/event-stream")
	w.Header().Set("Cache-Control", "no-store")
	s.mu.Lock()
	s.clients++
	s.everSeen = true
	s.mu.Unlock()
	defer func() {
		s.mu.Lock()
		s.clients--
		s.lastGone = time.Now()
		s.mu.Unlock()
	}()
	t := time.NewTicker(time.Second)
	defer t.Stop()
	for {
		st := s.cn.Snapshot()
		cf := getSettings()
		cf.LastEnc, cf.ShareEnc = "", "" // secrets never go to the page
		_, _, lastName, hasLast := loadLast()
		b, _ := json.Marshal(map[string]any{
			"state": st, "settings": cf, "hasLast": hasLast, "lastName": lastName, "version": version,
			"nets": len(localNets()), "share": s.host.Snapshot(), "device": deviceName(), "apk": apkSize(),
		})
		fmt.Fprintf(w, "data: %s\n\n", b)
		fl.Flush()
		select {
		case <-r.Context().Done():
			return
		case <-t.C:
		}
	}
}

// watchWindow decides what happens when the window has been closed for a few seconds.
func (s *Server) watchWindow(started time.Time) {
	for {
		select {
		case <-s.quit:
			return
		case <-time.After(time.Second):
		}
		s.mu.Lock()
		clients := s.clients
		gone := clients == 0 && ((s.everSeen && time.Since(s.lastGone) > 4*time.Second) || (!s.everSeen && time.Since(started) > 45*time.Second))
		if clients > 0 && s.hidden { // opened again from the tray icon or by starting the program once more
			s.hidden, s.asking = false, false
			trayHide()
		}
		hidden, asking, ping := s.hidden, s.asking, s.askPing
		s.mu.Unlock()
		if !gone || hidden {
			continue
		}
		busy := s.host.On() || s.cn.Busy()
		switch act := getSettings().CloseAction; {
		case !s.everSeenNow() || act == "exit" || (act == "ask" && !busy):
			logf("window closed: shutting down")
			s.shutdown()
			return
		case act == "tray":
			s.hide()
		case !asking:
			s.mu.Lock()
			s.asking, s.askPing = true, time.Now()
			s.mu.Unlock()
			openUISized(s.url+"&ask=1", 460, 360)
		case time.Since(ping) > 6*time.Second: // the question window was closed without an answer: do not drop the connection
			s.hide()
		}
	}
}

func (s *Server) everSeenNow() bool { s.mu.Lock(); defer s.mu.Unlock(); return s.everSeen }

func (s *Server) hide() {
	if !trayWorks() { // no icon possible: never leave the program running invisibly
		openUI(s.url)
		return
	}
	s.mu.Lock()
	s.hidden, s.asking = true, false
	s.mu.Unlock()
	trayShow()
	logf("window closed: running in the tray")
}

// closeChoice answers the "close or minimize?" question.
func (s *Server) closeChoice(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	var in struct {
		Choice   string
		Remember bool
	}
	json.NewDecoder(io.LimitReader(r.Body, 512)).Decode(&in)
	if in.Remember && (in.Choice == "tray" || in.Choice == "exit") {
		updateSettings(func(c *Settings) { c.CloseAction = in.Choice })
	}
	w.Write([]byte("{}"))
	if in.Choice == "exit" {
		go s.shutdown()
	} else {
		s.hide()
	}
}

// apk sends the Android app, so another phone can be set up from this computer.
func (s *Server) apk(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) {
		return
	}
	b := apkBytes()
	if b == nil {
		http.NotFound(w, r)
		return
	}
	w.Header().Set("Content-Type", "application/vnd.android.package-archive")
	w.Header().Set("Content-Disposition", `attachment; filename="HotShare.apk"`)
	w.Write(b)
}

var asset = regexp.MustCompile(`^/(qrcode\.js|jsQR\.js|font-(regular|bold)\.ttf|img/[a-z0-9-]+\.webp)$`)

// share starts / stops sharing from this computer and manages its devices.
func (s *Server) share(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	var in struct{ Action, ID, IP string }
	if json.NewDecoder(io.LimitReader(r.Body, 4096)).Decode(&in) != nil {
		http.Error(w, "bad request", 400)
		return
	}
	switch in.Action {
	case "start", "newcode":
		if s.cn.Busy() {
			http.Error(w, "receiving", 409)
			return
		}
		if in.Action == "newcode" && !s.host.On() {
			shareCode(true)
			break
		}
		s.host.allowPrivate = getSettings().AllowLAN
		if err := s.host.Start(shareCode(in.Action == "newcode")); err != nil {
			http.Error(w, "port busy", 409)
			return
		}
	case "stop":
		s.host.Stop()
	case "allow", "deny":
		s.host.Decide(in.ID, in.Action == "allow")
	case "block", "unblock":
		s.host.Block(in.ID, in.Action == "block")
	case "address":
		s.host.Prefer(in.IP)
	}
	w.Write([]byte("{}"))
}

// radar asks the local networks who is sharing (phones and computers). The answers carry no secret.
func (s *Server) radar(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	mine := map[string]bool{}
	for _, n := range localNets() {
		mine[n.IP.String()] = true
	}
	found := []map[string]string{}
	for _, f := range discoverBroadcast(r.Context(), 1200*time.Millisecond, s.cn.udpPort) {
		if !mine[f.IP] {
			found = append(found, map[string]string{"ip": f.IP, "name": f.Name})
		}
	}
	nets := []string{}
	for _, n := range localNets() {
		nets = append(nets, n.Name)
	}
	json.NewEncoder(w).Encode(map[string]any{"found": found, "nets": nets})
}

// open shows one of a fixed set of Windows settings pages.
func (s *Server) open(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	var in struct{ What string }
	json.NewDecoder(io.LimitReader(r.Body, 256)).Decode(&in)
	pages := map[string]string{"hotspot": "ms-settings:network-mobilehotspot", "wifi": "ms-settings:network-wifi", "bluetooth": "ms-settings:bluetooth", "camera": "ms-settings:privacy-webcam"}
	if p, ok := pages[in.What]; ok {
		openSettings(p)
	}
	w.Write([]byte("{}"))
}

var scrub = regexp.MustCompile(`\d{8}|(code|psk|pass(word)?)=[^&\s]+`)

func buildReport(cn *Connector) string {
	st := cn.Snapshot()
	cf := getSettings()
	px, _ := getProxy()
	var b strings.Builder
	fmt.Fprintf(&b, "HotShare Windows %s\n%s | %s/%s | %s\n", version, windowsVersion(), runtime.GOOS, runtime.GOARCH, time.Now().Format(time.RFC3339))
	fmt.Fprintf(&b, "\n[state] %s stage=%s error=%s host=%s hostIp=%s proxySet=%v latency=%dms denied=%d up=%d down=%d\n", st.S, st.Stage, st.Error, st.Host, st.HostIP, st.ProxySet, st.LatencyMs, st.Denied, st.Up, st.Down)
	fmt.Fprintf(&b, "[settings] lang=%s setProxy=%v localPort=%d autoReconnect=%v\n", cf.Lang, cf.SetProxy, cf.LocalPort, cf.AutoReconnect)
	fmt.Fprintf(&b, "[networks] %s\n", describeNets())
	fmt.Fprintf(&b, "[windows proxy] enable=%d server=%s pac=%v\n", px.Enable, scrubHost(px.Server), px.HasAutoConfig)
	fmt.Fprintf(&b, "\n[log - last 150 lines; codes and passwords are never written]\n%s\n", strings.Join(logTail(150), "\n"))
	return scrub.ReplaceAllString(b.String(), "***")
}

func scrubHost(s string) string {
	if strings.HasPrefix(s, "127.0.0.1:") {
		return s
	}
	if s == "" {
		return ""
	}
	return "(other proxy)"
}

func instanceLockFile() string { return filepath.Join(dataDir(), "ui.token") }

func writeTokenFile(tok string, port int) {
	os.WriteFile(instanceLockFile(), []byte(fmt.Sprintf("%d\n%s", port, tok)), 0o600)
}
