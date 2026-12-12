//go:build !windows

package main

import _ "embed"

//go:embed payload/HotShare.exe.gz
var payload []byte

func main() {}
