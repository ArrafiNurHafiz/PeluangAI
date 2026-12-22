# PRD — PeluangAI

Versi: 0.7 | Tanggal: 2026-12-18 | Status: Dasar disetujui; implementasi bertahap

Sumber: `PeluangAI-Dokumentasi -1-.md`, spesifikasi implementasi 1.0. Seluruh perilaku berikut adalah rencana, bukan klaim implementasi atau hasil uji. Ringkasan dan keputusan terbuka: `docs/interview_notes.md`.

## 1. Ringkasan & Tujuan

Membantu pemesan dan penyedia mikro membagi permintaan yang melampaui kapasitas satu penyedia, melalui pencocokan, perhitungan yang dapat diperiksa, persetujuan tiap pihak dan pelaksanaan yang tercatat.

## 2. Masalah yang Diselesaikan

Pencarian mitra, penyamaan mutu dan koordinasi pembagian secara manual diduga memakan waktu dan menyebabkan peluang hilang. Ini hipotesis; bukti lapangan belum tersedia.

## 3. Pengguna & Persona

- **Pemesan:** menerbitkan kebutuhan, menentukan izin pembagian, meninjau rencana, mengonfirmasi dan menerima hasil.
- **Penyedia mikro:** mengelola sumber daya, slot dan tarif, menyatakan minat, memilih keputusan sendiri dan mengerjakan bagiannya.
- Satu akun dapat memiliki kedua peran pada permintaan berbeda, bukan pada transaksi yang sama. Jumlah dan tingkat teknis pengguna awal belum ditentukan.

## 4. Scope

### 4.1 In-Scope (Must-have, P0)

Profil dan ketersediaan; permintaan internal; pencarian peluang dan minat; alokasi produk terutama makanan; usulan berversi dan persetujuan independen; konfirmasi aman; pesanan dan tugas persisten; penanganan gangguan manual; riwayat terbatas sesuai hak akses. Semua fitur ini dan agen AI harus benar-benar berfungsi. Akses melalui jaringan privat menggunakan autentikasi sungguhan.

### 4.2 In-Scope (Nice-to-have, P1)

Setelah P0 stabil: skenario jasa berbasis sesi dan sewa satu hari dengan pemeriksaan konflik dan satuan. Model dirancang mendukung produk, jasa dan sewa tanpa menyatakan seluruhnya siap pada P0.

### 4.3 Out-of-Scope

Pembayaran; pencarian kontak eksternal; pesan massal; integrasi marketplace; pencarian peluang eksternal dan kerja sama berulang pada rilis awal; pengalihan atau reservasi ulang otomatis setelah konfirmasi. Tidak ada deploy atau pengumpulan kredensial dalam tahap persyaratan ini.

## 5. Kebutuhan Fungsional

