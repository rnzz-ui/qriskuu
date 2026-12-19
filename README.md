# qriskuu — Android (`com.qriskuu`)

— Latest Version : 1.7.0
— Version Code   : 13
— APK Size       : 3.6 MB

Aplikasi kasir untuk merchant qriskuu.com: buat QRIS, pantau pembayaran live, refund, dan notifikasi uang masuk.
Kotlin · Jetpack Compose · Material 3 · WorkManager · OkHttp · ZXing. minSdk 26, targetSdk 36 (compileSdk 37.2). AGP 9 + Kotlin 2.4 bawaan.

## Menjalankan
1. Buka folder ini di **Android Studio** versi terbaru (mendukung AGP 9.5), tunggu Gradle sync.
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
Key disimpan terenkripsi AES-GCM dengan kunci di Android Keystore (`data/SecureStore.kt`). Key dari versi lama (EncryptedSharedPreferences) dipindahkan otomatis sekali saat app dibuka.

**Format respons (diuji dengan akun asli):** `data.id`, `status` (pending/paid/expired/canceled/refunded), `amount`, `base_amount`, `fee`, `payment_link`, `qr_url` (PNG), `created_at` / `expired_at` / `paid_at` / `canceled_at` (epoch detik), `payment_from` (mis. DANA), `method` (`gopay` | `shopee`). `GET /payments?page=&limit=` — default 20, maksimal 100 per halaman; app selalu memakai limit=100 dan memuat halaman berikutnya untuk laporan / "Muat lebih banyak". Profil: `merchant_name`, `username`, `logo_url`, `gopay_connected`, `shopee_connected`, `max_active_trx`, `plan`.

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

### Push FCM (aktif)
- Backend qriskuu mengirim push **data-only** untuk `payment.paid/expired/canceled/refunded` ke token yang didaftarkan lewat `POST /devices`.
- App mendaftarkan token saat login & tiap dibuka, menghapusnya (`DELETE /devices/:token`) saat logout, dedupe per `event_id`, lalu menampilkan notifikasi + pengumuman suara walau aplikasi tertutup.
- Pengaturan › "Push dari server" → tes `POST /devices/test`.
- Dengan push aktif, mode kasir hanya polling tiap 30 detik sebagai cadangan.
- `app/google-services.json` = project Firebase `qriskuu`. Tanpa file ini build tetap jalan, push nonaktif.

### (Lama) Upgrade ke push instan
qriskuu mengirim webhook (`payment.paid`, `payment.expired`, `payment.canceled`, `payment.refunded`) bertanda tangan
`X-QRISKUU-SIGNATURE` = HMAC-SHA256(raw body, webhook secret). Webhook hanya bisa diterima server, bukan HP. Untuk push real-time:
1. Buat endpoint kecil (Cloud Run / Vercel / Workers) → verifikasi HMAC dengan perbandingan constant-time.
2. Teruskan ke Firebase Cloud Messaging ke token device merchant.
3. Di app: tambah `firebase-messaging`, simpan token, dan panggil `Graph.notifier.onEvent(...)` dari `FirebaseMessagingService`.
   Semua UI notifikasi & inbox di app ini sudah siap dipakai ulang.

## Fitur 1.4
- **Kunci aplikasi** (Pengaturan › Keamanan): sidik jari/wajah atau PIN HP saat membuka aplikasi (terkunci lagi setelah >60 detik di latar belakang) dan sebelum refund.
- **Pembaruan di dalam aplikasi**: aplikasi mengecek rilis terbaru, mengunduh APK *release* yang ditandatangani, lalu membuka penginstal Android. Perlu izin "Instal aplikasi tidak dikenal" sekali. Hanya berlaku untuk APK yang ditandatangani keystore qriskuu (bukan APK debug).
- **Widget layar utama**: total masuk hari ini + tombol Buat QRIS; diperbarui setiap sinkron/push.
- **Siapkan HP kasir** (muncul sekali setelah login, bisa dibuka lagi di Pengaturan › Alat): checklist izin notifikasi + kategori "Pembayaran masuk", tanpa batasan baterai, izin pasang pembaruan, dan kunci layar. Beranda menampilkan peringatan merah bila notifikasi/baterai belum siap.
- **Laporan**: hari ini / 7 hari / 30 hari / bulan ini — grafik, rata-rata, tingkat berhasil, refund, metode, dompet pembayar, jam ramai, ekspor CSV.

## Fitur 1.5
- **6 widget layar utama**: Hari ini (total + Buat QRIS), Buat QRIS (2×2, lime), Nominal cepat (10rb/25rb/50rb/100rb → layar QRIS dengan nominal terisi), Transaksi terbaru (4 baris, ketuk → detail), 7 hari (grafik → Laporan), Mode kasir (toggle langsung dari widget).
- **Bahasa Indonesia / English**: Pengaturan › Bahasa (Ikuti HP / Indonesia / English). Semua teks, tanggal, notifikasi, widget, struk, dan suara pengumuman ikut berganti seketika.
- **Struk digital**: transaksi lunas → "Kirim struk" membuat gambar struk (logo, nominal, waktu, metode, dibayar via, ID) untuk dibagikan ke WhatsApp.
- **Pintasan ikon aplikasi**: tahan ikon qriskuu → Buat QRIS / Laporan.
- **Tile Quick Settings**: "Buat QRIS" dan "Mode kasir" (nyala/mati) di panel notifikasi.
- **Certificate pinning qriskuu.com**: CI menghitung pin SPKI intermediate + root dari rantai sertifikat asli saat build (step "Hitung pin sertifikat"); pinning otomatis nonaktif 180 hari setelah build agar aplikasi lama tidak macet bila CA berganti. Pembaruan aplikasi (GitHub) tidak di-pin, jadi selalu bisa update.
- **Suara tetap terdengar**: opsi di Pengaturan untuk memutar "Pembayaran diterima…" lewat volume alarm.

## Arah desain — v2 "terang, kartu, lime"
- Latar abu hangat `#EDEDEA`, kartu putih radius 20–28, satu kartu hero hitam per layar.
- Lime `#D4F54A` hanya untuk uang masuk, status aktif, dan CTA utama.
- Status = tag pastel: Lunas (lime), Menunggu (amber), Refund (biru), Gagal (abu).
- **Navbar mengambang**: kapsul putih berbayang; tab aktif melebar jadi pil hitam dengan ikon lime + label.
- Huruf **Plus Jakarta Sans** (dibundel di `res/font`), angka tabular.
- Detail pembayaran punya stepper Dibuat → Menunggu → Lunas, QR di kartu hitam.
- Desain Figma: file “qriskuu — Android App UI” (komponen v2: Tag, Navbar, Button, List Row).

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
