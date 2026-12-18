# Panduan Gaya Kode & Kontribusi

> **Bahasa:** [Bahasa Indonesia](CONTRIBUTING.id.md) | [English](../CONTRIBUTING.md)

Dokumen ini merangkum aturan resmi dari [CONTRIBUTING.md](../CONTRIBUTING.md) dalam bahasa Indonesia agar mudah diikuti oleh kontributor. Aturan di repo ini memang ketat—tujuannya supaya basis kode yang besar tetap rapi, konsisten, dan gampang dirawat dalam jangka panjang.

---

## 1. Prinsip Umum

- **Pahami dan uji kode yang kamu tulis:** Jangan asal tempel kode hasil AI mentah-mentah tanpa disesuaikan dengan pola proyek, dipahami alurnya, dan diuji.
- **Jangan ubah konfigurasi Gradle:** Jangan memodifikasi `gradle/`, `gradlew`, `gradlew.bat`, `gradle.properties`, atau `build.gradle` kecuali memang diminta secara eksplisit.
- **Komentar & dokumentasi kode wajib berbahasa Inggris:** Teks UI/lokalisasi punya file terjemahan sendiri, tetapi seluruh komentar di dalam kode Java dan JavaDoc harus berbahasa Inggris.

---

## 2. Aturan Pull Request

- **Sinkronkan dengan upstream terlebih dahulu:** Selalu tarik commit terbaru dari branch dasar (`master` atau branch versi Minecraft target) sebelum membuat branch baru dan mulai bekerja.
- **Wajib berdasarkan issue yang sudah ada:** Kerjakan hanya dari GitHub issue yang ada dan tautkan di PR (misalnya `Closes #<issue>` atau `Fixes #<issue>`). PR tanpa issue akan ditolak otomatis.
- **Ringkasan jelas dan rinci:** Jelaskan apa yang berubah, mengapa diubah, serta file/subsistem yang terdampak agar maintainer tidak perlu menebak.
- **Wajib sertakan gambar / screenshot sebagai konteks:** Lampirkan screenshot, gambar sebelum/sesudah (*before/after*), atau rekaman singkat pada deskripsi PR (khususnya untuk perubahan UI, rendering, animasi, lighting, atau perbaikan bug) agar maintainer langsung paham konteksnya.
- **Dokumentasikan cara penggunaan fitur baru:** Jika menambah fitur, pengaturan, command, keybind, atau API baru, tulis petunjuk pemakaiannya di deskripsi PR dan perbarui dokumentasi terkait.
- **Lisensi kontributor:** Semua kontribusi PR ke kode inti BBS Orbit otomatis berlisensi **LGPL-3.0-or-later** (sedangkan kontribusi di bawah `mchorse.bbs_mod.api` berlisensi **MIT**); lihat [LICENSE.md](../LICENSE.md).
- **Verifikasi sebelum membuka PR:** Jalankan `./gradlew build` (dan tes terkait) lalu cantumkan hasil verifikasi di PR.

---

## 3. Format & Organisasi Kode Java

### Urutan Isi Class
Susun anggota di dalam class dengan urutan tetap berikut:
1. Field: konstanta (`static final`), lalu `static`, lalu field instance
2. Blok `static {}`
3. Method `static`
4. Constructor instance
5. Method instance
6. Inner class, interface, enum, dan record

### Aturan Gaya Penulisan
- **Allman braces:** Kurung kurawal pembuka `{` **selalu diletakkan di baris baru**.
- **Wajib pakai `this.`:** Setiap pemanggilan method instance dan akses field instance wajib diawali `this.` (misalnya `this.width`, `this.updateLayout()`).
- **Ukuran method maksimal 150 baris:** Kalau satu method mulai membengkak lewat 150 baris, pecah menjadi helper method privat yang fokus pada satu tugas.
- **Spasi antar blok:**
  - Beri **2 baris kosong** di antara method, constructor, atau blok deklarasi variabel yang terpisah.
  - Beri **1 baris kosong** di antara dua blok `if` yang berurutan agar tidak mudah tertukar dengan `else if`.
  - Kelompokkan deklarasi variabel (biasanya objek dulu baru tipe primitif, kecuali logika memaksa urutan lain).
  - Pernyataan satu baris diperbolehkan hanya jika bentuknya seragam dan rapi berdampingan.
- **Tanpa `var`:** Selalu tulis tipe data secara eksplisit (misal `List<String> items = new ArrayList<>();`, jangan `var items = ...`).
- **Gunakan diamond operator (`<>`):** Tulis `new ArrayList<>()`, bukan `new ArrayList<String>()`.
- **Suffix angka huruf kapital:** Selalu pakai huruf besar untuk literal angka (`1F`, `2D`, `3L`), tanpa titik desimal kalau bilangan bulat (misal `10F`, bukan `10.0f`).
- **Hindari nama paket lengkap (FQN) di body kode:** Import class seperti biasa kecuali ada dua class bernama sama yang bentrok di satu file.
- **Hapus dead code & hindari duplikasi:** Jangan sisakan field/method privat yang tidak terpakai, dan cek kelas `*Utils` atau JOML sebelum menulis helper baru.
- **Gaya komentar:**
  - Komentar di dalam body method wajib pakai `/* ... */` (jangan pakai `//`).
  - Hindari komentar yang hanya mengulang hal yang sudah jelas terbaca dari kodenya; jelaskan *mengapa* keputusan itu diambil, bukan *apa* barisnya.
  - JavaDoc (`/** ... */`) diletakkan tepat di atas definisi class atau method, **sebelum** anotasi seperti `@Override` atau `@Mixin`.

### Contoh Kode Sesuai Standar

```java
public class ExampleHelper
{
    public static final float DEFAULT_SCALE = 1F;

    private int count;


    public static float computeScale(float width, float height)
    {
        float dx = width * 0.5F;
        float dy = height * 0.5F;

        return (float) Math.sqrt(dx * dx + dy * dy);
    }


    public ExampleHelper(int count)
    {
        this.count = count;
    }


    /**
     * Updates the internal counter when the limit is valid.
     */
    @Override
    public void update(int limit)
    {
        List<String> entries = new ArrayList<>();

        /* Keep valid entries separate before resetting count */
        if (limit > 0)
        {
            for (int i = 0; i < limit; i++)
            {
                entries.add(String.valueOf(i));
            }
        }

        if (!entries.isEmpty())
        {
            this.count = entries.size();
        }
    }
}
```