| ID | Prioritas | Kebutuhan dan kriteria penerimaan |
|---|---|---|
| FR-001 | P0 | Pemilik mengelola profil sumber daya, wilayah, spesifikasi, satuan, tarif dan slot. Slot tidak valid atau tumpang tindih untuk sumber daya yang sama ditolak; draf yang belum lengkap tetap dapat disimpan. |
| FR-002 | P0 | Pemesan membuat draf kebutuhan, memeriksa ekstraksi dan informasi yang kurang, termasuk tanggal pasti serta izin pembagian, sebelum menerbitkan permintaan valid. |
| FR-003 | P0 | Penyedia melihat permintaan internal aktif yang relevan beserta sumber, waktu, alasan kecocokan dan kapasitas pribadinya; dapat menyatakan atau menarik minat. Hasil kosong menjelaskan pilihan revisi. |
| FR-004 | P0 | Sistem hanya memakai kandidat yang berminat dan memenuhi jenis, wilayah, satuan, spesifikasi, izin dan interval. Untuk biaya linear, urutkan tarif lalu ID; alokasikan sampai terpenuhi. Jika pembagian dilarang, pilih satu penyedia yang mampu atau tampilkan kekurangan. |
| FR-005 | P0 | Usulan menampilkan alokasi, tarif, total, syarat, kekurangan dan masa berlaku. Kekurangan atau total di atas anggaran menghalangi konfirmasi; perubahan syarat memerlukan persetujuan pemesan, tanpa perubahan diam-diam. |
| FR-006 | P0 | Pemesan dan setiap penyedia teralokasi memutuskan dari sesi masing-masing atas versi aktif. Revisi, penolakan atau perubahan slot menutup versi lama; seluruh pihak wajib menyetujui versi baru. Usulan berlaku 30 menit atau sampai batas pemesanan, mana lebih awal. |
| FR-007 | P0 | Hanya pemesan dapat mengonfirmasi versi siap. Server mengunci permintaan dan slot menurut ID, memvalidasi ulang keputusan, tenggat, anggaran dan kapasitas, lalu membuat pesanan, reservasi dan tugas dalam satu transaksi; kegagalan membatalkan semuanya. Pengulangan sah dengan kunci idempotensi menghasilkan pesanan yang sama. |
| FR-008 | P0 | Penyedia memperbarui tugas miliknya dari ditugaskan hingga diserahkan; pemesan menerima atau meminta perbaikan. Pesanan selesai setelah semua bagian diterima; pesanan dan tugas tetap tersedia setelah muat ulang. |
| FR-009 | P0 | Gangguan pascakonfirmasi mencatat bagian terdampak, jumlah selesai dan penyelesaian. Pengalihan diselesaikan manual dengan persetujuan pihak terdampak; tugas selesai dipertahankan dan kuota belum terpakai dilepas sesuai hasil. |
| FR-010 | P0 | Agen meminta klarifikasi, menggunakan kandidat nyata dari alat dan menjelaskan hasil terstruktur. Ketika AI atau alat gagal, draf tetap dapat dibaca, pengguna dapat mencoba ulang, dan versi lama yang tidak sah tidak dapat dieksekusi. Agen tidak dapat menyetujui atau mengonfirmasi atas nama pengguna. |
| FR-011 | P0 | Peserta melihat riwayat dan data sesuai peran. Penyedia tidak melihat kontak, catatan privat atau rincian margin penyedia lain; rincian pengantaran dibatasi pada pihak terkonfirmasi yang memerlukannya. |
| FR-012 | P1 | Untuk jasa, server memeriksa kapasitas tiap sesi; untuk sewa satu hari, ketersediaan mencakup periode hingga pengembalian tercatat. Konflik slot ditolak. |
| FR-013 | P0 | Hanya akun bersandi dengan sesi individual. Tidak ada jalur masuk bersama, pembuatan mitra sintetis atau penyemaian pesanan. Minat, keputusan dan serah terima harus dilakukan oleh pihak terkait dan tersimpan setelah restart. |
| FR-014 | P0 | Asisten menggunakan `cbai/deepseek-v4.1-flash` melalui 9Router. Kunci kosong atau kegagalan layanan menghasilkan status tidak tersedia dan opsi coba lagi, tanpa simulasi atau pengalihan otomatis. Biaya dan kapasitas dihitung server. |
| FR-015 | P0 | Anggota dapat mengobrol tanpa draf dan bertanya lanjut tentang penggunaan PeluangAI, pemesanan dan pemenuhan pesanan UMKM. Topik lain, permintaan campuran dan upaya mengubah aturan ditolak tanpa masuk ke konteks berikutnya. Percakapan baru memulai konteks kosong. Obrolan tidak membaca data transaksi atau melakukan tindakan. |
| FR-016 | P0 | Penyedia dapat menurunkan tarif untuk jumlah yang dialokasikan kepadanya pada versi aktif. Jumlah, spesifikasi, waktu, tarif profil dan alokasi lain tetap. Tawaran membuat versi baru tanpa persetujuan. Pemesan dapat membandingkan biaya dengan tarif profil, meminta bantuan AI dan memeriksa anggaran sebelum semua pihak menyetujui ulang. |

## 6. Kebutuhan Non-Fungsional

| ID | Kebutuhan dan kriteria penerimaan |
|---|---|
| NFR-001 | Identitas, kepemilikan dan otorisasi ditegakkan server pada setiap operasi dan pemanggilan alat. Permintaan tanpa hak ditolak; keputusan memakai identitas sesi, bukan identitas pilihan klien. |
| NFR-002 | Server memvalidasi jumlah bulat positif maksimal 100.000, anggaran maksimal Rp100 miliar, rupiah bulat 64-bit, satuan konsisten, interval valid dan kapasitas terpesan 0 sampai kapasitas awal. Waktu server UTC; tampilan WIB; slot awal inklusif, akhir eksklusif. |
| NFR-003 | Konflik versi atau kapasitas menghasilkan 409; masukan tidak valid 422; akses terlarang 403. Konfirmasi bersamaan tidak menghasilkan reservasi berlebih atau pesanan ganda. |
| NFR-004 | Kunci API hanya di server. Konteks agen minimal; kontak dan bukti pribadi tidak dikirim ke model. Log menyimpan ringkasan tanpa kontak pribadi. Retensi data nyata diputuskan sebelum peluncuran publik. |
| NFR-005 | Antarmuka mengutamakan ponsel; label terlihat, status tidak bergantung pada warna, fokus keyboard, `aria-live` dan target sentuh minimal 44 px. Periksa lebar 360 px dan pembesaran 200%. |
| NFR-006 | Catat identitas operasi, durasi dan kode hasil alat; maksimum delapan panggilan alat dan dua pencarian alternatif per putaran, satu percobaan ulang gangguan sementara. Tidak ada kandidat fiktif. |
| NFR-007 | Data sintetis hanya di lingkungan pengujian terisolasi. Uji pemulihan cadangan pada basis data terpisah sebelum mengandalkannya. |

