# Dokumentasi PeluangAI

Versi 1.3 · 2026-12-22 · Acuan [PRD 0.7](../PRD.md) · [Status implementasi](STATUS.md)

PeluangAI membantu pemesan membagi satu permintaan produk kepada beberapa usaha. Penyedia memilih apakah ingin ikut. **Menyatakan minat, menyetujui pembagian, dan memesan kapasitas adalah tiga tindakan berbeda.** Baru saat pemesan mengonfirmasi, server membuat pesanan, mencadangkan kapasitas, dan membagikan tugas.

## Mulai sesuai kebutuhan

| Saya ingin… | Buka | Hasil yang dicari |
|---|---|---|
| Memahami idenya tanpa instalasi | Cerita empat halaman: [PDF](PeluangAI.pdf) atau [HTML mandiri](PeluangAI.html) | Contoh Rani, tiga dapur, satu mitra mundur, dan biaya setelah menawar. |
| Menyusun proposal Tech League 2026 | [Draf Word](bahan-proposal.docx) · [Panduan HTML](bahan-proposal.html) | Edit sampul, isi dan lampiran di Word. Gunakan HTML untuk catatan penyunting, rubrik dan daftar periksa pengumpulan. |
| Mencoba dari komputer sendiri | [Prasyarat](../README.md#prasyarat-sistem) dan [instalasi cepat](../README.md#mulai-menggunakan) | Aplikasi lokal siap, admin bisa masuk dan membuat akun terpisah. |
| Memesan, membuka usaha atau menangani kendala | [Panduan pengguna](penggunaan.md) | Langkah tiap peran, alasan tindakan terkunci, dan cara melanjutkan. |
| Mengoperasikan instalasi privat | [Panduan operator](../apps/api/README.md) | Konfigurasi LAN, pemutakhiran, diagnosis dan [pemulihan data](../apps/api/README.md#cadangan-dan-pemulihan). |
| Mengetahui apa yang dikirim ke AI | [Alur dan batas asisten](arsitektur/arsitektur.md#kontrak-alat-agen) dan [konfigurasi](../apps/api/README.md#asisten-ai) | Kapan perlu 9Router, apa yang dihitung server, dan apa yang terjadi jika model gagal. |
| Mengembangkan antarmuka | [Panduan web](../apps/web/README.md) dan [sistem desain](../design_system.md) | Struktur halaman, perilaku navigasi, token, aksesibilitas, dan gerak. |
| Mempresentasikan empat fitur utama | [Arsitektur fitur interaktif](arsitektur/fitur-utama.html) | Peran asisten AI, pencocokan peluang, pembagian pesanan, serta negosiasi dan pelaksanaan. |
| Melacak alur lintas modul | [Arsitektur](arsitektur/arsitektur.md), [diagram interaktif](arsitektur/arsitektur.html), [peta terstruktur](arsitektur/arsitektur.json) | Lokasi aturan bisnis, jalur permintaan, dan batas kepercayaan. |
| Mengintegrasikan klien | [Referensi API](api.md) | Metode dan URL, sesi, input, respons, kesalahan, dan pengulangan konfirmasi. |
| Memeriksa penyimpanan | [Kamus data](data.md) dan [migrasi SQL](../db/) | Kolom, relasi, status, transaksi, dan batas integritas database. |
| Menilai cakupan pengujian | [Matriks uji](test_matrix.md) dan [konfigurasi CI](../.github/workflows/ci.yml) | Skenario per persyaratan, cara menguji, dan hal yang belum dibuktikan. |
| Menelusuri keputusan produk | [Ringkasan awal](interview_notes.md), [kebutuhan dan prioritas](../PRD.md#4-scope), [status terkini](STATUS.md) | Bedakan hipotesis awal, target penerimaan, kemampuan saat ini, dan keputusan terbuka. |

**Paket dokumentasi dan proyek lengkap berbeda.** Bila salinan hanya berisi materi publikasi, baca PDF atau HTML secara lokal. Panduan instalasi, tautan sumber, dan perintah pengujian membutuhkan salinan lengkap dengan `peluang`, `apps/` dan `db/`. Dokumen administrasi magang dan formulir orisinalitas di folder ini bukan masukan aplikasi atau bagian dari prosedur instalasi.

## Istilah yang menentukan keputusan

| Istilah | Arti dalam PeluangAI |
|---|---|
| Aset, profil, slot | Aset adalah sumber daya bersama, misalnya dapur. Profil menjelaskan produk dan tarif satu pemilik usaha. Slot mencatat waktu dan kapasitas **aset**, bukan kuota baru untuk setiap profil. |
| Permintaan dan peluang | Pemesan menyimpan kebutuhan sebagai draf. Setelah terbit, permintaan yang cocok terlihat sebagai peluang bagi akun lain. |
| Minat | Kesediaan penyedia untuk ikut lewat satu slot. Belum berarti mendapat bagian. |
| Usulan dan alokasi | Usulan adalah satu versi rencana. Alokasi adalah jumlah dan tarif untuk satu slot di dalam versi tersebut. Usulan belum mengurangi kapasitas. |
| Tawaran harga | Penurunan tarif oleh pemilik alokasi. Berlaku untuk jumlah yang sama pada versi baru, bukan perubahan tarif profil. |
| Keputusan dan konfirmasi | Setiap pihak memberi keputusan sendiri. Pemesan baru dapat mengonfirmasi versi aktif jika semuanya setuju, jumlah terpenuhi, dan biaya sesuai anggaran. |
| Reservasi dan tugas | Reservasi mengikat kuota slot; tugas mencatat siapa mengerjakan berapa banyak serta hasil pemeriksaannya. |
| Insiden | Kesepakatan penanganan kendala setelah konfirmasi. Pelepasan kuota tidak otomatis mencarikan pengganti atau menyelesaikan pesanan asal. |

**Batas penggunaan:** sasaran saat ini produk di jaringan privat, terutama makanan. Ongkir termasuk tarif. Pembayaran berlangsung di luar aplikasi. Tidak ada pencarian kontak atau pesanan dari marketplace. Jasa per sesi dan sewa satu hari masih P1. Angka di materi cerita, contoh dua dapur di README, dan skenario uji PRD adalah contoh berbeda, bukan data penjualan atau hasil uji lapangan.

## Cara memperbarui dokumentasi

1. Perubahan ruang lingkup dimulai dari [PRD](../PRD.md). Pertahankan ID FR/NFR dan perbarui [matriks](test_matrix.md). Gunakan [status](STATUS.md) untuk kondisi sekarang, bukan entri riwayat lama.
2. Jika mengubah alur pengguna, cocokkan panduan dengan label dan keadaan layar, lalu periksa sistem desain. Untuk perubahan layanan, cocokkan kontrak HTTP dengan handler dan skema dengan migrasi. Jangan menyebut perilaku rencana sebagai fitur tersedia.
3. Jika struktur berubah, selaraskan `arsitektur.json`, narasi dan sumber diagram. Tinjau kembali tautan relatif, fragmen judul, perintah dari direktori yang disebutkan, dan contoh biaya. Cantumkan versi, tanggal, dan riwayat.
4. Saat berbagi, pilih keluaran untuk pembaca. Jangan sertakan `.env`, `.local/`, cadangan, token, sertifikat privat, data peserta, atau laporan alat yang memuat jalur lokal.

### Diagram teknis

Untuk tampilan empat fitur, ubah [sumber arsitektur fitur](arsitektur/fitur-utama.archify.json) dan gunakan perintah di bawah dengan `fitur-utama.archify.json` dan `fitur-utama.html` di direktori yang sama. Diagram ini memetakan fungsi, bukan urutan langkah atau jumlah layanan yang harus dijalankan.

Ubah [sumber diagram](arsitektur/arsitektur.archify.json), bukan HTML. Pertahankan `meta.feedback_links: false`. Dari akar proyek, dengan Node.js dan CLI [Archify](https://github.com/tt-a1i/archify) terpasang, jalankan ketika sumber diagram berubah:

```sh
cli="${ARCHIFY_CLI:-$HOME/.agents/skills/archify/bin/archify.mjs}"
node "$cli" finalize architecture docs/arsitektur/arsitektur.archify.json docs/arsitektur/arsitektur.html --quality showcase --json
node "$cli" check docs/arsitektur/arsitektur.html --require-provenance
```

Periksa hasil validasi, pembuatan, pemeriksaan artefak dan browser pada ringkasan `finalize`. Simpan berkas `.delivery.json` bersama hasil untuk pemeriksaan asal artefak. Diagram menjelaskan hubungan komponen, bukan hasil tes transaksi.

### Cerita untuk dibagikan

Ubah [naskah](PeluangAI.archify.json), [gaya cetak dan layar](publikasi/cerita.css) atau [ilustrasi](publikasi/nasi-kotak.svg). [Skrip penerbitan](publikasi/terbitkan.mjs) memakai ID panel untuk mengelompokkan empat halaman. Jika urutan atau ID berubah, selaraskan pengelompokannya juga. [Sampul README](publikasi/sampul.svg) terpisah dari isi cerita.

Dari akar proyek lengkap, siapkan Node.js, Archify, `pdfinfo` (Poppler), dependensi web dan Chromium. Jika Chromium tersedia, tetapkan `CHROME_BIN` ke berkas eksekusinya alih-alih mengunduh browser. `ARCHIFY_CLI` dapat menunjuk ke `bin/archify.mjs` instalasi lain.

```sh
(cd apps/web && npm ci && npx playwright install chromium)
node docs/publikasi/terbitkan.mjs
```

Perintah kedua mengganti `docs/PeluangAI.html` dan `docs/PeluangAI.pdf`. Skrip menjalankan `finalize explainer`, mengambil isi pembaca, menyematkan ikon, gambar dan font lokal, lalu mencetak dengan Chromium. Ia memeriksa jumlah halaman dan beberapa jejak alat. Buka HTML tanpa jaringan dan tinjau keempat halaman PDF: pastikan tabel utuh, contoh biaya benar, tidak ada kontrol editor atau kredit promosi, dan semua aset tampil. Proses ini tidak mengunggah berkas ke layanan publik.

## Riwayat

- 1.3 — 2026-12-22: Tambah draf Word dengan sampul resmi Tech League 2026.

- 1.2 — 2026-12-22: Tambah bahan proposal teknis sesuai panduan Software Development.

- 1.1 — 2026-12-18: Tambah diagram interaktif empat fitur utama.
- 1.0 — 2026-12-18: Indeks lintas peran, istilah transaksi, cakupan paket dan prosedur penerbitan.
