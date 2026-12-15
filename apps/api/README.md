# Backend PeluangAI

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

## Prasyarat dan setup manual dengan database eksternal

Butuh Python 3.11+, PostgreSQL dan reverse proxy yang melayani web dan API pada **origin yang sama**. Dari direktori `apps/api`, untuk pengembangan lokal:

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
export DATABASE_URL='postgresql://peluang@127.0.0.1:5432/peluang'
export PUBLIC_ORIGIN='http://localhost:3000'
psql "$DATABASE_URL" -X -1 -v ON_ERROR_STOP=1 -f ../../db/001_auth_assets.sql -f ../../db/002_profiles.sql -f ../../db/003_requests.sql -f ../../db/004_planning.sql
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

Dari terminal lain, `curl --fail https://192.168.1.20:18443/api/v1/ready` harus memberi `{"ready":true}` dengan CA tepercaya. Respons 503 berarti periksa origin, koneksi PostgreSQL, migrasi dan akun admin. Probe tidak menguji Gemini. Uji masuk, persetujuan lintas akun dan keluar dari perangkat peserta sebelum membuka akses.

### Cadangan dan pemulihan

Gunakan `pg_dump` dan `pg_restore` dengan versi mayor yang sama dengan PostgreSQL sumber dan tujuan. Contoh: gunakan klien 16 untuk server 16; klien 18 dapat mengirim `SET transaction_timeout` yang tidak didukung server 16. Simpan cadangan di media terenkripsi dengan akses terbatas. Jangan masukkan sesi aktif. Tentukan `BACKUP_FILE` baru dan `RESTORE_URL` untuk **database kosong yang berbeda**, milik role pemulihan dengan izin membuat tabel. Jangan memulihkan ke database aplikasi yang sedang berjalan.

```sh
umask 077
pg_dump -Fc --no-owner --no-acl --exclude-table-data=public.sessions -f "${BACKUP_FILE:?}" "${DATABASE_URL:?}"
pg_restore --single-transaction --no-owner --no-acl -d "${RESTORE_URL:?}" "$BACKUP_FILE"
psql "$RESTORE_URL" -X -c 'SELECT status, count(*) FROM orders GROUP BY status; SELECT count(*) FROM sessions;'
```

Bandingkan pesanan, tugas dan kuota dengan sumber saat cadangan dibuat; sesi harus kosong. Ulangi uji pemulihan secara berkala, sesuai jadwal cadangan dan retensi operator.

## Kontrak dan keamanan

Semua jalur diawali `/api/v1`. `POST /auth/login` menerima JSON `{username,password}`; `GET /auth/me` mengembalikan `{username,is_admin}`; `POST /auth/logout` membatalkan sesi. `GET /assets` memerlukan sesi dan mengembalikan array `{id,name,unit}`; `POST /assets` menerima `{name,unit}`, hanya administrator, dan menolak duplikat dengan 409. Identitas dan hak admin selalu diperiksa server. Nama aset dan satuan harus berisi teks, maksimal 120 dan 40 karakter setelah spasi tepi dibuang.

Setiap mutasi wajib membawa `Origin` yang sama persis dengan `PUBLIC_ORIGIN` dan `X-Requested-With: XMLHttpRequest`. Tidak ada CORS lintas origin. Cookie sesi HttpOnly, SameSite=Strict, Secure pada HTTPS; token acak hanya disimpan sebagai hash di database. Sesi habis setelah delapan jam, logout mencabut sesi tersebut. `POST /admin/users` menerima `{username,password}` dari admin dan hanya membuat anggota nonadmin. `POST /auth/password` menerima `{current_password,new_password}` dan mencabut semua sesi pengguna. Operator bertanggung jawab atas retensi, pemantauan dan pembersihan sesi kedaluwarsa.

Peserta dapat melihat status persetujuan penyelesaian melalui `GET /api/v1/tasks/{task_id}/incidents`: setiap insiden memiliki boolean `requester_approved` dan `provider_approved`. Persetujuan tetap diberikan oleh masing-masing peserta; hanya pemesan yang dapat menyelesaikan insiden setelah keduanya setuju.