## 7. Alur Pengguna

Profil dan slot → draf kebutuhan → publikasi → pencarian dan minat → perhitungan → pemeriksaan dan persetujuan versi → konfirmasi atomik → tugas dan penerimaan. Penolakan sebelum konfirmasi memicu perencanaan ulang; gangguan sesudahnya ditangani melalui kasus terpisah secara manual.

## 8. Model Data (ringkas)

Rancangan mencakup akun, profil, slot, permintaan, minat, versi usulan, alokasi, keputusan, pesanan, reservasi, tugas, insiden, operasi idempotensi dan peristiwa. Satu permintaan memiliki maksimal satu pesanan terkonfirmasi dan satu usulan aktif; satu keputusan terbaru per aktor per usulan; satu tugas dan reservasi per slot per pesanan. Rincian skema mengikuti dokumen sumber dan perlu diverifikasi saat desain teknis.

## 9. Autentikasi & Otorisasi

Akses jaringan privat menggunakan autentikasi sungguhan dan sesi terpisah, bukan login demo. Server memeriksa identitas sesi, kepemilikan dan hak akses pada setiap operasi. Administrator mengelola aset bersama dan hak aksesnya; kapasitas aset yang sama tidak boleh dihitung ganda. Autentikasi publik dan retensi data nyata belum diputuskan. Pemesan mengendalikan permintaannya sendiri; penyedia mengendalikan profil, keputusan dan tugasnya sendiri. Agen tidak berwenang mengambil keputusan manusia. Satu orang tidak dapat menjadi pemesan dan penyedia pada transaksi yang sama.

## 10. Integrasi & Dependensi

Next.js untuk web, FastAPI untuk API dan aturan transaksi, PostgreSQL untuk penyimpanan, serta DeepSeek melalui 9Router untuk prioritas klarifikasi. API memakai `/api/v1`, sesi terautentikasi dan idempotensi untuk operasi yang dapat diulang.

## 11. Asumsi, Risiko & Known Issues

- Dasar PRD disetujui pengguna; keputusan terbaru mewajibkan autentikasi sungguhan di jaringan privat. Dokumen sumber bukan hasil wawancara dan temuan lapangan belum tersedia.
- Untuk P0, logistik termasuk tarif; ongkir tetap terpisah tidak digunakan.
- Administrator mengelola identitas dan akses aset bersama. Mekanisme identifikasi fisik aset yang didaftarkan ulang, autentikasi publik, retensi, sasaran uji, anggaran dan tenggat masih perlu ditetapkan.
- Usulan tidak menahan stok; kapasitas dapat berubah sebelum konfirmasi dan harus diperiksa ulang.
- Risiko AI gagal, data privat terekspos, persetujuan palsu dan reservasi ganda ditangani oleh persyaratan di atas; efektivitasnya belum diuji.

## 12. Kriteria Sukses (terukur)

- Skenario sintetis 300 kotak, Rp3 juta: A150 dan B150; setelah B mundur A150, C100 dan D50 dengan seluruh persetujuan baru. Setelah A dan B mundur, kekurangan 120 dan konfirmasi terkunci.
- Anggaran Rp2,9 juta untuk biaya Rp3 juta menampilkan selisih Rp100.000 dan memblokir konfirmasi. Versi lama, konflik kapasitas, kegagalan tugas kedua dan operasi duplikat diuji tanpa reservasi atau pesanan ganda.
- Target uji awal: median koordinasi 25% lebih singkat daripada manual; minimal satu contoh kolaborasi terverifikasi; nol alokasi berlebih, duplikasi atau eksekusi tanpa izin pada kasus P0. Ini target, bukan hasil.
- Laporkan median, ukuran sampel dan kegagalan; nilai pesanan simulasi bukan pendapatan aktual. Seluruh uji awal berstatus belum dijalankan.

## 13. Riwayat Perubahan

- 0.7 — 2026-12-18: Tawaran khusus sebelum konfirmasi dan perbandingan biaya per versi.

- 0.6 — 2026-12-16: Tanya jawab khusus PeluangAI, terpisah dari analisis kebutuhan tersimpan.
- 0.5 — 2026-12-16: Hanya akun dan pesanan nyata. Asisten menggunakan DeepSeek melalui 9Router.

- 0.4 — 2026-12-16: Demo lomba di aplikasi yang sama dengan akun sintetis dan analisis tanpa kunci.

- 0.3 — 2026-12-14: Tetapkan autentikasi sungguhan di jaringan privat, pengelolaan aset bersama oleh administrator dan ongkir termasuk tarif P0.
- 0.2 — 2026-12-14: Catat persetujuan dasar, fungsi nyata dan batas login demo tertutup.
- 0.1 — 2026-12-14: Draf awal berdasarkan spesifikasi sumber; menunggu persetujuan.
