# PeluangAI — Android dan API

PeluangAI membantu pemesan membagi satu pesanan ke beberapa usaha sesuai kapasitas, jadwal, dan anggaran. [Aplikasi Android native](app/) mengakses [API FastAPI](apps/api/) melalui HTTPS. PostgreSQL dan kredensial layanan AI tetap di server; aplikasi memerlukan koneksi ke server.

API menangani akun, kapasitas UMKM, kebutuhan, minat, pembagian pesanan, tawaran harga, persetujuan setiap pihak, konfirmasi, tugas, insiden, dan asisten AI. Hanya pemesan yang boleh mengonfirmasi setelah semua pihak menyetujui versi yang sama.

**Versi web:** [kode dan dokumentasi web](web/README.md) ada di `web/`, dengan API dan database terpisah. Jalankan perintah khusus web dari direktori tersebut. Panduan di bawah ini untuk aplikasi Android dan servernya.

## Mencoba aplikasi Android tanpa menyiapkan server

1. Dari HP **Android 8.0 atau lebih baru**, [unduh PeluangAI.apk](https://github.com/ArrafiNurHafiz/PeluangAI/releases/download/v1.0.0-beta.3/PeluangAI.apk) atau buka [GitHub Release v1.0.0-beta.3](https://github.com/ArrafiNurHafiz/PeluangAI/releases/tag/v1.0.0-beta.3). Ini versi debug untuk demonstrasi, bukan untuk akun produksi.
2. Buka APK. Jika diminta, izinkan pemasangan dari aplikasi pengunduh tersebut saja. Setelah instalasi, nonaktifkan kembali izin itu. Sambungkan HP ke internet. Server sudah dikonfigurasi di APK.
3. Pilih **Mulai → Panitia Acara → Asisten → Cek kebutuhan**. Pilih permintaan katering terbit untuk 400 kotak, lalu tekan **Analisis kebutuhan**. Tidak perlu mendaftar atau memasukkan sandi. Sesi berlaku 30 menit; data demo dipakai bersama. Jangan masukkan data pribadi.
4. Periksa **Aktivitas asisten** untuk melihat hasil pencarian mitra, durasi dan ID operasi. Pada data awal, tiga dapur memasok 150, 150 dan 100 kotak. Total Rp4.375.000 dari anggaran Rp5.000.000. Hasil berubah jika peserta mengubah kapasitas atau tarif. Analisis tidak memesan kuota.
5. Untuk memeriksa risiko, pilih **Pesanan**, buka pesanan aktif 400 kotak, lalu di **Pemulihan porsi** pilih tugas 100 kotak dan tekan **Simulasikan kehilangan dapur**. Bandingkan hasilnya dengan **Tinjau risiko dengan AI**. Pada data awal, 300 kotak tetap tercakup tetapi tidak ada kapasitas pengganti meski tersisa Rp625.000.
6. Untuk melihat sisi penyedia, pilih **Beranda → Keluar → Mulai → Dapur Melati → Cari peluang**. Kembali ke beranda untuk keluar. Gunakan data demo saja. Jangan memilih **Buat usulan** jika hanya ingin melihat hasil: usulan baru membatalkan persetujuan versi sebelumnya.

## Teknologi dan lisensi

Klien memakai Kotlin, Jetpack Compose dan OkHttp. Server memakai Python, FastAPI, PostgreSQL dan layanan model melalui penghubung Hermes atau 9Router. Kode PeluangAI tidak diberikan dengan lisensi sumber terbuka. Terima kasih kepada pembuat [Fixel, Plus Jakarta Sans, dan Instrument Serif](app/src/main/assets/licenses/) serta pengelola pustaka yang tercantum di [Android](app/build.gradle.kts) dan [API](apps/api/pyproject.toml). Lisensi komponen pihak ketiga tetap berlaku.

## Hosting di Vercel

Android memanggil API Vercel. API menghubungi PostgreSQL eksternal untuk data dan Hermes di VPS untuk AI. Laptop pengembang tidak perlu menyala. Jangan menaruh kredensial database atau VPS di aplikasi Android.

1. Siapkan PostgreSQL eksternal yang dapat diakses melalui TLS. Dari komputer operator tepercaya, ikuti [setup manual](apps/api/README.md#prasyarat-dan-setup-manual-dengan-database-eksternal) untuk migrasi `db/001` hingga `010` pada database kosong dan pembuatan admin. Untuk instalasi lama, cadangkan lalu terapkan hanya migrasi lanjutan pada skema utama dan demo secara terpisah. Jangan menjalankan migrasi dari setiap permintaan atau build. Gunakan role aplikasi berizin terbatas untuk runtime.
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
5. Untuk melanjutkan simulasi 400 kotak, pilih **Buat usulan** sekali. Masuk bergantian sebagai Panitia Acara dan setiap dapur terpilih untuk **Setujui usulan** di **Pembagian**. Hanya pemesan yang bisa memilih **Konfirmasi pesanan**. Dapur Laras dan Jaya bisa mencoba menyatakan minat dari **Peluang** sebelum alokasi dihitung.
6. Setelah contoh standar dikonfirmasi atau tenggat 21 harinya habis, login Panitia Acara berikutnya menambahkan satu contoh baru jika kelima dapur demo masih terdaftar dengan aksesnya. Jadwal baru tidak bertumpuk dengan slot lama. Riwayat, kuota yang sudah dipesan, dan persetujuan lama tidak diubah. Pilih nomor permintaan baru untuk mengulang.

## Alur aplikasi Android

Pada versi pengembangan, pilih **Pemesan** di beranda untuk langsung **Buat permintaan** atau **Usaha saya** untuk mencari peluang dan mengatur kapasitas. Profil demo langsung membuka bagian sesuai peran. Berpindah bagian tidak mengganti akun atau hak akses. Pengingat mendesak tetap terlihat di kedua bagian. **Laporan pemenuhan** merangkum hasil yang diterima, bukan bukti pembayaran.

Di **Kebutuhan**, tinjau draf pesan, standar mutu, serta simulasi Hemat, Dapur paling sedikit, dan Cadangan. Simulasi tidak mengubah persetujuan. Di **Pesanan**, periksa progres dapur, catat pemeriksaan, dan beri ulasan setelah penerimaan. Titik pengambilan opsional hanya untuk perbandingan jarak garis lurus di HP.

Jika satu dapur berhenti, simulasikan dampaknya. Sepakati porsi yang dilepas dan biaya bersama dapur tersebut. Setelah insiden ditutup, terbitkan kebutuhan pengganti hanya untuk porsi yang dilepas. Biaya lama tetap diperhitungkan kecuali kedua pihak menyetujui pembebasan. Dapur pengganti harus menyatakan minat dan menyetujui usulan baru. Hanya pemesan yang boleh mengonfirmasi.

- Admin membuat akun individual, mendaftarkan aset dan memberikan akses. Setiap penyedia mengisi profil, tarif dan slot. Gunakan akun uji terpisah dari data produksi; jangan bagikan sandi melalui repositori.
- Pemesan dapat memeriksa hasil `POST agent/extract`, melengkapi draf, menyimpannya melalui `POST requests` dan menerbitkannya secara terpisah. Penyedia membuka `GET opportunities` dan menyatakan minat melalui akun masing-masing.
- `POST agent/turn` menerima `request_id`. Untuk pencarian pada permintaan terbit, Hermes menerima izin pembagian dan meminta `search_candidates` melalui perintah JSON. Server memvalidasi perintah dan mengirim jumlah kandidat untuk ditinjau model. `steps` mencatat pencarian yang dijalankan dan `action` menunjukkan langkah berikutnya. AI tidak dapat menerbitkan, menyetujui atau mengonfirmasi.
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
