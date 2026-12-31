package bridge

import (
	"io"
	"net/http"
	"strings"
	"time"
)

// bridgeAlreadyRunning reports whether something that identifies as
// ClovBilling Bridge already serves the local UI URL.
func bridgeAlreadyRunning(localURL string) bool {
	client := &http.Client{Timeout: 1200 * time.Millisecond}
	resp, err := client.Get(localURL)
	if err != nil {
		return false
	}
	defer resp.Body.Close()
	if resp.StatusCode != http.StatusOK {
		return false
	}
	body, err := io.ReadAll(io.LimitReader(resp.Body, 64*1024))
	if err != nil {
		return false
	}
	return strings.Contains(string(body), "ClovBilling Bridge")
}
