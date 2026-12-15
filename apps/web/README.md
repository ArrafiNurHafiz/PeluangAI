# PeluangAI web

Antarmuka Next.js memakai API untuk sesi, akses aset, profil, slot, kebutuhan, peluang, persetujuan, pesanan, insiden dan bantuan AI. Layanan dan database harus dikonfigurasi sesuai `../api/README.md`; ketersediaan Gemini tergantung konfigurasi server.

```sh
npm ci
npm run dev
```

Dalam mode pengembangan, Next.js meneruskan `/api/v1/*` ke backend `http://127.0.0.1:8000` secara default. Jika perlu, gunakan `BACKEND_ORIGIN` dengan origin tepercaya tanpa garis miring akhir. Build privat menggunakan Nginx sebagai gerbang, tanpa `BACKEND_ORIGIN`; lihat [panduan HTTPS dan database](../api/README.md).

Untuk pengembangan lokal, konfigurasikan backend dengan `PUBLIC_ORIGIN=http://localhost:3000` dan buka web melalui origin tersebut. Untuk akses jaringan privat, sajikan web melalui HTTPS dan atur `PUBLIC_ORIGIN` backend ke origin HTTPS yang digunakan browser, termasuk port jika bukan default. Gunakan HTTPS juga untuk hubungan ke backend jika melewati jaringan yang tidak tepercaya. Batasi akses langsung ke backend dan pastikan reverse proxy meneruskan header `Origin` asli; jangan menggantinya. Backend memeriksa Origin dan `X-Requested-With`, memakai cookie HttpOnly/SameSite/Secure untuk HTTPS, serta memeriksa otorisasi administrator. Browser hanya berkomunikasi dengan origin web dan tidak menyimpan kredensial atau token di localStorage.

## Mulai dari beranda

- **Saya mau pesan** → ceritakan kebutuhan → **Susun draf**. Web mengenali beberapa istilah produk, jumlah, lokasi dan anggaran secara lokal. Ini bukan analisis AI. Tinjau isian, tentukan spesifikasi, jadwal dan izin pembagian sendiri. Tidak ada yang disimpan ke server sebelum **Simpan draf**. Memuat ulang halaman menghapus isian awal.
- **Hitung anggaran** → pilih produk dan ubah wilayah, jumlah serta batas harga per satuan → **Lanjut ke draf**. Jumlah dikalikan batas harga menjadi anggaran maksimal, bukan harga yang dijanjikan penyedia. Mengganti produk memuat rincian awal produk yang dipilih.
- **Saya punya usaha** → **Atur profil usaha** atau **Lihat peluang**. Gunakan pencarian dan filter untuk memilih permintaan yang cocok dengan kapasitas. Menu tambahan memuat profil, aset dan akun.

Foto lokal dari Unsplash: [penjual sate](https://images.unsplash.com/photo-1545038505-0d1b01370345), [nasi](https://images.unsplash.com/photo-1666239308347-4292ea2ff777), [roti](https://images.unsplash.com/photo-1672826979217-7156a305acf5), [pakaian](https://images.unsplash.com/photo-1558769132-cb1aea458c5e). Foto dan pembagian di beranda merupakan ilustrasi, bukan identitas mitra atau data pesanan aktif.

## Demo di komputer ini

Buka [Akun demo](http://localhost:3000/#akun) setelah [penyiapan server review](../api/README.md#demo-lokal-tanpa-kata-sandi). Pilih **Demo pemesan** atau **Demo penyedia**. Keluar melalui Akun untuk berganti peran, atau gunakan jendela privat untuk menjalankan kedua sesi sekaligus. Akun bersama ini hanya untuk data contoh. Instalasi permanen dan jaringan privat tetap memerlukan kata sandi.

- **Pembagian:** pilih kebutuhan 300 nasi kotak. Dua dapur menyediakan 180 dan 120 kotak. Jika rencana sudah lewat 30 menit, pemesan bisa memilih **Hitung versi baru**. Setujui versi yang sama dari kedua akun, lalu konfirmasi sebagai pemesan.
- **Peluang:** sebagai penyedia, nyatakan minat untuk 100 kotak snack rapat. Pemesan kemudian dapat menghitung pembagiannya.
- **Pesanan & tugas:** penyedia bisa menyerahkan 120 nasi kotak. Pemesan bisa menerima atau meminta revisi untuk 80 kotak snack. Pesanan 60 kotak sudah selesai.

## Asisten AI

Buka **Asisten AI** (`/#ai`) dari navigasi utama atau bilah bawah ponsel setelah masuk. Pilih draf atau kebutuhan terbit milik Anda, lalu tekan **Analisis kebutuhan**. Asisten menanyakan informasi yang kurang atau menampilkan slot yang cocok dari penyedia yang berminat. AI tidak membuat keputusan. Tombol **Minta bantuan AI** pada kartu kebutuhan tetap tersedia.

Untuk demo, masuk sebagai **Demo pemesan** dan pilih 300 nasi kotak. Setiap baris kandidat mewakili satu slot, bukan selalu penyedia yang berbeda.

## Alur penggunaan

Untuk instalasi permanen, gunakan [panduan operator](../api/README.md#instalasi-persisten-yang-direkomendasikan). Masuk di `/#akun`. Administrator membuat akun peserta melalui **Tambah anggota**. Gunakan **Ubah kata sandi** untuk mengganti sandi awal; masuk kembali pada semua perangkat.

1. Administrator membuka `/#aset`, membuat aset dengan satuan yang benar, lalu memberi akses ke akun penyedia.
2. Penyedia membuka `/#profil`, mengisi profil dan slot pada aset. Pemesan membuka `/#kebutuhan`, menyimpan draf, memeriksa kelengkapan, kemudian menerbitkan. Semua waktu dalam WIB.
3. Penyedia menyatakan minat di `/#peluang`. Jenis, spesifikasi, wilayah, satuan dan jadwal harus cocok. Pemesan menghitung versi di `/#kolaborasi`.
4. Semua pihak meninjau dan menyetujui versi dari akun masing-masing. Pemesan memilih **Perbarui data**, lalu mengonfirmasi. Perubahan kebutuhan mengharuskan perhitungan dan keputusan baru.
5. Di `/#pesanan`, penyedia menyerahkan tugas dan pemesan menerima atau meminta perbaikan. Jika ada insiden, kedua pihak menyepakati penyelesaian sebelum pemesan menutup kasusnya. Kuota yang dilepas tetap tercatat sebagai kekurangan pesanan asal. Gunakan **Buat kebutuhan terpisah** hanya jika sisa masih diperlukan. Pesanan baru tidak menutup pesanan asal.

## Pengujian browser dari `apps/web`

Gunakan database PostgreSQL sekali pakai dengan nama berakhiran `_test` dan izin membuat skema. Set `TEST_DATABASE_URL`, pasang dependensi Python di `../api/.venv`, lalu jalankan `npm ci`, `npx playwright install --with-deps chromium`, `npm run build` dan `npm test`. Untuk Chrome yang sudah ada, set `CHROME_BIN` ke path executable sebagai pengganti instalasi Chromium. Dibutuhkan Linux, OpenSSL, curl dan Podman atau `CONTAINER_ENGINE=docker`. Kosongkan port 13001, 18081, 18443. Uji membuat skema acak baru per eksekusi; gunakan database sementara, bukan database aplikasi. Akun sintetis dan sertifikat lokal hanya untuk pengujian; Gemini eksternal tidak dipanggil.
