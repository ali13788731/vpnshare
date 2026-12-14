package main

import (
	"encoding/json"
	"net/http"
	"sort"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// What kind of traffic goes through HotShare (receiver and host side). An ESTIMATE: connections are encrypted, so only
// the site name, the extension / content type of plain http, the port and the size / speed of a connection are looked
// at. No content is read, stored or logged.
const (
	catWeb = iota
	catImage
	catVideo
	catDownload
	catSocial
	catChat
	catOther
	catCount
)

var catKeys = [catCount]string{"web", "image", "video", "download", "social", "chat", "other"}

var (
	hostVideo    = []string{"googlevideo.com", "youtube.com", "youtu.be", "aparat.com", "filimo.com", "namava.ir", "netflix.com", "nflxvideo.net", "twitch.tv", "ttvnw.net", "vimeo.com", "tiktokcdn.com", "tiktokv.com", "hotstar.com", "primevideo.com", "disneyplus.com", "dailymotion.com", "telewebion.com"}
	hostImage    = []string{"ytimg.com", "pinimg.com", "imgur.com", "unsplash.com", "staticflickr.com", "giphy.com", "images.", "img.", "image.", "photo.", "thumb", "wallpaper"}
	hostDownload = []string{"dl.google.com", "gvt1.com", "gvt2.com", "windowsupdate.com", "delivery.mp.microsoft.com", "steamcontent.com", "download.", "dl.", "dl-", "mirror", "objects.githubusercontent.com", "releases.", "update.", "updates.", "cafebazaar.ir", "myket.ir", "dropbox.com", "mega.nz", "mediafire.com", "wetransfer.com"}
	hostSocial   = []string{"instagram.com", "facebook.com", "fbcdn.net", "cdninstagram.com", "twitter.com", "x.com", "twimg.com", "snapchat.com", "reddit.com", "redd.it", "linkedin.com", "pinterest.com", "threads.net", "tumblr.com"}
	hostChat     = []string{"telegram.org", "t.me", "telegram.me", "whatsapp.net", "whatsapp.com", "signal.org", "bale.ai", "eitaa.com", "rubika.ir", "discord.com", "discord.gg", "discordapp.com", "viber.com", "line.me", "zoom.us", "teams.microsoft.com", "meet.google.com", "skype.com"}
	hostMediaCDN = []string{"fbcdn.net", "cdninstagram.com", "twimg.com", "tiktokcdn.com"}
)

func hasAny(h string, l []string) bool {
	for _, k := range l {
		if strings.Contains(h, k) {
			return true
		}
	}
	return false
}

// catByHost: -1 = the name says nothing (size / speed decide).
func catByHost(host string) int {
	h := strings.ToLower(host)
	switch {
	case h == "":
		return -1
	case hasAny(h, hostChat):
		return catChat
	case hasAny(h, hostVideo):
		return catVideo
	case hasAny(h, hostDownload):
		return catDownload
	case hasAny(h, hostImage):
		return catImage
	case hasAny(h, hostSocial):
		return catSocial
	}
	return -1
}

// catByContentType is exact for plain http responses.
func catByContentType(ct string) int {
	ct = strings.ToLower(ct)
	switch {
	case strings.HasPrefix(ct, "image/"):
		return catImage
	case strings.HasPrefix(ct, "video/"), strings.HasPrefix(ct, "audio/"), strings.Contains(ct, "mpegurl"), strings.Contains(ct, "dash+xml"):
		return catVideo
	case strings.HasPrefix(ct, "application/zip"), strings.HasPrefix(ct, "application/octet-stream"), strings.Contains(ct, "vnd.android.package"), strings.Contains(ct, "x-msdownload"), strings.Contains(ct, "x-rar"), strings.Contains(ct, "x-7z"):
		return catDownload
	case strings.HasPrefix(ct, "text/"), strings.Contains(ct, "json"), strings.Contains(ct, "javascript"), strings.Contains(ct, "xml"):
		return catWeb
	}
	return -1
}

func isIPLiteral(h string) bool {
	if strings.Contains(h, ":") {
		return true
	}
	for _, c := range h {
		if (c < '0' || c > '9') && c != '.' {
			return false
		}
	}
	return h != ""
}

// flow is one proxied connection; it re-decides its class as it grows (a long fast flow is a download or a stream).
type flow struct {
	host  string
	port  int
	hint  int // -1 none
	media bool
	t0    time.Time
	bytes atomic.Int64
}

func newFlow(host string, port int) *flow {
	f := &flow{host: "", port: port, hint: -1, t0: time.Now()}
	if !isIPLiteral(host) {
		f.host = strings.ToLower(host)
		f.hint = catByHost(host)
		f.media = hasAny(f.host, hostMediaCDN)
	}
	return f
}

func (f *flow) cat() int {
	b := f.bytes.Load()
	if f.hint >= 0 {
		if f.media || f.hint == catSocial {
			if b > 6<<20 {
				return catVideo
			}
			if f.media {
				return catImage
			}
			return catSocial
		}
		return f.hint
	}
	if f.port == 5222 || f.port == 5223 || f.port == 5228 || f.port == 3478 {
		return catChat
	}
	if f.port != 80 && f.port != 443 && f.port != 8080 && f.port != 8443 {
		if b > 20<<20 {
			return catDownload
		}
		return catOther
	}
	secs := time.Since(f.t0).Seconds()
	if secs < 1 {
		secs = 1
	}
	rate := float64(b) / secs
	switch {
	case b < 6<<20:
		return catWeb
	case rate > 1_800_000:
		return catDownload
	case secs > 25:
		return catVideo
	}
	return catDownload
}

// add counts n bytes for this flow in the global statistics and returns the class used.
func (f *flow) add(n int) {
	if n <= 0 {
		return
	}
	f.bytes.Add(int64(n))
	traffic.add(f.cat(), f.host, int64(n))
}

type trafficStats struct {
	mu      sync.Mutex
	cats    [catCount]int64
	hosts   map[string]int64
	started time.Time
	peak    int64
	winB    int64
	winT    time.Time
}

var traffic = &trafficStats{hosts: map[string]int64{}, started: time.Now()}

func (t *trafficStats) add(cat int, host string, n int64) {
	t.mu.Lock()
	now := time.Now()
	if t.winT.IsZero() {
		t.winT = now
	}
	t.winB += n
	if d := now.Sub(t.winT); d >= time.Second {
		if bps := t.winB * int64(time.Second) / int64(d); bps > t.peak {
			t.peak = bps
		}
		t.winB, t.winT = 0, now
	}
	t.cats[cat] += n
	if host != "" {
		if _, ok := t.hosts[host]; ok || len(t.hosts) < 500 {
			t.hosts[host] += n
		}
	}
	t.mu.Unlock()
}

func (t *trafficStats) reset() {
	t.mu.Lock()
	t.cats = [catCount]int64{}
	t.hosts = map[string]int64{}
	t.started = time.Now()
	t.peak = 0
	t.mu.Unlock()
}

type trafficView struct {
	Bytes map[string]int64 `json:"bytes"`
	Total int64            `json:"total"`
	Peak  int64            `json:"peak"`
	Since int64            `json:"since"`
	Top   [][2]any         `json:"top"`
}

func (t *trafficStats) view() trafficView {
	t.mu.Lock()
	defer t.mu.Unlock()
	v := trafficView{Bytes: map[string]int64{}, Peak: t.peak, Since: t.started.Unix()}
	for i, k := range catKeys {
		v.Bytes[k] = t.cats[i]
		v.Total += t.cats[i]
	}
	type kv struct {
		k string
		v int64
	}
	var l []kv
	for k, n := range t.hosts {
		l = append(l, kv{k, n})
	}
	sort.Slice(l, func(i, j int) bool { return l[i].v > l[j].v })
	for i := 0; i < len(l) && i < 8; i++ {
		v.Top = append(v.Top, [2]any{l[i].k, l[i].v})
	}
	return v
}

func (s *Server) trafficAPI(w http.ResponseWriter, r *http.Request) {
	if !s.auth(w, r) || r.Method != "POST" {
		return
	}
	var in struct {
		Reset bool `json:"reset"`
	}
	json.NewDecoder(http.MaxBytesReader(w, r.Body, 1024)).Decode(&in)
	if in.Reset {
		traffic.reset()
	}
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(traffic.view())
}
