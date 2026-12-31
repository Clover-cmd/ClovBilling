# ClovBilling

Aplikasi Android open source khusus kontrol **Smart Billing Warnet Jemi**,
tema merah-hitam. Dibuat oleh **Fikri** · TikTok
[@gtfelaina](https://www.tiktok.com/@gtfelaina) · GitHub
[Clover-cmd](https://github.com/Clover-cmd). Lisensi GPL-3.0.

## Fitur

- Peta 7 PC real-time: kosong / dipakai / sisa waktu / paket / nominal,
  diperbarui tiap 5 detik.
- Kontrol PC: mulai 1–2 jam, tambah waktu, stop, pindah sesi ke PC kosong,
  kunci dan buka layar.
- Notifikasi billing sisa 10 menit, 5 menit, dan selesai (termasuk cek
  berkala di latar tiap 15 menit).
- Pemasukan hari ini dan jumlah transaksi dari Bridge.
- Riwayat transaksi hari ini dari tabel Smart Billing bila skemanya dikenali.
- **ClovBilling Bridge** di PC kasir Windows: satu klik, QR pairing berisi
  semua alamat LAN, scan langsung nyambung tanpa input manual, penemuan
  ulang otomatis bila IP counter berubah, izin firewall private+public.
- Relay internet Supabase outbound-only untuk memantau dari data seluler /
  Wi-Fi lain setelah pairing QR sekali (aktivasi: jalankan
  `docs/supabase/clovbilling-relay.sql`, isi Project URL + anon key di
  Bridge; jangan pakai service-role key).
- Mode simulasi lokal di HP dan mode simulasi Bridge, selalu ditandai jujur.

## Batas keamanan yang disengaja

Kontrol **live terkunci** sampai database dan skema Smart Billing
terverifikasi manual di PC kasir. Bridge menolak perintah live dengan
HTTP 423 dan tidak pernah menulis ke database yang belum terbukti skemanya.
Mode baca (status PC, pemasukan, riwayat) jalan lebih dulu.

Preset Warnet Jemi: 7 PC, Rp3.000/jam, Rp5.000/2 jam.

## Cara pakai

1. Di PC kasir: ekstrak `ClovBillingBridge-windows.zip`, jalankan
   `ClovBillingBridge.exe`, klik **Mulai**. Bridge jalan di latar dan
   membuka browser ke `http://127.0.0.1:8766/`.
2. Di HP: buka ClovBilling → **Sambung** → **Scan QR Bridge**.
3. Peta PC langsung tampil. Pairing pertama harus satu LAN operator.

## Build

Android: `./gradlew testDebugUnitTest assembleRelease` (JDK 17).
Bridge: `cd bridge && go test ./...` lalu build Windows
`GOOS=windows GOARCH=amd64 go build ./cmd/clovbilling-bridge`.

APK rilis debug-signed untuk sideload/testing, belum Play Store.
