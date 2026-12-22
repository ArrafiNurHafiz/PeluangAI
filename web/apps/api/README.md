# Backend PeluangAI

Versi dokumentasi 1.0 · 2026-12-18 · [Indeks](../../docs/README.md) · [API](../../docs/api.md) · [Skema dan transaksi](../../docs/data.md)

## Pilih cara menjalankan

| Tujuan | Mulai dari | Alamat browser dan batas |
|---|---|---|
| Satu komputer, data persisten | Akar proyek: `./peluang setup` sekali, lalu `./peluang start` | `http://127.0.0.1:3100` saja. Jangan mengganti IP dengan `localhost`. |
| Peserta dalam LAN | Akar proyek: setup yang sama, lalu `./peluang private` dengan `PRIVATE_IP` dan `TLS_DIR` | `https://IP-privat:18443`. Sertifikat dan firewall dikelola operator. |
| Pengembangan dengan database sendiri | [Setup manual](#prasyarat-dan-setup-manual-dengan-database-eksternal), lalu [web pengembangan](../web/README.md) | `http://localhost:3000` melalui proksi Next.js. API pada `127.0.0.1:8000`. |
| Pengujian otomatis | [Matriks dan prasyarat uji](../../docs/test_matrix.md) | Database terpisah, bukan volume instalasi. Hentikan gerbang lokal/privat sebelum E2E. |


API menyediakan autentikasi, aset bersama, profil, slot, kebutuhan, minat, usulan, persetujuan, konfirmasi, tugas, insiden dan asisten AI. Jalur operasional dan integrasi eksternal memerlukan pengujian serta konfigurasi sebelum digunakan. `allocation.py` adalah kalkulasi mandiri; konfirmasi menggunakan aturan transaksi pada `planning.py`.

## Instalasi persisten yang direkomendasikan

Dari akar proyek di Linux, gunakan Bash, OpenSSL, Node 22+ dengan npm, `uv` atau Python 3.11+ dengan venv dan pip, serta Podman (atau ekspor `CONTAINER_ENGINE=docker`). Tidak memerlukan kunci Gemini.

```sh
./peluang setup
./peluang start
```

- Buka `http://127.0.0.1:3100/#akun` pada komputer ini. Gunakan nama `admin`; buka berkas privat `apps/api/.local/initial-admin` untuk sandi awal acak. Segera pilih **Ubah kata sandi**, masuk lagi, lalu hapus berkas sandi awal yang sudah tidak berlaku. Setup berikutnya tidak mengubah akun yang sudah ada.
- Di **Akun → Tambah anggota**, buat satu akun per peserta. Sampaikan sandi awal lewat kanal aman. Minta peserta mengubahnya; semua sesi akun tersebut berakhir saat sandi diganti. Ikuti [alur pemesanan](../web/README.md#alur-penggunaan).
- `Ctrl+C` menghentikan aplikasi. Jalankan `./peluang start` lagi setelah restart. PostgreSQL 16 berjalan di `127.0.0.1:55440` dalam kontainer `peluang-postgres`, dengan volume permanen `peluang-pg16`. Untuk memperbarui, cadangkan dulu, hentikan aplikasi, lalu ulangi setup dan start. Migrasi tercatat dan dicek terhadap checksum.
- Jangan unggah `.local/`, `.env`, cadangan, atau kunci sertifikat. Simpan rahasia database di `.local/` secara aman bersama cadangan terpisah. Jangan mengubah nama direktori instalasi saat volume masih terikat. `./peluang backup` menyimpan arsip tanpa isi tabel sesi ke `.local/backups/` memakai klien PostgreSQL dalam kontainer. Pindahkan salinan terenkripsi ke media lain; uji pemulihan pada database terpisah.
- Untuk LAN, **gantikan** start lokal dengan `PRIVATE_IP=192.168.1.20 TLS_DIR=/etc/peluang/tls ./peluang private`. Gunakan IP dan sertifikat jaringan sendiri seperti panduan HTTPS di bawah. Mode lokal, privat dan uji E2E menggunakan port hulu yang sama, jadi jangan jalankan bersamaan.

### Siklus instalasi dan pembaruan

[Peluncur](../../peluang) dijalankan dari akar proyek. Gunakan akun OS, mesin kontainer, dan lokasi instalasi yang sama setiap kali. Dengan Docker, `export CONTAINER_ENGINE=docker` berlaku untuk semua perintah di terminal tersebut. Tanpa argumen, `./peluang` berarti `start`, **bukan** `setup`.

| Perintah | Efek dan batas |
|---|---|
| `setup` | Menyiapkan `.local/` privat, membuat sandi DB bila volume belum ada, menyalin [.env.example](.env.example) bila perlu, memasang [dependensi Python](requirements.txt), menyiapkan dependensi web dan menjalankan build. Menyalakan PostgreSQL dan menjalankan [installer](install_db.py). Tidak menyalakan web. |
| `start` / `private` | Memastikan database tersedia, lalu menjalankan [gerbang](private.sh), API dan web hasil build. Tidak memasang dependensi atau menjalankan migrasi. |
| `backup` | Dapat menyalakan database yang berhenti. Menghasilkan arsip `pg_dump` format kustom tanpa data sesi. Tidak mencadangkan rahasia, role global, sertifikat, kode atau berkas konfigurasi. |

Peluncur menetapkan `DATABASE_URL` untuk `peluang_app` dan gerbang menetapkan `PUBLIC_ORIGIN`. Jangan mencoba mengalihkan instalasi terkelola ke database lain lewat `.env`: berkas itu dibaca oleh asisten, bukan oleh koneksi PostgreSQL. `installer.migrations` menyimpan nama berkas dan SHA-256. Migrasi manual dengan `psql` tidak mencatat riwayat ini; jangan mencampur kedua cara pada skema yang sama.

Untuk memperbarui instalasi terkelola:

1. Jadwalkan jeda penulisan. Hentikan aplikasi dengan `Ctrl+C`, lalu jalankan `./peluang backup` dari instalasi lama. Simpan arsip dan versi lama kode di tempat aman. Pastikan salinan dapat dipulihkan.
2. Pasang sumber baru **di lokasi yang sama**, pertahankan `.local/`, `.env` dan volume. Jangan mengubah migrasi bernomor yang sudah diterapkan.
3. Jalankan `./peluang setup` dan periksa keberhasilan build serta migrasi. Jalankan kembali mode yang sesuai. Jika proses gagal, baca pesan pertama; jangan hapus volume atau mengubah checksum agar setup lewat.
4. Uji `GET /api/v1/ready`, masuk dengan akun sendiri, lihat pesanan yang sudah ada, dan uji AI secara terpisah. Bila skema sudah berubah, jangan menjalankan kode lama sebelum kompatibilitas dipastikan. Tidak ada perintah pembatalan migrasi otomatis.

## Prasyarat dan setup manual dengan database eksternal

Butuh Python 3.11+, PostgreSQL dan reverse proxy yang melayani web dan API pada **origin yang sama**. Dari direktori `apps/api`, untuk pengembangan lokal:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
export DATABASE_URL='postgresql://peluang@127.0.0.1:5432/peluang'
export PUBLIC_ORIGIN='http://localhost:3000'
psql "$DATABASE_URL" -X -1 -v ON_ERROR_STOP=1 -f ../../db/001_auth_assets.sql -f ../../db/002_profiles.sql -f ../../db/003_requests.sql -f ../../db/004_planning.sql -f ../../db/005_price_offers.sql
.venv/bin/python provision_user.py --bootstrap
.venv/bin/uvicorn server:app --host 127.0.0.1 --port 8000
```

Ganti konfigurasi dengan milik sendiri melalui pengelola rahasia. Buat database dan role terpisah dengan hak minimum; migrasi sekali saja pada database kosong. Bootstrap meminta username dan password lewat terminal dan hanya berhasil jika tabel pengguna masih kosong. Untuk akun tambahan, operator tepercaya dapat menjalankan `.venv/bin/python provision_user.py`; tambahkan `--admin` hanya untuk administrator. Sandi 12–1024 karakter disimpan dengan Argon2. Belum ada pemulihan sandi mandiri jika lupa.

## Menjalankan versi privat di Linux

1. Siapkan PostgreSQL persisten (contoh: PostgreSQL 16 dengan volume data permanen). Batasi PostgreSQL ke loopback atau jaringan database. Simpan sandi role di `~/.pgpass` dengan mode 0600. Gunakan `DATABASE_URL` tanpa sandi sesuai alamat server. Terapkan langkah instalasi, migrasi dan bootstrap di atas, **tanpa** menjalankan perintah uvicorn terakhir. Buat akun terpisah untuk pemesan dan setiap penyedia.
2. Jalankan `(cd ../web && npm ci && npm run build)` dengan Node 22+ tanpa `BACKEND_ORIGIN`. Pasang Bash, OpenSSL dan Podman, atau atur `CONTAINER_ENGINE=docker` di Linux. Siapkan direktori khusus berisi `fullchain.pem` dan `privkey.pem` yang hanya dapat dibaca operator. Sertifikat harus memuat IP privat server pada SAN dan rantainya dipercaya semua klien.
3. Dari `apps/api`, sesuaikan alamat dan direktori, lalu jalankan:

```sh
export PRIVATE_IP=192.168.1.20 TLS_DIR=/etc/peluang/tls
bash private.sh
```

Buka `https://192.168.1.20:18443` dari jaringan yang diizinkan. Izinkan hanya port ini pada firewall untuk peserta. Nginx meneruskan `/api/v1/` ke API loopback 18081 dan halaman lain ke Next.js loopback 13001. Port harus kosong. Login dibatasi per IP (10/menit, burst 5; 429 saat penuh), termasuk bila pengguna berbagi NAT. API memeriksa origin eksak. `Ctrl+C` menghentikan ketiga proses, bukan PostgreSQL. Jangan gunakan HTTP selain untuk pengembangan lokal.

Dari terminal lain, `curl --fail https://192.168.1.20:18443/api/v1/ready` harus memberi `{"ready":true}` dengan CA tepercaya. Jika CA internal belum ada di penyimpanan sistem, tambahkan `--cacert` dengan berkas CA tepercaya. Jangan mengabaikan kesalahan sertifikat. Probe ini memeriksa format origin, koneksi, administrator, keberadaan tabel dan dua kolom migrasi 005. Probe tidak menguji inferensi AI, hak tulis, keberhasilan transaksi atau pemulihan cadangan. Uji masuk, persetujuan lintas akun dan keluar dari perangkat peserta sebelum membuka akses.

[Gerbang](private.conf.template) menggunakan jaringan host. IP yang diterima skrip adalah IPv4 loopback, `10.0.0.0/8`, `172.16.0.0/12` atau `192.168.0.0/16`; nilai bawaan `127.0.0.1` tidak membuka akses LAN. Hanya port gerbang yang perlu dijangkau klien. Batas badan permintaan Nginx 128 KiB. `Host` harus sama persis dengan IP dan port. Nginx menonaktifkan log akses, memberi `Cache-Control: no-store` dan menolak penyematan halaman dalam bingkai. Jangan mengandalkan log akses untuk audit keputusan bisnis.

### Cadangan dan pemulihan

Gunakan `pg_dump` dan `pg_restore` dengan versi mayor yang sama dengan PostgreSQL sumber dan tujuan. Contoh: gunakan klien 16 untuk server 16; klien 18 dapat mengirim `SET transaction_timeout` yang tidak didukung server 16. Simpan cadangan di media terenkripsi dengan akses terbatas. Jangan masukkan sesi aktif. Tentukan `BACKUP_FILE` baru dan `RESTORE_URL` untuk **database kosong yang berbeda**, milik role pemulihan dengan izin membuat tabel. Jangan memulihkan ke database aplikasi yang sedang berjalan.

```sh
umask 077
pg_dump -Fc --no-owner --no-acl --exclude-table-data=public.sessions -f "${BACKUP_FILE:?}" "${DATABASE_URL:?}"
pg_restore --single-transaction --no-owner --no-acl -d "${RESTORE_URL:?}" "$BACKUP_FILE"
psql "$RESTORE_URL" -X -c 'SELECT status, count(*) FROM orders GROUP BY status; SELECT count(*) FROM sessions;'
```

Untuk arsip dari `./peluang backup`, gunakan jalur hasilnya sebagai `BACKUP_FILE` dan mulai dari `pg_restore`, bukan `pg_dump`. Arsip menyertakan hash sandi dan data transaksi, jadi tetap sensitif walaupun tanpa sesi. Role, izin, koneksi dan konfigurasi aplikasi harus disiapkan terpisah sebelum database pemulihan dipakai oleh aplikasi.

Bandingkan pesanan dan tugas dengan catatan sumber saat cadangan dibuat. Di **database pemulihan**, jumlah sesi harus nol dan hasil `SELECT status, count(*) FROM tasks GROUP BY status ORDER BY status;` harus cocok dengan sumber. Jalankan juga [kueri rekonsiliasi kuota](../../docs/data.md#batas-integritas); hasil yang diharapkan kosong.

Selisih kuota harus diselidiki sebelum pemulihan dinyatakan layak. Jangan mengoreksi penghitung langsung pada database aktif. Catat waktu arsip, versi PostgreSQL, hasil dan durasi latihan tanpa menyertakan data akun. Jadwal pencadangan dan retensi menjadi tanggung jawab operator.

## Kontrak dan keamanan

Semua jalur diawali `/api/v1`. `POST /auth/login` menerima JSON `{username,password}`; `GET /auth/me` mengembalikan `{username,is_admin}`; `POST /auth/logout` membatalkan sesi. `GET /assets` memerlukan sesi dan mengembalikan array `{id,name,unit}`; `POST /assets` menerima `{name,unit}`, hanya administrator, dan menolak duplikat dengan 409. Identitas dan hak admin selalu diperiksa server. Nama aset dan satuan harus berisi teks, maksimal 120 dan 40 karakter setelah spasi tepi dibuang.

Setiap mutasi wajib membawa `Origin` yang sama persis dengan `PUBLIC_ORIGIN` dan `X-Requested-With: XMLHttpRequest`. Tidak ada CORS lintas origin. Cookie sesi HttpOnly, SameSite=Strict, Secure pada HTTPS; token acak hanya disimpan sebagai hash di database. Sesi habis setelah delapan jam, logout mencabut sesi tersebut. `POST /admin/users` menerima `{username,password}` dari admin dan hanya membuat anggota nonadmin. `POST /auth/password` menerima `{current_password,new_password}` dan mencabut semua sesi pengguna. Operator bertanggung jawab atas retensi, pemantauan dan pembersihan sesi kedaluwarsa.

Peserta dapat melihat status persetujuan penyelesaian melalui `GET /api/v1/tasks/{task_id}/incidents`: setiap insiden memiliki boolean `requester_approved` dan `provider_approved`. Persetujuan tetap diberikan oleh masing-masing peserta; hanya pemesan yang dapat menyelesaikan insiden setelah keduanya setuju.

Keputusan usulan melalui `POST /api/v1/proposals/{id}/decision` memerlukan `approved` berupa boolean JSON `true` atau `false`; nilai lain ditolak dengan 422 dan tidak mencatat keputusan.

`GET /assets` hanya menampilkan aset yang diberikan kepada akun, kecuali administrator. `GET /proposals` memberi `is_owner` dan `can_confirm` saat dibaca; konfirmasi selalu memvalidasi ulang. `GET /orders` menyertakan versi, spesifikasi, wilayah, jadwal dan satuan saat konfirmasi. Penyedia hanya melihat tugasnya. Setiap tugas menunjukkan jumlah semula, kuota yang dilepas dan apakah ada insiden aktif.

## Pengujian

Siapkan database PostgreSQL **uji terisolasi**, set `TEST_DATABASE_URL`, lalu jalankan `.venv/bin/python -m pytest -q` dari `apps/api`. Jangan gunakan database aplikasi. Uji API saja tidak memeriksa TLS atau pembatasan login di Nginx. Lihat [matriks pengujian](../../docs/test_matrix.md) untuk cakupan E2E dan pemeriksaan manual.

## Asisten AI

Jalankan 9Router di `127.0.0.1:20128`. Pada `apps/api/.env`, pilih `PELUANG_ASSISTANT=9router`, isi `NINEROUTER_API_KEY` dengan token 9Router dan gunakan `NINEROUTER_MODEL=cbai/deepseek-v4.1-flash`. Variabel proses mengalahkan nilai di berkas. Berkas dibaca per permintaan; jangan gunakan `NEXT_PUBLIC_`.

**Tanya asisten**: `POST /api/v1/agent/chat` menerima `message` (1–1.000 karakter) dan `context` opsional dari balasan `ok` terakhir. Pesan dan hingga empat pasang tanya jawab diteruskan ke DeepSeek melalui 9Router. Jangan sertakan data pribadi. Server memeriksa topik dan jawaban tanpa mengakses pesanan. `refused` dan `unavailable` tidak mengganti konteks. Riwayat tidak disimpan dalam basis data. Konteks terikat pada sesi dan proses API tunggal; setelah restart, mulai percakapan baru. Mode ini hanya aktif dengan 9Router.

Pilih **Asisten AI → Periksa kebutuhan → Analisis kebutuhan** setelah menyimpan draf. Server memeriksa kepemilikan dan mencari kandidat yang benar-benar berminat. 9Router menerima nama kolom yang belum lengkap dan jumlah kandidat melalui Chat Completions. Server memvalidasi JSON model, memakai prioritas pertanyaannya dan menghitung kapasitas, biaya serta selisih dari penawaran tersimpan.

Jika ada harga khusus aktif, analisis membandingkan versi itu, bukan menghitung ulang dari profil. 9Router menerima total awal dan baru, anggaran, kekurangan jumlah dan status kelayakan konfirmasi, tanpa identitas atau catatan. AI menentukan hal yang perlu ditinjau lebih dulu; server menampilkan angka dari versi tersimpan. Penawaran dan persetujuan tetap berfungsi tanpa AI.

Jika AI gagal, perbaiki koneksi atau kunci lalu pilih **Coba lagi**. Tidak ada simulasi atau perpindahan penyedia otomatis. Nilai proses, termasuk string kosong, mengalahkan `.env`. Perubahan lingkungan proses memerlukan peluncuran ulang. [Kode pemilihan model](agent_api.py) membedakan nilai **tidak disetel** dari nilai contoh yang disalin oleh `setup`:

| `PELUANG_ASSISTANT` | Pengaturan di server | Dukungan |
|---|---|---|
| `9router` (bawaan) | `NINEROUTER_API_KEY`, `NINEROUTER_MODEL` (bawaan `cbai/deepseek-v4.1-flash`) | Obrolan, analisis kebutuhan dan perbandingan harga. Router harus berjalan pada loopback server API. |
| `tokenhub` | `TOKENHUB_API_KEY`, `TOKENHUB_REGION`, `TOKENHUB_MODEL`. Contoh berkas: `guangzhou` dan `hy4`. Jika variabel sama sekali tidak ada: `singapore` dan `step-5`. Cocokkan kunci dengan wilayah. | Analisis biasa saja melalui Chat Completions. |
| `gemini` | `GOOGLE_API_KEY`, `GEMINI_MODEL` (bawaan `gemini-2.5-flash`) | Analisis biasa saja melalui Google ADK. |

**Pemeriksaan fungsi:** masuk sebagai pemesan. Coba pertanyaan penggunaan tanpa data pribadi, lalu analisis draf milik sendiri yang belum lengkap. Untuk perbandingan, gunakan usulan aktif dengan tawaran yang benar-benar dikirim penyedia. Tinjau `status` di respons, bukan hanya HTTP 200. [Batas data dan penanganan kegagalan](../../docs/arsitektur/arsitektur.md#kontrak-alat-agen).

## Diagnosis berdasarkan gejala

| Gejala | Periksa dahulu | Tindakan aman |
|---|---|---|
| Sandi DB hilang, volume milik instalasi lain atau nama kontainer sudah dipakai | Mesin kontainer, akun OS, jalur absolut instalasi dan label `peluang.root` | Kembali ke lokasi dan lingkungan asli. Pulihkan berkas sandi yang sesuai dari cadangan aman. Jangan buat volume pengganti di atas instalasi lama. |
| `Migrasi berubah` atau berkas tidak lengkap | Nama dan isi berkas `db/NNN_*.sql` terhadap rilis yang diterapkan | Kembalikan berkas asli, buat migrasi baru untuk perubahan berikutnya. |
| `BUILD_ID` tidak ada atau port tidak bisa dipakai | Mode instalasi, hasil build dan proses yang memakai port hulu | Jalankan setup terkelola atau build manual sesuai mode. Hentikan hanya proses milik sendiri yang bentrok. |
| PostgreSQL belum siap atau HTTP 503 dari `/ready` | Status `peluang-postgres`, koneksi, origin, admin dan migrasi 001–005 | Periksa log kontainer secara privat. Pastikan role aplikasi dapat membaca skema dan instalasi sesuai versi sumber. |
| HTTP 421 / 403 saat masuk | `Host` vs IP:port gerbang; `Origin` vs `PUBLIC_ORIGIN`; `X-Requested-With` | Gunakan URL yang diumumkan gerbang. Jangan menimpa origin klien. Untuk 403 setelah masuk, periksa juga peran dan kepemilikan. |
| HTTP 401 atau 429 | Sesi kedaluwarsa, perubahan sandi, kredensial atau batas login per IP | Masuk kembali setelah memeriksa akun. Jika dibatasi, tunggu sebelum mencoba; perhatikan NAT bersama. |
| HTTP 409 saat konfirmasi | Versi, tenggat, kuota, keputusan dan kunci pengulangan | Muat ulang pesanan dahulu. Jika respons hilang, ulangi **operasi yang sama** dengan `Idempotency-Key` yang sama. Jangan memakai kunci itu untuk versi lain. |
| HTTP 422 | Letak kesalahan di `detail`, satuan, waktu dengan zona, tipe angka dan boolean | Perbaiki bidang terkait; lihat [kontrak API](../../docs/api.md). |
| AI `unavailable` atau konteks 409 | Pilihan penyedia, kunci, jangkauan router, sesi dan restart server | Untuk konteks lama, mulai percakapan baru. Untuk gangguan layanan, lanjutkan perhitungan manual. Jangan menyalin token atau isi obrolan ke laporan. |

## Riwayat

- 1.0 — 2026-12-18: Pisahkan mode operasi, pemeriksaan kesiapan, siklus pembaruan, latihan pemulihan, konfigurasi asisten dan diagnosis.
