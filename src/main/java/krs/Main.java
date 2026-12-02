package krs;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;

import krs.Database.Course;
import krs.Database.Result;
import krs.Database.Student;

/**
 * Titik masuk (entry point) aplikasi CLI Sistem KRS Online:
 * mengatur alur login mahasiswa, verifikasi/pembayaran UKT via Midtrans, serta menu KRS.
 */
public class Main {

    // Nominal UKT mahasiswa reguler, interval pengecekan status (polling), dan batas waktu tunggu bayar.
    static final long BIAYA_UKT = 2_500_000L;      // biaya mahasiswa REGULER
    static final long POLL_INTERVAL_MS = 5_000;
    static final long PAYMENT_TIMEOUT_MS = 15 * 60 * 1000;

    // Objek pembantu akses database, komunikasi API Midtrans, dan pembaca input terminal.
    static final Database db = new Database();
    static final MidtransClient midtrans = new MidtransClient();
    static final Scanner in = new Scanner(System.in);

    /** Menjalankan alur utama aplikasi: set encoding UTF-8, cek NIM & status bayar, lalu buka menu KRS. */
    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));

        try {
            judul("SISTEM KRS ONLINE");
            System.out.print("Masukkan NIM: ");
            Student s = db.getStudent(in.nextLine().trim());
            if (s == null) {
                System.out.println("NIM tidak terdaftar.");
                return;
            }
            System.out.println("\nSelamat datang, " + s.nama() + " (" + s.jenis() + ")");

            // KIPK langsung ke KRS. Reguler harus lunas dulu.
            if (s.jenis().equals("KIPK")) {
                System.out.println("Status KIPK: bebas biaya, langsung ke menu KRS.");
            } else if (s.paid()) {
                System.out.println("Pembayaran sudah lunas.");
            } else if (!prosesPembayaran(s)) {
                System.out.println("Anda harus menyelesaikan pembayaran untuk mengakses KRS.");
                return;
            }

            menuKrs(s);
        } catch (SQLException e) {
            System.out.println("Kesalahan database: " + e.getMessage());
        }
    }

    // ---------- pembayaran ----------

    /**
     * Membuat transaksi QRIS di Midtrans, menampilkan QR & URL simulator,
     * lalu melakukan polling status pembayaran sampai lunas, gagal, dibatalkan, atau habis waktu.
     */
    static boolean prosesPembayaran(Student s) throws SQLException {
        String orderId = "KRS-" + s.nim() + "-" + System.currentTimeMillis() / 1000;
        NumberFormat rp = NumberFormat.getInstance(new Locale("id", "ID"));
        System.out.println("\nTagihan UKT: Rp " + rp.format(BIAYA_UKT));

        String qr;
        try {
            qr = midtrans.createQris(orderId, BIAYA_UKT);
            System.out.println("Scan QR berikut dengan aplikasi e-wallet / mobile banking:\n");
            QrPrinter.print(qr);
            if (midtrans.lastQrUrl != null) {
                System.out.println("\nURL gambar QR (untuk simulator sandbox):\n" + midtrans.lastQrUrl);
            }
        } catch (Exception e) {
            System.out.println("Gagal membuat QR pembayaran: " + e.getMessage());
            return false;
        }

        System.out.println("\nOrder ID: " + orderId);
        System.out.println("Menunggu pembayaran... (tekan Enter untuk batal)\n");

        long mulai = System.currentTimeMillis();
        try {
            while (System.currentTimeMillis() - mulai < PAYMENT_TIMEOUT_MS) {
                if (System.in.available() > 0) {
                    in.nextLine();
                    System.out.println("Pembayaran dibatalkan.");
                    return false;
                }

                String status = midtrans.checkStatus(orderId);
                switch (status) {
                    case "settlement", "capture" -> {
                        db.markPaid(s.nim());
                        System.out.println("Pembayaran berhasil!");
                        return true;
                    }
                    case "expire", "cancel", "deny", "failure" -> {
                        System.out.println("Pembayaran gagal (status: " + status + ").");
                        return false;
                    }
                    default -> System.out.print("  status: " + status + " ...\r");
                }
                Thread.sleep(POLL_INTERVAL_MS);
            }
        } catch (Exception e) {
            System.out.println("\nGagal mengecek status: " + e.getMessage());
            return false;
        }

        System.out.println("Waktu pembayaran habis.");
        return false;
    }

    // ---------- menu KRS ----------

    /** Menampilkan loop menu utama KRS untuk melihat, menambah, atau menghapus mata kuliah. */
    static void menuKrs(Student s) throws SQLException {
        while (true) {
            System.out.println();
            judul("MENU KRS - " + s.nama());
            System.out.println("1. Daftar mata kuliah");
            System.out.println("2. Ambil mata kuliah");
            System.out.println("3. Hapus mata kuliah");
            System.out.println("4. Lihat KRS saya");
            System.out.println("0. Keluar");
            System.out.print("\nPilih menu: ");

            switch (in.nextLine().trim()) {
                case "1" -> lihatMatkul();
                case "2" -> {
                    lihatMatkul();
                    System.out.print("\nKode mata kuliah: ");
                    cetak(db.addCourse(s.nim(), in.nextLine()));
                }
                case "3" -> {
                    lihatKrs(s.nim());
                    System.out.print("\nKode mata kuliah: ");
                    cetak(db.removeCourse(s.nim(), in.nextLine()));
                }
                case "4" -> lihatKrs(s.nim());
                case "0" -> {
                    System.out.println("Terima kasih.");
                    return;
                }
                default -> System.out.println("Pilihan tidak valid.");
            }
        }
    }

    /** Menampilkan seluruh daftar mata kuliah yang tersedia dalam format tabel teks. */
    static void lihatMatkul() throws SQLException {
        judul("DAFTAR MATA KULIAH");
        System.out.printf("%-8s%-34s%4s%n", "Kode", "Mata Kuliah", "SKS");
        garis('-');
        for (Course c : db.listCourses()) {
            System.out.printf("%-8s%-34s%4d%n", c.kode(), c.nama(), c.sks());
        }
    }

    /** Menampilkan mata kuliah yang sudah diambil mahasiswa beserta total SKS dan batas maksimalnya. */
    static void lihatKrs(String nim) throws SQLException {
        judul("KRS SAYA");
        List<Course> rows = db.listKrs(nim);
        if (rows.isEmpty()) {
            System.out.println("KRS masih kosong.");
            return;
        }
        System.out.printf("%-4s%-8s%-32s%4s%n", "No", "Kode", "Mata Kuliah", "SKS");
        garis('-');
        int no = 1;
        for (Course c : rows) {
            System.out.printf("%-4d%-8s%-32s%4d%n", no++, c.kode(), c.nama(), c.sks());
        }
        garis('-');
        System.out.println("Total SKS: " + db.totalSks(nim) + " / " + Database.MAX_SKS);
    }

    // ---------- util tampilan ----------

    /** Mencetak pesan hasil operasi KRS dengan awalan [OK] atau [GAGAL]. */
    static void cetak(Result r) {
        System.out.println((r.ok() ? "[OK] " : "[GAGAL] ") + r.message());
    }

    /** Mencetak garis pembatas horizontal sepanjang 52 karakter menggunakan karakter tertentu. */
    static void garis(char ch) {
        System.out.println(String.valueOf(ch).repeat(52));
    }

    /** Mencetak header judul berbingkai garis '=' dengan teks rata tengah. */
    static void judul(String teks) {
        garis('=');
        int pad = Math.max(0, (52 - teks.length()) / 2);
        System.out.println(" ".repeat(pad) + teks);
        garis('=');
    }
}