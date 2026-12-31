package main

import (
	"archive/zip"
	"bufio"
	"bytes"
	"encoding/json"
	"fmt"
	"io"
	"net"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"sort"
	"strings"
	"sync"
	"time"
)

type SpyEngine struct {
	mu          sync.Mutex
	dataDir     string
	xrayBinPath string
	state       PersistedState
	status      RuntimeStatus
	logs        []LogEntry
	xrayCmd     *exec.Cmd
	stopWatch   chan struct{}
}

func NewSpyEngine(embeddedXray []byte) (*SpyEngine, error) {
	cfgDir, err := os.UserConfigDir()
	if err != nil {
		cfgDir = "."
	}
	dataDir := filepath.Join(cfgDir, "SpyVPN")
	if err := os.MkdirAll(dataDir, 0o755); err != nil {
		return nil, err
	}

	xrayPath := filepath.Join(dataDir, "xray.exe")
	if len(embeddedXray) > 0 {
		needWrite := true
		if st, err := os.Stat(xrayPath); err == nil && st.Size() == int64(len(embeddedXray)) {
			needWrite = false
		}
		if needWrite {
			if err := os.WriteFile(xrayPath, embeddedXray, 0o755); err != nil {
				return nil, fmt.Errorf("failed to extract xray.exe: %w", err)
			}
		}
	} else {
		// Also check if xray.exe is placed next to SpyVPN.exe
		if exePath, err := os.Executable(); err == nil {
			localXray := filepath.Join(filepath.Dir(exePath), "xray.exe")
			if _, err := os.Stat(localXray); err == nil {
				xrayPath = localXray
			}
		}
	}

	eng := &SpyEngine{
		dataDir:     dataDir,
		xrayBinPath: xrayPath,
		status: RuntimeStatus{
			State: "disconnected",
		},
		state: PersistedState{
			Settings: AppSettings{
				RoutingMode:        "social_only",
				PrimaryDNS:         "94.140.14.14",
				SecondaryDNS:       "1.1.1.1",
				BlockAds:           true,
				AutoReconnect:      true,
				WatchdogInterval:   3,
				SystemProxyEnabled: true,
				Language:           "ar",
			},
		},
	}
	eng.loadState()
	eng.addLog("INFO", "Spy VPN Windows engine initialized (Xray v26.12.22)")
	return eng, nil
}

func (e *SpyEngine) addLog(level, msg string) {
	e.mu.Lock()
	defer e.mu.Unlock()
	e.addLogLocked(level, msg)
}

func (e *SpyEngine) addLogLocked(level, msg string) {
	if len(e.logs) >= 200 {
		e.logs = e.logs[1:]
	}
	e.logs = append(e.logs, LogEntry{
		Time:    time.Now().Format("15:04:05"),
		Level:   level,
		Message: msg,
	})
}

func (e *SpyEngine) loadState() {
	path := filepath.Join(e.dataDir, "state.json")
	b, err := os.ReadFile(path)
	if err != nil {
		return
	}
	var s PersistedState
	if err := json.Unmarshal(b, &s); err == nil {
		if s.Settings.PrimaryDNS == "" {
			s.Settings.PrimaryDNS = "1.1.1.1"
		}
		if s.Settings.SecondaryDNS == "" {
			s.Settings.SecondaryDNS = "8.8.8.8"
		}
		if s.Settings.WatchdogInterval <= 0 {
			s.Settings.WatchdogInterval = 15
		}
		if s.Settings.Language == "" {
			s.Settings.Language = "ar"
		}
		e.state = s
	}
}

func (e *SpyEngine) saveStateLocked() {
	path := filepath.Join(e.dataDir, "state.json")
	b, err := json.MarshalIndent(e.state, "", "  ")
	if err == nil {
		_ = os.WriteFile(path, b, 0o644)
	}
}

func (e *SpyEngine) Snapshot() map[string]any {
	e.mu.Lock()
	defer e.mu.Unlock()
	return map[string]any{
		"state":  e.state,
		"status": e.status,
		"logs":   e.logs,
	}
}

