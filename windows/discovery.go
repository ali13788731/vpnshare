package main

import (
	"context"
	"fmt"
	"net"
	"strconv"
	"strings"
	"sync"
	"time"
)

const discoveryPort = 47474

type Found struct {
	IP     string
	Port   int
	Name   string
	Paid   bool // reported by the phone itself, display only - never relied on to allow/deny anything
	Status string // "" unknown, "P" paid, "F" free (and still under the trial)
}

// skipIface hides virtual/secure connection adapters: the phone is never behind them.
func skipIface(name string) bool {
	n := strings.ToLower(name)
	for _, k := range []string{"vpn", "tap", "tun", "wintun", "wireguard", "vmware", "virtualbox", "vbox", "hyper-v", "vethernet", "loopback", "bluetooth", "wsl", "docker"} {
		if strings.Contains(n, k) {
			return true
		}
	}
	return false
}

type LocalNet struct {
	Name string
	IP   net.IP
	Mask net.IPMask
}

// localNets lists the usable IPv4 networks of this computer (Wi-Fi, Ethernet, USB tethering...).
func localNets() []LocalNet {
	var out []LocalNet
	ifs, _ := net.Interfaces()
	for _, ifc := range ifs {
		if ifc.Flags&net.FlagUp == 0 || ifc.Flags&net.FlagLoopback != 0 || skipIface(ifc.Name) {
			continue
		}
		addrs, _ := ifc.Addrs()
		for _, a := range addrs {
			if n, ok := a.(*net.IPNet); ok {
				if v4 := n.IP.To4(); v4 != nil && !v4.IsLinkLocalUnicast() {
					out = append(out, LocalNet{ifc.Name, v4, n.Mask})
				}
			}
		}
	}
	return out
}

func bcast(n LocalNet) net.IP {
	ip, m := n.IP.To4(), n.Mask
	if len(m) != 4 {
		return nil
	}
	b := make(net.IP, 4)
	for i := range b {
		b[i] = ip[i] | ^m[i]
	}
	return b
}

// discoverBroadcast asks every local network "who is sharing?" (UDP broadcast, no secret inside) and
// returns the phones that answered. It works on any shared Wi-Fi / hotspot / USB-tethering link.
func discoverBroadcast(ctx context.Context, wait time.Duration, port int) []Found {
	var mu sync.Mutex
	seen := map[string]Found{}
	var wg sync.WaitGroup
	for _, n := range localNets() {
		wg.Add(1)
		go func(n LocalNet) {
			defer wg.Done()
			pc, err := net.ListenUDP("udp4", &net.UDPAddr{IP: n.IP})
			if err != nil {
				return
			}
			defer pc.Close()
			for _, dst := range []net.IP{bcast(n), net.IPv4bcast} {
				if dst != nil {
					pc.WriteToUDP([]byte("HS1?"), &net.UDPAddr{IP: dst, Port: port})
				}
			}
			deadline := time.Now().Add(wait)
			buf := make([]byte, 128)
			for time.Now().Before(deadline) && ctx.Err() == nil {
				pc.SetReadDeadline(deadline)
				k, from, err := pc.ReadFromUDP(buf)
				if err != nil {
					return
				}
				s := string(buf[:k])
				if !strings.HasPrefix(s, "HS1!") {
					continue
				}
				p, rest, _ := strings.Cut(s[4:], "|")
				name, status, _ := strings.Cut(rest, "|")
				status, _, _ = strings.Cut(status, "|") // 4th field = device id (new), not part of the status
				pn, err := strconv.Atoi(p)
				if err != nil || pn < 1024 || pn > 65535 {
					continue
				}
				mu.Lock()
				seen[from.IP.String()] = Found{from.IP.String(), pn, name, status == "P", status}
				mu.Unlock()
			}
		}(n)
	}
	wg.Wait()
	var out []Found
	for _, f := range seen {
		out = append(out, f)
	}
	return out
}

// scanSubnets is the last resort: knock on the code's port on every address of each local /24.
func scanSubnets(ctx context.Context, port int, code, user string) (string, bool) {
	type job struct{ ip string }
	jobs := make(chan job, 256)
	res := make(chan string, 1)
	var wg sync.WaitGroup
	for w := 0; w < 64; w++ {
		wg.Add(1)
		go func() {
			defer wg.Done()
			for j := range jobs {
				if ctx.Err() != nil {
					continue
				}
				c, err := net.DialTimeout("tcp", net.JoinHostPort(j.ip, strconv.Itoa(port)), 400*time.Millisecond)
				if err != nil {
					continue
				}
				c.Close()
				if r, _ := Probe(j.ip, port, code, user, 2*time.Second); r != ProbeUnreachable {
					select {
					case res <- j.ip:
					default:
					}
				}
			}
		}()
	}
	for _, n := range localNets() {
		if !n.IP.IsPrivate() {
			continue
		}
		base := n.IP.To4()
		for i := 1; i < 255; i++ {
			ip := net.IPv4(base[0], base[1], base[2], byte(i)).String()
			if ip != n.IP.String() {
				jobs <- job{ip}
			}
		}
	}
	close(jobs)
	wg.Wait()
	select {
	case ip := <-res:
		return ip, true
	default:
		return "", false
	}
}

func describeNets() string {
	var parts []string
	for _, n := range localNets() {
		ip := n.IP.To4()
		parts = append(parts, fmt.Sprintf("%s %d.%d.%d.x", n.Name, ip[0], ip[1], ip[2]))
	}
	return strings.Join(parts, "; ")
}
