# PeluangAI — API untuk Android

Cabang `backend-android` hanya berisi server. Antarmuka dibuat di aplikasi Android native, tanpa WebView, Next.js, atau Node.js. HP mengakses FastAPI melalui HTTPS. PostgreSQL dan kredensial layanan AI tetap di server; aplikasi memerlukan koneksi ke server.

API menangani akun, kapasitas UMKM, kebutuhan, minat, pembagian pesanan, tawaran harga, persetujuan setiap pihak, konfirmasi, tugas, insiden, dan asisten AI. Hanya pemesan yang boleh mengonfirmasi setelah semua pihak menyetujui versi yang sama.

## Jalankan server

Di Linux, siapkan Bash, OpenSSL, `uv` atau Python 3.11+ dengan venv dan pip, serta Podman atau Docker (`export CONTAINER_ENGINE=docker`). Untuk pengujian di komputer server:

```sh
./peluang setup
./peluang start
```

Dari terminal kedua, jalankan `curl --fail http://127.0.0.1:3100/api/v1/ready`. Hasil yang diharapkan: `{"ready":true}`. Ini tidak menguji layanan AI. `GET /` mengembalikan 404 karena tidak ada website. Instalasi ini menggunakan volume PostgreSQL tersendiri, bukan data atau akun instalasi web.

## Akses dari internet: pilih satu

### Vercel — API tanpa komputer lokal

1. Siapkan PostgreSQL eksternal yang dapat diakses melalui TLS. Dari komputer operator tepercaya, ikuti [setup manual](apps/api/README.md#prasyarat-dan-setup-manual-dengan-database-eksternal) untuk migrasi `db/001` hingga `005` pada database kosong dan pembuatan admin. Jangan menjalankan migrasi dari setiap permintaan atau build. Gunakan role aplikasi berizin terbatas untuk runtime.
2. Impor cabang `backend-android` di [Vercel](https://vercel.com/docs/frameworks/backend/fastapi). Pilih **Root Directory `apps/api`** dan **FastAPI**. Gunakan pengaturan build bawaan. `server:app` memuat seluruh router. Nginx dan `./peluang` tidak digunakan di Vercel.
3. Atur variabel lingkungan server: `DATABASE_URL` (URL PostgreSQL dengan TLS), `PUBLIC_ORIGIN` (misalnya `https://peluang-api.vercel.app`, tanpa path atau garis miring akhir) dan `PELUANG_CONTEXT_KEY` (buat sekali dengan `openssl rand -hex 32`, simpan sebagai rahasia yang sama untuk semua instance). Gunakan database dan kunci terpisah untuk preview.
4. Untuk AI, atur `PELUANG_ASSISTANT=9router`, `NINEROUTER_API_KEY`, `NINEROUTER_MODEL` dan `NINEROUTER_ORIGIN` (misalnya `https://router.example.org`). Vercel tidak bisa mengakses 9Router di loopback komputer Anda. Gunakan layanan HTTPS terautentikasi yang hanya mengekspos endpoint model. Atur waktu eksekusi fungsi lebih dari 45 detik.
5. Sebelum membuka akses, pasang batas permintaan login per IP di Vercel Firewall untuk `/api/v1/auth/login` karena Nginx lokal tidak ikut berjalan. Deploy ulang setelah mengubah konfigurasi. Pastikan domain produksi sama persis dengan `PUBLIC_ORIGIN`.

### Cloudflare Tunnel — server sendiri harus tetap menyala

Jalankan `./peluang setup`, lalu **gantikan** `./peluang start` dengan:

```sh
TUNNEL_HOST=api.example.org ./peluang tunnel
```

Ganti `api.example.org` dengan domain sendiri. Jalankan `cloudflared` di mesin yang sama sesuai [panduan Cloudflare Tunnel](https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/get-started/create-remote-tunnel/). Buat rute **Published application** untuk hostname tersebut ke `http://127.0.0.1:3101` tanpa menimpa header `Host`. Aktifkan HTTPS di Cloudflare. Proksi hanya menerima hostname yang dikonfigurasi dan trafik dengan `X-Forwarded-Proto: https`. Jangan arahkan tunnel langsung ke Uvicorn, PostgreSQL, atau 9Router. Jangan simpan token tunnel dalam Git atau APK.

Untuk kedua opsi, periksa `GET https://<domain>/api/v1/ready`, kemudian login dan `GET auth/me`. Gunakan `https://<domain>/api/v1/` sebagai URL dasar Android dan `https://<domain>` sebagai `Origin` di langkah 5–6 berikut. Gunakan data demo terisolasi untuk pengujian publik.

## Hubungkan HP Android melalui LAN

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
