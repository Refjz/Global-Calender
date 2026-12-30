# Server kalender bareng

Server hanya menyimpan data terenkripsi. Nama kalender, nama anggota, dan isi acara dikunci di HP dengan kunci dari kode undangan, dan kode itu tidak pernah dikirim ke server. Yang masih terlihat di server: ID acak kalender, jumlah dan ukuran data, waktu kalender dibuat, dan alamat IP di log Supabase.

## Memasang (sekali saja)

Sudah dipasang di project Supabase **Kalender Global** (Singapore, paket gratis), dan alamatnya sudah ada di `gradle.properties`. Langkah ini hanya perlu diulang kalau pindah project.

1. Buat project di [supabase.com](https://supabase.com/dashboard). Pilih region yang dekat dengan pengguna, misalnya Singapore.
2. Buka **SQL Editor**, tempel seluruh isi [`migrations/20261226150000_shared_calendars.sql`](migrations/20261226150000_shared_calendars.sql), lalu klik **Run**.
3. Buka **Settings → API Keys** dan salin **publishable key** (`sb_publishable_…`). Jangan pernah memakai secret key di app.
4. Isi dua baris di `gradle.properties`, lalu build ulang app:
   ```properties
   sharedUrl=https://<project-ref>.supabase.co
   sharedKey=sb_publishable_...
   ```

Dua nilai ini memang ikut di dalam app dan aman di-commit. Selama kosong, menu "Kalender bareng" tidak muncul.

Paket gratis Supabase dibatasi 500 MB data dan 5 GB transfer, dan project dijeda kalau seminggu tidak dipakai ([harga](https://supabase.com/pricing)). Saat dijeda, acara tetap bisa dibuka di HP dan perubahan dikirim setelah project dinyalakan lagi.

## Cara kerja

- Satu kode undangan = satu rahasia 128 bit. Dari situ HP menurunkan ID kalender, token akses, dan kunci enkripsi AES-256-GCM.
- Empat fungsi `kg_create`, `kg_pull`, `kg_push`, dan `kg_delete` adalah satu-satunya pintu masuk. Tabelnya ada di skema `kalender` yang tidak dibuka ke API.
- Kalau dua orang mengubah acara yang sama, simpanan yang terakhir sampai di server yang dipakai.
- Hanya HP pembuat kalender yang bisa menghapusnya untuk semua anggota atau mengganti kodenya.
- Siapa pun yang punya kode bisa membaca dan mengubah acara. Untuk mengeluarkan seseorang, pembuat memakai "Ganti kode undangan", lalu anggota lain masuk lagi dengan kode baru.
- Batas: 5.000 item (termasuk yang sudah dihapus) dan 2 juta karakter per kalender, serta 300 kalender baru per jam untuk seluruh app.

Supabase Advisor akan memberi peringatan bahwa fungsi `SECURITY DEFINER` bisa dipanggil `anon`. Itu disengaja: tiap fungsi memeriksa tokennya sendiri.

## Tes

`POSTGREST=/path/ke/postgrest supabase/tests/run.sh` menjalankan sinkronisasi dua HP melawan Postgres dan PostgREST sungguhan. `./gradlew :core:test` biasa melewati tes itu.
