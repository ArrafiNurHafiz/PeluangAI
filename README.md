<h1 align="center">
  <img src="docs/publikasi/sampul.svg" width="100%" alt="PeluangAI — Pesanan besar, digarap bareng.">
</h1>

<p align="center">
  <strong>Pemesan cukup mengajukan satu permintaan.</strong><br>
  PeluangAI membantu beberapa UMKM mengerjakannya bersama sesuai kapasitas, jadwal, dan anggaran.
</p>

<p align="center">
  <a href="docs/PeluangAI.pdf"><strong>Baca PDF</strong></a> &nbsp;·&nbsp;
  <a href="#contoh-penggunaan">Alur pesanan</a> &nbsp;·&nbsp;
  <a href="#mulai-menggunakan">Instalasi</a> &nbsp;·&nbsp;
  <a href="#akses-demo">Demo</a>
</p>

> **Dokumentasi saja.** Untuk mengenal idenya, baca cerita empat halaman di atas atau unduh [versi HTML](docs/PeluangAI.html). Instalasi dan demo memerlukan kode aplikasi yang belum disertakan di `main`.

## Fitur utama

Rani perlu **300 nasi kotak** untuk acara kampus. Satu dapur hanya sanggup membuat 180. Dengan izin Rani, dapur kedua bisa mengambil 120 sisanya. Keduanya tahu berapa yang harus dimasak, kapan harus siap, dan berapa tarif yang disepakati.

| Saat kamu ingin… | Yang bisa kamu lakukan di PeluangAI |
| :--- | :--- |
| Memesan dalam jumlah besar | Tulis kebutuhan sekali, hitung batas belanja, lalu pilih satu penyedia atau izinkan pembagian. |
| Mengisi jadwal produksi yang kosong | Pasang tarif dan kapasitas, lihat permintaan yang cocok, lalu nyatakan minat tanpa langsung terikat. |
| Memahami hasil pencocokan | Minta **Asisten AI** memeriksa rincian yang kurang dan menjelaskan kandidat yang memenuhi syarat. |
| Menyetujui biaya | Tinjau jumlah, tarif, dan total per bagian. Pesanan belum bisa dikonfirmasi jika kapasitas kurang atau anggaran terlampaui. |
| Memeriksa hasil | Terima tiap bagian, minta perbaikan, atau catat kendala. Pesanan selesai setelah semua bagian diterima. |

**Keputusan tetap di tangan pengguna.** Hanya pemesan dan penyedia yang dapat menyetujui pembagian. Pembayaran diatur langsung oleh kedua pihak di luar aplikasi.

## Teknologi

| Lapisan | Teknologi | Peran |
| :--- | :--- | :--- |
| Web | Next.js 16 · React 19 · GSAP | Formulir pesanan, ruang kerja, dan animasi interaktif |
| API | Python · FastAPI · Uvicorn | Sesi, hak akses, pencocokan, dan konfirmasi |
| Data | PostgreSQL 16 · Psycopg 3 | Riwayat pesanan dan reservasi kapasitas dalam satu transaksi |
| Asisten opsional | Tencent TokenHub · Gemini via Google ADK · 9Router | Klarifikasi kebutuhan dan penjelasan kandidat |
| Operasional | Nginx · Podman atau Docker | Gerbang web dan API, HTTPS untuk jaringan privat |
| Pengujian | pytest · Playwright | Aturan transaksi dan alur lintas akun di browser |

[Arsitektur sistem](docs/arsitektur/arsitektur.md) · [Kebutuhan produk](PRD.md) · [Sistem desain](design_system.md)

## Prasyarat sistem

Untuk instalasi lokal dengan skrip `peluang`, siapkan:

- **Linux** dengan Bash, OpenSSL, dan **Node.js 22+** beserta npm.
- **uv** untuk menyiapkan Python 3.13, atau **Python 3.11+** dengan `venv` dan `pip`.
- **Podman** atau **Docker** yang sudah berjalan. Skrip menyiapkan PostgreSQL dan Nginx dalam kontainer.
- Port lokal `3100` (web), `13001` (Next.js), `18081` (API), dan `55440` (PostgreSQL) yang belum dipakai.

