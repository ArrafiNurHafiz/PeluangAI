# Panduan pengguna PeluangAI

Versi: 1.0 | 2026-12-18 | Akun privat · [PRD 0.7](../PRD.md)

[Indeks dokumentasi](README.md) · [Instalasi](../README.md#mulai-menggunakan) · [Panduan web untuk pengembang](../apps/web/README.md)

Gunakan alamat yang diberikan pengelola jaringan. Bagian setelah `/` pada tabel adalah pintasan di alamat tersebut. Pemesan dan penyedia bertransaksi dari **akun berbeda**. Pilihan di beranda hanya mengarahkan Anda ke pekerjaan yang sesuai, bukan mengubah hak akun.

| Tujuan | Menu dan alamat | Pengguna |
|---|---|---|
| Mencoba contoh dan kalkulator | Beranda `/` atau `/#beranda` | Semua orang |
| Masuk atau mengelola sandi | Masuk `/#masuk` · Akun saya `/#akun` | Anggota dan administrator |
| Mendaftarkan fasilitas dan membagi akses | Aset bersama `/#aset` | Administrator mengelola; anggota melihat aset yang dapat diakses |
| Menawarkan kapasitas | Profil usaha `/#profil` | Penyedia |
| Menulis dan menerbitkan kebutuhan | Permintaan `/#kebutuhan` | Pemesan |
| Menyatakan minat | Peluang `/#peluang` | Penyedia |
| Bertanya atau memeriksa kebutuhan | Asisten AI `/#ai` | Semua akun; pemeriksaan hanya untuk kebutuhan sendiri |
| Menghitung, menawar dan menyetujui | Pembagian `/#kolaborasi` | Pemesan dan penyedia terkait |
| Serah terima dan insiden | Pesanan `/#pesanan` | Pemesan dan penyedia terkait |

Pilih logo PeluangAI untuk kembali ke beranda. Di layar kecil, gunakan bilah tugas atau **Menu** untuk membuka halaman yang tidak terlihat, lalu **Tutup menu** untuk kembali. Inisial akun membuka **Akun saya**. Gunakan Tab dan **Lewati ke konten** untuk melewati navigasi. Tema **Terang**, **Sistem** atau **Gelap** tersedia antara lain di bawah beranda.

## Akun dan akses

1. Minta akun kepada administrator. Isi **Nama pengguna** dan **Kata sandi**, lalu **Masuk**. Jika sebelumnya membuka halaman privat, lanjutkan di halaman tersebut. Dari `/#masuk`, anggota menuju Permintaan dan administrator menuju Aset bersama.
2. Di **Akun saya → Ubah kata sandi**, isi sandi saat ini, sandi baru yang berbeda (12–1.024 karakter) dan konfirmasi. Pilih **Simpan kata sandi**, lalu masuk lagi di semua perangkat. Jangan bagikan sandi, termasuk melalui asisten.
3. Pilih **Keluar** sebelum meninggalkan perangkat bersama. Jika lupa sandi, hubungi pengelola; formulir ganti sandi memerlukan sandi saat ini.

### Administrator: siapkan anggota dan aset

- Di **Akun saya → Tambah anggota**, isikan nama unik 3–64 karakter (huruf Latin tanpa aksen, angka, titik, tanda hubung atau garis bawah), sandi awal dan konfirmasinya. Pilih **Buat akun anggota**. Sampaikan sandi secara pribadi dan minta anggota menggantinya.
- Di **Aset bersama**, isi **Nama aset** dan **Satuan**, lalu **Tambah aset**. Misalnya, daftarkan satu dapur dengan satuan `kotak`. Jangan mendaftarkan fasilitas fisik yang sama dua kali untuk membagi akses; kapasitasnya bisa terhitung ganda.
- Di **Hak akses aset**, pilih **Aset** dan **Pengguna**, lalu **Berikan akses**. Periksa **Anggota dengan akses**. Untuk mencabut hak, pilih kembali pasangan yang tepat dan tekan **Cabut akses**. Koordinasikan dahulu pekerjaan yang sudah dikonfirmasi; pencabutan bukan pengalihan tugas.

## Beranda: mulai tanpa menerbitkan

- **Saya mau pesan**: tulis kebutuhan hingga 500 karakter, misalnya “300 nasi kotak di Bandung, anggaran Rp6.900.000”. Pilih **Susun draf**. Web mengenali sebagian isian secara lokal, bukan melalui AI. Periksa hasilnya. **Teks asli Anda** hanya pengingat; yang tersimpan adalah isi formulir setelah **Simpan draf**. Muat ulang dapat menghilangkan isian awal.
- **Hitung anggaran** (`/#anggaran`): pilih produk, wilayah, jumlah dan batas harga per satuan. Contoh: 300 × Rp23.000 = Rp6.900.000. Ini batas belanja, bukan penawaran. Ganti produk untuk memuat nilai awal produk lain. Pilih **Lanjut ke draf** untuk membawa hasilnya ke Permintaan.
- **Saya punya usaha**: pilih **Atur profil usaha** untuk menyiapkan kapasitas atau **Lihat peluang** jika profil dan slot sudah tersedia.
- **Tentang PeluangAI** (`/#tentang`) memberi contoh kapasitas satu hingga tiga dapur. Di **Cara kerja** (`/#cara-kerja`), pilih tahap untuk melihat contoh. Buka **Pertanyaan umum** (`/#pertanyaan`) dan pilih **Pemesan**, **Pemilik usaha** atau **Kesepakatan**. Angka dan foto beranda adalah ilustrasi, bukan transaksi akun.

## Penyedia: profil dan waktu tersedia

1. Buka **Profil usaha → Tambah profil**. Pilih aset yang benar karena satuan mengikuti aset. Isi **Produk atau layanan**, **Wilayah**, **Spesifikasi** dan **Tarif per satuan (Rp)**, lalu **Simpan profil**. Profil yang belum lengkap bisa disimpan, tetapi lengkapi sebelum mencari peluang. Untuk koreksi, gunakan formulir **Ubah profil** bernomor.
2. Di bagian slot aset, isi **Mulai (WIB)**, **Selesai (WIB)** dan **Kapasitas**, lalu **Simpan slot**. Kapasitas adalah jumlah yang dapat dikerjakan selama interval tersebut, bukan per jam. Gunakan bilangan bulat 1–100.000. Waktu selesai harus setelah mulai. Slot pada aset yang sama tidak boleh bertumpang tindih; satu slot boleh mulai tepat saat slot sebelumnya berakhir.
3. Cek kapasitas yang sudah dipesan sebelum menyanggupi pekerjaan lain. Pilih **Ubah** untuk mengoreksi slot atau **Batal ubah** untuk membatalkan suntingan. Slot dengan reservasi tidak dapat diubah. Perubahan dapat membuat pembagian lama tidak berlaku.

## Pemesan: dari draf ke permintaan terbit

1. Buka **Permintaan** langsung atau lanjutkan dari beranda. Isi produk, wilayah, spesifikasi, jumlah, satuan dan **Anggaran maksimal (Rp)** untuk seluruh pesanan. Gunakan jumlah bulat 1–100.000 dan rupiah bulat 0–100 miliar. Hindari kontak atau data pribadi dalam spesifikasi yang akan dibaca penyedia.
2. Tentukan tanggal dan jam **Mulai**, **Selesai** serta **Batas pemesanan** dalam WIB. Batas adalah waktu terakhir untuk mengonfirmasi, bukan waktu pengantaran. Pilih waktu di masa depan, paling lambat saat pekerjaan mulai. Contoh untuk besok: batas 07.00, mulai 08.00, selesai 11.00.
3. Pada **Izin pembagian**, pilih **Boleh dibagi** jika beberapa penyedia boleh mengerjakan bagian berbeda. **Tidak boleh dibagi** memerlukan satu slot yang cukup untuk seluruh jumlah. **Belum dipilih** bukan persetujuan.
4. Pilih **Simpan draf**. Cari kartunya di **Kebutuhan tersimpan**. Status **Draf** belum terlihat sebagai peluang. Gunakan **Ubah draf** untuk melengkapi bagian yang kurang, simpan kembali, lalu pilih **Terbitkan kebutuhan**. Status **Diterbitkan** berarti penyedia yang cocok dapat menyatakan minat. Kapasitas belum dicadangkan.
5. Untuk koreksi sebelum konfirmasi, pilih **Ubah kebutuhan → Simpan perubahan kebutuhan**. Periksa kembali kecocokan dan hitung versi baru; persetujuan lama tidak dapat dipakai. Pilih **Batal ubah** bila tidak ingin menyimpan suntingan.

## Penyedia: mencari peluang dan menyatakan minat

Cari berdasarkan produk, wilayah, spesifikasi atau nama aset. Gunakan **Semua**, **Belum diminati** atau **Saya minati**. Buka **Mengapa cocok?** dan periksa jadwal, jumlah, sisa kapasitas serta izin pembagian. Satu permintaan bisa muncul untuk beberapa slot.

Pilih **Nyatakan minat** pada slot yang benar, lalu **Cek pembagian**. Minat belum mencadangkan kapasitas atau menjamin alokasi. Pemesan perlu menghitung rencana. Jika tidak lagi tersedia sebelum konfirmasi, pilih **Tarik minat**; tindakan ini menutup rencana aktif untuk kebutuhan tersebut. Setelah konfirmasi, gunakan prosedur insiden.

## Pembagian: tawaran, keputusan dan konfirmasi

1. **Pemesan** memilih **Lihat pembagian** dari kartu terbit atau memilih **Kebutuhan diterbitkan** di Pembagian, lalu **Hitung versi baru**. Sistem memakai slot yang cocok dan berminat, mengutamakan tarif rendah. Periksa nomor versi, waktu berlaku, jumlah per bagian, tarif, total, kekurangan dan anggaran. Rencana **Aktif** berlaku paling lama 30 menit atau sampai batas pemesanan, mana yang lebih awal. Belum ada reservasi.
2. **Penyedia** meninjau **Bagian Anda**. Jika ingin menurunkan tarif positif, buka **Tawarkan harga baru** untuk slot terkait. Isi harga satuan bulat dari Rp0 hingga kurang dari tarif saat ini dan, bila perlu, catatan maksimal 300 karakter. Periksa subtotal lalu **Kirim tawaran**. Turun dari Rp27.000 ke Rp26.000 untuk 120 kotak menghemat Rp120.000. Jumlah, jadwal, spesifikasi, tarif profil dan bagian lain tidak berubah.
3. **Pemesan** memilih **Perbarui data** untuk melihat tawaran dan penghematan terhadap tarif profil. Jika tersedia, gunakan **Bandingkan dengan AI** untuk membaca perbandingan. **Jangan memilih Hitung versi baru hanya untuk menyegarkan layar**: perhitungan ulang memakai tarif profil dan menghapus harga khusus dari rencana baru. Centang pernyataan penghitungan ulang hanya bila itu yang diinginkan.
4. **Semua pihak**, termasuk pengirim tawaran, memeriksa versi aktif yang sama dari akun masing-masing dan memilih **Setujui versi ini**. Satu penyedia yang mendapat beberapa bagian cukup mengambil keputusan sekali per versi. **Tolak versi ini** menutup versi untuk semua pihak. Setiap tawaran baru menghasilkan versi baru tanpa persetujuan.
5. **Pemesan** memilih **Perbarui data** dan memeriksa jumlah pihak yang setuju, termasuk dirinya. Jika kapasitas penuh, biaya sesuai anggaran dan seluruh keputusan lengkap, pilih **Konfirmasi pesanan** saat **Siap dikonfirmasi**. Server memeriksa ulang. Setelah **Dikonfirmasi**, buka **Pesanan** untuk melihat tugas. Pembayaran diatur langsung di luar aplikasi.

## Pesanan: penyerahan dan pemeriksaan

| Status tugas | Langkah berikutnya |
|---|---|
| Ditugaskan | Penyedia menyelesaikan bagian sesuai jumlah dan jadwal, lalu memilih **Serahkan tugas**. |
| Diserahkan | Pemesan memeriksa hasil nyata. Pilih **Terima hasil** jika sesuai atau **Minta perbaikan** jika belum. |
| Perlu perbaikan | Penyedia memperbaiki hasil lalu memilih **Serahkan tugas** lagi. |
| Diterima | Bagian ini selesai. Periksa tugas lain; penyedia hanya melihat kemajuan tugasnya sendiri. |
| Dibatalkan | Tidak ada hasil dari tugas tersebut setelah penyelesaian insiden. Periksa jumlah yang dilepas. |

Pesanan berstatus **Selesai** hanya jika semua tugas diterima dan tidak ada kuota yang dilepas. Status selesai pada satu insiden tidak sama dengan selesai pada pesanan.

### Bila ada gangguan setelah konfirmasi

1. Pemesan atau penyedia terkait membuka tugas yang belum diterima atau dibatalkan. Isi **Gangguan**, **Penyelesaian yang diusulkan** dan **Jumlah yang sudah selesai** (0 sampai jumlah tugas), lalu **Catat insiden**. Selama insiden **Terbuka**, serah terima tugas tersebut ditunda.
2. Cocokkan angka dan usulan bersama. Jika sesuai, masing-masing memilih **Setujui penyelesaian**. Setelah kedua persetujuan tercatat, pemesan memilih **Selesaikan insiden**. Jangan menyetujui jumlah yang masih diperselisihkan.
3. Jika ada hasil, tugas menjadi **Diserahkan** sebesar jumlah selesai dan perlu diperiksa pemesan. Jika nol, tugas **Dibatalkan**. Sisa kapasitas dilepas, bukan dipindahkan. Misalnya, selesai 80 dari 120 berarti 40 belum terpenuhi.
4. Bila sisa masih diperlukan, pemesan memilih **Buat kebutuhan terpisah**, mengisi sendiri kekurangannya dan menjalankan alur baru. Pesanan baru tidak menutup kekurangan pesanan asal.

## Asisten AI

- **Tanya asisten** tidak memerlukan draf. Pilih contoh atau tulis pertanyaan tentang pemesanan, kapasitas usaha atau penggunaan PeluangAI (maksimal 1.000 karakter). Enter mengirim, Shift+Enter membuat baris baru. Obrolan tidak membuka transaksi. Hingga empat pasang tanya jawab terakhir dipakai sebagai konteks. Pertanyaan di luar topik atau campuran ditolak. **Percakapan baru** membersihkan konteks; riwayat sementara hilang jika meninggalkan halaman atau memuat ulang.
- **Periksa kebutuhan → Pilih kebutuhan → Analisis kebutuhan** hanya untuk draf atau kebutuhan terbit milik sendiri. Bisa juga melalui **Minta bantuan AI** pada kartu. Periksa nomor kebutuhan sebelum menganalisis. Lengkapi sendiri isian yang kurang; daftar kandidat menghitung slot yang cocok dan berminat, bukan jumlah usaha unik.
- Jangan mengirim sandi, kontak, bukti pribadi atau informasi rahasia. AI tidak menerbitkan, menyetujui atau mengonfirmasi. Jika layanan tidak tersedia, periksa isian dan angka di **Permintaan** atau **Pembagian** secara manual.

## Mengatasi kendala

| Gejala | Yang perlu dilakukan |
|---|---|
| Pemeriksaan sesi gagal atau data tidak termuat | Pastikan alamat dan jaringan benar. Gunakan **Coba periksa sesi lagi**, **Coba muat aset lagi** atau **Coba lagi** sesuai layar. Masuk ulang bila sesi berakhir. |
| Aset tidak ada atau akses ditolak | Pastikan akun yang aktif benar. Minta administrator memeriksa pasangan aset dan pengguna. Jangan membuat aset duplikat. |
| Terbitkan kebutuhan tidak aktif | Simpan suntingan, baca daftar isian yang kurang, pastikan jadwal valid dan pilih izin pembagian secara eksplisit. |
| Peluang kosong | Pilih **Tampilkan semua** untuk menghapus pencarian dan filter, atau **Semua peluang** bila membuka tautan khusus. Periksa profil, satuan aset, spesifikasi, wilayah, kapasitas serta slot yang mencakup seluruh pekerjaan. Pastikan permintaan akun lain masih terbuka. |
| Pembagian kosong atau kapasitas kurang | Minat saja belum menghasilkan rencana. Tunggu slot yang cukup dan berminat, lalu minta pemesan menghitung ulang. Bila tidak boleh dibagi, beberapa slot kecil tidak dapat digabung. |
| Biaya terlalu tinggi | Tunggu tawaran lebih rendah atau tinjau kembali kebutuhan dan anggaran. Muat tawaran dengan **Perbarui data** sebelum memutuskan. |
| Versi **Tidak berlaku** atau **Kedaluwarsa** | Buka versi aktif terbaru. Jika tidak ada, pemesan perlu menghitung ulang dan semua pihak menyetujui lagi. Bila batas telah lewat, perbaiki dahulu jadwal kebutuhan yang masih dapat diubah. |
| Koneksi putus saat konfirmasi | Periksa **Pesanan** dan muat ulang data **Pembagian** sebelum mengulang. Jika belum tercatat dan versi yang sama masih siap, coba kembali dari tab yang sama. Jangan membuat permintaan duplikat. |
| Tombol serah terima tidak muncul | Periksa peran, status tugas dan insiden terbuka. Pilih **Perbarui data** setelah pihak lain bertindak. |

## Riwayat

- 2026-12-18 · 1.0 — Panduan akun privat, transaksi per peran, tawaran, insiden, bantuan AI dan pemulihan kesalahan.
