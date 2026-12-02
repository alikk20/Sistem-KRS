package krs;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/**
 * Mengelola seluruh koneksi dan operasi data ke database MariaDB
 * untuk kebutuhan mahasiswa, mata kuliah, serta pengisian KRS.
 */
public class Database {

    // Batas maksimum total SKS yang boleh diambil mahasiswa dalam satu periode KRS.
    public static final int MAX_SKS = 21;

    // Representasi data mahasiswa
    public record Student(String nim, String nama, String jenis, boolean paid) {}

    // Representasi data mata kuliah beserta bobot SKS-nya.
    public record Course(String kode, String nama, int sks) {}

    // Pembungkus hasil operasi (ok menandakan berhasil/gagal, message berisi pesan status).
    public record Result(boolean ok, String message) {}

    // Konfigurasi koneksi database, membaca environment variable jika ada atau memakai nilai bawaan.
    private final String url  = env("DB_URL", "jdbc:mariadb://localhost:3306/krs_db");
    private final String user = env("DB_USER", "root");
    private final String pass = env("DB_PASS", "12345678");

    /** Mengambil nilai environment variable; jika kosong/tidak ada, kembalikan nilai default. */
    private static String env(String key, String def) {
        String v = System.getenv(key);
        return (v == null || v.isBlank()) ? def : v;
    }

    /** Membuka koneksi baru ke database MariaDB menggunakan JDBC. */
    private Connection conn() throws SQLException {
        return DriverManager.getConnection(url, user, pass);
    }

    /** Mengambil data satu mahasiswa berdasarkan NIM; mengembalikan null jika tidak ditemukan. */
    public Student getStudent(String nim) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("SELECT * FROM students WHERE nim = ?")) {
            ps.setString(1, nim);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                return new Student(rs.getString("nim"), rs.getString("nama"),
                        rs.getString("jenis"), rs.getInt("paid") == 1);
            }
        }
    }

    /** Menandai status pembayaran mahasiswa menjadi lunas (paid = 1) di tabel students. */
    public void markPaid(String nim) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("UPDATE students SET paid = 1 WHERE nim = ?")) {
            ps.setString(1, nim);
            ps.executeUpdate();
        }
    }

    /** Mengambil seluruh daftar mata kuliah yang tersedia, diurutkan berdasarkan kode. */
    public List<Course> listCourses() throws SQLException {
        List<Course> out = new ArrayList<>();
        try (Connection c = conn();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM courses ORDER BY kode")) {
            while (rs.next()) {
                out.add(new Course(rs.getString("kode"), rs.getString("nama"), rs.getInt("sks")));
            }
        }
        return out;
    }

    /** Mengambil daftar mata kuliah yang sudah diambil mahasiswa tertentu di tabel krs. */
    public List<Course> listKrs(String nim) throws SQLException {
        List<Course> out = new ArrayList<>();
        String sql = "SELECT c.kode, c.nama, c.sks FROM krs k "
                   + "JOIN courses c ON c.kode = k.kode WHERE k.nim = ? ORDER BY c.kode";
        try (Connection c = conn(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, nim);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new Course(rs.getString("kode"), rs.getString("nama"), rs.getInt("sks")));
                }
            }
        }
        return out;
    }

    /** Menghitung jumlah total SKS mata kuliah yang sedang diambil oleh mahasiswa. */
    public int totalSks(String nim) throws SQLException {
        return listKrs(nim).stream().mapToInt(Course::sks).sum();
    }

    /**
     * Memvalidasi dan menambahkan mata kuliah ke KRS mahasiswa:
     * mengecek keberadaan kode MK, duplikasi di KRS, serta batas maksimum SKS.
     */
    public Result addCourse(String nim, String kode) throws SQLException {
        kode = kode.trim().toUpperCase();
        Course course = null;
        for (Course c : listCourses()) {
            if (c.kode().equals(kode)) course = c;
        }
        if (course == null) return new Result(false, "Kode mata kuliah tidak ditemukan.");

        for (Course c : listKrs(nim)) {
            if (c.kode().equals(kode)) return new Result(false, "Mata kuliah sudah ada di KRS.");
        }
        if (totalSks(nim) + course.sks() > MAX_SKS) {
            return new Result(false, "Total SKS melebihi batas " + MAX_SKS + ".");
        }

        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("INSERT INTO krs (nim, kode) VALUES (?, ?)")) {
            ps.setString(1, nim);
            ps.setString(2, kode);
            ps.executeUpdate();
        }
        return new Result(true, course.nama() + " berhasil ditambahkan.");
    }

    /** Menghapus mata kuliah tertentu dari KRS mahasiswa berdasarkan NIM dan kode mata kuliah. */
    public Result removeCourse(String nim, String kode) throws SQLException {
        try (Connection c = conn();
             PreparedStatement ps = c.prepareStatement("DELETE FROM krs WHERE nim = ? AND kode = ?")) {
            ps.setString(1, nim);
            ps.setString(2, kode.trim().toUpperCase());
            return ps.executeUpdate() > 0
                    ? new Result(true, "Mata kuliah dihapus dari KRS.")
                    : new Result(false, "Mata kuliah tidak ada di KRS.");
        }
    }
}