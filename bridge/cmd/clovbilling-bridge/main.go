package main

import (
	"flag"
	"os"

	"github.com/Clover-cmd/ClovBilling/bridge/internal/bridge"
)

func main() {
	port := flag.Int("port", 8766, "port API lokal")
	simulate := flag.Bool("simulate", false, "mode simulasi eksplisit untuk pengujian")
	noBrowser := flag.Bool("no-browser", false, "jangan buka halaman lokal")
	flag.Parse()

	app, err := bridge.New(bridge.Options{Port: *port, Simulate: *simulate, OpenBrowser: !*noBrowser})
	if err != nil {
		// GUI-subsystem exe: no console, so report visibly or the
		// operator only sees that the exe "does not open".
		bridge.ReportFatal(err)
		os.Exit(1)
	}
	if err := app.Run(); err != nil {
		bridge.ReportFatal(err)
		os.Exit(1)
	}
}
