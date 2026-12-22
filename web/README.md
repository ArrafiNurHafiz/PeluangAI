<h1 align="center">
  <img src="docs/publikasi/sampul.svg" width="100%" alt="PeluangAI — Pesanan besar, digarap bareng.">
</h1>

<p align="center">
  <strong>Pemesan cukup mengajukan satu permintaan.</strong><br>
  PeluangAI membantu beberapa UMKM mengerjakannya bersama sesuai kapasitas, jadwal, dan anggaran.
</p>

<p align="center">
  <a href="docs/README.md"><strong>Dokumentasi lengkap</strong></a> &nbsp;·&nbsp;
  <a href="docs/PeluangAI.pdf"><strong>Baca PDF</strong></a> &nbsp;·&nbsp;
  <a href="#contoh-penggunaan">Alur pesanan</a> &nbsp;·&nbsp;
  <a href="#mulai-menggunakan">Instalasi</a> &nbsp;·&nbsp;
  <a href="#akses-akun">Akses akun</a>
</p>

> **Untuk pembaca:** cerita empat halaman juga tersedia sebagai [HTML mandiri](docs/PeluangAI.html). Jika salinan yang kamu terima hanya berisi dokumentasi, tidak perlu menjalankan perintah instalasi. Untuk menjalankan aplikasi, pastikan `peluang`, `apps/` dan `db/` tersedia.
>
> **Untuk pengguna dan tim teknis:** [Panduan per peran](docs/penggunaan.md) · [Operasi server](apps/api/README.md) · [Kontrak API](docs/api.md) · [Kamus data](docs/data.md) · [Matriks uji](docs/test_matrix.md) · [Status dan batas fitur](docs/STATUS.md)

## Fitur utama

Rani perlu **300 nasi kotak** untuk acara kampus. Satu dapur hanya sanggup membuat 180. Dengan izin Rani, dapur kedua bisa mengambil 120 sisanya. Keduanya tahu berapa yang harus dimasak, kapan harus siap, dan berapa tarif yang disepakati.

| Saat kamu ingin… | Yang bisa kamu lakukan di PeluangAI |
| :--- | :--- |
| Memesan dalam jumlah besar | Tulis kebutuhan sekali, hitung batas belanja, lalu pilih satu penyedia atau izinkan pembagian. |
| Mengisi jadwal produksi yang kosong | Pasang tarif dan kapasitas, lihat permintaan yang cocok, lalu nyatakan minat tanpa langsung terikat. |
| Bertanya sebelum membuat draf | Buka **Asisten AI → Tanya asisten** untuk membahas pesanan dan kapasitas usaha, lalu ajukan pertanyaan lanjutan. |
| Memahami hasil pencocokan | Minta **Asisten AI** memeriksa rincian yang kurang dan menjelaskan kandidat yang memenuhi syarat. |
| Menawar harga | Penyedia bisa menurunkan tarif untuk bagiannya. Pemesan membandingkan total dan sisa anggaran sebelum semua pihak menyetujui ulang. |
| Menyetujui biaya | Tinjau jumlah, tarif, dan total per bagian. Pesanan belum bisa dikonfirmasi jika kapasitas kurang atau anggaran terlampaui. |
| Memeriksa hasil | Terima tiap bagian, minta perbaikan, atau catat kendala. Pesanan selesai setelah semua bagian diterima. |

**Keputusan tetap di tangan pengguna.** Hanya pemesan dan penyedia yang dapat menyetujui pembagian. Pembayaran diatur langsung oleh kedua pihak di luar aplikasi.

## Teknologi

| Lapisan | Teknologi | Peran |
| :--- | :--- | :--- |
| Web | Next.js 16 · React 19 · GSAP | Formulir pesanan, ruang kerja, dan animasi interaktif |
| API | Python · FastAPI · Uvicorn | Sesi, hak akses, pencocokan, dan konfirmasi |
| Data | PostgreSQL 16 · Psycopg 3 | Riwayat pesanan dan reservasi kapasitas dalam satu transaksi |
| Asisten AI | DeepSeek V4.1 Flash lewat 9Router | Percakapan seputar PeluangAI dan prioritas pertanyaan tentang draf |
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

`./peluang setup` menyiapkan `apps/api/.env` bila belum ada. Aktifkan 9Router di `127.0.0.1:20128`, isi `NINEROUTER_API_KEY` di server, lalu gunakan `PELUANG_ASSISTANT=9router` dan `NINEROUTER_MODEL=cbai/deepseek-v4.1-flash`.

Jika koneksi atau kunci bermasalah, asisten menyatakan tidak tersedia. Pengguna tetap bisa memeriksa draf dan menghitung pembagian secara manual. [Panduan konfigurasi AI](apps/api/README.md#asisten-ai)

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

**Kalau harganya terlalu tinggi?** Misalnya, dapur pengganti meminta Rp27.000 per kotak. Dengan 180 kotak dari dapur pertama, totalnya Rp7.200.000. Lewat **Pembagian → Tawarkan harga baru**, dapur pengganti menurunkan harga 120 kotak menjadi Rp24.000 per kotak. Total baru Rp6.840.000, sisa anggaran Rp60.000. Harga khusus hanya berlaku untuk bagian itu. Rani memilih **Perbarui data** dan bisa memakai **Bandingkan dengan AI** untuk meninjau biaya. Mengirim tawaran belum berarti menyetujuinya.

## Akses akun

Setiap orang masuk dengan nama pengguna dan kata sandi sendiri. Administrator menambahkan anggota di **Akun → Tambah anggota**. Untuk bertransaksi, pemesan dan penyedia harus menggunakan akun berbeda. Pesanan, minat dan persetujuan hanya muncul setelah dibuat oleh pemilik akun terkait.

## Lisensi dan apresiasi

Belum ada lisensi terbuka untuk PeluangAI. Hubungi [pengelola proyek](https://github.com/ArrafiNurHafiz) untuk izin penggunaan atau distribusi di luar hak yang diberikan oleh ketentuan GitHub.

Terima kasih kepada komunitas [Next.js](https://nextjs.org/), [FastAPI](https://fastapi.tiangolo.com/), [PostgreSQL](https://www.postgresql.org/), dan [GSAP](https://gsap.com/). Foto antarmuka berasal dari [kontributor Unsplash yang tercantum di panduan web](apps/web/README.md#mulai-dari-beranda). Pustaka, font, dan aset pihak ketiga mengikuti lisensi masing-masing.

## Riwayat dokumentasi

- 1.0 — 2026-12-18: Panduan pengguna, operator, pengembang dan pengujian terhubung melalui [indeks dokumentasi](docs/README.md). Contoh biaya memakai skenario dua dapur.
