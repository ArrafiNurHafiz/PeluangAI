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

## Hubungkan HP Android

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
