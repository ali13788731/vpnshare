package main

import (
	"bufio"
	"context"
	"errors"
	"io"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"sync/atomic"
	"time"
)

// Bridge is the local proxy (127.0.0.1 only): one port that speaks SOCKS5 and HTTP/HTTPS proxy and forwards
// every connection to the phone. Host names are always resolved by the phone (inside its secure connection), never locally.
type Bridge struct {
	up       atomic.Pointer[Upstream]
	Port     int
	Up, Down atomic.Int64
	Denied   atomic.Int64 // requests refused by the host (not approved / limit reached)
	LastErr  atomic.Value // string

	ln    net.Listener
	httpL *chanListener
	srv   *http.Server
	sem   chan struct{}
	mu    sync.Mutex
	conns map[net.Conn]struct{}
	done  chan struct{}
}

const (
	maxLocalConns = 400
	idleTimeout   = 5 * time.Minute
	approvalWait  = 70 * time.Second
)

func NewBridge(up Upstream) *Bridge {
	b := &Bridge{sem: make(chan struct{}, maxLocalConns), conns: map[net.Conn]struct{}{}, done: make(chan struct{})}
	b.up.Store(&up)
	return b
}

// SetUpstream switches to a new phone address (e.g. after an IP change) without dropping the local port.
func (b *Bridge) SetUpstream(up Upstream) { b.up.Store(&up) }

func (b *Bridge) upstream() Upstream { return *b.up.Load() }

func (b *Bridge) Start(preferred int) error {
	var ln net.Listener
	var err error
	if preferred > 0 {
		ln, err = net.Listen("tcp", "127.0.0.1:"+strconv.Itoa(preferred))
	}
	if ln == nil {
		ln, err = net.Listen("tcp", "127.0.0.1:0")
		if err != nil {
			return err
		}
	}
	b.ln = ln
	b.Port = ln.Addr().(*net.TCPAddr).Port
	b.httpL = newChanListener(ln.Addr())
	b.srv = &http.Server{Handler: http.HandlerFunc(b.serveHTTP), ReadHeaderTimeout: 20 * time.Second}
	go b.srv.Serve(b.httpL)
	go b.acceptLoop()
	return nil
}

func (b *Bridge) Stop() {
	select {
	case <-b.done:
		return
	default:
		close(b.done)
	}
	if b.ln != nil {
		b.ln.Close()
	}
	if b.httpL != nil {
		b.httpL.Close()
	}
	b.mu.Lock()
	for c := range b.conns {
		c.Close()
	}
	b.mu.Unlock()
}

func (b *Bridge) track(c net.Conn) func() {
	b.mu.Lock()
	b.conns[c] = struct{}{}
	b.mu.Unlock()
	return func() {
		b.mu.Lock()
		delete(b.conns, c)
		b.mu.Unlock()
		c.Close()
	}
}

func (b *Bridge) acceptLoop() {
	for {
		c, err := b.ln.Accept()
		if err != nil {
			return
		}
		select {
		case b.sem <- struct{}{}:
		default:
			c.Close() // too many local connections: protect the machine
			continue
		}
		go func() {
			defer func() { <-b.sem }()
			b.route(c)
		}()
	}
}

type peekConn struct {
	net.Conn
	r *bufio.Reader
}

func (p *peekConn) Read(x []byte) (int, error) { return p.r.Read(x) }

func (b *Bridge) route(c net.Conn) {
	pc := &peekConn{Conn: c, r: bufio.NewReader(c)}
	c.SetReadDeadline(time.Now().Add(20 * time.Second))
	first, err := pc.r.Peek(1)
	c.SetReadDeadline(time.Time{})
	if err != nil {
		c.Close()
		return
	}
	if first[0] == 5 {
		defer b.track(pc)()
		b.socks(pc)
		return
	}
	if !b.httpL.push(pc) { // handed to the HTTP server, which closes it
		c.Close()
	}
}

func (b *Bridge) note(err error) {
	if errors.Is(err, errDenied) {
		b.Denied.Add(1)
	}
	b.LastErr.Store(err.Error())
}

