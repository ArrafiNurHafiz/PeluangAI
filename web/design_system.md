# Design system — PeluangAI

Versi: 0.19 | 2026-12-18 | Status: Pasar kolaborasi UMKM

## Prinsip

Utamakan layar ponsel, bahasa Indonesia sederhana, keterbacaan angka, keputusan sadar dan transparansi status. Warna dan tipografi berikut adalah asumsi reversibel, bukan identitas merek yang telah disetujui.

## Token

| Kelompok | Nama | Nilai |
|---|---|---|
| Gelap | canvas, surface, text, muted | `#10231C`, `#183229`, `#F5F9F4`, `#AEC6BB` |
| Terang | canvas, surface, text, muted | `#FBFAF4`, `#FFFFFF`, `#132F27`, `#536A60` |
| Aksi | utama, teks, fokus (terang / gelap) | `#096047` / `#8AE5B7`, putih / `#102F26`, `#087257` / `#8AE5B7` |
| Semantik | peringatan, galat (terang / gelap) | `#784300` / `#FFCC83`, `#AA2C25` / `#FFB4AB` |
| Aksen | aprikot, hijau muda, hijau malam | `#FFB35B`, `#E1F1E7`, `#102F26` |
| Tipografi | isi, judul | Inter 400–700, Aeonik 500 |
| Ukuran | navigasi, body, lead, judul utama | `13px`, `15px`, `17–22px`, judul `36–88px` |
| Spasi | 1, 2, 3, 4, 6, 8 | `4px`, `8px`, `12px`, `16px`, `24px`, `32px` |
| Radius | bidang, panel, foto, tombol | `10px`, `16px`, `32px`, `999px` |
| Kolom | lebar maksimum, margin desktop / ponsel | `1280px`, `24px` / `16px` |
| Breakpoint | tombol sejajar, tablet, desktop | `540px`, `802px`, `1018px` |
| Lapisan | globe, tekstur, teks, navigasi | `20`, `25`, `30`, `60` |
| Ruang kerja | kertas, garis, aksi, aksen muda | gunakan canvas, line, accent, tint sesuai tema |
| Sukses | terang / gelap | `#106B50` / `#77E2BE` |
| Operasional | lebar isi, panel, bidang isian, ruang dalam | `1120px`, `16px`, `10px`, `16–24px` |
| Judul operasional | halaman, bagian, subbagian | `32 / 28px`, `20px`, `16px` |
| Gerak | cepat, normal | `120ms`, `200ms` |

Gunakan token semantik, bukan nilai acak dalam komponen. Uji kontras kombinasi aktual WCAG AA sebelum persetujuan; angka belum diuji.

## Komponen dan keadaan

