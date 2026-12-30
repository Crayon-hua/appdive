package main

import (
	"context"
	"database/sql"
	_ "embed"
	_ "github.com/go-sql-driver/mysql"
	"log"
	"os"
	"strings"
	"time"
)

//go:embed init.sql
var schema string
var db *sql.DB

func initStore() {
	dsn := os.Getenv("MYSQL_DSN")
	if dsn == "" {
		return
	}
	var err error
	db, err = sql.Open("mysql", dsn)
	if err != nil {
		log.Fatal("invalid MYSQL_DSN")
	}
	for _, stmt := range strings.Split(schema, ";") {
		if strings.TrimSpace(stmt) == "" {
			continue
		}
		if _, err = db.Exec(stmt); err != nil {
			log.Fatal("cannot initialize database")
		}
	}
	go func() {
		for {
			if _, err := db.Exec("DELETE FROM session_usage WHERE created_at < NOW() - INTERVAL 7 DAY"); err != nil {
				log.Println("retention failed")
			}
			time.Sleep(time.Hour)
		}
	}()
}
func persist(id string, s session, end bool, action string) {
	if db == nil {
		return
	}
	ctx, cancel := context.WithTimeout(context.Background(), 2*time.Second)
	defer cancel()
	_, err := db.ExecContext(ctx, "INSERT INTO session_usage(id,turns,usd,ended) VALUES (?,?,?,?) ON DUPLICATE KEY UPDATE turns=GREATEST(turns,?),usd=GREATEST(usd,?),ended=ended OR ?", id, s.Turns, s.USD, end, s.Turns, s.USD, end)
	if err == nil && action != "" {
		_, err = db.ExecContext(ctx, "INSERT INTO action_log(session_id,action) VALUES (?,?)", id, action)
	}
	if err != nil {
		log.Println("usage persistence failed")
	}
}
