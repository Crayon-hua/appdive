package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
)

func TestAccess(t *testing.T) {
	a := &api{token: "private", sessions: map[string]session{}}
	for _, p := range []string{"/sessions", "/sessions/abc"} {
		w := httptest.NewRecorder()
		a.router().ServeHTTP(w, httptest.NewRequest("POST", p, nil))
		if w.Code != 401 {
			t.Fatal(w.Code)
		}
	}
	if len(tools()) != 12 {
		t.Fatal("tool set")
	}
}
func TestLifecycle(t *testing.T) {
	a := &api{token: "private", sessions: map[string]session{"12345678": {}}}
	for _, body := range []string{`{"usd":-1}`, `{"usd":0.1,"turns":1,"end":true}`} {
		w := httptest.NewRecorder()
		r := httptest.NewRequest(http.MethodPost, "/sessions/12345678", strings.NewReader(body))
		r.Header.Set("Authorization", "Bearer private")
		a.router().ServeHTTP(w, r)
		if strings.Contains(body, "-1") {
			if w.Code != 400 {
				t.Fatal(w.Code)
			}
		} else {
			var s session
			json.Unmarshal(w.Body.Bytes(), &s)
			if s.Turns != 1 || len(a.sessions) != 0 {
				t.Fatal(s)
			}
		}
	}
}
