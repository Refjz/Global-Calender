# Kalender Global

Aplikasi kalender Android yang menyesuaikan diri dengan budaya negara penggunanya.
*"The calendar that knows where you're from."*

Status: **MVP awal (v0.1.0)**. Culture Pack tersedia untuk 🇮🇩 Indonesia, 🇯🇵 Jepang, 🇺🇸 Amerika Serikat, plus mode umum.

## Fitur yang sudah ada

| Fitur | Keterangan |
|---|---|
| Onboarding | Negara ditebak dari SIM → jaringan → region HP → zona waktu (tanpa GPS), lalu dikonfirmasi pengguna. Bisa tambah negara lain. |
| Culture Pack | JSON per negara (`core/src/main/resources/packs/`). Modul bisa dinyalakan/dimatikan kapan saja. Modul keagamaan tidak pernah aktif otomatis. |
| Indonesia | Tanggal merah + cuti bersama 2026 & 2027 (SKB 3 Menteri), pencari long weekend & hari kejepit, countdown gajian, weton/pasaran + neptu, tanggal Hijriah (bisa digeser ±2 hari). |
| Jepang | Libur nasional dihitung dari aturan undang-undang (termasuk 振替休日 dan 国民の休日), tahun era Reiwa. |
| Amerika Serikat | Libur federal dengan tanggal *observed*, hari peringatan (Tax Day, Mother's Day, dll.), minggu mulai Minggu, jam 12. |
| Input bahasa natural | Indonesia + Inggris: `rapat besok jam 3`, `lunch w/ Sarah next fri 1pm`, `review senin minggu depan jam 10`, `workshop tomorrow 2-4pm`. |
| Sinkron Google Calendar | Dua arah lewat kalender bawaan Android (CalendarContract), tanpa login di app. Opsional. |
| Offline & privasi | Tanpa akun, tanpa GPS. Acara lokal tersimpan di HP. |
| Widget | Tanggal hari ini di semua kalender aktif, libur berikutnya, 4 acara terdekat. Warna Material You di Android 12+. |
| Laporkan tanggal salah | Tombol "Salah?" di tiap hari libur membuka laporan siap kirim. |

## Struktur

```
core/   Kotlin murni (bisa dites tanpa Android SDK)
  calendars/  Hijriah, Jawa, era Jepang, tahun Buddha
  holidays/   aturan libur JP/US, pencari long weekend
  pack/       model Culture Pack + pack bawaan
  nlp/        parser input bahasa natural
  detect/     tebakan negara dari sinyal perangkat
app/    Android (Jetpack Compose, Material 3, widget)
```

## Build

```bash
./gradlew :core:test                 # unit test logika inti
./gradlew :app:assembleDebug         # APK debug (butuh Android SDK)
./gradlew :core:test -PcoreOnly=true # tanpa Android SDK
```

GitHub Actions membangun APK debug di setiap push ke `main`; unduh dari tab **Actions → artifact `kalender-global-debug-apk`**.

## Menambah negara

1. Buat `core/src/main/resources/packs/<kode>.json` mengikuti `id.json`.
2. Libur yang bisa dihitung (tanggal tetap / "Senin kedua") sebaiknya jadi `HolidayRuleSet`; libur lunar/Islam/keputusan pemerintah masuk ke `holidays`.
3. Tambahkan kode negara ke `BundledPacks.countries` dan tulis tes yang membandingkan dengan sumber resmi.

Update pack tanpa rilis Play Store: isi `PACK_BASE_URL` di `app/build.gradle.kts`; app mengunduh `<base>/<kode>.json` dan memakai versi yang lebih baru.

## Belum ada (berikutnya)

- Rokuyō, kalender lunar China/Korea, Ibrani, Persia, Ethiopia, Panchang
- Jadwal sholat (modul keagamaan, opt-in)
- Pola rotasi kerja shift + hitung jam/lembur
- Pencari jam meeting lintas zona waktu, kalender bersama, AI time-blocking
- Gambar "Long weekend 2027" siap posting (sekarang baru teks)
- Server pack & backend laporan tanggal salah
