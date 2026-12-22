# Kontrak API PeluangAI

Versi: 1.0 | Tanggal: 2026-12-18 | Mode B · P0 privat | [Indeks dokumentasi](README.md)

Dokumen ini mencakup **41 operasi** yang didaftarkan [aplikasi FastAPI](../apps/api/server.py). Semua jalur di tabel relatif terhadap **`/api/v1`**. Contoh alamat lokal lengkap: `http://127.0.0.1:3100/api/v1/ready`. Gunakan origin HTTPS instalasi untuk akses jaringan privat. Lihat [panduan server](../apps/api/README.md) untuk instalasi dan [PRD 0.7](../PRD.md) untuk kebutuhan produk.

[Akun](#akun-dan-kesiapan) · [Aset](#aset-dan-hak-akses) · [Profil dan slot](#profil-dan-slot) · [Permintaan dan minat](#permintaan-peluang-dan-minat) · [Usulan](#usulan-harga-dan-konfirmasi) · [Pesanan](#pesanan-tugas-dan-insiden) · [AI](#asisten-ai) · [Contoh transaksi](#contoh-transaksi-lintas-akun)

## Aturan semua operasi

- **Sesi.** Hanya pemeriksaan kesiapan dan login yang tidak memerlukan sesi. Login mengirim `Set-Cookie` untuk `peluang_session`, `Path=/`, `Max-Age=28800` (8 jam), `HttpOnly`, `SameSite=Strict`, serta `Secure` pada HTTPS. Kirim kembali cookie pada origin yang sama. Tidak ada token akses di JSON. Pisahkan sesi setiap akun; jangan mencatat cookie atau sandi.
- **Permintaan selain GET**, termasuk login, logout, tindakan tanpa isi dan kedua operasi AI, wajib membawa `Origin` yang sama persis dengan `PUBLIC_ORIGIN` (skema, host, port, tanpa garis miring penutup) dan `X-Requested-With: XMLHttpRequest`. Browser mengatur `Origin` sendiri. Konfirmasi juga memerlukan `Idempotency-Key`.
- **Format.** Kirim objek dengan `Content-Type: application/json` bila ada isi. Model masukan menolak kolom tambahan. Dalam tabel, `—` berarti tanpa isi, `?` berarti opsional, dan `T[]` berarti larik objek `T`. ID di jalur dan parameter kueri berupa bilangan bulat. Respons sukses langsung berisi JSON yang disebutkan, tanpa pembungkus `data`; `204` tanpa isi. Daftar tidak memakai paginasi.
- **Peran.** *Anggota* berarti akun mana pun yang masuk. *Pemesan* adalah pemilik permintaan. *Penyedia* memakai akun berbeda pada transaksi itu. *Peserta* usulan/pesanan berarti pemesan atau penyedia yang mendapat bagian; untuk tugas/insiden hanya pemesan dan penyedia tugas tersebut. Admin tidak otomatis menjadi peserta.
- **Angka dan waktu.** Kirim angka jumlah, tarif, anggaran dan ID di JSON sebagai bilangan bulat, bukan string, pecahan atau boolean. Jumlah dan kapasitas 1–100.000; tarif per satuan dan anggaran 0–100.000.000.000 rupiah. Gunakan `true`/`false` JSON untuk boolean. Kirim waktu ISO 8601 dengan zona, misalnya `2027-01-15T08:00:00+07:00` (WIB). Bandingkan waktu absolut, bukan teks offset. Interval mencakup awal, tidak mencakup akhir; `starts_at < ends_at`.
- **Teks bisnis.** Buang spasi tepi; jangan kirim karakter NUL. `name`, `category`, `region` masing-masing 1–120 karakter, `unit` 1–40, `specification` 1–4.000. Kolom yang boleh kosong memakai `null`, bukan string kosong.

### Membaca kegagalan

Tabel operasi mencatat kegagalan khusus. Secara umum, **401** berarti sesi tidak ada, tidak sah atau kedaluwarsa; **403** berarti header asal salah atau hak tidak cukup; **404** objek tidak ditemukan; **409** tindakan berbenturan dengan keadaan terkini; **422** masukan tidak valid, termasuk parameter, header wajib konfirmasi atau isi. Saat menerima 409, baca ulang objek dan versinya sebelum memutuskan tindakan berikutnya.

`detail` dapat berupa teks, daftar galat validasi (`loc`, `type`, `msg`, tanpa nilai masukan), atau objek `missing` untuk permintaan belum lengkap. Contoh tiga respons terpisah:

```json
{"detail":"Approvals are incomplete"}
```

```json
{"detail":[{"loc":["body","approved"],"type":"bool_type","msg":"Input should be a valid boolean"}]}
```

```json
{"detail":{"missing":["deadline","splittable"]}}
```

[Gerbang Nginx](../apps/api/private.conf.template) memberi `Cache-Control: no-store`, membatasi isi hingga 128 KiB (413), menolak `Host` yang tidak sesuai (421), serta membatasi login per IP (10/menit, lonjakan 5, lalu 429). Galat dari gerbang tidak harus berupa JSON FastAPI. Rute dokumentasi bawaan FastAPI seperti `/docs` dan `/openapi.json` bukan bagian dari `/api/v1/` yang diteruskan gerbang ke API.

## Akun dan kesiapan

Sumber: [sesi dan administrasi](../apps/api/main.py) serta [daftar pengguna](../apps/api/profiles.py). `Akun` = `{username, is_admin}`. `username` harus cocok dengan `^[A-Za-z0-9_.-]{3,64}$`. Sandi saat ini 1–1.024 karakter, sandi baru 12–1.024 karakter. Nama pengguna dan sandi tidak dipangkas otomatis.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `GET /ready` | Tanpa sesi | — | 200 `{"ready":true}` | 503 bila origin, database, tabel wajib, kolom harga khusus atau keberadaan admin gagal diperiksa. Tidak menguji AI. |
| `POST /auth/login` | Tanpa sesi | `{username, password}` | 200 `Akun` dan cookie baru | 401 kredensial salah; 429 di gerbang bila melampaui batas. |
| `GET /auth/me` | Anggota | — | 200 `Akun` | Memeriksa sesi saat ini; tidak mengembalikan ID atau memperpanjang sesi. |
| `POST /auth/logout` | Anggota | — | 204 | Mencabut sesi ini dan menghapus cookie. Pengulangan tanpa sesi sah menghasilkan 401. |
| `POST /auth/password` | Anggota | `{current_password, new_password}` | 204 | 403 sandi lama salah; 422 sandi sama; 401 bila kredensial sudah berubah saat pembaruan. Semua sesi akun dicabut, masuk kembali. |
| `GET /admin/users` | Admin | — | 200 `{id, username}[]` | 403 bukan admin. Urut nama lalu ID; gunakan `id` untuk akses aset. |
| `POST /admin/users` | Admin | `{username, password}` dengan sandi baru | 201 `Akun` | Hanya membuat anggota nonadmin. 403 bukan admin; 409 nama sudah ada. |

## Aset dan hak akses

Sumber: [aset](../apps/api/main.py), [hak akses](../apps/api/profiles.py). `Aset` = `{id, name, unit}`; `Akses` = `{asset_id, user_id}`. Untuk mengelola profil dan slot, admin sekalipun harus mendapat akses eksplisit. Aset tidak otomatis diberikan kepada pembuatnya.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `GET /assets` | Anggota | — | 200 `Aset[]` | Admin melihat semua; lainnya hanya aset yang diberikan. Urut nama lalu ID. |
| `POST /assets` | Admin | `{name, unit}` | 201 `Aset` | 403 bukan admin; 409 pasangan nama dan satuan sudah ada. |
| `GET /asset-access` | Anggota | — | 200 `Akses[]` | Admin melihat semua penugasan; anggota lain hanya miliknya. |
| `PUT /assets/{asset_id}/access/{user_id}` | Admin | — | 200 `Akses` | 403 bukan admin; 404 aset atau pengguna tidak ada. Pengulangan tidak menggandakan akses. |
| `DELETE /assets/{asset_id}/access/{user_id}` | Admin | — | 204 | 403 bukan admin; 404 aset tidak ada. Jika pasangan akses tidak ada, tetap 204. Pencabutan membatalkan usulan aktif yang memakai pasangan itu. |

## Profil dan slot

Sumber: [profil dan slot](../apps/api/profiles.py), [kolom tersimpan](../db/002_profiles.sql). `DataProfil` berisi `category`, `region`, `specification`, `rate_idr`; semuanya opsional dan boleh `null`. `Profil` menambahkan `id`, `user_id`, `asset_id`, `unit` dari aset. `Jadwal` mewajibkan `starts_at`, `ends_at`, `capacity`. `Slot` menambahkan `id`, `asset_id`, `reserved` (jumlah yang telah dipesan). `asset_id` untuk pembuatan harus positif.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `GET /profiles` | Anggota | — | 200 `Profil[]` | Hanya profil sendiri dengan akses aset yang masih aktif, urut ID. |
| `POST /profiles` | Pemegang akses | `asset_id` dan kolom `DataProfil` | 201 `Profil` | 404 aset tidak ada; 403 tanpa akses. Profil belum lengkap boleh disimpan. |
| `PATCH /profiles/{profile_id}` | Pemilik profil dengan akses | Sebagian `DataProfil` | 200 `Profil` | 404 profil tidak ada; 403 bukan pemilik atau tanpa akses. Kolom yang tidak dikirim tetap; `null` mengosongkan. |
| `GET /slots` | Pemegang akses | Kueri wajib `?asset_id=7` | 200 `Slot[]` | 403 bila tidak ada akses ke ID itu; 422 kueri tidak valid. Urut waktu mulai lalu ID. |
| `POST /slots` | Pemegang akses | `asset_id` dan seluruh `Jadwal` | 201 `Slot` | 404 aset tidak ada; 403 tanpa akses; 409 tumpang tindih pada aset yang sama. |
| `PATCH /slots/{slot_id}` | Pemegang akses | Seluruh `Jadwal`, tanpa `asset_id` | 200 `Slot` | 404 slot tidak ada; 403 tanpa akses; 409 bila `reserved > 0` atau jadwal tumpang tindih. |

Slot milik aset bersama, bukan profil individu. Dua interval yang hanya bersentuhan diperbolehkan. Kapasitas tersisa = `capacity - reserved`. Pembaruan slot atau profil yang dipakai usulan aktif membatalkan versi tersebut, bahkan bila nilai yang ditulis sama; `PATCH` profil dengan `{}` hanya membaca profil.

## Permintaan, peluang dan minat

Sumber: [permintaan dan pencocokan](../apps/api/requests_api.py). `Kebutuhan` terdiri dari sepuluh kolom: `category`, `region`, `specification`, `unit`, `quantity`, `budget_idr`, `starts_at`, `ends_at`, `deadline` (batas pemesanan), `splittable` (izin membagi). Setiap kolom boleh dihilangkan atau `null` pada draf. Jika waktunya tersedia, `deadline <= starts_at < ends_at`. Untuk terbit, seluruh kolom harus terisi dan `deadline` harus di masa depan. `false` dan anggaran `0` terhitung terisi.

`Permintaan` = `Kebutuhan` ditambah `id`, `owner_id`, `status` (`draft`, `published`, `confirmed`) dan `missing` (daftar nama kolom yang kosong). `Minat` = `{request_id, slot_id, interested}`.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `POST /requests` | Anggota | `Kebutuhan`, minimal `{}` | 201 `Permintaan` | Selalu `draft`, bahkan bila lengkap. 422 bila interval atau nilai tidak valid. |
| `GET /requests` | Anggota | — | 200 `Permintaan[]` | Milik sendiri saja, ID terbesar dahulu. |
| `GET /requests/{request_id}` | Pemesan | — | 200 `Permintaan` | 404 tidak ada; 403 bukan pemilik. |
| `PUT /requests/{request_id}` | Pemesan | Pengganti seluruh `Kebutuhan` | 200 `Permintaan` | 404 tidak ada; 403 bukan pemilik; 409 sudah dikonfirmasi. Kolom yang dilewatkan menjadi `null`; bila sudah terbit, aturan publikasi berlaku (422) dan perubahan membatalkan usulan aktif. |
| `POST /requests/{request_id}/publish` | Pemesan | — | 200 `Permintaan` dengan `published` | 404 tidak ada; 403 bukan pemilik; 409 bukan draf; 422 ada kolom kosong atau tenggat terlewati. |
| `GET /opportunities` | Anggota | — | 200 `{items, empty_reason}` | Hanya kecocokan untuk akun ini. Bila kosong, `items: []` dan alasan berupa teks; bila ada hasil, alasan kosong bernilai `null`. |
| `POST /requests/{request_id}/interests/{slot_id}` | Penyedia cocok | — | 201 `Minat`, `interested: true` | 404 permintaan atau slot tidak ada; 403 bila tidak cocok, termasuk permintaan sendiri. Pengulangan yang masih memenuhi syarat tidak menggandakan minat. |
| `DELETE /requests/{request_id}/interests/{slot_id}` | Pemilik minat | — | 200 `Minat`, `interested: false` | 404 permintaan atau slot tidak ada; 409 bukan `published`; 403 pemesan atau tidak punya minat itu. Penarikan membatalkan usulan aktif permintaan. |

**Kecocokan** memerlukan permintaan orang lain yang terbit dan belum melewati tenggat, profil lengkap dengan akses aktif, kategori/wilayah/spesifikasi/satuan sama tanpa membedakan kapital, slot mencakup seluruh interval dan kuota tersisa positif. Tidak harus cukup untuk seluruh jumlah atau sesuai anggaran. Menyatakan minat belum memesan kuota.

Setiap elemen `items` memuat `id` permintaan, seluruh `Kebutuhan`, `profile_id`, `asset_id`, `asset_name`, `slot_id`, `slot_starts_at`, `slot_ends_at`, `available`, `rate_idr`, `interested`, `source: "internal"` dan `reason`. Satu slot dapat muncul untuk beberapa profil; minat terikat pada permintaan, akun dan slot, bukan ID profil.

## Usulan, harga dan konfirmasi

Sumber: [perencanaan](../apps/api/planning.py), [aturan pembatalan](../db/004_planning.sql) dan [harga khusus](../db/005_price_offers.sql). Gunakan **`id` usulan**, bukan nomor `version` atau ID permintaan, pada operasi versi tertentu.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `POST /requests/{request_id}/proposals` | Pemesan | — | 201 `Usulan` | 404 permintaan tidak ada; 403 bukan pemilik; 409 belum terbit, sudah dikonfirmasi atau lewat tenggat. Tetap membuat versi bila kandidat kosong atau biaya berlebih. |
| `GET /proposals` | Anggota | — | 200 `Usulan[]` | Semua versi yang melibatkan akun ini, ID terbesar dahulu. |
| `GET /proposals/{proposal_id}` | Peserta usulan | — | 200 `Usulan` | 404 tidak ada; 403 bukan peserta. |
| `POST /proposals/{proposal_id}/offers` | Penyedia teralokasi | `{slot_id, rate_idr, note?}` | 201 `Usulan` baru dari sisi penyedia | 404 usulan tidak ada; 403 bukan penyedia bagian itu; 409 versi tidak aktif; 422 tarif tidak lebih rendah dari tarif terkini. |
| `POST /proposals/{proposal_id}/decision` | Peserta usulan | `{approved}` boolean | 200 `Usulan` | 404 tidak ada; 403 bukan peserta; 409 tidak aktif; 422 selain boolean. Memperbarui keputusan akun ini; `false` membatalkan versi. |
| `POST /proposals/{proposal_id}/confirm` | Pemesan | —; header `Idempotency-Key` wajib | 200 `{order_id}` | 404 usulan tidak ada; 403 bukan pemesan; 422 kunci hilang atau panjang salah; 409 konflik kunci, pesanan sudah ada, versi tidak aktif atau syarat belum terpenuhi. |

### Membaca usulan

- **Semua peserta:** `id`, `request_id`, `version`, `status` (`active`, `invalid`, `expired`, `confirmed`), `expires_at`, `created_at`, `owner_id`, `shortage` (jumlah kurang), `is_owner`, `can_confirm`, `allocations`, `decisions` dan salinan `Kebutuhan` versi itu kecuali `budget_idr` untuk penyedia.
- **Pemesan:** melihat seluruh alokasi dan keputusan, `budget_idr`, `total_idr`, `over_budget_idr` (minimal nol), `savings_idr` (penghematan dari tarif profil). Penyedia hanya menerima alokasi dan keputusan sendiri; keempat angka biaya agregat itu tidak dikirim dan `can_confirm` selalu `false`.
- **Alokasi:** `{slot_id, provider_id, quantity, rate_idr, profile_rate_idr, note}`. Tarif profil pembanding dan catatan dapat `null`. **Keputusan:** `{user_id, approved, decided_at}`. Belum ada entri berarti belum memutuskan.

### Versi dan kelayakan

1. Server memilih kandidat cocok yang berminat. Per slot, ambil tarif terendah, lalu ID penyedia dan ID profil terkecil bila seri. Urutkan slot terpilih menurut tarif lalu ID slot. Bila boleh dibagi, isi kebutuhan berurutan. Bila tidak, pilih satu slot termurah yang cukup; jika tak ada yang cukup, gunakan satu slot berkapasitas tersisa terbesar dan laporkan kekurangan. Tanpa kandidat, kekurangan sama dengan seluruh jumlah.
2. Tiap perhitungan baru atau tawaran mengganti versi aktif dengan ID baru tanpa keputusan. Masa berlaku sampai 30 menit sejak pembuatan versi atau `deadline`, mana yang lebih awal. `expired` dihitung saat dibaca. Perubahan syarat, penolakan, penarikan minat, hilangnya akses atau kapasitas yang tak lagi cukup dapat membuat versi `invalid`.
3. Tawaran menerima `slot_id` positif hingga 2⁶³−1 dan tarif lebih rendah, termasuk nol. `note` opsional, maksimal 300 karakter setelah pemangkasan; kosong disimpan sebagai `null`. Jumlah, syarat dan bagian lain tetap. Tarif profil asal tetap menjadi pembanding, termasuk setelah beberapa penurunan. **Menghitung ulang dari permintaan memakai tarif profil lagi**, bukan harga khusus. Menawar tidak sama dengan menyetujui.
4. `can_confirm` adalah hasil pemeriksaan saat dibaca. Server memeriksa kembali versi aktif, waktu, kecocokan, kapasitas, jumlah tepat tanpa kekurangan, satu alokasi bila tidak boleh dibagi, total sesuai perkalian jumlah dan tarif, total tidak melebihi anggaran, serta persetujuan pemesan dan setiap penyedia pada versi yang sama.

### Idempotensi konfirmasi

Pilih kunci unik **1–128 karakter per pemesan** untuk satu konfirmasi. Simpan bersama ID usulan sampai hasil diketahui. Jika koneksi putus setelah pengiriman, ulangi dengan **akun, ID usulan dan kunci yang sama**. Bila berhasil sebelumnya, server mengembalikan `order_id` semula tanpa memeriksa ulang keaktifan versi yang sudah dikonfirmasi. Kunci yang sudah dipakai untuk usulan lain oleh pemesan itu menghasilkan 409; mengganti kunci untuk permintaan yang sudah dikonfirmasi juga 409.

Konfirmasi mengunci data dan membuat satu pesanan, satu reservasi dan satu tugas per alokasi dalam satu transaksi. Jika gagal, perubahan dibatalkan. Bila berhasil, permintaan dan usulan menjadi `confirmed`; usulan lain yang kekurangan kuota akibat reservasi ini menjadi `invalid`. Jangan mengulangi pembuatan versi untuk memeriksa apakah konfirmasi berhasil.

## Pesanan, tugas dan insiden

Sumber: [pelaksanaan pesanan](../apps/api/planning.py). `Pesanan` berisi `id`, `request_id`, `owner_id`, `status` (`active` atau `completed`), `created_at`, `is_owner`, `proposal_id`, `version`, `category`, `region`, `specification`, `unit`, `starts_at`, `ends_at` sesuai versi konfirmasi, serta `tasks`. Pemesan melihat semua tugas; penyedia hanya tugas sendiri, termasuk pada respons tindakan.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `GET /orders` | Anggota | — | 200 `Pesanan[]` | Hanya pesanan yang melibatkan akun ini, ID terbesar dahulu. |
| `GET /orders/{order_id}` | Peserta pesanan | — | 200 `Pesanan` | 404 tidak ada; 403 bukan peserta. |
| `POST /tasks/{task_id}/transition` | Sesuai tindakan | `{action}` | 200 `Pesanan` | 404 tugas tidak ada; 403 pelaku salah; 409 ada insiden terbuka atau urutan tidak sah; 422 tindakan tidak dikenal. |
| `POST /tasks/{task_id}/incidents` | Peserta tugas | `{description, completed_quantity, resolution}` | 201 `Insiden` | 404 tugas tidak ada; 403 bukan peserta; 409 tugas diterima/dibatalkan, jumlah selesai melebihi tugas atau insiden lain masih terbuka. |
| `GET /tasks/{task_id}/incidents` | Peserta tugas | — | 200 `Insiden[]` dengan dua penanda persetujuan | 404 tugas tidak ada; 403 bukan peserta. Urut ID menaik. |
| `POST /incidents/{incident_id}/approve` | Peserta tugas | — | 200 `{id, status: "open"}` | 404 tidak ada; 403 bukan peserta; 409 sudah selesai. Pengulangan saat terbuka tidak menggandakan persetujuan. |
| `POST /incidents/{incident_id}/resolve` | Pemesan | — | 200 `Pesanan` | 404 tidak ada; 403 bukan pemesan; 409 sudah selesai, persetujuan belum lengkap atau kuota gagal dilepas. |

**Tugas** berisi `{id, provider_id, quantity, status, slot_id, released, original_quantity, has_open_incident}`. `original_quantity` adalah jumlah saat konfirmasi dan `released` adalah kuota yang sudah dilepas. Tindakan berikut berlaku bila tidak ada insiden terbuka pada tugas tersebut:

| `action` | Pelaku | Status asal | Hasil |
|---|---|---|---|
| `submit` | Penyedia tugas | `assigned` atau `revision` | `submitted` |
| `revise` | Pemesan | `submitted` | `revision` |
| `accept` | Pemesan | `submitted` | `accepted` |

**Insiden** memuat `id`, `task_id`, `created_by`, `description`, `completed_quantity`, `resolution`, `status` (`open` atau `resolved`), `created_at`. Deskripsi dan usulan penyelesaian masing-masing 1–4.000 karakter setelah pemangkasan; jumlah selesai 0–100.000 dan tidak melebihi jumlah tugas saat itu. Hanya daftar insiden yang menambahkan boolean `requester_approved` dan `provider_approved`. Membuka insiden tidak otomatis menyetujui penyelesaian.

Setelah kedua pihak menyetujui, pemesan menyelesaikan insiden. Server melepas selisih jumlah tugas dan jumlah selesai. Jika ada hasil, `quantity` menjadi jumlah selesai dan tugas menjadi `submitted` untuk diperiksa. Jika nol, tugas menjadi `cancelled` dan `quantity` tetap menunjukkan jumlah tugas sebelumnya. **Pesanan hanya menjadi `completed` bila semua tugas `accepted` dan tidak ada kuota yang dilepas.** Penanganan sisa pekerjaan bersifat manual, tanpa pengalihan otomatis.

## Asisten AI

Sumber: [kontrak agen](../apps/api/agent_api.py) dan [konfigurasi penyedia](../apps/api/README.md#asisten-ai). Kedua operasi memakai sesi dan header mutasi, mengirim `Cache-Control: no-store` saat sukses dan tidak mengubah transaksi. **Periksa `status` di JSON walaupun HTTP 200.** Tidak ada peralihan penyedia otomatis.

| Operasi | Pelaku | Masukan | Sukses | Syarat atau kegagalan khusus |
|---|---|---|---|---|
| `POST /agent/chat` | Anggota | `{message, context?}` | 200 `{status, answer, context}` | 409 konteks tidak sah atau kedaluwarsa; 422 format tidak valid. Tidak perlu ID permintaan. |
| `POST /agent/turn` | Pemesan | `{request_id, proposal_id?}` | 200 `Analisis` | 404 permintaan tidak ditemukan **atau bukan milik akun**; 409 ID bukan versi harga khusus aktif permintaan itu atau versi berubah saat dibandingkan. |

### Percakapan

`message` wajib 1–1.000 karakter setelah pemangkasan. Hindari karakter kontrol (tab dan baris baru LF diizinkan), kontak, URL dan rahasia. `context` boleh hilang atau `null` untuk percakapan baru, maksimal 24.000 karakter bila dikirim. Contoh:

```json
{"message":"Apakah dua dapur boleh berbagi pesanan 300 kotak?"}
```

- `ok`: tampilkan `answer` dan kirim kembali string `context` persis seperti diterima untuk pertanyaan lanjutan. Isinya mencakup hingga empat pasang percakapan terakhir, bertanda tangan, **bukan terenkripsi**. Jangan menyimpannya di log. Konteks terikat sesi dan proses API; setelah 409, mulai tanpa konteks.
- `refused`: topik atau jawaban ditolak, misalnya berisi data privat atau instruksi untuk mengubah aturan. `unavailable`: layanan belum tersedia, coba lagi. Pada keduanya `context` bernilai `null`; pertahankan konteks `ok` terakhir, jangan menambahkan percakapan yang gagal.
- Chat hanya memakai 9Router. Pesan dan riwayat yang lolos pemeriksaan awal dikirim ke model; calon jawaban diperiksa sebelum ditampilkan. Chat tidak membaca data pesanan dan tidak menyimpan riwayat ke database.

### Analisis kebutuhan dan harga

ID masukan positif hingga 2⁶³−1; `proposal_id` boleh `null`. `Analisis` berisi `status` (`ok` atau `unavailable`), `request_id`, `questions` (larik teks), `explanation` (teks), `candidates` (larik `{slot_id, provider_id, profile_id, capacity, rate_idr}`), `can_retry` (boolean) dan **hanya untuk perbandingan** `proposal_id`.

- Tanpa tawaran aktif, kirim misalnya `{"request_id":41}`. Pada draf, server menanyakan kolom yang kurang; pada permintaan terbit, server mencari kandidat berminat dan layak. `capacity` berarti sisa slot, bukan jumlah alokasi. Pada permintaan terkonfirmasi, arahannya melihat pesanan. Model memprioritaskan pertanyaan dari nama kolom kosong dan agregat pencarian, bukan menentukan kandidat atau menghitung biaya.
- Bila ada harga khusus aktif, server otomatis membandingkannya. Kirim `proposal_id` untuk memastikan versi yang dimaksud. Model menerima total awal, total baru, anggaran, kekurangan dan `can_confirm`, bukan identitas atau catatan. `questions` dan `candidates` kosong karena server memakai versi tersimpan. Chat dan perbandingan harga memerlukan 9Router; analisis biasa juga mendukung penyedia lain jika dikonfigurasi eksplisit.
- Waktu tunggu AI dibatasi 45 detik per putaran. Analisis membatasi pemanggilan alat hingga delapan, termasuk maksimal dua pencarian alternatif, dan paling banyak satu percobaan ulang untuk gangguan sementara. Pada `ok`, `can_retry` bernilai `false`. Jika AI gagal, kandidat kosong dan `can_retry: true`; pertanyaan draf yang belum terisi tetap tersedia. Contoh respons kegagalan perbandingan:

```json
{
  "status": "unavailable",
  "request_id": 41,
  "proposal_id": 83,
  "questions": [],
  "explanation": "AI belum tersedia. Rincian harga tetap bisa diperiksa di Pembagian.",
  "candidates": [],
  "can_retry": true
}
```

## Contoh transaksi lintas akun

ID dan waktu berikut ilustratif. Gunakan ID hasil operasi masing-masing, sesuaikan tenggat agar masih di masa depan dan kirim header sesi yang sesuai. Setiap blok JSON masukan di bawah dikirim terpisah.

**1. Siapkan dua penyedia.** Admin membuat dua aset bersatuan `kotak`, lalu memberi akses kepada akun berbeda. Penyedia pertama membuat profil di `/profiles` dan slot di `/slots` untuk aset 7:

```json
{"asset_id":7,"category":"Nasi kotak","region":"Bandung","specification":"Ayam bakar, sambal terpisah","rate_idr":22000}
```

```json
{"asset_id":7,"starts_at":"2027-01-15T07:00:00+07:00","ends_at":"2027-01-15T12:00:00+07:00","capacity":180}
```

Penyedia kedua menggunakan aset lain, dengan kategori, wilayah, spesifikasi dan jadwal sama, tarif 27.000 dan kapasitas 120. Misalkan slot mereka masing-masing 51 dan 52.

**2. Terbitkan permintaan.** Pemesan membuat draf di `/requests`:

```json
{
  "category": "Nasi kotak",
  "region": "Bandung",
  "specification": "Ayam bakar, sambal terpisah",
  "unit": "kotak",
  "quantity": 300,
  "budget_idr": 6900000,
  "starts_at": "2027-01-15T08:00:00+07:00",
  "ends_at": "2027-01-15T11:00:00+07:00",
  "deadline": "2027-01-14T16:00:00+07:00",
  "splittable": true
}
```

Jika hasilnya `id: 41` dan `missing: []`, pemesan mengirim POST tanpa isi ke `/requests/41/publish`. Kedua penyedia membaca `/opportunities` lalu masing-masing mengirim POST tanpa isi ke `/requests/41/interests/51` dan `/requests/41/interests/52` dari sesinya sendiri.

**3. Bandingkan versi.** Pemesan mengirim POST ke `/requests/41/proposals`. Misalkan ID usulan 82. Total Rp7.200.000 melebihi anggaran sebesar Rp300.000. Penyedia kedua mengirim tawaran ke `/proposals/82/offers`:

```json
{"slot_id":52,"rate_idr":24000,"note":"Harga khusus untuk 120 kotak."}
```

Misalkan versi baru ber-ID 83. Pemesan memuat ulang usulan: total Rp6.840.000, hemat Rp360.000, sisa anggaran Rp60.000. Untuk membandingkan versi itu melalui `/agent/turn`, kirim:

```json
{"request_id":41,"proposal_id":83}
```

**4. Setujui dan konfirmasi.** Pemesan dan kedua penyedia masing-masing mengirim `{"approved":true}` ke `/proposals/83/decision` dari sesinya. Setelah pemesan membaca `can_confirm: true`, ia mengirim POST tanpa isi ke `/proposals/83/confirm` dengan cookie sesi dan header berikut untuk mode lokal:

```http
Origin: http://127.0.0.1:3100
X-Requested-With: XMLHttpRequest
Idempotency-Key: pesanan-41-usulan-83-01
```

Contoh hasil pertama dan pengulangan dengan kunci sama:

```json
{"order_id":95}
```

**5. Serahkan dan periksa.** Baca `/orders/95` untuk ID tugas. Pada `/tasks/110/transition`, misalnya, penyedia mengirim `{"action":"submit"}` lalu pemesan mengirim `{"action":"accept"}` atau `{"action":"revise"}`. Jika tugas lain berjumlah 120 kotak hanya dapat dipenuhi sebagian, salah satu pesertanya bisa membuka insiden di `/tasks/111/incidents` sebelum penerimaan:

```json
{"description":"Sebagian kemasan rusak.","completed_quantity":100,"resolution":"Serahkan 100 kotak dan lepaskan kuota 20 kotak."}
```

Jika ID insiden 12, kedua peserta masing-masing mengirim POST ke `/incidents/12/approve`, lalu pemesan ke `/incidents/12/resolve`. Periksa `released: 20`, `quantity: 100` dan `status: "submitted"` pada tugas itu. Penerimaan hasil parsial tidak menutup pesanan secara otomatis.

## Riwayat

- 1.0 — 2026-12-18: Kontrak 41 operasi P0 privat, aturan akses dan validasi, contoh konfirmasi idempoten, perbandingan harga dengan AI serta penyelesaian insiden.
