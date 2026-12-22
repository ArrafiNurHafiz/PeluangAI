# PeluangAI web

[Indeks dokumentasi](../../docs/README.md) · [Manual pengguna per peran](../../docs/penggunaan.md) · [PRD 0.7](../../PRD.md) · [Sistem desain](../../design_system.md)

Antarmuka Next.js memakai API untuk sesi, akses aset, profil, slot, kebutuhan, peluang, persetujuan, pesanan, insiden dan bantuan AI. Ikuti [panduan server](../api/README.md) untuk menyiapkan database dan 9Router.

```sh
npm ci
npm run dev
```

Dalam mode pengembangan, Next.js meneruskan `/api/v1/*` ke backend `http://127.0.0.1:8000` secara default. Jika perlu, gunakan `BACKEND_ORIGIN` dengan origin tepercaya tanpa garis miring akhir. Build privat menggunakan Nginx sebagai gerbang, tanpa `BACKEND_ORIGIN`; lihat [panduan HTTPS dan database](../api/README.md).

Untuk pengembangan lokal, konfigurasikan backend dengan `PUBLIC_ORIGIN=http://localhost:3000` dan buka web melalui origin tersebut. Untuk akses jaringan privat, sajikan web melalui HTTPS dan atur `PUBLIC_ORIGIN` backend ke origin HTTPS yang digunakan browser, termasuk port jika bukan default. Gunakan HTTPS juga untuk hubungan ke backend jika melewati jaringan yang tidak tepercaya. Batasi akses langsung ke backend dan pastikan reverse proxy meneruskan header `Origin` asli; jangan menggantinya. Backend memeriksa Origin dan `X-Requested-With`, memakai cookie HttpOnly/SameSite/Secure untuk HTTPS, serta memeriksa otorisasi administrator. Browser hanya berkomunikasi dengan origin web dan tidak menyimpan kredensial atau token di localStorage.

## Peta implementasi web

[package.json](package.json) mendefinisikan Next.js 16, React 19, GSAP serta skrip `dev`, `build`, `start` dan `test`. Jalankan dari `apps/web`. `npm run build` membuat hasil produksi; `npm start` menyajikannya, bukan menggantikan gerbang privat. Aturan proksi ada di [next.config.js](next.config.js).

### Halaman dan fragmen URL

[app/layout.js](app/layout.js) menetapkan bahasa Indonesia, metadata dan urutan CSS. [app/page.js](app/page.js) memasang `AccountProvider` dan `Workspace` pada satu halaman `/`. Navigasi internal memakai `pushState` dan state React; pembukaan tautan langsung serta perubahan fragmen oleh browser dibaca saat pemulihan rute dan `hashchange`. Fragmen bukan endpoint server dan bukan bukti hak akses.

| Alamat | Komponen | Tanggung jawab |
|---|---|---|
| `/`, `/#beranda` | `Landing` di [landing.js](app/landing.js) | Pemilihan tujuan, isian awal, contoh kapasitas, `#tentang`, `#cara-kerja`, `#pertanyaan` dan [kalkulator](app/order-planner.js) `#anggaran`. |
| `/#masuk`, `/#akun` | `SignIn` di [page.js](app/page.js), `AccountPage` di [session.js](app/session.js) | Pemeriksaan sesi, masuk, keluar, sandi dan penambahan anggota. Setelah masuk dari `#masuk`, tujuan administrator adalah aset; anggota lain menuju permintaan. |
| `/#aset` | `AssetsPage` di [session.js](app/session.js) dan `AccessPage` di [product.js](app/product.js) | Katalog aset dan pemberian atau pencabutan hak; pembuatan aset memperbarui pilihan akses melalui `assetsVersion`. |
| `/#profil` | `ProfilesPage` | `ProfileForm` dan `Slots` untuk profil serta interval kapasitas per aset. |
| `/#kebutuhan` | `RequestsPage` | `RequestForm`, isian awal dari beranda, penyimpanan, penerbitan dan bantuan per kartu. |
| `/#peluang` | `OpportunitiesPage` | Pencarian dan filter lokal atas data API, minat per slot. |
| `/#ai` | `AssistantPage` | `Conversation` untuk obrolan sementara dan `RequestActions` untuk pemeriksaan kebutuhan. |
| `/#kolaborasi` | `PlansPage` | Versi, batas waktu, `PriceOffer`, `OfferComparison`, `PlanProgress`, keputusan dan konfirmasi. |
| `/#pesanan` | `OrdersPage` | `OrderProgress`, `TaskGuidance`, transisi tugas dan `Incidents` per tugas. |

