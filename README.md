# qriskuu — Android (`com.qriskuu`)

— Latest Version : 1.0.0
— Version Code   : 1
— APK Size       : 18.4 MB

Aplikasi kasir untuk merchant qriskuu.com: buat QRIS, pantau pembayaran live, refund, dan notifikasi uang masuk.
Kotlin · Jetpack Compose · Material 3 · WorkManager · OkHttp · ZXing. minSdk 26, targetSdk 35.

## Menjalankan
1. Buka folder ini di **Android Studio** (Ladybug atau lebih baru), tunggu Gradle sync.
2. Run ▶ ke HP/emulator.
3. Di layar pertama, tempel **API key** dari qriskuu.com › Settings › Account (email akun harus sudah terverifikasi).

Build rilis: `./gradlew assembleRelease` (atur signing config dulu).

## Integrasi qriskuu.com
| Fitur di app | Endpoint |
|---|---|
| Verifikasi key & profil merchant | `GET /merchant/profile` |
| Buat QRIS + link bayar | `POST /payments` `{amount, method}` |
| Deeplink GoPay/ShopeePay (opsional) | `POST /deeplink` |
| Status live (polling 3 dtk di layar QR) | `GET /payments/:trxid/status` |
| Riwayat & deteksi perubahan | `GET /payments` |
| Batalkan | `POST /payments/:trxid/cancel` |
| Refund penuh / parsial | `POST /payments/:trxid/refund` `{amount?}` |

Header: `X-API-Key`. Envelope: `{success, code, message, data, meta}`.
Key disimpan terenkripsi (EncryptedSharedPreferences / Android Keystore).

> ⚠️ Dokumen publik qriskuu.com belum merinci isi `data` (nama field trxid, qr_string, payment_url, status, dll.)
> maupun body refund. Parser di `data/Models.kt` sengaja **toleran** — membaca beberapa kemungkinan nama field.
> Setelah melihat respons asli dari akunmu, rapikan `parsePayment()` agar sesuai persis.

## Sistem notifikasi
- **Channel**: Pembayaran masuk (HIGH, bunyi + getar), Status transaksi (kedaluwarsa/batal/refund), Mode kasir, Akun & sistem.
- **Latar belakang**: `SyncWorker` tiap ±15 menit (batas minimum Android) membandingkan status terbaru vs status tersimpan → notifikasi untuk setiap perubahan, termasuk pembayaran dari Payment Link di dashboard.
- **Mode kasir** (`CashierService`): foreground service, cek tiap 8 detik (≈8 req/menit, aman untuk limit 100/menit paket Starter) + **pengumuman suara**: “Pembayaran diterima, lima puluh ribu rupiah” — seperti soundbox.
- **Live di layar QR**: polling 3 detik, lalu animasi layar penuh “Diterima” + haptic; notifikasi sistem untuk transaksi yang sedang dibuka ditahan supaya tidak dobel.
- **Inbox** dalam aplikasi dengan status dibaca/belum, badge di bar bawah.
- Tap notifikasi → `qriskuu://payment/{trxid}` membuka struk transaksinya.
- Izin `POST_NOTIFICATIONS` diminta setelah login (Android 13+).

### Upgrade ke push instan (tanpa polling)
qriskuu mengirim webhook (`payment.paid`, `payment.expired`, `payment.canceled`, `payment.refunded`) bertanda tangan
`X-QRISKUU-SIGNATURE` = HMAC-SHA256(raw body, webhook secret). Webhook hanya bisa diterima server, bukan HP. Untuk push real-time:
1. Buat endpoint kecil (Cloud Run / Vercel / Workers) → verifikasi HMAC dengan perbandingan constant-time.
2. Teruskan ke Firebase Cloud Messaging ke token device merchant.
3. Di app: tambah `firebase-messaging`, simpan token, dan panggil `Graph.notifier.onEvent(...)` dari `FirebaseMessagingService`.
   Semua UI notifikasi & inbox di app ini sudah siap dipakai ulang.

## Arah desain — “struk kasir digital”
- Dasar `#09090B` (warna brand qriskuu.com), permukaan bertingkat, garis 1dp — tanpa bayangan, tanpa gradien, tanpa glassmorphism.
- **Satu** aksen: lime `#C8F031`, khusus uang masuk & aksi utama. Kuning = menunggu, biru = refund, merah = destruktif.
- Nominal = tokoh utama: monospace besar, tabular. Label kecil kapital monospace dengan letter-spacing.
- QR di kartu putih kontras penuh (mudah dipindai di bawah lampu toko), dipisah garis sobekan struk.
- Momen sukses: layar lime penuh + centang yang tergambar + haptic.
- Keypad besar untuk input nominal satu tangan, chip +10rb/+25rb/+50rb/+100rb, pemilih GoPay/ShopeePay tersegmentasi.

## Struktur
```
data/     QriskuuApi (REST), Models (parser), Prefs (key terenkripsi, inbox), Repository (sync & diff)
notify/   Notifier (channel & notifikasi), SyncWorker, CashierService (soundbox), Boot/Action receivers
ui/       theme, components, screens (Connect, Home, Charge, Payment, Transaksi, Notifikasi, Pengaturan)
```

## CI — Build APK
Workflow `.github/workflows/build-apk.yml` berjalan saat push ke `main`, tag `v*`, pull request, atau manual (Actions › Build APK › Run workflow).
- Hasil: APK debug + release di tab **Actions** (artifact) dan di **Releases**.
- Versi dibaca dari baris *Latest Version* / *Version Code* di atas; bisa ditimpa saat run manual atau lewat tag `v1.2.3`.
- Signing release (opsional) — isi secrets: `ANDROID_KEYSTORE_BASE64`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, `ANDROID_KEY_PASSWORD`. Tanpa secrets, APK release dibuat *unsigned*.
- ⚠️ Setelah build sukses, workflow menulis ulang branch `main` menjadi satu commit bersih `Qriskuu vX (N)` (history lama dihapus) dan memperbarui tag — sama seperti repo skinxtraa.