## Variabel lingkungan

**Alur pemesanan bisa berjalan tanpa kunci AI.** Untuk instalasi lokal standar, kamu bisa langsung ke [langkah instalasi](#mulai-menggunakan). Skrip mengatur `DATABASE_URL` dan `PUBLIC_ORIGIN` serta menyiapkan `apps/api/.env` jika belum ada.

<details>
<summary><strong>Aktifkan Asisten AI</strong> · pilih satu penyedia</summary>

Isi `apps/api/.env` di server. Biarkan kunci penyedia lain kosong.

| Penyedia | Kunci | Pengaturan model |
| :--- | :--- | :--- |
| Tencent TokenHub | `TOKENHUB_API_KEY` | `TOKENHUB_REGION=guangzhou` dan `TOKENHUB_MODEL=hy4` jika layanan tersebut aktif di akunmu |
| Google Gemini | `GOOGLE_API_KEY` | `GEMINI_MODEL=gemini-2.5-flash` |
| 9Router lokal | `NINEROUTER_API_KEY` | `NINEROUTER_MODEL=cx/gpt-6.1-terra` atau model lokal yang mendukung pemanggilan fungsi |

Urutan pemilihan: Tencent, Gemini, lalu 9Router. Aplikasi tidak berpindah penyedia otomatis saat terjadi galat. Variabel proses mengalahkan nilai di berkas. [Panduan konfigurasi AI](apps/api/README.md#langkah-terakhir-asisten-ai-opsional)

</details>

<details>
<summary><strong>Pengaturan server, pengembangan, dan pengujian</strong></summary>

| Variabel | Kapan digunakan |
| :--- | :--- |
| `CONTAINER_ENGINE` | Bawaan `podman`. Ekspor `docker` sebelum menjalankan skrip jika memakai Docker. |
| `DATABASE_URL` | Alamat PostgreSQL bila menjalankan API secara manual. |
| `PUBLIC_ORIGIN` | Origin browser persis, termasuk skema dan port. Untuk pengembangan: `http://localhost:3000`. |
| `BACKEND_ORIGIN` | Tujuan proksi Next.js saat pengembangan. Bawaan `http://127.0.0.1:8000`. |
| `PRIVATE_IP`, `TLS_DIR` | Alamat IP privat dan direktori absolut berisi `fullchain.pem` serta `privkey.pem` untuk HTTPS. |
| `TEST_DATABASE_URL` | Database uji terpisah dengan nama berakhiran `_test`. Jangan gunakan database aplikasi. |

</details>

> Jangan unggah `apps/api/.env`, direktori `apps/api/.local/`, atau kunci TLS. Jangan beri awalan `NEXT_PUBLIC_` pada rahasia server.

## Mulai menggunakan

Dari **direktori proyek lengkap** yang berisi `peluang`, `apps/`, dan `db/`, jalankan:

```bash
# Khusus pengguna Docker, jalankan lebih dulu: export CONTAINER_ENGINE=docker
./peluang setup
./peluang start
```

1. Buka [PeluangAI lokal](http://127.0.0.1:3100/#akun). Masuk sebagai `admin` dengan sandi awal acak dari `apps/api/.local/initial-admin`. Segera ubah sandi melalui **Akun → Ubah kata sandi** dan masuk kembali.
2. Buat akun pemesan dan penyedia melalui **Tambah anggota**. Di **Aset bersama**, daftarkan dapur dengan satuan `kotak` dan berikan akses kepada penyedia.
3. Masuk sebagai penyedia. Buka **Profil usaha** untuk mengisi produk, wilayah, tarif, jadwal, dan kapasitas. Semua jadwal menggunakan WIB.

Untuk memeriksa kesiapan aplikasi dari terminal kedua:

```bash
curl --fail http://127.0.0.1:3100/api/v1/ready
```

Respons `{"ready":true}` menandakan aplikasi dan database siap, bukan bahwa penyedia AI sudah terhubung. Tekan `Ctrl+C` untuk menghentikan web dan API. Jalankan `./peluang start` untuk membuka kembali.

[Instalasi manual dan HTTPS](apps/api/README.md) · [Panduan penggunaan web](apps/web/README.md#alur-penggunaan)

## Contoh penggunaan

**Pesanan Rani · Bandung · 300 nasi kotak · Anggaran Rp6.900.000**

> “Saya butuh 300 nasi kotak ayam bakar, tumis buncis, dan sambal terpisah untuk acara kampus di Bandung.”

1. **Pemesan** memilih **Saya mau pesan → Susun draf**, melengkapi waktu pengerjaan, mengizinkan pembagian, lalu menerbitkan permintaan.
2. **Penyedia** membuka **Peluang** dan menyatakan minat. Sistem memeriksa spesifikasi, wilayah, satuan, jadwal, dan kapasitas yang tersedia.
3. **Pemesan** membuka **Pembagian**. Dengan dua dapur yang memenuhi syarat, rencananya menjadi:

| Dapur | Jumlah | Tarif per kotak | Subtotal |
| :--- | ---: | ---: | ---: |
| Dapur pertama | 180 | Rp22.000 | Rp3.960.000 |
| Dapur kedua | 120 | Rp23.000 | Rp2.760.000 |
| **Total** | **300** | | **Rp6.720.000** |

Masih ada **Rp180.000** dari anggaran Rani. Setelah semua pihak menyetujui versi yang sama, Rani mengonfirmasi pesanan. Di **Pesanan**, tiap dapur menyerahkan bagiannya dan Rani memeriksa hasilnya.

**Jika dapur kedua mundur sebelum konfirmasi**, masih kurang 120 kotak. Rani bisa menunggu penyedia lain dan menghitung ulang pembagian. Semua pihak harus menyetujui rencana baru.

## Akses demo

Mode demo hanya tersedia pada [server demo lokal](http://localhost:3000/#akun) yang sudah [disiapkan dengan data sintetis](apps/api/README.md#demo-lokal-tanpa-kata-sandi). Pilih tombol sesuai peran, tanpa mengetik nama pengguna atau sandi.

| Tombol masuk | Akun | Kata sandi | Coba tindakan ini |
| :--- | :--- | :--- | :--- |
| **Demo pemesan** | `demo-pemesan` | Tidak diperlukan | Tinjau pembagian 300 nasi kotak. |
| **Demo penyedia** | `demo-penyedia` | Tidak diperlukan | Nyatakan minat untuk 100 kotak snack rapat. |

Gunakan jendela biasa dan privat untuk mencoba kedua peran sekaligus. Akun ini dipakai bersama dan tidak memiliki akses admin. Jangan masukkan data pribadi.

**Tidak melihat tombol demo?** Instalasi persisten di port `3100` dan jaringan privat memerlukan akun bersandi. Login demo dibatasi pada `localhost:3000` dengan database `peluang_review` di `127.0.0.1:55439`.

## Lisensi dan apresiasi

Belum ada lisensi terbuka untuk PeluangAI. Hubungi [pengelola proyek](https://github.com/ArrafiNurHafiz) untuk izin penggunaan atau distribusi di luar hak yang diberikan oleh ketentuan GitHub.

Terima kasih kepada komunitas [Next.js](https://nextjs.org/), [FastAPI](https://fastapi.tiangolo.com/), [PostgreSQL](https://www.postgresql.org/), dan [GSAP](https://gsap.com/). Foto antarmuka berasal dari [kontributor Unsplash yang tercantum di panduan web](apps/web/README.md#mulai-dari-beranda). Pustaka, font, dan aset pihak ketiga mengikuti lisensi masing-masing.
