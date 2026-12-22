# PeluangAI — Android dan API

PeluangAI membantu pemesan membagi satu pesanan ke beberapa usaha sesuai kapasitas, jadwal, dan anggaran. [Aplikasi Android native](app/) mengakses [API FastAPI](apps/api/) melalui HTTPS. PostgreSQL dan kredensial layanan AI tetap di server; aplikasi memerlukan koneksi ke server.

API menangani akun, kapasitas UMKM, kebutuhan, minat, pembagian pesanan, tawaran harga, persetujuan setiap pihak, konfirmasi, tugas, insiden, dan asisten AI. Hanya pemesan yang boleh mengonfirmasi setelah semua pihak menyetujui versi yang sama.

**Versi web:** [kode dan dokumentasi web](web/README.md) ada di `web/`, dengan API dan database terpisah. Jalankan perintah khusus web dari direktori tersebut. Panduan di bawah ini untuk aplikasi Android dan servernya.

## Hosting di Vercel

Android memanggil API Vercel. API menghubungi PostgreSQL eksternal untuk data dan Hermes di VPS untuk AI. Laptop pengembang tidak perlu menyala. Jangan menaruh kredensial database atau VPS di aplikasi Android.

1. Siapkan PostgreSQL eksternal yang dapat diakses melalui TLS. Dari komputer operator tepercaya, ikuti [setup manual](apps/api/README.md#prasyarat-dan-setup-manual-dengan-database-eksternal) untuk migrasi `db/001` hingga `007` pada database kosong dan pembuatan admin. Jika sudah sampai `005`, jalankan hanya `006` dan `007`. Jangan menjalankan migrasi dari setiap permintaan atau build. Gunakan role aplikasi berizin terbatas untuk runtime.
2. Impor cabang `main` di [Vercel](https://vercel.com/docs/frameworks/backend/fastapi). Pilih **Root Directory `apps/api`** dan **FastAPI**. Gunakan pengaturan build bawaan. `server:app` memuat seluruh router. Nginx dan `./peluang` tidak digunakan di Vercel.
3. Atur variabel lingkungan server: `DATABASE_URL` (URL PostgreSQL dengan TLS), `PUBLIC_ORIGIN` (misalnya `https://peluang-api.vercel.app`, tanpa path atau garis miring akhir) dan `PELUANG_CONTEXT_KEY` (buat sekali dengan `openssl rand -hex 32`, simpan sebagai rahasia yang sama untuk semua instance). Gunakan database dan kunci terpisah untuk preview.
4. Untuk AI, atur `PELUANG_ASSISTANT=hermes`, `HERMES_API_KEY` (token penghubung VPS), `HERMES_MODEL=upstage/solar-mini-4-5:free` dan `HERMES_ORIGIN` (origin HTTPS tanpa path). Ikuti [panduan Hermes](apps/api/README.md#asisten-ai). Atur waktu eksekusi fungsi lebih dari 45 detik.
5. API membatasi login lintas instance melalui PostgreSQL. Tambahkan Vercel Firewall di depan `/api/v1/auth/login` untuk menahan lonjakan sebelum mencapai fungsi. Deploy ulang setelah mengubah konfigurasi. Pastikan domain produksi sama persis dengan `PUBLIC_ORIGIN`.

Setelah deploy, periksa `GET https://<domain>/api/v1/ready` dan `GET https://<domain>/api/v1/openapi.json`. Respons `{"ready":true}` memeriksa konfigurasi origin, skema dan admin PostgreSQL, bukan koneksi AI. Uji terpisah dengan `POST /api/v1/agent/chat` setelah login. Gunakan data demo terisolasi untuk pengujian publik.

## Menyambungkan APK Android

Gunakan nilai `PUBLIC_ORIGIN` yang sama di Vercel dan saat membangun aplikasi: origin HTTPS huruf kecil, tanpa `/api/v1`, garis miring akhir atau port default. Dengan JDK 21 dan Android SDK 35, ekspor `PUBLIC_ORIGIN` lalu jalankan `./gradlew :app:assembleDebug` dari akar repositori. Untuk GitHub Actions gunakan **Settings → Secrets and variables → Actions → Variables → PUBLIC_ORIGIN**. Hanya alamat publik ini yang masuk ke APK. Klien menambahkan `/api/v1/` sendiri dan mengirim origin yang sama saat login. Jika variabel kosong, masukkan alamat server sekali pada layar masuk.

### Masuk demo tanpa sandi

1. Setelah memasang database utama, jalankan sekali dari akar repositori dengan akun migrasi: `psql "$MIGRATION_DATABASE_URL" -X -v runtime=peluang_app -f db/demo.sql`. Sesuaikan `runtime` dengan nama role aplikasi di `DATABASE_URL`. Skrip membuat skema baru `peluang_demo` dengan contoh katering dan peluang di Bandung. Tidak menimpa skema yang sudah ada.
2. Atur `PELUANG_DEMO=1` di **lingkungan server** untuk presentasi, lalu deploy ulang. Batasi akses dan penggunaan AI selama presentasi karena semua pengunjung dapat memakai sesi ini. Nonaktifkan dengan `PELUANG_DEMO=0` dan deploy ulang. Login akun biasa tidak berubah.
3. Jika skema demo lama sudah ada, jalankan `psql "$DATABASE_URL" -X -v ON_ERROR_STOP=1 -f db/demo_accounts.sql` sekali untuk menambahkan enam akun tanpa menimpa data. Instalasi baru menjalankannya melalui `db/demo.sql`.
4. Pada **Masuk demo**, ketuk nama pemesan atau UMKM. `POST /api/v1/auth/guest` menerima `{"username":"panitia"}` atau salah satu dari `demo`, `dapur_melati`, `dapur_sari`, `dapur_rasa`, `dapur_nusa`, `dapur_laras`, `dapur_jaya`. APK lama yang mengirim `{}` tetap masuk sebagai `demo`. Sesi 30 menit, tanpa hak admin. Gunakan **Keluar** untuk berganti akun. Data tiap identitas dipakai bersama dan tetap tersimpan setelah logout. Jangan gunakan data pribadi.
5. Contoh pembagian: buka **Panitia Acara** untuk memeriksa 400 kotak. Dapur Sari, Rasa, dan Nusa sudah berminat. Hitung pembagian, kemudian masuk sebagai masing-masing pihak untuk memberi persetujuan. Dapur Laras dan Jaya bisa mencoba menyatakan minat dari **Peluang**. Tenggat contoh 21 hari sejak pemasangan.

## Alur aplikasi Android

- Admin membuat akun individual, mendaftarkan aset dan memberikan akses. Setiap penyedia mengisi profil, tarif dan slot. Gunakan akun uji terpisah dari data produksi; jangan bagikan sandi melalui repositori.
- Pemesan dapat memeriksa hasil `POST agent/extract`, melengkapi draf, menyimpannya melalui `POST requests` dan menerbitkannya secara terpisah. Penyedia membuka `GET opportunities` dan menyatakan minat melalui akun masing-masing.
- `POST agent/turn` menerima `request_id`. Untuk permintaan terbit, server mencari kandidat dan hanya mengirim jumlahnya ke Hermes. Tampilkan `steps` sebagai riwayat alat dan `action` sebagai petunjuk berikutnya. Layanan AI tidak memiliki alat untuk menerbitkan, menyetujui atau mengonfirmasi.
- Pemesan membuat usulan melalui `POST requests/{id}/proposals`. Semua pihak menyetujui versi aktif sebelum pemesan memanggil `POST proposals/{id}/confirm` dengan `Idempotency-Key` unik. Gunakan kembali kunci yang sama bila koneksi terputus sebelum hasil diterima.
- Setiap penyedia menyerahkan tugasnya, pemesan menerima atau meminta revisi. Untuk sewa, penyedia juga mencatat pengembalian. Lihat [kontrak API](apps/api/README.md#kontrak-dan-keamanan).

## Pengembangan lokal dan uji LAN (opsional)

Jalur ini tidak diperlukan oleh Vercel. Di Linux, siapkan Bash, OpenSSL, `uv` atau Python 3.11+ dengan venv dan pip, serta Podman atau Docker (`export CONTAINER_ENGINE=docker`).

```sh
./peluang setup
./peluang start
```

Periksa `curl --fail http://127.0.0.1:3100/api/v1/ready`. `GET /` mengembalikan 404 karena tidak ada website. Instalasi lokal menggunakan volume PostgreSQL terpisah.

1. Hentikan `start` dengan Ctrl+C. Hubungkan HP ke jaringan privat server. Gunakan IP server, bukan `127.0.0.1` milik HP.
2. Siapkan `fullchain.pem` dan `privkey.pem` di direktori khusus server. Sertifikat harus mencakup IP server pada SAN dan dipercaya aplikasi. Jangan menonaktifkan pemeriksaan TLS.
3. Sesuaikan IP dan lokasi sertifikat, lalu jalankan:

```sh
PRIVATE_IP=192.168.1.20 TLS_DIR=/etc/peluang/tls ./peluang private
```

4. Di aplikasi, gunakan izin `android.permission.INTERNET` dan URL dasar `https://192.168.1.20:18443/api/v1/`. Periksa `GET ready`. Skema JSON untuk pengembangan klien tersedia di `GET openapi.json` relatif terhadap URL dasar tersebut.
5. Untuk setiap permintaan yang mengubah data, termasuk login dan logout, kirim `Origin: https://192.168.1.20:18443` (tanpa garis miring atau jalur) dan `X-Requested-With: XMLHttpRequest`. Gunakan `Content-Type: application/json` untuk isi JSON.
6. Kirim `POST auth/login` dengan `username` dan `password`. Gunakan satu klien HTTP dengan penyimpanan cookie sesi (misalnya `CookieJar` pada OkHttp). Kirim kembali cookie `peluang_session` ke server yang sama. Uji `GET auth/me`, lalu `POST auth/logout` untuk mencabut sesi. Jika menerima 401, minta pengguna masuk kembali. Jangan menanam sandi admin, kunci AI, atau kredensial database dalam APK.

Lihat [panduan operator](apps/api/README.md) untuk akun awal, konfigurasi AI, migrasi, pemulihan, dan pengujian. Vercel memakai [dependensi produksi](apps/api/pyproject.toml) untuk FastAPI di Singapura. Untuk pengembangan, jalankan `python -m pip install -r requirements.txt` dari `apps/api` agar Uvicorn, pytest dan Google ADK untuk Gemini ikut terpasang. Tidak ada lisensi terbuka yang diberikan untuk kode PeluangAI.