func (e *SpyEngine) ImportText(raw string) (int, error) {
	trimmed := strings.TrimSpace(raw)
	if strings.HasPrefix(strings.ToLower(trimmed), "http://") || strings.HasPrefix(strings.ToLower(trimmed), "https://") {
		return e.AddSubscription("Spy Sub", trimmed)
	}
	profiles := ParseSubscriptionPayload(trimmed, "")
	if len(profiles) == 0 {
		return 0, fmt.Errorf("no valid proxy links found")
	}
	e.mu.Lock()
	e.state.Profiles = append(e.state.Profiles, profiles...)
	if e.state.SelectedProfileID == "" {
		e.state.SelectedProfileID = profiles[0].ID
	}
	e.saveStateLocked()
	e.addLogLocked("INFO", fmt.Sprintf("Imported %d node(s)", len(profiles)))
	e.mu.Unlock()
	return len(profiles), nil
}

func (e *SpyEngine) AddSubscription(name, subURL string) (int, error) {
	cleanURL := strings.TrimSpace(subURL)
	client := &http.Client{Timeout: 20 * time.Second}
	req, err := http.NewRequest("GET", cleanURL, nil)
	if err != nil {
		return 0, err
	}
	req.Header.Set("User-Agent", "SpyVPN/1.0 (HappCompatible; Windows)")
	resp, err := client.Do(req)
	if err != nil {
		return 0, err
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 400 {
		return 0, fmt.Errorf("HTTP %d", resp.StatusCode)
	}
	bodyBytes, err := io.ReadAll(resp.Body)
	if err != nil {
		return 0, err
	}

	subID := newID()
	profiles := ParseSubscriptionPayload(string(bodyBytes), subID)
	if len(profiles) == 0 {
		return 0, fmt.Errorf("no valid nodes in subscription")
	}
	up, down, total, expire := ParseUserInfoHeader(resp.Header.Get("Subscription-Userinfo"))

	e.mu.Lock()
	if name == "" {
		name = fmt.Sprintf("Subscription %d", len(e.state.Subscriptions)+1)
	}
	sub := Subscription{
		ID:            subID,
		Name:          name,
		URL:           cleanURL,
		LastUpdatedAt: time.Now().UnixMilli(),
		UploadBytes:   up,
		DownloadBytes: down,
		TotalBytes:    total,
		ExpireSec:     expire,
		ProfileCount:  len(profiles),
	}
	e.state.Subscriptions = append(e.state.Subscriptions, sub)
	e.state.Profiles = append(e.state.Profiles, profiles...)
	if e.state.SelectedProfileID == "" {
		e.state.SelectedProfileID = profiles[0].ID
	}
	e.saveStateLocked()
	e.addLogLocked("INFO", fmt.Sprintf("Added subscription %s (%d nodes)", name, len(profiles)))
	e.mu.Unlock()
	return len(profiles), nil
}

func (e *SpyEngine) PingAll() {
	e.mu.Lock()
	profiles := make([]ProxyProfile, len(e.state.Profiles))
	copy(profiles, e.state.Profiles)
	e.mu.Unlock()

	var wg sync.WaitGroup
	sem := make(chan struct{}, 8)
	results := make(map[string]*int64)
	var resMu sync.Mutex

	for _, p := range profiles {
		wg.Add(1)
		go func(prof ProxyProfile) {
			defer wg.Done()
			sem <- struct{}{}
			defer func() { <-sem }()

			start := time.Now()
			conn, err := net.DialTimeout("tcp", fmt.Sprintf("%s:%d", prof.Address, prof.Port), 3*time.Second)
			var ms *int64
			if err == nil {
				_ = conn.Close()
				val := time.Since(start).Milliseconds()
				if val < 1 {
					val = 1
				}
				ms = &val
			}
			resMu.Lock()
			results[prof.ID] = ms
			resMu.Unlock()
		}(p)
	}
	wg.Wait()

	e.mu.Lock()
	for i := range e.state.Profiles {
		if lat, ok := results[e.state.Profiles[i].ID]; ok {
			e.state.Profiles[i].LatencyMs = lat
		}
	}
	sort.SliceStable(e.state.Profiles, func(i, j int) bool {
		if e.state.Profiles[i].IsFavorite != e.state.Profiles[j].IsFavorite {
			return e.state.Profiles[i].IsFavorite
		}
		li := int64(1 << 60)
		lj := int64(1 << 60)
		if e.state.Profiles[i].LatencyMs != nil {
			li = *e.state.Profiles[i].LatencyMs
		}
		if e.state.Profiles[j].LatencyMs != nil {
			lj = *e.state.Profiles[j].LatencyMs
		}
		return li < lj
	})
	e.saveStateLocked()
	e.addLogLocked("INFO", "Completed latency ping for all nodes")
	e.mu.Unlock()
}

func (e *SpyEngine) Connect() error {
	e.mu.Lock()
	var selected *ProxyProfile
	for i := range e.state.Profiles {
		if e.state.Profiles[i].ID == e.state.SelectedProfileID {
			selected = &e.state.Profiles[i]
			break
		}
	}
	if selected == nil && len(e.state.Profiles) > 0 {
		selected = &e.state.Profiles[0]
		e.state.SelectedProfileID = selected.ID
	}
	if selected == nil {
		e.status.LastError = "الرجاء إضافة أو اختيار سيرفر أولاً"
		e.mu.Unlock()
		return fmt.Errorf("no server selected")
	}
	profile := *selected
	settings := e.state.Settings
	e.status.State = "connecting"
	e.status.LastError = ""
	e.status.ActiveProfile = profile.Name
	e.status.ActiveEndpoint = fmt.Sprintf("%s:%d", profile.Address, profile.Port)
	e.mu.Unlock()

	if err := e.startXrayProcess(profile, settings); err != nil {
		e.mu.Lock()
		e.status.State = "disconnected"
		e.status.LastError = err.Error()
		e.addLogLocked("ERROR", err.Error())
		e.mu.Unlock()
		return err
	}

	e.mu.Lock()
	e.status.State = "connected"
	e.status.ConnectedSince = time.Now().UnixMilli()
	e.addLogLocked("INFO", fmt.Sprintf("Connected to %s (%s)", profile.Name, profile.Protocol))
	if settings.AutoReconnect {
		e.startWatchdogLocked(profile, settings)
	}
	e.mu.Unlock()
	return nil
}

func (e *SpyEngine) ensureXrayBinary() error {
	if _, err := os.Stat(e.xrayBinPath); err == nil {
		return nil
	}
	e.addLog("INFO", "Downloading Xray-core v26.12.22 for Windows...")
	const dlURL = "https://github.com/XTLS/Xray-core/releases/download/v26.12.22/Xray-windows-64.zip"
	client := &http.Client{Timeout: 120 * time.Second}
	resp, err := client.Get(dlURL)
	if err != nil {
		return fmt.Errorf("failed to download xray.exe: %w", err)
	}
	defer resp.Body.Close()
	if resp.StatusCode >= 400 {
		return fmt.Errorf("download xray.exe HTTP %d", resp.StatusCode)
	}
	zipData, err := io.ReadAll(resp.Body)
	if err != nil {
		return err
	}
	zr, err := zip.NewReader(bytes.NewReader(zipData), int64(len(zipData)))
	if err != nil {
		return err
	}
	for _, f := range zr.File {
		if strings.EqualFold(filepath.Base(f.Name), "xray.exe") {
			rc, err := f.Open()
			if err != nil {
				return err
			}
			defer rc.Close()
			out, err := os.OpenFile(e.xrayBinPath, os.O_CREATE|os.O_WRONLY|os.O_TRUNC, 0o755)
			if err != nil {
				return err
			}
			_, copyErr := io.Copy(out, rc)
			_ = out.Close()
			if copyErr != nil {
				return copyErr
			}
			e.addLog("INFO", "Xray-core v26.12.22 ready")
			return nil
		}
	}
	return fmt.Errorf("xray.exe not found in release archive")
}

func (e *SpyEngine) startXrayProcess(profile ProxyProfile, settings AppSettings) error {
	e.stopXrayProcess()
	if err := e.ensureXrayBinary(); err != nil {
		return err
	}

	socksPort := findFreePort(10808)
	httpPort := findFreePort(10809)
	if httpPort == socksPort {
		httpPort = findFreePort(socksPort + 1)
	}

	cfgJSON, err := BuildXrayConfig(profile, settings, socksPort, httpPort)
	if err != nil {
		return err
	}
	cfgPath := filepath.Join(e.dataDir, "config.json")
	if err := os.WriteFile(cfgPath, []byte(cfgJSON), 0o600); err != nil {
		return err
	}

	cmd := exec.Command(e.xrayBinPath, "run", "-c", cfgPath)
	hideConsoleWindow(cmd)
	var stderr bytes.Buffer
	stdout, _ := cmd.StdoutPipe()
	cmd.Stderr = &stderr

	if err := cmd.Start(); err != nil {
		return fmt.Errorf("failed to start xray.exe: %w", err)
	}

	go func() {
		if stdout == nil {
			return
		}
		sc := bufio.NewScanner(stdout)
		for sc.Scan() {
			line := strings.TrimSpace(sc.Text())
			if line != "" {
				e.addLog("INFO", "xray: "+line)
			}
		}
	}()

	// Give Xray 600ms to validate config & bind ports
	time.Sleep(600 * time.Millisecond)
	if cmd.ProcessState != nil && cmd.ProcessState.Exited() {
		errMsg := strings.TrimSpace(stderr.String())
		if errMsg == "" {
			errMsg = "xray.exe exited unexpectedly"
		}
		return fmt.Errorf("%s", errMsg)
	}

	if settings.SystemProxyEnabled {
		if err := SetWindowsSystemProxy(httpPort); err != nil {
			e.addLog("WARN", "System proxy setup warning: "+err.Error())
		}
	}

	e.mu.Lock()
	e.xrayCmd = cmd
	e.status.SocksPort = socksPort
	e.status.HttpPort = httpPort
	e.mu.Unlock()
	return nil
}

func (e *SpyEngine) startWatchdogLocked(profile ProxyProfile, settings AppSettings) {
	if e.stopWatch != nil {
		close(e.stopWatch)
	}
	ch := make(chan struct{})
	e.stopWatch = ch
	interval := time.Duration(settings.WatchdogInterval) * time.Second
	if interval < 3*time.Second || interval > 10*time.Second {
		interval = 3 * time.Second
	}

	go func() {
		ticker := time.NewTicker(interval)
		defer ticker.Stop()
		for {
			select {
			case <-ch:
				return
			case <-ticker.C:
				e.mu.Lock()
				cmd := e.xrayCmd
				state := e.status.State
				socksPort := e.status.SocksPort
				e.mu.Unlock()
				if state != "connected" || cmd == nil {
					return
				}
				exited := cmd.ProcessState != nil && cmd.ProcessState.Exited()
				portDead := false
				if !exited && socksPort > 0 {
					c, err := net.DialTimeout("tcp", fmt.Sprintf("127.0.0.1:%d", socksPort), time.Second)
					if err != nil {
						portDead = true
					} else {
						_ = c.Close()
					}
				}
				if exited || portDead {
					e.addLog("WARN", "Watchdog: drop detected, reconnecting immediately...")
					e.mu.Lock()
					e.status.State = "reconnecting"
					e.status.ReconnectCount++
					e.mu.Unlock()
					if err := e.startXrayProcess(profile, settings); err == nil {
						e.mu.Lock()
						e.status.State = "connected"
						e.addLogLocked("INFO", "Watchdog recovered connection in <2s")
						e.mu.Unlock()
					}
				}
			}
		}
	}()
}

func (e *SpyEngine) Disconnect() {
	e.mu.Lock()
	if e.stopWatch != nil {
		close(e.stopWatch)
		e.stopWatch = nil
	}
	e.mu.Unlock()

	e.stopXrayProcess()
	_ = ClearWindowsSystemProxy()

	e.mu.Lock()
	e.status.State = "disconnected"
	e.status.ConnectedSince = 0
	e.status.SocksPort = 0
	e.status.HttpPort = 0
	e.addLogLocked("INFO", "Disconnected and restored system proxy")
	e.mu.Unlock()
}

func (e *SpyEngine) stopXrayProcess() {
	e.mu.Lock()
	cmd := e.xrayCmd
	e.xrayCmd = nil
	e.mu.Unlock()
	if cmd != nil && cmd.Process != nil {
		_ = cmd.Process.Kill()
		_ = cmd.Wait()
	}
}

func findFreePort(preferred int) int {
	ln, err := net.Listen("tcp", fmt.Sprintf("127.0.0.1:%d", preferred))
	if err == nil {
		_ = ln.Close()
		return preferred
	}
	ln2, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		return preferred
	}
	defer ln2.Close()
	return ln2.Addr().(*net.TCPAddr).Port
}