Komponen produk tanpa tautan terpisah berada di [app/product.js](app/product.js). Lima rute tugas menerima akhiran `/<id>` berupa **ID kebutuhan** bulat positif, bukan ID pesanan, versi atau slot. `/#kebutuhan/42` membuka suntingan draf atau memfokuskan kartu. `/#ai/42` memilih pemeriksaan; bila ID tidak tersedia, pemilih dapat menampilkan kebutuhan terbit lain atau entri pertama. `/#peluang/42`, `/#kolaborasi/42` dan `/#pesanan/42` menyaring daftar sesuai ID. Fragmen tak dikenal kembali ke beranda; `#konten` khusus tautan lewati navigasi.

### Data dan batas kepercayaan

- [session.js](app/session.js) membungkus `fetch` ke `/api/v1` dengan `credentials: 'same-origin'`, `cache: 'no-store'` dan, untuk mutasi, JSON beserta `X-Requested-With: XMLHttpRequest`. Respons 204 menjadi `null`. Kegagalan membawa status HTTP dan `detail` jika berupa teks JSON. `AccountProvider` memegang status sesi. `Desk` dipasang ulang saat identitas berubah.
- [product.js](app/product.js) memisahkan pemuatan (`useData`, `State`) dan mutasi (`useAction`, `Feedback`). Setelah mutasi, halaman terkait memuat ulang data; untuk tindakan akun lain gunakan **Perbarui data**. Pengatur waktu kedaluwarsa mengubah tampilan lokal, bukan status transaksi server.
- `localTime`, `isoTime` dan `Time` menangani isian dan tampilan WIB. Anggaran kalkulator dan subtotal tawaran hanyalah pratinjau. Nilai alokasi, visibilitas data, keputusan, `can_confirm` dan reservasi ditentukan [API](../api/README.md) di server.
- Konfirmasi mengirim `Idempotency-Key` dari `crypto.randomUUID()` yang dipakai kembali lewat `sessionStorage` per nama pengguna dan ID usulan dalam tab yang sama. Sediakan konteks aman (HTTPS atau localhost). Ini bukan token sesi. `localStorage` menyimpan pilihan `peluang-theme`; isian awal dan percakapan berada di memori komponen.

### Tampilan dan aksesibilitas

[style.css](app/style.css) mengimpor [showcase.css](app/showcase.css) untuk beranda. Lihat juga [workspace.css](app/workspace.css) untuk ruang kerja, [accounts.css](app/accounts.css) untuk akun dan [product.css](app/product.css) untuk transaksi. [symbol.js](app/symbol.js) menyediakan ikon dan keadaan kosong, [kitchens.js](app/kitchens.js) ilustrasi dapur, [public/visual](public/visual/) aset lokal termasuk modul globe yang dimuat saat senggang.