| Komponen | Varian dan keadaan |
|---|---|
| Tombol | utama, sekunder, bahaya; default, hover, active, disabled, loading; target sentuh minimal 44px |
| Input | teks, angka, tanggal, pilihan; default, fokus, disabled, error; label dan petunjuk selalu terlihat |
| Formulir | draf, validasi, pengiriman, sukses, gagal; kesalahan di dekat kolom dan input tetap tersimpan |
| Kartu | peluang, profil, alokasi; tampilkan sumber, tanggal, status dan angka relevan |
| Modal | konfirmasi atau pembatalan; fokus terkunci, tombol batal, Esc jika aman; kembalikan fokus |
| Tabel | riwayat dan pembagian; header jelas, overflow dapat digulir, alternatif bertumpuk di mobile |
| Navigasi | Merek, jalur pemesan dan penyedia, Asisten AI, akun; menu tambahan berupa dialog yang bisa ditutup dengan Esc. |
| Asisten AI | Ikon bintang, akses langsung dari navigasi dan kartu. Periksa data milik sendiri, tampilkan kandidat nyata atau cara mencoba lagi. |
| Percakapan | Pilihan Tanya asisten dan Periksa kebutuhan. Pertanyaan pengguna rata kanan, balasan berlabel rata kiri. Sediakan pertanyaan pembuka, kolom berlabel, status menunggu, penjelasan batas topik, kirim ulang dan percakapan baru. |
| Tawaran harga | Di Pembagian, tampilkan jumlah tetap, tarif awal dan usulan, penghematan, catatan serta dampak terhadap persetujuan. Pemesan melihat perbandingan total dan anggaran tanpa menunggu AI. |
| Akses akun | Masuk dengan nama pengguna dan kata sandi. Beri tahu bahwa administrator menyediakan akun. Tampilkan keadaan kosong bila belum ada data. |
| Beranda | Dua pilihan peran, kotak cerita pesanan, ilustrasi tiga dapur yang berbagi satu pesanan, deret kategori, panduan bertahap, kalkulator anggaran dan globe interaktif. |
| Kalkulator anggaran | Daftar produk dengan ilustrasi tinta dan lembar hitung bertepi perforasi. Pilihan aktif memiliki tanda centang atau garis bawah. Harga satuan menentukan batas belanja, bukan tarif penyedia. Teruskan isian ke draf saja. |
| Ilustrasi dapur | Tinta `#12362E`, dinding `#FFF4D9`, bayangan `#E0C59B`, daun `#79C5A0`, terakota `#F08A63` dan aksen aprikot. Jumlah tiap dapur mengikuti contoh pembagian. |
| Tautan “bareng” | Hover dan fokus keyboard mengganti penjelasan di bawah judul, tanpa menutup teks atau menggeser formulir. Klik menuju cara kerja. |
| Panduan publik | Jelaskan manfaat untuk kedua peran. Tampilkan empat langkah tanpa login. Langkah aktif menampilkan contoh di sampingnya pada desktop atau tepat di bawahnya pada ponsel. |
| Perbandingan kapasitas | Gunakan palet ilustrasi dapur. Satu bungkusan mewakili sepuluh kotak. Nyatakan jumlah terpenuhi dan kekurangan dalam teks. Pilihan jumlah dapur tidak mengubah draf. |
| Pertanyaan umum | Kelompokkan menurut pemesan, pemilik usaha, dan kesepakatan. Gunakan `details` dan `summary` yang dapat dibuka dengan keyboard. Jelaskan batas layanan dan pilihan jika pesanan belum cocok. |
| Cerita pesanan | Isian bebas sebagai titik awal draf. Simpan hanya di memori sebelum masuk. Jangan otomatis menerbitkan, memilih izin pembagian atau menebak tanggal. |
| Tema | Ikuti sistem atau pilihan terang/gelap tersimpan. Jaga kontras teks di atas foto. |
| Notifikasi | Info, sukses, peringatan, galat. Teks menjelaskan tindakan, `aria-live` sesuai urgensi. |

## Layout, aksesibilitas dan gerak

Pada ponsel gunakan navigasi bawah untuk tindakan utama dan menu tambahan untuk usaha dan akun. Target sentuh minimal 44 px. Judul ketik berhenti di “besar”; pembaca layar langsung mendapat kata akhir. Gerak masuk, kursor, guliran kategori, sorotan contoh, transisi tahap, perpindahan halaman dan globe mengikuti `prefers-reduced-motion`. Beri kendali jeda pada deret kategori. Uji 320px, zoom 200%, fokus dan kontras AA.

Masuk memasangkan foto pelaku usaha dengan formulir selebar 420 px. Ringkas pada ponsel. Sebutkan tujuan jika sesi diperlukan.

Di ruang pengguna, utamakan peluang, permintaan dan tindakan yang bisa dilakukan sekarang. Jangan tampilkan footer promosi. Gunakan panel bergaris, kelompok isian dua kolom yang dapat ditumpuk, angka tabular dan aksi berlabel. Jelaskan langkah berikutnya saat data kosong. Tampilkan selisih anggaran dalam rupiah, status tugas, persetujuan, dan tombol “Perbarui data”.

