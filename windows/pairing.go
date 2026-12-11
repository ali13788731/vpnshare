package main

import (
	"encoding/base64"
	"net"
	"net/url"
	"regexp"
	"strings"
	"unicode/utf8"
)

// Same wire contract as the Android app (Wire.kt / Pairing.kt).

var (
	codeRe = regexp.MustCompile(`^\d{8}$`)
	idRe   = regexp.MustCompile(`^[A-Za-z0-9]{6,32}$`)
)

type Offer struct {
	IP   string `json:"ip"`
	Code string `json:"-"`
	SSID string `json:"ssid"`
	Name string `json:"name"`
}

// normalizeDigits turns Persian/Arabic-Indic digits into ASCII.
func normalizeDigits(s string) string {
	var b strings.Builder
	for _, r := range s {
		switch {
		case r >= '۰' && r <= '۹':
			b.WriteRune('0' + (r - '۰'))
		case r >= '٠' && r <= '٩':
			b.WriteRune('0' + (r - '٠'))
		default:
			b.WriteRune(r)
		}
	}
	return b.String()
}

func portFor(code string) int {
	n := 0
	for _, c := range code[:min(4, len(code))] {
		n = n*10 + int(c-'0')
	}
	return 20000 + n%20000
}

func userFor(name, id string) string {
	name = strings.TrimSpace(name)
	for utf8.RuneCountInString(name) > 24 {
		_, sz := utf8.DecodeLastRuneInString(name)
		name = name[:len(name)-sz]
	}
	if name == "" {
		name = "Device"
	}
	u := "hs:" + base64.RawURLEncoding.EncodeToString([]byte(name))
	if idRe.MatchString(id) {
		u += ":" + id
	}
	return u
}

// parseOffer understands hotshare://connect?ip=..&code=..&ssid=..&n=.. (the QR / link of the phone).
func parseOffer(text string) (Offer, bool) {
	t := normalizeDigits(strings.TrimSpace(text))
	if len(t) < 12 || !strings.EqualFold(t[:12], "hotshare://c") {
		return Offer{}, false
	}
	i := strings.Index(t, "?")
	if i < 0 {
		return Offer{}, false
	}
	q, err := url.ParseQuery(t[i+1:])
	if err != nil {
		return Offer{}, false
	}
	code := q.Get("code")
	if !codeRe.MatchString(code) {
		return Offer{}, false
	}
	ip := q.Get("ip")
	if ip != "" && net.ParseIP(ip) == nil {
		return Offer{}, false
	}
	return Offer{IP: ip, Code: code, SSID: q.Get("ssid"), Name: q.Get("n")}, true
}

// offerURI is the text inside the QR code of a sharing computer (same format as the phone's).
func offerURI(ip, code, name string) string {
	q := "ip=" + url.QueryEscape(ip) + "&code=" + code
	if name != "" {
		q += "&n=" + strings.ReplaceAll(url.QueryEscape(name), "+", "%20")
	}
	return "hotshare://connect?" + q
}
