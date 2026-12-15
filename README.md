# Kalender Global

Aplikasi kalender Android yang menyesuaikan diri dengan budaya negara penggunanya.
*"The calendar that knows where you're from."*

Status: **v0.3.0**. Culture Pack tersedia untuk 🇮🇩 Indonesia, 🇯🇵 Jepang, 🇺🇸 Amerika Serikat, 🇩🇪 Jerman, 🇸🇦 Arab Saudi, plus mode umum.

## Fitur yang sudah ada

| Fitur | Keterangan |
|---|---|
| Onboarding | Negara ditebak dari SIM → jaringan → region HP → zona waktu (tanpa GPS), lalu dikonfirmasi pengguna. Bisa tambah negara lain. |
| Culture Pack | JSON per negara (`core/src/main/resources/packs/`). Modul bisa dinyalakan/dimatikan kapan saja. Modul keagamaan tidak pernah aktif otomatis. |
| Indonesia | Tanggal merah + cuti bersama 2026 & 2027 (SKB 3 Menteri), pencari long weekend & hari kejepit, countdown gajian, weton/pasaran + neptu, tanggal Hijriah (bisa digeser ±2 hari). |
| Jepang | Libur nasional dihitung dari aturan undang-undang (termasuk 振替休日 dan 国民の休日), tahun era Reiwa. |
| Amerika Serikat | Libur federal dengan tanggal *observed*, hari peringatan (Tax Day, Mother's Day, dll.), minggu mulai Minggu, jam 12. |
| Jerman | Libur nasional + 16 negara bagian (dipilih saat onboarding), nomor minggu (KW) di kalender, Brückentage. |
| Arab Saudi | Tanggal Hijriah Umm al-Qura tampil utama, akhir pekan Jumat–Sabtu, Hari Pendirian, Hari Nasional, Idulfitri & Iduladha (perkiraan sampai diumumkan). |
| Cari jam meeting | Beberapa kota sekaligus, jam kerja 09–17 lokal, akhir pekan & tanggal merah tiap negara. Waktu terbaik bisa disimpan atau dibagikan. |
| Agenda & cari | Daftar 90 hari ke depan; cari acara/hari libur setahun ke belakang dan ke depan. |
| Gambar long weekend | Gambar 1080×1350 siap posting ke IG/WA dengan watermark app. |
| Input bahasa natural | Indonesia + Inggris: `rapat besok jam 3`, `lunch w/ Sarah next fri 1pm`, `workshop tomorrow 2-4pm`, `futsal tiap senin jam 8 malam`, `bayar kos tiap tanggal 5`, `standup tiap hari kerja jam 9`, `rapat besok jam 10 ingatkan 1 jam sebelumnya`. |
| Sinkron Google Calendar | Dua arah lewat kalender bawaan Android (CalendarContract), tanpa login di app. Opsional. |
| Offline & privasi | Tanpa akun, tanpa GPS. Acara lokal tersimpan di HP. |
| Kalender shift | 6 pola siap pakai (pabrik 3 shift, perawat, 4-on-4-off, Panama 2-2-3, satpam, kantor) atau pola sendiri. Shift lewat tengah malam, tukar shift per tanggal, badge shift di kalender & widget. |
| Hitung jam kerja | Per bulan: jam kerja, lembur di atas batas mingguan (default 40 jam), jam malam 22–06, jam kerja di tanggal merah. |
| Acara berulang | Harian, mingguan (pilih hari), bulanan (tgl 31 jatuh ke akhir bulan), tahunan, tahunan Hijriah. Hapus satu tanggal saja dari seri. Ke Google Calendar dikirim sebagai RRULE. |
| Pengingat | Notifikasi untuk acara di HP, tetap jalan setelah restart. Acara di Google Calendar memakai pengingat Google. |
| Iklan | AdMob: banner di bawah kalender; interstisial saat keluar dari layar Pengaturan/Shift/Long weekend dan tiap 5 kali ganti bulan, maksimal sekali per menit. Persetujuan GDPR lewat UMP. Build debug memakai unit iklan uji Google. |
| Widget | Tanggal hari ini di semua kalender aktif, libur berikutnya, 4 acara terdekat. Warna Material You di Android 12+. |
| Laporkan tanggal salah | Tombol "Salah?" di tiap hari libur membuka laporan siap kirim. |

## Struktur

```
core/   Kotlin murni (bisa dites tanpa Android SDK)
  calendars/  Hijriah, Jawa, era Jepang, tahun Buddha
  holidays/   aturan libur JP/US, pencari long weekend
  pack/       model Culture Pack + pack bawaan
  nlp/        parser input bahasa natural
  shift/      pola rotasi shift + hitung jam kerja
  meeting/    pencari jam meeting lintas zona waktu
  recurrence/ aturan acara berulang (termasuk Hijriah)
  detect/     tebakan negara dari sinyal perangkat
app/    Android (Jetpack Compose, Material 3, widget)
```

## Build

Build release memakai unit iklan AdMob asli; build debug memakai unit uji.

### Build AAB & APK rilis di Android Studio

1. **Buka project**: File → Open → pilih folder repo ini (folder root, bukan `app/`). Tunggu Gradle sync selesai. Butuh JDK 17 (bawaan Android Studio sudah cukup) dan Android SDK 35.
2. **Buat keystore upload** (sekali saja): Build → Generate Signed App Bundle / APK → Android App Bundle → Next → *Create new…*. Simpan file `.jks` di folder `keystore/` di root repo (sudah di-ignore git), alias `upload`.
3. **Pilih salah satu cara signing:**
   - **Lewat wizard** (paling gampang): Build → Generate Signed App Bundle / APK → pilih *Android App Bundle* untuk AAB atau *APK* untuk APK → isi keystore → pilih varian `release` → Create.
   - **Otomatis lewat Gradle**: salin `keystore.properties.example` jadi `keystore.properties`, isi path & password. Setelah itu cukup Build → Build App Bundle(s) / APK(s), atau dari terminal:
     ```bash
     ./gradlew :app:bundleRelease    # AAB untuk Play Store
     ./gradlew :app:assembleRelease  # APK untuk dipasang langsung
     ```
4. **Hasilnya**:
   - AAB: `app/build/outputs/bundle/release/app-release.aab`
   - APK: `app/build/outputs/apk/release/app-release.apk` (wizard menaruhnya di `app/release/`)
   - File deobfuscation R8: `app/build/outputs/mapping/release/mapping.txt`. File ini dan simbol debug native sudah ikut terbungkus di dalam AAB, jadi Play Console membacanya otomatis. Simpan `mapping.txt` tiap rilis untuk jaga-jaga (misalnya untuk APK yang dibagikan di luar Play).

Sebelum upload versi baru ke Play Store, naikkan `versionCode` (dan `versionName`) di `app/build.gradle.kts`.

> Simpan file `.jks` dan password-nya di tempat aman. Tanpa itu kamu tidak bisa merilis update dengan upload key yang sama (kecuali minta reset upload key ke Google).

### Build lain

```bash
./gradlew :core:test                 # unit test logika inti
./gradlew :app:assembleDebug         # APK debug (butuh Android SDK)
./gradlew :core:test -PcoreOnly=true # tanpa Android SDK
```

GitHub Actions membangun APK debug serta AAB + APK release di setiap push ke `main`; unduh dari tab **Actions → artifact `kalender-global-debug-apk` / `kalender-global-release`**. Release dari CI belum ditandatangani, kecuali kamu mengisi secret repo `KEYSTORE_BASE64` (isi `base64 -w0 upload-keystore.jks`), `KEYSTORE_PASSWORD`, `KEY_ALIAS`, dan `KEY_PASSWORD`.

## Menambah negara

1. Buat `core/src/main/resources/packs/<kode>.json` mengikuti `id.json`.
2. Libur yang bisa dihitung (tanggal tetap / "Senin kedua") sebaiknya jadi `HolidayRuleSet`; libur lunar/Islam/keputusan pemerintah masuk ke `holidays`.
3. Tambahkan kode negara ke `BundledPacks.countries` dan tulis tes yang membandingkan dengan sumber resmi.

Update pack tanpa rilis Play Store: isi `PACK_BASE_URL` di `app/build.gradle.kts`; app mengunduh `<base>/<kode>.json` dan memakai versi yang lebih baru.

## Belum ada (berikutnya)

- Rokuyō, kalender lunar China/Korea, Ibrani, Persia, Ethiopia, Panchang
- Jadwal sholat (modul keagamaan, opt-in)
- Ekspor rekap jam kerja shift (PDF/CSV) dan hitung gaji lembur
- Link booking untuk meeting, kalender bersama, AI time-blocking
- Negara bagian AS, kalender lunar China/Korea, Thailand
- Server pack & backend laporan tanggal salah
