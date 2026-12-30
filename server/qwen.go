package main

import (
	"bytes"
	"io"
	"net/http"
	"os"
	"regexp"
	"sync"
	"time"
)

const qwenModel = "qwen3.8-omni-flash-realtime"

var workspacePattern = regexp.MustCompile("^[a-zA-Z0-9-]{1,90}$")
var gate sync.Mutex
var recent []time.Time

func admit(now time.Time) bool {
	gate.Lock()
	defer gate.Unlock()
	for len(recent) > 0 && now.Sub(recent[0]) >= time.Hour {
		recent = recent[1:]
	}
	if len(recent) >= 60 || len(recent) > 0 && now.Sub(recent[len(recent)-1]) < time.Second {
		return false
	}
	recent = append(recent, now)
	return true
}
func qwenCall(w http.ResponseWriter, r *http.Request) {
	key := os.Getenv("DASHSCOPE_API_KEY")
	workspace := os.Getenv("DASHSCOPE_WORKSPACE")
	if key == "" || !workspacePattern.MatchString(workspace) {
		http.Error(w, "offline", 503)
		return
	}
	offer, err := io.ReadAll(http.MaxBytesReader(w, r.Body, 65536))
	if err != nil || !bytes.HasPrefix(offer, []byte("v=0")) || !bytes.Contains(offer, []byte("m=audio")) || !bytes.Contains(offer, []byte("m=video")) {
		http.Error(w, "invalid offer", 400)
		return
	}
	if !admit(time.Now()) {
		http.Error(w, "busy", 429)
		return
	}
	url := "https://" + workspace + ".cn-beijing.maas.aliyuncs.com/api/v1/webrtc/realtime?model=" + qwenModel
	req, err := http.NewRequestWithContext(r.Context(), "POST", url, bytes.NewReader(offer))
	if err != nil {
		http.Error(w, "invalid config", 503)
		return
	}
	req.Header.Set("Authorization", "Bearer "+key)
	req.Header.Set("Content-Type", "application/sdp")
	client := http.Client{Timeout: 18 * time.Second, CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse }}
	res, err := client.Do(req)
	if err != nil {
		http.Error(w, "provider unavailable", 502)
		return
	}
	defer res.Body.Close()
	answer, err := io.ReadAll(io.LimitReader(res.Body, 65536))
	if err != nil || res.StatusCode/100 != 2 || !bytes.HasPrefix(answer, []byte("v=0")) || bytes.Contains(answer, []byte(key)) {
		http.Error(w, "provider refused", 502)
		return
	}
	w.Header().Set("Content-Type", "application/sdp")
	w.Header().Set("Cache-Control", "no-store")
	w.Write(answer)
}
