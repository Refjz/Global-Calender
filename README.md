# Kalender Global

Aplikasi kalender Android yang menyesuaikan diri dengan budaya negara penggunanya.
*"The calendar that knows where you're from."*

Status: **v0.5.1**. Culture Pack tersedia untuk 🇮🇩 Indonesia, 🇯🇵 Jepang, 🇺🇸 Amerika Serikat, 🇩🇪 Jerman, 🇸🇦 Arab Saudi, 🇲🇾 Malaysia, 🇵🇭 Filipina, 🇮🇳 India, 🇸🇬 Singapura, 🇻🇳 Vietnam, 🇹🇭 Thailand, plus mode umum.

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
| Malaysia | Libur federal + Tahun Baru & Deepavali 2026–2027 (libur khusus negeri bagian belum), modul Hijriah & Ramadan. |
| Filipina | Regular holidays + special non-working days 2026–2027 dari Proclamation No. 1006 & 1427. Idulfitri/Iduladha menyusul setelah diproklamasikan. Minggu mulai Minggu, jam 12. |
| India | 17 libur pemerintah pusat 2027 (DoP&T, daftar Delhi); 2026 hanya hari nasional tetap. |
| Cari jam meeting | Beberapa kota sekaligus, jam kerja 09–17 lokal, akhir pekan & tanggal merah tiap negara. Waktu terbaik bisa disimpan atau dibagikan. |
| Agenda & cari | Daftar 90 hari ke depan; cari acara/hari libur setahun ke belakang dan ke depan. |
| Gambar long weekend | Gambar 1080×1350 siap posting ke IG/WA dengan watermark app. |
| Input bahasa natural | Indonesia + Inggris: `rapat besok jam 3`, `lunch w/ Sarah next fri 1pm`, `workshop tomorrow 2-4pm`, `futsal tiap senin jam 8 malam`, `bayar kos tiap tanggal 5`, `standup tiap hari kerja jam 9`, `rapat besok jam 10 ingatkan 1 jam sebelumnya`, `cuti 24-26 des`. |
| Sinkron Google Calendar | Dua arah lewat kalender bawaan Android (CalendarContract), tanpa login di app. Opsional. |
| Offline & privasi | Tanpa akun, tanpa GPS. Acara lokal tersimpan di HP. |
| Kalender shift | 6 pola siap pakai (pabrik 3 shift, perawat, 4-on-4-off, Panama 2-2-3, satpam, kantor) atau pola sendiri. Shift lewat tengah malam, tukar shift per tanggal, badge shift di kalender & widget. |
| Hitung jam kerja | Per bulan: jam kerja, lembur di atas batas mingguan (default 40 jam), jam malam 22–06, jam kerja di tanggal merah. |
| Acara berulang | Harian, mingguan (pilih hari), bulanan (tgl 31 jatuh ke akhir bulan), tahunan, tahunan Hijriah. Hapus satu tanggal saja dari seri. Pola "Senin ke-2", "Jumat terakhir", dan "hari kerja terakhir" dari file .ics juga dipahami. Ke Google Calendar dikirim sebagai RRULE. |
| Acara beberapa hari | Tanggal selesai bisa diisi di editor; acara tampil di tiap harinya. |
| Pengingat | Notifikasi untuk acara di HP, tetap jalan setelah restart. Acara di Google Calendar memakai pengingat Google. |
| Iklan | AdMob: banner di bawah kalender; interstisial saat keluar dari layar Pengaturan/Shift/Long weekend dan tiap 5 kali ganti bulan, maksimal sekali per menit. Persetujuan GDPR lewat UMP. Build debug memakai unit iklan uji Google. |
| Widget | Tanggal hari ini di semua kalender aktif, libur berikutnya, 4 acara terdekat. Warna Material You di Android 12+. |
| Backup & pindah HP | Pengaturan → Backup: file JSON berisi semua acara + pengaturan (negara, shift, gajian) lewat pemilih file sistem (Drive, Download, dll.), lalu Pulihkan di HP baru. Juga ekspor/impor `.ics` dari/ke Google Calendar, Outlook, iPhone. |
| Backup otomatis | Pengaturan → Backup otomatis: pilih Google Drive sebagai lokasi file sekali lewat pemilih file sistem, lalu file ditulis ulang ±5 menit setelah perubahan terakhir. Tanpa login Google di app; app hanya punya izin ke satu file itu. Kalau file tidak bisa ditulis lagi, muncul chip peringatan di layar utama. |
| Update data libur online | Pack terbaru diambil dari `core/src/main/resources/packs/` di branch `main` (maks. tiap 12 jam, atau tombol "Cek update"). Lihat bagian *Update data libur* di bawah. |
| Hapus iklan | Pembelian sekali lewat Google Play Billing (produk `remove_ads`), dicek ulang tiap app dibuka; refund = iklan muncul lagi. Tombol "Pulihkan pembelian". |
| Ulang tahun | Opsional: ulang tahun dari kontak HP tampil di kalender, agenda & widget (dengan umur kalau tahunnya ada), pengingat H-1 jam 09.00. Izin kontak hanya diminta saat fitur dinyalakan. |
| Countdown acara | Tiap acara di HP bisa dipasang "Hitung mundur": chip "⏳ Nikahan · 12 hari lagi" di layar utama (maks. 3). |
| Widget long weekend | Widget kedua: "12 hari lagi" ke long weekend berikutnya, plus tips hari kejepit ("cuti 1 hari → libur 4 hari"). Ketuk untuk membuka daftar long weekend. |
| Mode Ramadan | Modul keagamaan (tidak aktif otomatis) di pack ID, SA, MY: chip "Ramadan hari ke-12 · Imsak 04:28 · Buka 18:22", jadwal imsakiyah sebulan penuh yang bisa dibagikan. 77 kota (semua ibu kota provinsi RI + kota diaspora), pilih manual tanpa GPS. Metode Kemenag (20°, ihtiyat 2 menit), JAKIM, Umm al-Qura, MWL. |
| Notifikasi sahur & buka | Di layar *Jadwal Ramadan*, mati sampai dinyalakan: sahur 30/45/60/90 menit sebelum imsak, buka tepat Maghrib. Notifikasi sholat Maghrib tidak dobel saat notifikasi buka aktif. |
| Perencana cuti | Menu ⋮ → *Perencana cuti*: isi sisa cuti, app mencari kombinasi libur terbanyak (beberapa kali libur) atau satu libur terpanjang, lalu bisa disimpan ke kalender. |
| Kalender setahun & cetak | Menu ⋮ → *Kalender setahun & cetak*: gambar 1080×1350 setahun penuh atau per bulan (tanggal merah merah, cuti bersama oranye) dan PDF A4 13 halaman siap cetak, semuanya dengan watermark app. |
| Jadwal sholat | Modul keagamaan opt-in (ID, MY, SA, SG): Subuh, Terbit, Dzuhur, Ashar (Syafi'i), Maghrib, Isya untuk kota pilihan, chip "🕌 Ashar 15:29 · 1 j 20 m lagi" di layar utama, dan notifikasi tiap waktu sholat. Isya Umm al-Qura = Maghrib + 90 menit (120 saat Ramadan). |
| Upah lembur & ekspor shift | Isi gaji per bulan di layar Shift: upah per jam (gaji/173), lembur 1,5× jam pertama lalu 2×, kerja di tanggal merah 2×/3×/4× (PP 35/2021). Rekap bulanan bisa diekspor ke PDF atau CSV (Excel/Sheets). |
| Kalender Imlek & shio | Modul `chinese_lunar` (ID, MY, SG): tanggal 农历 di kalender dan shio + elemen tahun (2027: Kambing Api). Tabel 1940–2100 dari ICU, dicek ulang dengan new moon algoritma Meeus per zona waktu (Imlek 2027 = 6 Feb). |
| Âm lịch & Rokuyō | Vietnam: kalender lunar UTC+7 + con giáp. Jepang: modul `rokuyo` (大安, 仏滅, 友引, …) dari kalender lunar lama UTC+9. |
| Premium | Pembelian `remove_ads` sekarang juga membuka 7 warna tema, mode hitam AMOLED, dan widget kalender bulan (hari ini dilingkari). |
| Rating Play Store | Kartu ulasan resmi Google Play setelah menyimpan acara, hanya untuk yang sudah membuka app di 5 hari berbeda selama ≥1 minggu; jeda 90 hari, maksimal 3 kali. |
| Laporkan tanggal salah | Tombol "Salah?" di tiap hari libur membuka laporan siap kirim. |

## Update data libur (tanpa update app)

App mengambil `https://raw.githubusercontent.com/refjz/global-calender/main/core/src/main/resources/packs/<negara>.json` dan memakai salinan itu kalau `version`-nya lebih tinggi dari yang terpasang. Jadi untuk membetulkan tanggal (misal Idulfitri digeser, SKB cuti bersama baru):

1. Edit JSON pack-nya, **naikkan `version`** (misal `2026.12.2` → `2027.1.1`; dibandingkan per angka).
2. Jalankan `./gradlew :core:test`, lalu merge ke `main`. Dalam ≤12 jam semua pengguna v0.4.0+ dapat data baru.
3. Kalau pack butuh fitur app yang baru (aturan libur baru, dll.), isi `minAppVersion` dengan `versionCode` app yang mendukungnya, supaya versi lama tetap memakai data lamanya.

Karena `main` langsung jadi sumber data live, jangan merge perubahan pack yang belum dicek.

## Persiapan rilis v0.4.0 di Play Console

- **Hapus iklan**: Monetize → Products → In-app products → buat produk `remove_ads` (sekali beli), isi harga, Activate. Tanpa ini tombol Beli menampilkan "belum tersedia".
- **Data safety**: tambahkan *Contacts* (dibaca di perangkat untuk ulang tahun, tidak dikumpulkan/dibagikan) dan *Purchase history* (lewat Google Play). Izin `READ_CONTACTS` hanya diminta saat fitur ulang tahun dinyalakan.

## Persiapan rilis v0.5.1 di Play Console

- **Exact alarm**: isi deklarasi *Exact alarms* di App content → pilih *Calendar*. App memakai `USE_EXACT_ALARM` supaya pengingat acara, waktu sholat, sahur, dan buka berbunyi tepat waktu; izin ini boleh dipakai aplikasi kalender yang menampilkan notifikasi acara.
- Kartu ulasan Google Play hanya muncul di app yang dipasang dari Play Store (termasuk internal testing), tidak di APK biasa.

## Struktur

```
core/   Kotlin murni (bisa dites tanpa Android SDK)
  calendars/  Hijriah, Jawa, era Jepang, tahun Buddha
  holidays/   aturan libur JP/US, pencari long weekend
  pack/       model Culture Pack + pack bawaan
  nlp/        parser input bahasa natural
  shift/      pola rotasi shift + hitung jam kerja
  meeting/    pencari jam meeting lintas zona waktu
  ics/        baca/tulis iCalendar (.ics) untuk backup & impor
  ramadan/    jadwal imsak/Subuh/Maghrib dari posisi matahari + daftar kota
  birthday/   format tanggal ulang tahun dari kontak
  recurrence/ aturan acara berulang (termasuk Hijriah)
  event/      acara beberapa hari
  payday/     tanggal gajian berikutnya
  rating/     kapan mengajak kasih rating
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
./gradlew :app:testDebugUnitTest     # alarm, backup, dan layar lewat Robolectric (gambar di app/build/screens)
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

- Kalender lunar Korea, Ibrani, Persia, Ethiopia, Panchang
- Link booking untuk meeting, kalender bersama, AI time-blocking
- Negara bagian AS, kalender lunar Korea, libur SG/VN/TH 2026 & 2028
- Server pack & backend laporan tanggal salah
