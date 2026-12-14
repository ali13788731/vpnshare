package main

import "testing"

func TestClassify(t *testing.T) {
	cases := []struct {
		host string
		port int
		n    int
		want int
	}{
		{"rr1---sn.googlevideo.com", 443, 100, catVideo},
		{"api.telegram.org", 443, 100, catChat},
		{"dl.google.com", 443, 100, catDownload},
		{"i.imgur.com", 443, 100, catImage},
		{"www.instagram.com", 443, 1 << 10, catSocial},
		{"scontent.cdninstagram.com", 443, 1 << 10, catImage},
		{"scontent.cdninstagram.com", 443, 10 << 20, catVideo},
		{"example.org", 443, 200 << 10, catWeb},
		{"203.0.113.9", 443, 200 << 10, catWeb},
		{"203.0.113.9", 6881, 30 << 20, catDownload},
	}
	for _, c := range cases {
		f := newFlow(c.host, c.port)
		f.bytes.Store(int64(c.n))
		if got := f.cat(); got != c.want {
			t.Errorf("%s:%d n=%d got %s want %s", c.host, c.port, c.n, catKeys[got], catKeys[c.want])
		}
	}
	if catByContentType("image/webp") != catImage || catByContentType("video/mp4") != catVideo || catByContentType("text/html; charset=utf-8") != catWeb {
		t.Error("content type")
	}
}

func TestStatsView(t *testing.T) {
	traffic.reset()
	f := newFlow("www.youtube.com", 443)
	f.add(5000)
	v := traffic.view()
	if v.Total != 5000 || v.Bytes["video"] != 5000 || len(v.Top) != 1 {
		t.Fatalf("view %+v", v)
	}
}
