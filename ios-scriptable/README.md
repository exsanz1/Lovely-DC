# Pasang Widget CloseBy di iPhone (100% Gratis via Scriptable)

Panduan singkat untuk menampilkan foto, coretan, dan mood pasangan langsung di Home Screen iPhone tanpa perlu Apple Developer Account.

## Prasyarat
- Pasangan sudah membuka **Web Companion PWA CloseBy** di Safari iPhone, login, dan terhubung dengan ruang kalian (via kode 6 karakter).
- Pasangan sudah menginstal aplikasi gratis **Scriptable** dari App Store.

## Langkah 1 — Tambahkan Web PWA ke Home Screen (untuk Notifikasi Push)
1. Buka URL Web Companion CloseBy (Cloudflare Pages) di **Safari** iPhone.
2. Ketuk ikon **Share** (kotak dengan panah ke atas) di bagian bawah layar.
3. Pilih **Add to Home Screen** (Tambah ke Layar Utama), lalu ketuk **Add**.
4. Buka ikon **CloseBy** dari Home Screen, masuk ke **Pengaturan** (ikon roda gigi), lalu ketuk **Aktifkan Notifikasi Push** dan pilih **Allow**.

## Langkah 2 — Salin Konfigurasi Widget
1. Masih di **Pengaturan** Web Companion CloseBy, gulir ke bagian **Setup Widget iPhone (Scriptable)**.
2. Ketuk tombol **Salin konfigurasi Scriptable** (1 klik).

## Langkah 3 — Pasang Skrip di Scriptable
1. Unduh dan buka aplikasi **Scriptable** (gratis di App Store).
2. Ketuk tombol **`+`** di pojok kanan atas untuk membuat skrip baru.
3. Salin seluruh isi file [`closeby-widget.js`](./closeby-widget.js) lalu tempel ke editor Scriptable.
4. Ganti baris `WORKER_BASE_URL`, `ROOM_ID`, `WIDGET_SECRET`, `PWA_URL`, dan `PARTNER_UID` di bagian paling atas dengan hasil salinan dari Langkah 2.
5. Ketuk judul skrip di atas lalu ganti namanya menjadi **`CloseBy`**, lalu ketuk **Done**.
6. *(Opsional)* Ketuk tombol **Play** di pojok kanan bawah untuk memastikan pratinjau widget tampil normal.

## Langkah 4 — Tambahkan Widget ke Home Screen iPhone
1. Kembali ke Home Screen iPhone, lalu tekan lama area kosong sampai ikon bergoyang.
2. Ketuk **`+`** (atau **Edit -> Add Widget**) di pojok kiri atas.
3. Cari **Scriptable**, lalu pilih ukuran:
   - **Small (2x2):** Foto/coretan penuh dengan badge mood pasangan di pojok atas dan caption di bawah.
   - **Medium (4x2):** Foto/coretan di kiri dengan nama pasangan, badge mood, caption, dan jam update di kanan.
4. Ketuk **Add Widget**, lalu ketuk widget Scriptable yang baru muncul untuk mengeditnya:
   - **Script:** pilih `CloseBy`
   - **When Interacting:** pilih `Open URL` *(widget otomatis membuka Web Companion CloseBy saat di-tap)*
5. Selesai! Widget menyimpan cache lokal di iPhone sehingga foto terakhir tetap tampil meski iPhone sedang offline atau sinyal lemah.

## Catatan Keamanan
- Skrip mengirim `WIDGET_SECRET` lewat HTTP header `X-Widget-Secret` (tidak pernah lewat URL query string).
- Jangan bagikan `WIDGET_SECRET` ke orang lain. Jika salah satu pihak melakukan **Putuskan koneksi pasangan**, akses feed widget otomatis dicabut seketika.
