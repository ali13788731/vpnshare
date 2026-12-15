package main

import (
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
)

// ProxyState is the part of the Windows "Internet Settings" that HotShare touches.
type ProxyState struct {
	HasEnable     bool   `json:"hasEnable"`
	Enable        uint32 `json:"enable"`
	HasServer     bool   `json:"hasServer"`
	Server        string `json:"server"`
	HasOverride   bool   `json:"hasOverride"`
	Override      string `json:"override"`
	HasAutoConfig bool   `json:"hasAutoConfig"`
	AutoConfig    string `json:"autoConfig"`
}

type proxyBackup struct {
	Original ProxyState `json:"original"`
	Applied  string     `json:"applied"` // the server string we set; restore only if it is still ours
}

const bypass = "localhost;127.*;10.*;172.16.*;172.17.*;172.18.*;172.19.*;172.20.*;172.21.*;172.22.*;172.23.*;172.24.*;172.25.*;172.26.*;172.27.*;172.28.*;172.29.*;172.30.*;172.31.*;192.168.*;169.254.*;<local>"

func backupPath() string { return filepath.Join(dataDir(), "proxy-backup.json") }

// applyProxy points Windows at the local bridge. The previous state is written to disk FIRST so that a crash,
// a power cut or an uninstall can always put the network settings back.
func applyProxy(port int) error {
	cur, err := getProxy()
	if err != nil {
		return err
	}
	ours := fmt.Sprintf("127.0.0.1:%d", port)
	if _, err := os.Stat(backupPath()); err != nil { // never overwrite a backup of the user's REAL settings with our own
		b, _ := json.Marshal(proxyBackup{Original: cur, Applied: ours})
		if err := os.WriteFile(backupPath(), b, 0o600); err != nil {
			return err
		}
	} else {
		var pb proxyBackup
		if raw, e := os.ReadFile(backupPath()); e == nil && json.Unmarshal(raw, &pb) == nil {
			pb.Applied = ours
			b, _ := json.Marshal(pb)
			os.WriteFile(backupPath(), b, 0o600)
		}
	}
	n := cur
	n.HasEnable, n.Enable = true, 1
	n.HasServer, n.Server = true, ours
	n.HasOverride, n.Override = true, bypass
	n.HasAutoConfig, n.AutoConfig = false, "" // a PAC script would override our proxy
	if err := setProxy(n); err != nil {
		return err
	}
	notifyProxy()
	return nil
}

// restoreProxy undoes applyProxy. Unless force is set it does nothing when the user (or another secure-connection app) has
// changed the proxy since, so we never destroy someone else's settings.
func restoreProxy(force bool) bool {
	raw, err := os.ReadFile(backupPath())
	if err != nil {
		return false
	}
	var pb proxyBackup
	if json.Unmarshal(raw, &pb) != nil {
		os.Remove(backupPath())
		return false
	}
	cur, err := getProxy()
	if err == nil && !force && cur.Enable == 1 && cur.Server != "" && cur.Server != pb.Applied {
		os.Remove(backupPath()) // someone else owns the proxy now
		return false
	}
	o := pb.Original
	if o.HasEnable && o.Enable == 1 && o.HasServer && o.Server == pb.Applied {
		o.Enable = 0 // the backup itself was one of ours (older crash): switch it off instead
	}
	if err := setProxy(o); err != nil {
		logf("restore proxy failed: %v", err)
		return false
	}
	notifyProxy()
	os.Remove(backupPath())
	return true
}
