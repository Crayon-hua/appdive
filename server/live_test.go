package main

import (
	"encoding/json"
	"net/http/httptest"
	"os"
	"testing"
)

func TestLiveTicket(t *testing.T) {
	key := os.Getenv("OPENAI_API_KEY")
	if key == "" {
		t.Skip("set OPENAI_API_KEY for real ticket test")
	}
	a := &api{key: key, model: "gpt-realtime-2.1", url: "https://api.openai.com/v1/realtime/client_secrets", sessions: map[string]session{}}
	w := httptest.NewRecorder()
	a.create(w, httptest.NewRequest("POST", "/sessions", nil))
	var got struct{ Value string }
	if w.Code != 200 || json.Unmarshal(w.Body.Bytes(), &got) != nil || got.Value == "" {
		t.Fatal("credential request failed", w.Code)
	}
}