Keputusan usulan melalui `POST /api/v1/proposals/{id}/decision` memerlukan `approved` berupa boolean JSON `true` atau `false`; nilai lain ditolak dengan 422 dan tidak mencatat keputusan.

`GET /assets` hanya menampilkan aset yang diberikan kepada akun, kecuali administrator. `GET /proposals` memberi `is_owner` dan `can_confirm` saat dibaca; konfirmasi selalu memvalidasi ulang. `GET /orders` menyertakan versi, spesifikasi, wilayah, jadwal dan satuan saat konfirmasi. Penyedia hanya melihat tugasnya. Setiap tugas menunjukkan jumlah semula, kuota yang dilepas dan apakah ada insiden aktif.

## Demo lokal tanpa kata sandi

Hanya untuk database sementara `peluang_review` di `127.0.0.1:55439`, dengan migrasi terpasang dan `PUBLIC_ORIGIN=http://localhost:3000`. Jalankan API dan web pada loopback saja. Untuk mengaktifkan, jalankan dari akar repositori:

```sh
podman exec -i peluang-review-db psql -X -v ON_ERROR_STOP=1 -U postgres -d peluang_review < apps/api/demo.sql
```

Skrip mengisi tiga aset dan profil, enam kebutuhan serta tiga pesanan contoh. Jadwal dihitung dari hari pemasangan (WIB). Menjalankan ulang skrip tidak menggandakan contoh atau mengatur ulang tindakan peserta. Jika jadwal berbenturan dengan slot yang sudah ada, pemasangan contoh dibatalkan tanpa mengubah data.

`GET /api/v1/auth/demo` memeriksa ketersediaan. `POST /api/v1/auth/demo` menerima `{"role":"pemesan"}` atau `{"role":"penyedia"}` dengan pemeriksaan origin dan menerbitkan sesi biasa khusus akun contoh nonadmin. Tidak ada akses tanpa sandi untuk pengguna lain. Jangan gunakan data nyata atau meneruskan port demo ke jaringan. Untuk menonaktifkan, hentikan layanan review.

## Pengujian

Siapkan database PostgreSQL **uji terisolasi**, set `TEST_DATABASE_URL`, lalu jalankan `.venv/bin/pytest -q`. Jangan gunakan database aplikasi. Pengujian tidak membuktikan keamanan TLS, reverse proxy, rate limiting atau kesiapan produksi.

## Langkah terakhir: asisten AI (opsional)

Isi `apps/api/.env` di server lalu buka **Asisten AI → Analisis kebutuhan**. Setiap nilai lingkungan proses mengalahkan nilai bernama sama di berkas. Konfigurasi berkas dibaca ulang tiap permintaan tanpa restart. Jangan pakai `NEXT_PUBLIC_`. Kunci pertama yang terisi menentukan penyedia:

1. Tencent TokenHub: isi `TOKENHUB_API_KEY`, `TOKENHUB_REGION=guangzhou` dan `TOKENHUB_MODEL=hy4` sesuai layanan. Untuk galat `401006`, periksa aktivasi model dan ID layanan di **Online Inference** untuk wilayah tersebut. Gunakan nilai `model` dari contoh panggilan layanan aktif. Instalasi tanpa pengaturan wilayah dan model tetap memakai `singapore` dan `step-5`. Kosongkan `TOKENHUB_MODEL` untuk melewati Tencent.
2. Gemini langsung: `GOOGLE_API_KEY`; `GEMINI_MODEL` opsional.
3. 9Router lokal: `NINEROUTER_API_KEY` dengan token 9Router dan `NINEROUTER_MODEL` (default `cx/gpt-6.1-terra`). Aktifkan 9Router di `127.0.0.1:20128` dengan akses Chat Completions dan pemanggilan fungsi.

Kosongkan ketiga kunci untuk menonaktifkan AI. Tidak ada peralihan penyedia saat gagal. Hanya nama kolom yang belum lengkap dan hasil agregat pencarian yang diteruskan. Identitas, detail pribadi, dan keputusan tetap di aplikasi.
