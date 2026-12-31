package main

import (
	_ "embed"
	"encoding/json"
	"fmt"
	"log"
	"net"
	"net/http"
	"os"
	"os/signal"
	"syscall"
)

//go:embed ui/index.html
var embeddedUI []byte

func main() {
	engine, err := NewSpyEngine(nil)
	if err != nil {
		log.Fatalf("Failed to initialize Spy VPN: %v", err)
	}
	defer engine.Disconnect()

	mux := http.NewServeMux()
	mux.HandleFunc("/", func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Content-Type", "text/html; charset=utf-8")
		_, _ = w.Write(embeddedUI)
	})

	mux.HandleFunc("/api/state", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/connect", func(w http.ResponseWriter, r *http.Request) {
		if err := engine.Connect(); err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/disconnect", func(w http.ResponseWriter, r *http.Request) {
		engine.Disconnect()
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/import", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			Text string `json:"text"`
			Name string `json:"name"`
			URL  string `json:"url"`
		}
		_ = json.NewDecoder(r.Body).Decode(&body)
		var count int
		var err error
		if body.URL != "" {
			count, err = engine.AddSubscription(body.Name, body.URL)
		} else {
			count, err = engine.ImportText(body.Text)
		}
		if err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		writeJSON(w, map[string]any{"imported": count, "snapshot": engine.Snapshot()})
	})

	mux.HandleFunc("/api/select", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			ID string `json:"id"`
		}
		_ = json.NewDecoder(r.Body).Decode(&body)
		engine.mu.Lock()
		engine.state.SelectedProfileID = body.ID
		engine.saveStateLocked()
		engine.mu.Unlock()
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/delete", func(w http.ResponseWriter, r *http.Request) {
		var body struct {
			ID string `json:"id"`
		}
		_ = json.NewDecoder(r.Body).Decode(&body)
		engine.mu.Lock()
		var kept []ProxyProfile
		for _, p := range engine.state.Profiles {
			if p.ID != body.ID {
				kept = append(kept, p)
			}
		}
		engine.state.Profiles = kept
		if engine.state.SelectedProfileID == body.ID {
			if len(kept) > 0 {
				engine.state.SelectedProfileID = kept[0].ID
			} else {
				engine.state.SelectedProfileID = ""
			}
		}
		engine.saveStateLocked()
		engine.mu.Unlock()
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/ping", func(w http.ResponseWriter, r *http.Request) {
		engine.PingAll()
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/toggle-mode", func(w http.ResponseWriter, r *http.Request) {
		engine.mu.Lock()
		if engine.state.Settings.RoutingMode == "social_only" {
			engine.state.Settings.RoutingMode = "global"
		} else {
			engine.state.Settings.RoutingMode = "social_only"
		}
		engine.saveStateLocked()
		wasConnected := engine.status.State == "connected" || engine.status.State == "reconnecting"
		engine.mu.Unlock()
		if wasConnected {
			_ = engine.Connect()
		}
		writeJSON(w, engine.Snapshot())
	})

	mux.HandleFunc("/api/settings", func(w http.ResponseWriter, r *http.Request) {
		var s AppSettings
		if err := json.NewDecoder(r.Body).Decode(&s); err != nil {
			http.Error(w, err.Error(), http.StatusBadRequest)
			return
		}
		engine.mu.Lock()
		engine.state.Settings = s
		engine.saveStateLocked()
		engine.mu.Unlock()
		writeJSON(w, engine.Snapshot())
	})

	ln, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		log.Fatal(err)
	}
	port := ln.Addr().(*net.TCPAddr).Port
	appURL := fmt.Sprintf("http://127.0.0.1:%d", port)
	fmt.Printf("Spy VPN Windows running at %s\n", appURL)
	go openDesktopWindow(appURL)

	sigCh := make(chan os.Signal, 1)
	signal.Notify(sigCh, os.Interrupt, syscall.SIGTERM)
	go func() {
		<-sigCh
		engine.Disconnect()
		os.Exit(0)
	}()

	log.Fatal(http.Serve(ln, mux))
}

func writeJSON(w http.ResponseWriter, v any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	_ = json.NewEncoder(w).Encode(v)
}