Aksi akun memakai panel buka-tutup berlabel, konfirmasi kata sandi dan pesan kesalahan di dekat kontrol. Tambah anggota hanya terlihat bagi administrator. Jelaskan bahwa mengganti sandi mengakhiri semua sesi sebelum pengguna menyimpan.

## Nada dan panduan

Gunakan kalimat singkat: “Tinjau pembagian”, “Kapasitas berubah, hitung ulang”. Jangan menjanjikan ketersediaan sebelum konfirmasi atau menampilkan hasil simulasi sebagai data nyata.

## Materi yang dibagikan

Tampilkan hanya identitas PeluangAI. Jangan pernah tampilkan merek, slogan, banner, tautan promosi atau kontrol milik alat pembuat dokumen. Aturan ini juga berlaku di bagian paling bawah halaman, judul tab, ikon, pratinjau tautan dan judul PDF. `feedback_links: false` saja tidak menghapus semua identitas alat. Terbitkan hanya konten pembaca melalui `node docs/publikasi/terbitkan.mjs`, lalu periksa hasil web dan cetak.

Gunakan contoh konkret dengan tokoh yang sama sampai akhir. Tandai simulasi, bedakan kemampuan saat ini dari usulan, dan jelaskan dampak tiap pilihan bagi kedua pihak.

## Riwayat

- 0.19 — 2026-12-18: Penawaran harga per bagian dan perbandingan biaya di Pembagian.

- 0.18 — 2026-12-16: Percakapan sementara di Asisten AI.
- 0.17 — 2026-12-16: Formulir akun individu untuk semua pengguna, tanpa pintasan ganti peran.

- 0.16 — 2026-12-16: Masuk dan berganti peran untuk lomba, penanda analisis lokal.

- 0.15 — 2026-12-15: Perbandingan kapasitas dapur dan pertanyaan umum menurut topik.

- 0.14 — 2026-12-15: Daftar produk dan lembar hitung menggantikan galeri foto. Tarif, persetujuan, dan penerimaan dijelaskan melalui pesanan Rani.

- 0.13 — 2026-12-15: Tentang PeluangAI, contoh proses dari permintaan hingga penerimaan, peran AI dan pertanyaan umum.

- 0.12 — 2026-12-15: Ilustrasi dapur menggantikan foto lengkung. Penjelasan pembagian tampil di bawah judul.

- 0.11 — 2026-12-15: Beranda dua peran dan halaman transaksi berfokus pada pesanan bersama, dengan gerak dan tema yang dapat diakses.

- 0.10 — 2026-12-15: Materi berbagi menggunakan identitas produk saja dan cerita yang dapat diikuti tanpa istilah teknis.

- 0.9 — 2026-12-15: Tambahkan menu dan halaman Asisten AI dengan akses langsung dari ponsel.

- 0.8 — 2026-12-15: Pisahkan halaman masuk, navigasi aplikasi dan panel operasional dari tata letak beranda.

- 0.7 — 2026-12-15: Pada server demo, tampilkan tombol pemesan dan penyedia serta peringatan data bersama sebelum formulir masuk biasa.

- 0.6 — 2026-12-15: Pengelolaan anggota dan kata sandi lewat panel Akun.

- 0.5 — 2026-12-15: Navigasi setelah masuk serta status keputusan dan pelaksanaan lintas sesi.

- 0.4 — 2026-12-14: Padukan judul, warna aksi, panel dan tipografi The Nile dengan globe serta navigasi Better Stack.

- 0.3 — 2026-12-14: Gunakan font, tekstur, globe, komposisi responsif dan tema dari referensi lokal. Contoh usaha bukan transaksi nyata.

- 0.2 — 2026-12-14: Adaptasi referensi Better Stack: permukaan gelap, aksen indigo, navigasi horizontal dan komposisi hero dengan lengkung.
- 0.1 — 2026-12-14: Usulan awal, menunggu tinjauan.