// pipe copies in both directions with idle timeouts and counts bytes.
func (b *Bridge) pipe(a, r net.Conn, pre []byte, fl *flow) {
	var wg sync.WaitGroup
	wg.Add(2)
	cp := func(dst, src net.Conn, ctr *atomic.Int64) {
		defer wg.Done()
		buf := make([]byte, 32*1024)
		for {
			src.SetReadDeadline(time.Now().Add(idleTimeout))
			n, err := src.Read(buf)
			if n > 0 {
				if _, werr := dst.Write(buf[:n]); werr != nil {
					break
				}
				ctr.Add(int64(n))
				if fl != nil {
					fl.add(n)
				}
			}
			if err != nil {
				break
			}
		}
		if tc, ok := dst.(*net.TCPConn); ok {
			tc.CloseWrite()
		} else {
			dst.Close()
		}
	}
	if len(pre) > 0 {
		r.Write(pre)
		b.Up.Add(int64(len(pre)))
		if fl != nil {
			fl.add(len(pre))
		}
	}
	go cp(r, a, &b.Up)
	go cp(a, r, &b.Down)
	wg.Wait()
}

/* ───────── SOCKS5 (no password: local only) ───────── */

func (b *Bridge) socks(c *peekConn) {
	var h [2]byte
	if _, err := io.ReadFull(c.r, h[:]); err != nil {
		return
	}
	if _, err := io.ReadFull(c.r, make([]byte, h[1])); err != nil {
		return
	}
	c.Write([]byte{5, 0})
	var q [4]byte
	if _, err := io.ReadFull(c.r, q[:]); err != nil {
		return
	}
	var host string
	switch q[3] {
	case 1:
		var a [4]byte
		io.ReadFull(c.r, a[:])
		host = net.IP(a[:]).String()
	case 3:
		l, _ := c.r.ReadByte()
		d := make([]byte, l)
		io.ReadFull(c.r, d)
		host = string(d)
	case 4:
		var a [16]byte
		io.ReadFull(c.r, a[:])
		host = net.IP(a[:]).String()
	default:
		return
	}
	var p [2]byte
	if _, err := io.ReadFull(c.r, p[:]); err != nil {
		return
	}
	port := int(p[0])<<8 | int(p[1])
	fail := []byte{5, 4, 0, 1, 0, 0, 0, 0, 0, 0}
	switch q[1] {
	case 1:
		ctx, cancel := context.WithCancel(context.Background())
		defer cancel()
		go func() { <-b.done; cancel() }()
		r, err := b.upstream().Dial(ctx, host, port, approvalWait)
		if err != nil {
			b.note(err)
			if errors.Is(err, errDenied) {
				fail[1] = 2
			}
			c.Write(fail)
			return
		}
		defer r.Close()
		c.Write([]byte{5, 0, 0, 1, 127, 0, 0, 1, 0, 0})
		b.pipe(c, r, nil, newFlow(host, port))
	case 3:
		b.udp(c)
	default:
		fail[1] = 7
		c.Write(fail)
	}
}

