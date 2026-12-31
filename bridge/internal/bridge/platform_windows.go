//go:build windows

package bridge

import (
	"encoding/base64"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"unsafe"

	"golang.org/x/sys/windows"
)

func detectSmartBillingInstall() bool {
	candidates := []string{
		`C:\Program Files\Smart Billing`, `C:\Program Files (x86)\Smart Billing`,
		`C:\Smart Billing`, `C:\SmartBilling`, `D:\Smart Billing`, `D:\SmartBilling`,
	}
	for _, path := range candidates {
		if _, err := os.Stat(path); err == nil {
			return true
		}
	}
	out, err := exec.Command("tasklist", "/FO", "CSV", "/NH").Output()
	if err == nil {
		text := strings.ToLower(string(out))
		if strings.Contains(text, "smartbilling") || strings.Contains(text, "smart billing") || strings.Contains(text, "sb_svr") || strings.Contains(text, "gwarnet") {
			return true
		}
	}
	out, err = exec.Command("reg", "query", `HKLM\SOFTWARE\Microsoft\Microsoft SQL Server`, "/s", "/v", "InstalledInstances").Output()
	return err == nil && len(out) > 0
}

type dataBlob struct {
	cbData uint32
	pbData *byte
}

var (
	crypt32              = windows.NewLazySystemDLL("crypt32.dll")
	procCryptProtectData = crypt32.NewProc("CryptProtectData")
	procCryptUnprotect   = crypt32.NewProc("CryptUnprotectData")
	kernel32             = windows.NewLazySystemDLL("kernel32.dll")
	procLocalFree        = kernel32.NewProc("LocalFree")
)

func dpapi(data []byte, protect bool) ([]byte, error) {
	if len(data) == 0 {
		return nil, nil
	}
	in := dataBlob{cbData: uint32(len(data)), pbData: &data[0]}
	var out dataBlob
	proc := procCryptUnprotect
	if protect {
		proc = procCryptProtectData
	}
	r, _, err := proc.Call(
		uintptr(unsafe.Pointer(&in)), 0, 0, 0, 0, 0,
		uintptr(unsafe.Pointer(&out)),
	)
	if r == 0 {
		return nil, err
	}
	defer procLocalFree.Call(uintptr(unsafe.Pointer(out.pbData)))
	result := make([]byte, out.cbData)
	copy(result, unsafe.Slice(out.pbData, out.cbData))
	return result, nil
}

func encryptSecret(plain string) (string, error) {
	encrypted, err := dpapi([]byte(plain), true)
	if err != nil {
		return "", err
	}
	return "dpapi:" + base64.StdEncoding.EncodeToString(encrypted), nil
}

func decryptSecret(encoded string) (string, error) {
	if !strings.HasPrefix(encoded, "dpapi:") {
		return "", fmt.Errorf("format kredensial tidak dikenal")
	}
	raw, err := base64.StdEncoding.DecodeString(strings.TrimPrefix(encoded, "dpapi:"))
	if err != nil {
		return "", err
	}
	plain, err := dpapi(raw, false)
	return string(plain), err
}

func openBrowser(url string) {
	// The bridge is a GUI-subsystem exe with no window of its own: the
	// browser page IS the UI. If the default-browser handler is broken,
	// a single rundll32 call fails silently and the app looks like it
	// "does not open", so fall back through the other shell routes.
	attempts := [][]string{
		{"rundll32", "url.dll,FileProtocolHandler", url},
		{"cmd", "/c", "start", "", url},
		{"explorer", url},
	}
	for _, args := range attempts {
		if err := exec.Command(args[0], args[1:]...).Start(); err == nil {
			return
		}
	}
}

var (
	user32          = windows.NewLazySystemDLL("user32.dll")
	procMessageBoxW = user32.NewProc("MessageBoxW")
)

// notifyUser shows a modal message box. A GUI-subsystem exe has no
// console, so without this every fatal error is invisible.
func notifyUser(title, body string, isError bool) {
	flags := uintptr(0x00000040) // MB_OK | MB_ICONINFORMATION
	if isError {
		flags = 0x00000010 // MB_OK | MB_ICONERROR
	}
	titlePtr, err := windows.UTF16PtrFromString(title)
	if err != nil {
		return
	}
	bodyPtr, err := windows.UTF16PtrFromString(body)
	if err != nil {
		return
	}
	_, _, _ = procMessageBoxW.Call(0,
		uintptr(unsafe.Pointer(bodyPtr)),
		uintptr(unsafe.Pointer(titlePtr)),
		flags)
}

func setAutoStart(enabled bool) error {
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	if enabled {
		return exec.Command("reg", "add", `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`,
			"/v", "ClovBillingBridge", "/t", "REG_SZ", "/d", `"`+exe+`"`, "/f").Run()
	}
	_ = exec.Command("reg", "delete", `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`,
		"/v", "ClovBillingBridge", "/f").Run()
	return nil
}

func requestFirewall(port int) error {
	rule := fmt.Sprintf("ClovBilling Bridge %d", port)
	command := fmt.Sprintf(
		"Start-Process netsh -ArgumentList 'advfirewall firewall add rule name=\"%s\" dir=in action=allow protocol=TCP localport=%d profile=private,public' -Verb RunAs",
		rule, port,
	)
	return exec.Command("powershell", "-NoProfile", "-Command", command).Start()
}

func executableDir() string {
	exe, err := os.Executable()
	if err != nil {
		return "."
	}
	return filepath.Dir(exe)
}

func discoverSQLInstances() []SQLInstanceInfo {
	// Implemented in sql_windows.go via registry + service queries.
	return discoverSQLInstancesWindows()
}
