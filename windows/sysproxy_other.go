//go:build !windows

package main

func SetWindowsSystemProxy(httpPort int) error { return nil }
func ClearWindowsSystemProxy() error         { return nil }
