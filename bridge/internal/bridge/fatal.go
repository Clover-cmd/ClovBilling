package bridge

import (
	"fmt"
	"os"
	"path/filepath"
	"time"
)

// ReportFatal makes a startup failure visible. The Windows build is a
// GUI-subsystem exe with no console, so log.Fatal alone exits silently
// and the operator only sees that "the exe does not open". This writes
// ClovBillingBridge-error.log next to the exe and shows a message box.
func ReportFatal(err error) {
	logPath := filepath.Join(executableDir(), "ClovBillingBridge-error.log")
	line := fmt.Sprintf("%s ClovBilling Bridge %s gagal jalan: %v\n",
		time.Now().Format("2006-01-02 15:04:05"), Version, err)
	if f, openErr := os.OpenFile(logPath, os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644); openErr == nil {
		_, _ = f.WriteString(line)
		_ = f.Close()
	}
	notifyUser("ClovBilling Bridge gagal dibuka",
		fmt.Sprintf("Bridge tidak bisa jalan.\n\nPenyebab: %v\n\n"+
			"Coba tutup Bridge lama di Task Manager (ClovBillingBridge.exe), "+
			"lalu jalankan lagi. Detailnya tersimpan di:\n%s", err, logPath),
		true)
}