Ikuti [aturan tata letak, aksesibilitas dan gerak](../../design_system.md#layout-aksesibilitas-dan-gerak). Saat mengubah halaman, periksa fokus setelah navigasi, dialog menu, status teks selain warna, kondisi memuat/kosong/galat, tema sistem serta `prefers-reduced-motion`. Cek juga keyboard, lebar 360 px dan pembesaran 200%.

## Mulai dari beranda

- **Saya mau pesan** → ceritakan kebutuhan → **Susun draf**. Web mengenali beberapa istilah produk, jumlah, lokasi dan anggaran secara lokal. Ini bukan analisis AI. Tinjau isian, tentukan spesifikasi, jadwal dan izin pembagian sendiri. Tidak ada yang disimpan ke server sebelum **Simpan draf**. Memuat ulang halaman menghapus isian awal.
- **Hitung anggaran** → pilih produk dan ubah wilayah, jumlah serta batas harga per satuan → **Lanjut ke draf**. Jumlah dikalikan batas harga menjadi anggaran maksimal, bukan harga yang dijanjikan penyedia. Mengganti produk memuat rincian awal produk yang dipilih.
- **Saya punya usaha** → **Atur profil usaha** atau **Lihat peluang**. Gunakan pencarian dan filter untuk memilih permintaan yang cocok dengan kapasitas. Menu tambahan memuat profil, aset dan akun.

Foto lokal dari Unsplash: [penjual sate](https://images.unsplash.com/photo-1545038505-0d1b01370345), [nasi](https://images.unsplash.com/photo-1666239308347-4292ea2ff777), [roti](https://images.unsplash.com/photo-1672826979217-7156a305acf5), [pakaian](https://images.unsplash.com/photo-1558769132-cb1aea458c5e). Foto dan pembagian di beranda merupakan ilustrasi, bukan identitas mitra atau data pesanan aktif.

## Asisten AI

Buka **Asisten AI** (`/#ai`) setelah masuk. Ada dua pilihan:

- **Tanya asisten**: bahas pesanan atau kapasitas usaha tanpa draf. Tekan Enter untuk mengirim, Shift+Enter untuk baris baru. Asisten menggunakan hingga empat tanya jawab terakhir, tanpa membaca pesanan Anda. Pilih **Percakapan baru** untuk menghapus konteks. Riwayat sementara hilang saat meninggalkan halaman atau memuat ulang. Jangan kirim kontak, bukti atau data rahasia.
- **Periksa kebutuhan**: pilih draf atau kebutuhan terbit milik Anda, lalu tekan **Analisis kebutuhan**. Asisten menanyakan informasi yang kurang atau menampilkan slot yang cocok dari penyedia yang berminat. AI tidak membuat keputusan. Tombol **Minta bantuan AI** pada kartu kebutuhan tetap tersedia.

Setiap baris kandidat mewakili satu slot, bukan selalu penyedia yang berbeda. Jika AI tidak tersedia, coba kembali atau lanjutkan lewat menu **Pembagian**.

## Alur penggunaan

Lihat [manual pengguna](../../docs/penggunaan.md) untuk rincian kontrol, status, batas isian dan langkah pemulihan per peran.

Untuk instalasi permanen, gunakan [panduan operator](../api/README.md#instalasi-persisten-yang-direkomendasikan). Masuk di `/#akun`. Administrator membuat akun peserta melalui **Tambah anggota**. Gunakan **Ubah kata sandi** untuk mengganti sandi awal; masuk kembali pada semua perangkat.

1. Administrator membuka `/#aset`, membuat aset dengan satuan yang benar, lalu memberi akses ke akun penyedia.
2. Penyedia membuka `/#profil`, mengisi profil dan slot pada aset. Pemesan membuka `/#kebutuhan`, menyimpan draf, memeriksa kelengkapan, kemudian menerbitkan. Semua waktu dalam WIB.
3. Penyedia menyatakan minat di `/#peluang`. Jenis, spesifikasi, wilayah, satuan dan jadwal harus cocok. Pemesan menghitung versi di `/#kolaborasi`.
4. Semua pihak meninjau dan menyetujui versi dari akun masing-masing. Pemesan memilih **Perbarui data**, lalu mengonfirmasi. Perubahan kebutuhan mengharuskan perhitungan dan keputusan baru.
5. Di `/#pesanan`, penyedia menyerahkan tugas dan pemesan menerima atau meminta perbaikan. Jika ada insiden, kedua pihak menyepakati penyelesaian sebelum pemesan menutup kasusnya. Kuota yang dilepas tetap tercatat sebagai kekurangan pesanan asal. Gunakan **Buat kebutuhan terpisah** hanya jika sisa masih diperlukan. Pesanan baru tidak menutup pesanan asal.

### Menawar sebelum konfirmasi

Di **Pembagian**, penyedia membuka **Tawarkan harga baru** pada bagian aktif, mengisi harga satuan yang lebih rendah serta catatan bila perlu, lalu memilih **Kirim tawaran**. Jumlah, jadwal dan spesifikasi tetap. Pemesan memilih **Perbarui data** untuk melihat total dan penghematan terhadap tarif profil. **Bandingkan dengan AI** membantu meninjau anggaran dan kekurangan kapasitas.

Semua pihak termasuk pengirim perlu menyetujui versi baru. **Hitung versi baru** berarti memulai lagi dari tarif profil, tanpa harga khusus maupun persetujuan sebelumnya.

## Pengujian browser dari `apps/web`

`npm test` menguji transaksi saat AI tidak tersedia, tanpa memakai kredensial operator. Untuk menguji inferensi sungguhan dengan konfigurasi 9Router server, gunakan `E2E_LIVE_AI=1 npm test`. Keduanya memakai akun uji terisolasi.

Gunakan database PostgreSQL sekali pakai dengan nama berakhiran `_test` dan izin membuat skema. Set `TEST_DATABASE_URL`, pasang dependensi Python di `../api/.venv`, lalu jalankan `npm ci`, `npx playwright install --with-deps chromium`, `npm run build` dan `npm test`. Untuk Chrome yang sudah ada, set `CHROME_BIN` ke path executable sebagai pengganti instalasi Chromium. Dibutuhkan Linux, OpenSSL, curl dan Podman atau `CONTAINER_ENGINE=docker`. Kosongkan port 13001, 18081, 18443. Uji membuat skema acak baru per eksekusi; gunakan database sementara, bukan database aplikasi. Akun sintetis dan sertifikat lokal hanya untuk pengujian; Gemini eksternal tidak dipanggil.

Lihat [matriks uji](../../docs/test_matrix.md) untuk nama skenario, perintah CI dan pengecekan manual.

## Riwayat dokumentasi

- 1.0 — 2026-12-18: Peta halaman, state klien, batas kepercayaan, aksesibilitas dan panduan pengguna per peran.
