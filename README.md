# KRS CLI (Java + MariaDB + Midtrans)

Aplikasi KRS berbasis terminal. Mahasiswa **REGULER** harus membayar lewat QRIS Midtrans dulu, mahasiswa **KIPK** langsung masuk menu KRS.

## Struktur
```
krs-java/
├── pom.xml
├── schema.sql                      # tabel + data contoh MariaDB
└── src/main/java/krs/
    ├── Main.java                   # alur utama + menu KRS
    ├── Database.java               # JDBC ke MariaDB
    ├── MidtransClient.java         # buat QRIS + cek status
    └── QrPrinter.java              # render QR di terminal
```

## Kebutuhan
- JDK 17+
- Maven
- MariaDB

## Setup database
```bash
mysql -u root -p < schema.sql
```

## Konfigurasi (environment variable)
| Variabel | Keterangan | Default |
|---|---|---|
| `DB_URL` | URL JDBC | `jdbc:mariadb://localhost:3306/krs_db` |
| `DB_USER` | user database | `root` |
| `DB_PASS` | password database | kosong |
| `MIDTRANS_SERVER_KEY` | Server Key Midtrans | wajib (kecuali mode simulasi) |
| `MIDTRANS_ENV` | `sandbox` / `production` | `sandbox` |
| `MOCK_PAYMENT` | `1` = simulasi, lunas otomatis ±10 detik | tidak aktif |

## Menjalankan

Mode simulasi (tanpa akun Midtrans):
```bash
# Linux / Mac
export DB_PASS="passwordmu"
MOCK_PAYMENT=1 mvn -q compile exec:java

# Windows PowerShell
$env:DB_PASS="passwordmu"; $env:MOCK_PAYMENT="1"; mvn -q compile exec:java
```

Mode Midtrans Sandbox:
```bash
export DB_PASS="passwordmu"
export MIDTRANS_SERVER_KEY="SB-Mid-server-xxxxxxxx"
mvn -q compile exec:java
```
Untuk tes bayar di sandbox, scan QR memakai simulator: https://simulator.sandbox.midtrans.com/

## Catatan
- QR dicetak untuk terminal berlatar **gelap**. Kalau terminal Anda berlatar terang dan QR sulit terbaca, perbesar jendela atau ganti tema terminal.
- Di Windows, jalankan `chcp 65001` dulu agar karakter blok QR tampil benar.
- Data contoh: 2024001 (REGULER), 2024002 (KIPK), 2024003 (REGULER).
- Untuk mengulang tes pembayaran: `UPDATE students SET paid = 0;`
