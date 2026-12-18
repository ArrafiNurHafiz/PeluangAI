# PeluangAI — API untuk Android

Cabang `backend-android` hanya berisi server. Antarmuka dibuat di aplikasi Android native, tanpa WebView, Next.js, atau Node.js. HP mengakses FastAPI melalui HTTPS. PostgreSQL dan kredensial layanan AI tetap di server; aplikasi memerlukan koneksi ke server.

API menangani akun, kapasitas UMKM, kebutuhan, minat, pembagian pesanan, tawaran harga, persetujuan setiap pihak, konfirmasi, tugas, insiden, dan asisten AI. Hanya pemesan yang boleh mengonfirmasi setelah semua pihak menyetujui versi yang sama.

## Hosting di Vercel

Android memanggil API Vercel. API menghubungi PostgreSQL eksternal untuk data dan 9Router di VPS untuk AI. Laptop pengembang tidak perlu menyala. Jangan menaruh kredensial database atau VPS di aplikasi Android.

1. Siapkan PostgreSQL eksternal yang dapat diakses melalui TLS. Dari komputer operator tepercaya, ikuti [setup manual](apps/api/README.md#prasyarat-dan-setup-manual-dengan-database-eksternal) untuk migrasi `db/001` hingga `007` pada database kosong dan pembuatan admin. Jika sudah sampai `005`, jalankan hanya `006` dan `007`. Jangan menjalankan migrasi dari setiap permintaan atau build. Gunakan role aplikasi berizin terbatas untuk runtime.
2. Impor cabang `backend-android` di [Vercel](https://vercel.com/docs/frameworks/backend/fastapi). Pilih **Root Directory `apps/api`** dan **FastAPI**. Gunakan pengaturan build bawaan. `server:app` memuat seluruh router. Nginx dan `./peluang` tidak digunakan di Vercel.
3. Atur variabel lingkungan server: `DATABASE_URL` (URL PostgreSQL dengan TLS), `PUBLIC_ORIGIN` (misalnya `https://peluang-api.vercel.app`, tanpa path atau garis miring akhir) dan `PELUANG_CONTEXT_KEY` (buat sekali dengan `openssl rand -hex 32`, simpan sebagai rahasia yang sama untuk semua instance). Gunakan database dan kunci terpisah untuk preview.
4. Untuk AI, atur `PELUANG_ASSISTANT=9router`, `NINEROUTER_API_KEY`, `NINEROUTER_MODEL=cbai/deepseek-v4.1-flash` dan `NINEROUTER_ORIGIN` sesuai VPS. Jika endpoint adalah `https://router.example.org/v1/chat/completions`, isikan hanya `https://router.example.org`. Gunakan HTTPS terautentikasi dan jangan publikasikan panel admin. Tanpa origin VPS di production/preview, AI dilaporkan tidak tersedia. Atur waktu eksekusi fungsi lebih dari 45 detik.
5. API membatasi login lintas instance melalui PostgreSQL. Tambahkan Vercel Firewall di depan `/api/v1/auth/login` untuk menahan lonjakan sebelum mencapai fungsi. Deploy ulang setelah mengubah konfigurasi. Pastikan domain produksi sama persis dengan `PUBLIC_ORIGIN`.

Setelah deploy, periksa `GET https://<domain>/api/v1/ready` dan `GET https://<domain>/api/v1/openapi.json`. Respons `{"ready":true}` memeriksa konfigurasi origin, skema dan admin PostgreSQL, bukan koneksi AI. Uji terpisah dengan `POST /api/v1/agent/chat` setelah login. Gunakan data demo terisolasi untuk pengujian publik.

Untuk Android, gunakan `https://<domain>/api/v1/` sebagai URL dasar dan `https://<domain>` sebagai `Origin`. Ikuti langkah 5–6 di bawah dengan domain Vercel menggantikan IP LAN.

## Alur aplikasi Android

- Admin membuat akun individual, mendaftarkan aset dan memberikan akses. Setiap penyedia mengisi profil, tarif dan slot. Gunakan akun uji terpisah dari data produksi; jangan bagikan sandi melalui repositori.
- Pemesan dapat memeriksa hasil `POST agent/extract`, melengkapi draf, menyimpannya melalui `POST requests` dan menerbitkannya secara terpisah. Penyedia membuka `GET opportunities` dan menyatakan minat melalui akun masing-masing.
- `POST agent/turn` menerima `request_id`. Untuk permintaan terbit, 9Router harus mendukung pemanggilan fungsi. Tampilkan `steps` sebagai riwayat alat dan `action` sebagai petunjuk berikutnya. Layanan AI tidak memiliki alat untuk menerbitkan, menyetujui atau mengonfirmasi.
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

Lihat [panduan operator](apps/api/README.md) untuk akun awal, konfigurasi AI, migrasi, pemulihan, dan pengujian. [Dependensi Python](apps/api/requirements.txt) mencakup FastAPI, Uvicorn, Psycopg, Argon2, HTTPX, dan Google ADK. Tidak ada lisensi terbuka yang diberikan untuk kode PeluangAI.
