package main

type ProxyProfile struct {
	ID             string `json:"id"`
	Name           string `json:"name"`
	Protocol       string `json:"protocol"`
	Address        string `json:"address"`
	Port           int    `json:"port"`
	UUIDOrPassword string `json:"uuidOrPassword"`
	Network        string `json:"network"`
	Security       string `json:"security"`
	SNI            string `json:"sni"`
	Host           string `json:"host"`
	Path           string `json:"path"`
	Fingerprint    string `json:"fingerprint"`
	PublicKey      string `json:"publicKey"`
	ShortID        string `json:"shortId"`
	Flow           string `json:"flow"`
	ALPN           string `json:"alpn"`
	Method         string `json:"method"`
	RawURI         string `json:"rawUri"`
	SubscriptionID string `json:"subscriptionId,omitempty"`
	LatencyMs      *int64 `json:"latencyMs,omitempty"`
	IsFavorite     bool   `json:"isFavorite"`
}

type Subscription struct {
	ID            string `json:"id"`
	Name          string `json:"name"`
	URL           string `json:"url"`
	LastUpdatedAt int64  `json:"lastUpdatedAt"`
	UploadBytes   int64  `json:"uploadBytes"`
	DownloadBytes int64  `json:"downloadBytes"`
	TotalBytes    int64  `json:"totalBytes"`
	ExpireSec     int64  `json:"expireSec"`
	ProfileCount  int    `json:"profileCount"`
}

type AppSettings struct {
	RoutingMode        string `json:"routingMode"` // "global", "bypass_lan", "social_only"
	PrimaryDNS         string `json:"primaryDns"`
	SecondaryDNS       string `json:"secondaryDns"`
	BlockAds           bool   `json:"blockAds"`
	AutoReconnect      bool   `json:"autoReconnect"`
	WatchdogInterval   int    `json:"watchdogIntervalSec"`
	SystemProxyEnabled bool   `json:"systemProxyEnabled"`
	Language           string `json:"language"` // "ar", "ru", "en"
}

type LogEntry struct {
	Time    string `json:"time"`
	Level   string `json:"level"`
	Message string `json:"message"`
}

type RuntimeStatus struct {
	State          string `json:"state"` // "disconnected", "connecting", "connected", "reconnecting"
	ActiveProfile  string `json:"activeProfile"`
	ActiveEndpoint string `json:"activeEndpoint"`
	ConnectedSince int64  `json:"connectedSince"`
	ReconnectCount int    `json:"reconnectCount"`
	LastError      string `json:"lastError"`
	SocksPort      int    `json:"socksPort"`
	HttpPort       int    `json:"httpPort"`
}

type PersistedState struct {
	Profiles          []ProxyProfile `json:"profiles"`
	Subscriptions     []Subscription `json:"subscriptions"`
	SelectedProfileID string         `json:"selectedProfileId"`
	Settings          AppSettings    `json:"settings"`
}
