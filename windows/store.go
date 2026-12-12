package main

import (
	"encoding/base64"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"sync"
	"time"
)

const version = "4.0.0"

type Settings struct {
	Lang          string `json:"lang"`  // fa | en
	Theme         string `json:"theme"` // system | light | dark
	SetProxy      bool   `json:"setProxy"`
	LocalPort     int    `json:"localPort"`
	TutorialSeen  bool   `json:"tutorialSeen"`
	AutoReconnect bool   `json:"autoReconnect"`
	LastEnc       string `json:"lastEnc,omitempty"` // DPAPI-protected "ip|code|name"
	LastName      string `json:"lastName,omitempty"`
	DeviceID      string `json:"deviceId"`
	AutoApprove   bool   `json:"autoApprove"`
	AllowLAN      bool   `json:"allowLan"`
	CloseAction   string `json:"closeAction"`        // ask | tray | exit
	ShareEnc      string `json:"shareEnc,omitempty"` // DPAPI-protected share code
}

var (
	setMu sync.Mutex
	cfg   = Settings{Lang: "fa", Theme: "system", SetProxy: true, LocalPort: 18080, AutoReconnect: true, CloseAction: "ask"}
)

func dataDir() string {
	d := filepath.Join(baseDir(), "HotShare")
	os.MkdirAll(d, 0o700)
	return d
}

func loadSettings() {
	setMu.Lock()
	defer setMu.Unlock()
	if b, err := os.ReadFile(filepath.Join(dataDir(), "settings.json")); err == nil {
		json.Unmarshal(b, &cfg)
	}
	if cfg.Lang != "fa" && cfg.Lang != "en" {
		cfg.Lang = "fa"
	}
	if cfg.LocalPort < 1024 || cfg.LocalPort > 65535 {
		cfg.LocalPort = 18080
	}
	if !idRe.MatchString(cfg.DeviceID) {
		cfg.DeviceID = randomID(12)
		saveLocked()
	}
}

func saveLocked() {
	b, _ := json.MarshalIndent(cfg, "", " ")
	tmp := filepath.Join(dataDir(), "settings.json.tmp")
	if os.WriteFile(tmp, b, 0o600) == nil {
		os.Rename(tmp, filepath.Join(dataDir(), "settings.json"))
	}
}

func updateSettings(f func(*Settings)) {
	setMu.Lock()
	defer setMu.Unlock()
	f(&cfg)
	saveLocked()
}

func getSettings() Settings { setMu.Lock(); defer setMu.Unlock(); return cfg }

func rememberLast(o Offer, ip string) {
	enc := base64.StdEncoding.EncodeToString(protect([]byte(ip + "|" + o.Code + "|" + o.Name)))
	updateSettings(func(s *Settings) { s.LastEnc = enc; s.LastName = o.Name })
}

func loadLast() (ip, code, name string, ok bool) {
	s := getSettings()
	raw, err := base64.StdEncoding.DecodeString(s.LastEnc)
	if err != nil || s.LastEnc == "" {
		return
	}
	plain, err := unprotect(raw)
	if err != nil {
		return
	}
	p := strings.SplitN(string(plain), "|", 3)
	if len(p) != 3 || !codeRe.MatchString(p[1]) {
		return
	}
	return p[0], p[1], p[2], true
}

func forgetLast() { updateSettings(func(s *Settings) { s.LastEnc = ""; s.LastName = "" }) }

/* ── log: never contains codes, passwords or traffic; size-capped ── */

var logMu sync.Mutex

func logf(format string, a ...any) {
	logMu.Lock()
	defer logMu.Unlock()
	p := filepath.Join(dataDir(), "hotshare.log")
	if st, err := os.Stat(p); err == nil && st.Size() > 256*1024 {
		os.Rename(p, p+".1")
	}
	f, err := os.OpenFile(p, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o600)
	if err != nil {
		return
	}
	defer f.Close()
	fmt.Fprintf(f, "%s %s\n", time.Now().Format("2006-01-02 15:04:05"), fmt.Sprintf(format, a...))
}

func logTail(n int) []string {
	b, _ := os.ReadFile(filepath.Join(dataDir(), "hotshare.log"))
	lines := strings.Split(strings.TrimSpace(string(b)), "\n")
	if len(lines) > n {
		lines = lines[len(lines)-n:]
	}
	return lines
}

/* the code of "share from this computer": stable until the user asks for a new one */
func shareCode(fresh bool) string {
	if !fresh {
		if raw, err := base64.StdEncoding.DecodeString(getSettings().ShareEnc); err == nil && len(raw) > 0 {
			if b, err := unprotect(raw); err == nil && codeRe.MatchString(string(b)) {
				return string(b)
			}
		}
	}
	c := newCode()
	updateSettings(func(s *Settings) { s.ShareEnc = base64.StdEncoding.EncodeToString(protect([]byte(c))) })
	return c
}
