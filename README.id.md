# Trackit

[English](README.md)

Aplikasi Android yang mencatat pengeluaranmu secara otomatis. Trackit membaca notifikasi yang memang sudah dikirim aplikasi bank dan dompet digitalmu, lalu mencatat nominalnya, toko atau orangnya, dan apakah uangnya masuk atau keluar.

Gratis dan open source. **Tanpa izin internet, tanpa akun, tanpa iklan: datamu tidak bisa keluar dari ponsel.**

![Trackit: ringkasan sebulan, pengeluaran per platform dan per toko, mode terang dan gelap](docs/screenshots.png)

## Yang bisa dilakukan

- Mencatat sendiri pembayaran, transfer, refund, biaya admin, dan tarik tunai.
- Menampilkan pengeluaran tiap bulan per hari, per platform, dan per toko atau orang.
- Tidak menghitung top up dompet digital sebagai pengeluaran, karena itu cuma uangmu yang pindah tempat.
- Menggabungkan pembayaran yang diumumkan dua aplikasi (misalnya GoPay dan Gojek) supaya dihitung sekali saja.
- Tidak pernah menebak: notifikasi yang kurang jelas menunggu keputusanmu di **Tinjau**.
- Tersedia dalam bahasa Indonesia dan Inggris, mode terang dan gelap.

**Aplikasi yang didukung:** ShopeePay, Shopee, GoPay, Gojek, DANA, OVO, LinkAja, BCA mobile, myBCA, blu, BRImo, Livin' by Mandiri, BNI Mobile Banking, wondr by BNI, BSI Mobile, BYOND by BSI, Bank Jago, Krom Bank, SeaBank, Jenius, dan Allo Bank.

> Trackit masih baru. Bank bisa mengubah teks notifikasinya kapan saja, dan beberapa format belum dicek dengan notifikasi asli. Bandingkan catatan beberapa hari pertama dengan aplikasi bankmu, dan [laporkan kalau ada yang salah](#bantu-perbaiki).

## Cara memasang

Butuh Android 8 atau lebih baru. Unduh APK hanya dari [Releases](../../releases/latest), lalu buka di ponselmu.

### Kalau diblokir Play Protect

Di beberapa negara, termasuk Indonesia, Google Play Protect menghentikan *semua* aplikasi yang bisa membaca notifikasi kalau dipasang dari browser, aplikasi chat, atau pengelola file. Pesannya kurang lebih "Aplikasi diblokir untuk melindungi perangkat Anda". Izin itu sering dipakai penipu untuk mencuri kode OTP, jadi aturannya masuk akal. Trackit ikut kena karena cara kerjanya memang membaca notifikasi.

Kamu bisa memasangnya lewat komputer:

1. Di ponsel, buka **Setelan > Tentang ponsel**, ketuk **Nomor build** 7 kali, lalu aktifkan **Debugging USB** di **Opsi pengembang**.
2. Di komputer, unduh [platform-tools](https://developer.android.com/tools/releases/platform-tools) dari Google, lalu ekstrak.
3. Sambungkan ponsel dengan kabel USB dan izinkan koneksinya di ponsel.
4. Buka terminal di folder platform-tools dan jalankan perintah ini, sesuaikan dengan lokasi APK-nya.

   ```
   adb install -r Trackit-0.4.1.apk
   ```

5. Matikan lagi debugging USB. Beberapa aplikasi bank tidak mau dibuka selama itu aktif.

Biarkan Play Protect tetap aktif. Waspadai juga siapa pun yang mengirim APK dan memintamu mematikannya, termasuk kalau APK-nya Trackit.

### Pengaturan awal

1. Buka Trackit, ketuk **Buka akses notifikasi**, lalu aktifkan untuk Trackit.
2. Kalau muncul "Setelan dibatasi": buka **Info aplikasi** Trackit, ketuk menu tiga titik, pilih **Izinkan setelan dibatasi**, lalu coba lagi.
3. Matikan pengoptimalan baterai untuk Trackit, karena beberapa ponsel menghentikannya di latar belakang.

**Android 15 atau lebih baru** menyembunyikan pesan yang mirip kode keamanan, dan kadang transaksi asli ikut tersembunyi. Pesan seperti itu muncul di Tinjau tanpa teksnya. Supaya Trackit bisa membacanya, jalankan perintah ini sekali dari komputer, lalu matikan dan nyalakan lagi akses notifikasinya:

```
adb shell cmd appops set id.trackit RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

### Memperbarui

Unduh APK yang baru, lalu pasang **di atas** versi yang sudah ada dengan cara yang sama seperti pertama kali. Catatan transaksi dan setelanmu tetap ada. Jangan hapus versi lama dulu, karena datanya ikut terhapus. Halaman unduhannya bisa dibuka dari **Setelan > Versi** di aplikasi.

## Privasi

Akses notifikasi Android mencakup semua aplikasi di ponsel, jadi kamu perlu tahu persis apa yang dilakukan Trackit:

- Trackit hanya melihat aplikasi di daftar di atas, dan masing-masing bisa kamu matikan. Yang lain diabaikan dan tidak pernah disimpan.
- Kode OTP, promo, tagihan, dan pembayaran gagal tidak disimpan.
- Nomor rekening dan nomor telepon hanya disisakan 4 digit terakhir sebelum disimpan.
- Aplikasi ini tidak punya izin internet, jadi tidak bisa mengirim apa pun. [Manifest-nya](app/src/main/AndroidManifest.xml) pendek dan bisa kamu cek sendiri.
- Data tidak ikut cadangan Android. Kalau aplikasinya dihapus, datanya ikut terhapus.

## Bantu perbaiki

Yang paling berguna adalah teks notifikasi asli. [Buat issue](../../issues/new) berisi nama aplikasi dan teksnya. **Ganti dulu nama, nomor rekening, nomor telepon, dan nomor referensinya**, karena issue bisa dilihat semua orang.

Cara build, cara mengecek keaslian APK, dan penjelasan teknis ada di [README bahasa Inggris](README.md).

## Lisensi

[MIT](LICENSE). Trackit tidak berafiliasi dengan bank atau dompet digital mana pun yang disebut di sini.
