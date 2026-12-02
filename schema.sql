CREATE DATABASE IF NOT EXISTS krs_db CHARACTER SET utf8mb4;
USE krs_db;

CREATE TABLE IF NOT EXISTS students (
    nim   VARCHAR(20)  PRIMARY KEY,
    nama  VARCHAR(100) NOT NULL,
    jenis ENUM('KIPK', 'REGULER') NOT NULL,
    paid  TINYINT(1)   NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS courses (
    kode VARCHAR(10)  PRIMARY KEY,
    nama VARCHAR(100) NOT NULL,
    sks  INT          NOT NULL
);

CREATE TABLE IF NOT EXISTS krs (
    nim  VARCHAR(20) NOT NULL,
    kode VARCHAR(10) NOT NULL,
    PRIMARY KEY (nim, kode),
    FOREIGN KEY (nim)  REFERENCES students(nim),
    FOREIGN KEY (kode) REFERENCES courses(kode)
);

INSERT IGNORE INTO students (nim, nama, jenis) VALUES
    ('26051130027', 'Muhammad Faiz Ramadhan', 'REGULER'),
    ('26051130030', 'Laudya Azkiya Shafyeera', 'REGULER'),
    ('26051130032', 'Rafa Ali Khomaini', 'KIPK');

INSERT IGNORE INTO courses (kode, nama, sks) VALUES
    ('TI001', 'Pendidikan Agama', 2),
    ('TI002', 'Bahasa Inggris Tujuan Khusus',   2),
    ('TI002', 'Kalkulus Diferensial',           2),
    ('TI004', 'K3LH',                           2),
    ('TI005', 'Pemrograman 1',                  2),
    ('TI006', 'Elektronika Digital',            2),
    ('TI007', 'Logika',                         2),
    ('TI008', 'Fisika',                         2);