func (b *Bridge) udp(c *peekConn) {
	ctl, relay, err := b.upstream().UDPAssociate()
	if err != nil {
		b.note(err)
		c.Write([]byte{5, 7, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	defer ctl.Close()
	local, err := net.ListenUDP("udp4", &net.UDPAddr{IP: net.IPv4(127, 0, 0, 1)})
	if err != nil {
		c.Write([]byte{5, 1, 0, 1, 0, 0, 0, 0, 0, 0})
		return
	}
	defer local.Close()
	lp := local.LocalAddr().(*net.UDPAddr).Port
	c.Write([]byte{5, 0, 0, 1, 127, 0, 0, 1, byte(lp >> 8), byte(lp)})
	var client atomic.Pointer[net.UDPAddr]
	stop := make(chan struct{})
	var once sync.Once
	end := func() { once.Do(func() { close(stop); local.Close(); ctl.Close(); c.Close() }) }
	go func() { io.Copy(io.Discard, c.r); end() }()
	go func() { io.Copy(io.Discard, ctl); end() }()
	buf := make([]byte, 65535)
	for {
		local.SetReadDeadline(time.Now().Add(idleTimeout))
		n, from, err := local.ReadFromUDP(buf)
		if err != nil {
			end()
			return
		}
		if from.IP.Equal(relay.IP) && from.Port == relay.Port { // answer from the phone: back to the application
			if cl := client.Load(); cl != nil {
				local.WriteToUDP(buf[:n], cl)
				b.Down.Add(int64(n))
			}
		} else if from.IP.IsLoopback() { // packet from a local application: to the phone
			client.Store(from)
			local.WriteToUDP(buf[:n], relay)
			b.Up.Add(int64(n))
		}
	}
}

/* ───────── HTTP / HTTPS proxy (net/http does the parsing) ───────── */

var hop = []string{"Connection", "Proxy-Connection", "Keep-Alive", "Proxy-Authenticate", "Proxy-Authorization", "Te", "Trailer", "Transfer-Encoding", "Upgrade"}

func (b *Bridge) transport() *http.Transport {
	return &http.Transport{
		DialContext: func(ctx context.Context, _, addr string) (net.Conn, error) {
			h, p, err := net.SplitHostPort(addr)
			if err != nil {
				return nil, err
			}
			pn, _ := strconv.Atoi(p)
			return b.upstream().Dial(ctx, h, pn, approvalWait)
		},
		MaxIdleConns: 32, IdleConnTimeout: 30 * time.Second, ResponseHeaderTimeout: 90 * time.Second,
		DisableCompression: true,
	}
}

var proxyTransport struct {
	once sync.Once
	t    *http.Transport
}

func (b *Bridge) serveHTTP(w http.ResponseWriter, r *http.Request) {
	if r.Method == http.MethodConnect {
		b.connect(w, r)
		return
	}
	if !r.URL.IsAbs() { // a web page must not be able to use this port as an ordinary web server
		http.Error(w, "HotShare local proxy", http.StatusBadRequest)
		return
	}
	proxyTransport.once.Do(func() { proxyTransport.t = b.transport() })
	out := r.Clone(r.Context())
	out.RequestURI = ""
	for _, h := range hop {
		out.Header.Del(h)
	}
	resp, err := proxyTransport.t.RoundTrip(out)
	if err != nil {
		b.note(err)
		code := http.StatusBadGateway
		if errors.Is(err, errDenied) {
			code = http.StatusForbidden
		}
		http.Error(w, "HotShare: "+err.Error(), code)
		return
	}
	defer resp.Body.Close()
	for _, h := range hop {
		resp.Header.Del(h)
	}
	for k, v := range resp.Header {
		w.Header()[k] = v
	}
	w.WriteHeader(resp.StatusCode)
	n, _ := io.Copy(w, resp.Body)
	b.Down.Add(n)
	hf := newFlow(out.URL.Hostname(), 80)
	if c := catByContentType(resp.Header.Get("Content-Type")); c >= 0 {
		hf.hint = c
	}
	hf.add(int(n))
	b.Up.Add(r.ContentLength)
}

func (b *Bridge) connect(w http.ResponseWriter, r *http.Request) {
	host, port, err := net.SplitHostPort(r.Host)
	if err != nil {
		host, port = r.Host, "443"
	}
	pn, _ := strconv.Atoi(port)
	r2, err := b.upstream().Dial(r.Context(), strings.Trim(host, "[]"), pn, approvalWait)
	if err != nil {
		b.note(err)
		code := http.StatusBadGateway
		if errors.Is(err, errDenied) {
			code = http.StatusForbidden
		}
		http.Error(w, "HotShare: "+err.Error(), code)
		return
	}
	hj, ok := w.(http.Hijacker)
	if !ok {
		r2.Close()
		return
	}
	c, brw, err := hj.Hijack()
	if err != nil {
		r2.Close()
		return
	}
	defer b.track(c)()
	defer r2.Close()
	c.Write([]byte("HTTP/1.1 200 Connection Established\r\n\r\n"))
	var pre []byte
	if n := brw.Reader.Buffered(); n > 0 {
		pre, _ = brw.Reader.Peek(n)
	}
	b.pipe(c, r2, pre, newFlow(strings.Trim(host, "[]"), pn))
}

/* ───────── listener that receives connections pushed by route() ───────── */

type chanListener struct {
	addr net.Addr
	ch   chan net.Conn
	once sync.Once
	done chan struct{}
}

func newChanListener(a net.Addr) *chanListener {
	return &chanListener{addr: a, ch: make(chan net.Conn, 16), done: make(chan struct{})}
}
func (l *chanListener) push(c net.Conn) bool {
	select {
	case l.ch <- c:
		return true
	case <-l.done:
		return false
	}
}
func (l *chanListener) Accept() (net.Conn, error) {
	select {
	case c := <-l.ch:
		return c, nil
	case <-l.done:
		return nil, net.ErrClosed
	}
}
func (l *chanListener) Close() error   { l.once.Do(func() { close(l.done) }); return nil }
func (l *chanListener) Addr() net.Addr { return l.addr }
