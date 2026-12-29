# Backend PeluangAI

API menyediakan autentikasi, aset bersama, profil, slot, kebutuhan, minat, usulan, persetujuan, konfirmasi, tugas, insiden dan asisten AI. Jalur operasional dan integrasi eksternal memerlukan pengujian serta konfigurasi sebelum digunakan. `allocation.py` adalah kalkulasi mandiri; konfirmasi menggunakan aturan transaksi pada `planning.py`.

Untuk hosting Vercel gunakan [panduan hosting API](../../README.md#hosting-di-vercel) dan database eksternal. Instalasi lokal di bawah hanya untuk pengembangan atau jaringan privat.

## Instalasi persisten lokal

Dari akar proyek di Linux, gunakan Bash, OpenSSL, `uv` atau Python 3.11+ dengan venv dan pip, serta Podman (atau ekspor `CONTAINER_ENGINE=docker`).

```sh
./peluang setup
./peluang start
```

- Periksa `http://127.0.0.1:3100/api/v1/ready`. Masuk melalui API dengan nama `admin` dan sandi awal dari berkas privat `apps/api/.local/initial-admin`. Segera ganti sandi melalui `POST /api/v1/auth/password`, masuk lagi, lalu hapus berkas sandi awal yang sudah tidak berlaku. Setup berikutnya tidak mengubah akun yang sudah ada.
- Gunakan `POST /api/v1/admin/users` untuk membuat satu akun per peserta. Sampaikan sandi awal lewat kanal aman. Minta peserta mengubahnya; semua sesi akun tersebut berakhir saat sandi diganti.
- `Ctrl+C` menghentikan API dan Nginx. PostgreSQL 16 tetap berjalan di `127.0.0.1:55441` dalam kontainer `peluang-android-postgres`, dengan volume permanen `peluang-android-pg16`. Untuk memperbarui, cadangkan dulu, hentikan API, lalu ulangi setup dan start. Migrasi tercatat dan dicek terhadap checksum.
- Jangan unggah `.local/`, `.env`, cadangan, atau kunci sertifikat. Simpan rahasia database di `.local/` secara aman bersama cadangan terpisah. Jangan mengubah nama direktori instalasi saat volume masih terikat. `./peluang backup` menyimpan arsip tanpa isi tabel sesi ke `.local/backups/` memakai klien PostgreSQL dalam kontainer. Pindahkan salinan terenkripsi ke media lain; uji pemulihan pada database terpisah.
- Untuk LAN, **gantikan** start lokal dengan `PRIVATE_IP=192.168.1.20 TLS_DIR=/etc/peluang/tls ./peluang private`. Gunakan IP dan sertifikat jaringan sendiri seperti panduan HTTPS di bawah. Jangan jalankan dua server pada port API yang sama.

## Prasyarat dan setup manual dengan database eksternal

Butuh Python 3.11+ dan PostgreSQL. Dari direktori `apps/api`, untuk pengembangan lokal tanpa proksi:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
export DATABASE_URL='postgresql://peluang@127.0.0.1:5432/peluang'
export PUBLIC_ORIGIN='http://127.0.0.1:8000'
psql "$DATABASE_URL" -X -1 -v ON_ERROR_STOP=1 \
  -f ../../db/001_auth_assets.sql -f ../../db/002_profiles.sql -f ../../db/003_requests.sql \
  -f ../../db/004_planning.sql -f ../../db/005_price_offers.sql \
  -f ../../db/006_rental_returns.sql -f ../../db/007_login_limits.sql \
  -f ../../db/008_recovery.sql -f ../../db/009_production.sql -f ../../db/010_trust.sql
.venv/bin/python provision_user.py --bootstrap
.venv/bin/uvicorn server:app --host 127.0.0.1 --port 8000
```

Ganti konfigurasi dengan milik sendiri melalui pengelola rahasia. Buat database dan role terpisah dengan hak minimum; migrasi sekali saja pada database kosong. Bootstrap meminta username dan password lewat terminal dan hanya berhasil jika tabel pengguna masih kosong. Untuk akun tambahan, operator tepercaya dapat menjalankan `.venv/bin/python provision_user.py`; tambahkan `--admin` hanya untuk administrator. Sandi 12–1024 karakter disimpan dengan Argon2. Belum ada pemulihan sandi mandiri jika lupa.

Untuk instalasi lama, cadangkan dan hentikan API. Jalankan hanya migrasi yang belum terpasang secara berurutan dalam satu transaksi per skema. Dari `007`, jalankan `008`–`010`. Jika demo sudah terpasang, ulangi migrasi yang diperlukan dengan `SET LOCAL search_path TO peluang_demo` dalam transaksi terpisah. Jangan ulangi bootstrap atau `demo.sql`. Perbarui hak role runtime pada masing-masing skema: `SELECT`, `INSERT`, `UPDATE` pada tabel aplikasi dan `USAGE` pada sequence termasuk yang baru, serta `DELETE` pada `sessions`, `login_limits`, `asset_access` dan `interests` untuk skema utama, hanya `sessions` dan `interests` untuk demo.

Migrasi `006` membatalkan usulan sewa `hari` yang masih aktif. Buat usulan baru dan minta persetujuan ulang. Pesanan lama tidak otomatis dianggap kembali: catat pengembalian aktual dan koreksi slot sewa lama berkapasitas lebih dari satu sebelum dipakai kembali.

## Menjalankan versi privat di Linux

1. Siapkan PostgreSQL persisten (contoh: PostgreSQL 16 dengan volume data permanen). Batasi PostgreSQL ke loopback atau jaringan database. Simpan sandi role di `~/.pgpass` dengan mode 0600. Gunakan `DATABASE_URL` tanpa sandi sesuai alamat server. Terapkan langkah instalasi, migrasi dan bootstrap di atas, **tanpa** menjalankan perintah uvicorn terakhir. Buat akun terpisah untuk pemesan dan setiap penyedia.
2. Pasang Bash, OpenSSL dan Podman, atau atur `CONTAINER_ENGINE=docker` di Linux. Siapkan direktori khusus berisi `fullchain.pem` dan `privkey.pem` yang hanya dapat dibaca operator. Sertifikat harus memuat IP privat server pada SAN dan rantainya dipercaya aplikasi Android.
3. Dari `apps/api`, sesuaikan alamat dan direktori, lalu jalankan:

```sh
export PRIVATE_IP=192.168.1.20 TLS_DIR=/etc/peluang/tls
bash private.sh
```

Gunakan `https://192.168.1.20:18443/api/v1/` dari jaringan yang diizinkan. Izinkan hanya port ini pada firewall untuk peserta. Nginx meneruskan `/api/v1/` ke API loopback 18081 dan menolak jalur lain dengan 404. Port harus kosong. Login dibatasi per IP (10/menit, burst 5; 429 saat penuh), termasuk bila pengguna berbagi NAT. API memeriksa origin eksak. `Ctrl+C` menghentikan Nginx dan API, bukan PostgreSQL. Jangan gunakan HTTP selain untuk pengembangan lokal.

Dari terminal lain, `curl --fail https://192.168.1.20:18443/api/v1/ready` harus memberi `{"ready":true}` dengan CA tepercaya. Respons 503 berarti periksa origin, koneksi PostgreSQL, migrasi dan akun admin. Probe tidak menguji penyedia AI. Uji masuk, persetujuan lintas akun dan keluar dari perangkat peserta sebelum membuka akses.

### Cadangan dan pemulihan

Gunakan `pg_dump` dan `pg_restore` dengan versi mayor yang sama dengan PostgreSQL sumber dan tujuan. Contoh: gunakan klien 16 untuk server 16; klien 18 dapat mengirim `SET transaction_timeout` yang tidak didukung server 16. Simpan cadangan di media terenkripsi dengan akses terbatas. Jangan masukkan sesi aktif. Tentukan `BACKUP_FILE` baru dan `RESTORE_URL` untuk **database kosong yang berbeda**, milik role pemulihan dengan izin membuat tabel. Jangan memulihkan ke database aplikasi yang sedang berjalan.

```sh
umask 077
pg_dump -Fc --no-owner --no-acl --exclude-table-data=public.sessions --exclude-table-data=public.login_limits -f "${BACKUP_FILE:?}" "${DATABASE_URL:?}"
pg_restore --single-transaction --no-owner --no-acl -d "${RESTORE_URL:?}" "$BACKUP_FILE"
psql "$RESTORE_URL" -X -c 'SELECT status, count(*) FROM orders GROUP BY status; SELECT count(*) FROM sessions;'
```

Bandingkan pesanan, tugas dan kuota dengan sumber saat cadangan dibuat; sesi harus kosong. Ulangi uji pemulihan secara berkala, sesuai jadwal cadangan dan retensi operator.

## Kontrak dan keamanan

Semua jalur diawali `/api/v1`. `POST /auth/login` menerima JSON `{username,password}`; `GET /auth/me` mengembalikan `{username,is_admin}`; `POST /auth/logout` membatalkan sesi. `GET /assets` memerlukan sesi dan mengembalikan array `{id,name,unit}`; `POST /assets` menerima `{name,unit}`, hanya administrator, dan menolak duplikat dengan 409. Identitas dan hak admin selalu diperiksa server. Nama aset dan satuan harus berisi teks, maksimal 120 dan 40 karakter setelah spasi tepi dibuang.

Setiap mutasi wajib membawa `Origin` yang sama persis dengan `PUBLIC_ORIGIN` dan `X-Requested-With: XMLHttpRequest`. Tidak ada CORS lintas origin. Cookie sesi HttpOnly, SameSite=Strict, Secure pada HTTPS; token acak hanya disimpan sebagai hash di database. Sesi habis setelah delapan jam, logout mencabut sesi tersebut. `POST /admin/users` menerima `{username,password}` dari admin dan hanya membuat anggota nonadmin. `POST /auth/password` menerima `{current_password,new_password}` dan mencabut semua sesi pengguna. Operator bertanggung jawab atas retensi, pemantauan dan pembersihan sesi kedaluwarsa.

Peserta dapat melihat status persetujuan penyelesaian melalui `GET /api/v1/tasks/{task_id}/incidents`: setiap insiden memiliki boolean `requester_approved` dan `provider_approved`. Persetujuan tetap diberikan oleh masing-masing peserta; hanya pemesan yang dapat menyelesaikan insiden setelah keduanya setuju.

- `GET /overview` menampilkan tindakan dan dampak per akun. `GET /requests/{id}/strategies` tidak membuat versi; `POST /requests/{id}/proposals?strategy=cheapest|fewest|reserve` menghitung ulang saat membuat versi.
- `GET /tasks/{id}/recovery` menyimulasikan kegagalan. `GET /incidents/{id}/recovery` meninjau biaya dan kandidat. `POST /agent/recovery` menerima salah satu `task_id` atau `incident_id`; hanya angka agregat dan penanda kondisi dikirim ke Hermes atau 9Router, tanpa identitas dan teks bebas. Jika AI gagal, simulasi manual tetap tersedia. `POST /incidents/{id}/recovery` menerbitkan kebutuhan pengganti satu kali, bukan reservasi. `waive_cost` wajib sama saat persetujuan insiden; bawaan `false`.
- `POST /tasks/{id}/progress` mencatat tahap berurutan. Bila ada `quality_standard`, keputusan penerimaan atau revisi wajib menyertakan `inspection` dengan `submitted_at` yang sesuai. `POST /tasks/{id}/review` hanya setelah diterima. `PUT /businesses/me` mengubah profil dan membatalkan verifikasi. Verifikasi melalui `PUT /admin/businesses/{id}/verification` memerlukan admin independen dan versi terkini.

Keputusan usulan melalui `POST /api/v1/proposals/{id}/decision` memerlukan `approved` berupa boolean JSON `true` atau `false`; nilai lain ditolak dengan 422 dan tidak mencatat keputusan.

`GET /assets` hanya menampilkan aset yang diberikan kepada akun, kecuali administrator. `GET /proposals` memberi `is_owner` dan `can_confirm` saat dibaca; konfirmasi selalu memvalidasi ulang. `GET /orders` menyertakan versi, spesifikasi, wilayah, jadwal dan satuan saat konfirmasi. Penyedia hanya melihat tugasnya. Setiap tugas menunjukkan jumlah semula, kuota yang dilepas dan apakah ada insiden aktif.

API membatasi login hingga 10 percobaan per sumber IP selama 60 detik termasuk login berhasil. Saat menerima 429, tunggu sesuai `Retry-After` (detik). Penghitung PostgreSQL menyimpan hash sumber; pengguna di balik NAT dapat berbagi batas. Di Vercel, IP berasal dari [header platform](https://vercel.com/docs/headers/request-headers#x-vercel-forwarded-for). Kegagalan koneksi database memberi 503; muat ulang status sebelum mengulangi operasi yang mengubah data.

Untuk jasa, satuan `sesi` membutuhkan slot yang mencakup seluruh interval. Untuk sewa, gunakan satuan `hari`, maksimal 24 jam, satu aset fisik per unit kapasitas. Selama aset belum dikembalikan, slot lain pada aset itu tidak dapat digunakan. Penyedia terkait memanggil `POST /tasks/{task_id}/return` tanpa isi setelah menerima pengembalian. Baca `tasks[].returned_at` pada pesanan; penerimaan pekerjaan bukan bukti pengembalian.

Selesaikan insiden sebelum mencatat pengembalian. Pengembalian sebelum waktu mulai ditolak kecuali tugas sudah dibatalkan. Mengulang panggilan tidak mengubah waktu pengembalian. Jika menyatakan minat pada slot yang kini penuh atau tertahan, tangani 409 dengan memuat ulang peluang; 403 berarti tidak berhak atau tidak cocok.

## Pengujian

Siapkan database PostgreSQL **uji terisolasi**, set `TEST_DATABASE_URL`, lalu jalankan `.venv/bin/python -m pytest -q`. Jangan gunakan database aplikasi. `test_android_flow.py` memakai enam sesi melalui FastAPI dan PostgreSQL asli; hanya respons model eksternal yang disimulasikan. Uji lokal tidak membuktikan TLS, reverse proxy, akses ke VPS atau kesiapan deployment.

## Asisten AI

Pada Vercel atau `apps/api/.env`, pilih `PELUANG_ASSISTANT=hermes`. Gunakan `HERMES_ORIGIN` berupa origin HTTPS penghubung tanpa path, `HERMES_API_KEY` berupa token penghubung dan `HERMES_MODEL=upstage/solar-mini-4-5:free`. Variabel proses mengalahkan berkas. Deploy ulang setelah mengubah konfigurasi Vercel.

Di VPS, pastikan `hermes proxy status` menunjukkan Nous Portal siap. Jalankan `hermes-proxy.service` dengan `hermes proxy start --provider nous --host 127.0.0.1 --port 8645`. Token proxy `/root/.hermes/proxy_token` tetap di VPS. Jangan meneruskan port ini ke internet. Jika token proxy dirotasi, jalankan ulang layanan penghubung.

Pasang Node.js 22 di `/usr/local/bin/node`, `apps/hermes/gateway.mjs` di `/opt/peluang-ai/` dan `apps/hermes/peluang-ai.service` di `/etc/systemd/system/`. Simpan **token penghubung terpisah** berupa 32 byte acak dalam format heksadesimal di `/etc/peluang-ai.token` (root, 0600). Jalankan `systemctl daemon-reload` lalu `systemctl enable --now hermes-proxy peluang-ai`. Teruskan HTTPS hanya ke `127.0.0.1:18473`. Penghubung hanya menerima `POST /v1/chat/completions` terautentikasi untuk Solar Mini 4.5 Free tanpa akses alat. Jangan kirim kunci ke Android. `ready` tidak memeriksa kuota model.

Alternatif: pilih `PELUANG_ASSISTANT=9router`, isi `NINEROUTER_API_KEY` dengan token 9Router dan gunakan `NINEROUTER_MODEL=cbai/deepseek-v4.1-flash`.

Untuk 9Router di server lain, isi `NINEROUTER_ORIGIN` dengan origin HTTPS tepercaya tanpa path atau garis miring akhir. Token dikirim ke `/v1/chat/completions` pada origin tersebut. Jangan buka panel admin 9Router ke internet.

**Pratinjau kebutuhan**: `POST /api/v1/agent/extract` menerima `{"message":"Butuh 300 kotak makanan halal di Bandung. Anggaran Rp3 juta. Boleh dibagi."}` (1–1.000 karakter). Pesan dikirim ke model; jangan cantumkan kontak atau rahasia. Tampilkan `draft`, `missing` dan `questions` untuk diperiksa. Informasi yang meragukan tetap `null`. Gunakan tanggal lengkap dan jam WIB, misalnya `12 Januari 2030 pukul 08.00–10.00 WIB`; waktu dikembalikan dalam UTC. Hanya kirim isi `draft` yang sudah diperiksa ke `POST /requests`. `refused` berarti masukan ditolak, `unavailable` berarti proses gagal dan dapat dicoba ulang. Tidak ada penyimpanan atau publikasi otomatis.

**Tanya asisten**: `POST /api/v1/agent/chat` menerima `message` (1–1.000 karakter) dan `context` opsional dari balasan `ok` terakhir. Pesan dan hingga empat pasang tanya jawab diteruskan ke model melalui Hermes atau 9Router. Jangan sertakan data pribadi. Server memeriksa topik dan jawaban tanpa mengakses pesanan. `refused` dan `unavailable` tidak mengganti konteks. Riwayat tidak disimpan dalam basis data aplikasi. Konteks terikat pada sesi. Untuk banyak proses, atur `PELUANG_CONTEXT_KEY` yang sama di lingkungan proses, bukan di APK. Tanpa kunci ini konteks berakhir saat proses berganti. Rotasi kunci mengharuskan percakapan baru.

Untuk analisis kebutuhan yang sudah disimpan, kirim `POST /agent/turn` dengan `request_id`. Server memeriksa pemilik. Untuk pencarian pada permintaan terbit, 9Router memakai pemanggilan fungsi bawaan. Penghubung Hermes hanya menerima teks: model menerima `splittable` dan harus meminta pencarian lewat JSON `{"tool":"search_candidates","alternative":false}`. `alternative` harus boolean dan hanya mengubah urutan tampilan. Server menentukan pemilik dan permintaan dari sesi dan data tersimpan. Perintah lain atau parameter tambahan ditolak sebelum pencarian. Model menerima jumlah kandidat dan nama kolom yang belum diisi, bukan identitas atau tarif. Jika penilaian model bertentangan dengan hasil pencarian, respons `unavailable` tidak menampilkan kandidat.

`operation_id` menghubungkan hasil dengan log, `steps` mencatat panggilan nyata dan `action` menunjukkan tindak lanjut. Server menghitung kapasitas, biaya dan selisih dari penawaran tersimpan. Analisis tidak membuat usulan atau reservasi.

Jika ada harga khusus aktif, analisis membandingkan versi itu, bukan menghitung ulang dari profil. Model menerima total awal dan baru, anggaran, kekurangan jumlah dan status kelayakan konfirmasi, tanpa identitas atau catatan. AI menentukan hal yang perlu ditinjau lebih dulu; server menampilkan angka dari versi tersimpan. Penawaran dan persetujuan tetap berfungsi tanpa AI.

Jika AI gagal, perbaiki koneksi atau kunci lalu pilih **Coba lagi**. Tidak ada simulasi atau perpindahan penyedia otomatis. Integrasi lain hanya aktif bila dipilih secara eksplisit: `tokenhub` memakai `TOKENHUB_API_KEY`, `TOKENHUB_REGION`, `TOKENHUB_MODEL`; `gemini` memakai `GOOGLE_API_KEY` dan `GEMINI_MODEL`.
