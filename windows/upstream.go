package main

import (
	"context"
	"errors"
	"fmt"
	"io"
	"net"
	"strconv"
	"time"
)

// Upstream is the SOCKS5 server on the phone (user/password = device name+id / 8-digit code).
type Upstream struct {
	Host string
	Port int
	User string
	Pass string
}

func (u Upstream) addr() string { return net.JoinHostPort(u.Host, strconv.Itoa(u.Port)) }

var (
	errAuth    = errors.New("auth")
	errDenied  = errors.New("denied") // SOCKS reply 2: the host owner has not allowed this device (yet) / limit reached
	errRefused = errors.New("refused")
)

type SocksError struct{ Code byte }

func (e SocksError) Error() string { return fmt.Sprintf("upstream socks error %d", e.Code) }

func handshake(c net.Conn, up Upstream) error {
	if _, err := c.Write([]byte{5, 1, 2}); err != nil {
		return err
	}
	var m [2]byte
	if _, err := io.ReadFull(c, m[:]); err != nil {
		return err
	}
	if m[0] != 5 || m[1] != 2 {
		return errors.New("no acceptable method")
	}
	u, p := []byte(up.User), []byte(up.Pass)
	req := append([]byte{1, byte(len(u))}, u...)
	req = append(req, byte(len(p)))
	req = append(req, p...)
	if _, err := c.Write(req); err != nil {
		return err
	}
	var r [2]byte
	if _, err := io.ReadFull(c, r[:]); err != nil {
		return err
	}
	if r[1] != 0 {
		return errAuth
	}
	return nil
}

func addrBytes(host string) ([]byte, error) {
	if ip := net.ParseIP(host); ip != nil {
		if v4 := ip.To4(); v4 != nil {
			return append([]byte{1}, v4...), nil
		}
		return append([]byte{4}, ip.To16()...), nil
	}
	if len(host) == 0 || len(host) > 255 {
		return nil, errors.New("bad host")
	}
	return append([]byte{3, byte(len(host))}, host...), nil
}

type reply struct {
	Code byte
	Addr string
	Port int
}

func readReply(c net.Conn) (reply, error) {
	var h [4]byte
	if _, err := io.ReadFull(c, h[:]); err != nil {
		return reply{}, err
	}
	if h[0] != 5 {
		return reply{}, errors.New("bad reply")
	}
	var addr string
	switch h[3] {
	case 1:
		var a [4]byte
		if _, err := io.ReadFull(c, a[:]); err != nil {
			return reply{}, err
		}
		addr = net.IP(a[:]).String()
	case 3:
		var l [1]byte
		if _, err := io.ReadFull(c, l[:]); err != nil {
			return reply{}, err
		}
		b := make([]byte, l[0])
		if _, err := io.ReadFull(c, b); err != nil {
			return reply{}, err
		}
		addr = string(b)
	default:
		var a [16]byte
		if _, err := io.ReadFull(c, a[:]); err != nil {
			return reply{}, err
		}
		addr = net.IP(a[:]).String()
	}
	var p [2]byte
	if _, err := io.ReadFull(c, p[:]); err != nil {
		return reply{}, err
	}
	return reply{h[1], addr, int(p[0])<<8 | int(p[1])}, nil
}

// Dial opens a tunnel to host:port through the phone. The host may hold the first request while its owner decides,
// so waiting for the reply is allowed to take long (approvalWait).
func (up Upstream) Dial(ctx context.Context, host string, port int, approvalWait time.Duration) (net.Conn, error) {
	d := net.Dialer{Timeout: 8 * time.Second, KeepAlive: 30 * time.Second}
	c, err := d.DialContext(ctx, "tcp", up.addr())
	if err != nil {
		return nil, err
	}
	fail := func(e error) (net.Conn, error) { c.Close(); return nil, e }
	c.SetDeadline(time.Now().Add(10 * time.Second))
	if err := handshake(c, up); err != nil {
		return fail(err)
	}
	ab, err := addrBytes(host)
	if err != nil {
		return fail(err)
	}
	req := append([]byte{5, 1, 0}, ab...)
	req = append(req, byte(port>>8), byte(port))
	if _, err := c.Write(req); err != nil {
		return fail(err)
	}
	c.SetReadDeadline(time.Now().Add(approvalWait))
	r, err := readReply(c)
	if err != nil {
		return fail(err)
	}
	if r.Code != 0 {
		switch r.Code {
		case 2:
			return fail(errDenied)
		case 5:
			return fail(errRefused)
		}
		return fail(SocksError{r.Code})
	}
	c.SetDeadline(time.Time{})
	return c, nil
}

type ProbeResult string

const (
	ProbeOK          ProbeResult = "OK"
	ProbeWrongCode   ProbeResult = "WRONG_CODE"
	ProbeUnreachable ProbeResult = "UNREACHABLE"
)

// Probe checks that a SOCKS5 server answers and accepts the code. rtt is the TCP connect time.
func Probe(ip string, port int, code, user string, timeout time.Duration) (ProbeResult, time.Duration) {
	up := Upstream{Host: ip, Port: port, User: user, Pass: code}
	t0 := time.Now()
	c, err := net.DialTimeout("tcp", up.addr(), timeout)
	if err != nil {
		return ProbeUnreachable, 0
	}
	rtt := time.Since(t0)
	defer c.Close()
	c.SetDeadline(time.Now().Add(timeout))
	if err := handshake(c, up); err != nil {
		if errors.Is(err, errAuth) {
			return ProbeWrongCode, rtt
		}
		return ProbeUnreachable, rtt
	}
	return ProbeOK, rtt
}

// UDPAssociate opens a UDP relay on the phone; the returned conn must stay open while the relay is used.
func (up Upstream) UDPAssociate() (net.Conn, *net.UDPAddr, error) {
	c, err := net.DialTimeout("tcp", up.addr(), 6*time.Second)
	if err != nil {
		return nil, nil, err
	}
	c.SetDeadline(time.Now().Add(60 * time.Second))
	if err := handshake(c, up); err != nil {
		c.Close()
		return nil, nil, err
	}
	if _, err := c.Write([]byte{5, 3, 0, 1, 0, 0, 0, 0, 0, 0}); err != nil {
		c.Close()
		return nil, nil, err
	}
	r, err := readReply(c)
	if err != nil || r.Code != 0 {
		c.Close()
		if err == nil {
			err = SocksError{r.Code}
		}
		return nil, nil, err
	}
	c.SetDeadline(time.Time{})
	host := r.Addr
	if host == "" || host == "0.0.0.0" {
		host = up.Host
	}
	ua, err := net.ResolveUDPAddr("udp", net.JoinHostPort(host, strconv.Itoa(r.Port)))
	if err != nil {
		c.Close()
		return nil, nil, err
	}
	return c, ua, nil
}
