package krs;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import java.util.Map;

public class QrPrinter {

    /**
     * Mencetak QR ke terminal. Modul terang dicetak sebagai blok putih,
     * sehingga cocok untuk terminal dengan latar gelap (umumnya).
     * Setiap 2 baris QR digabung jadi 1 baris teks agar proporsi tetap persegi.
     */
    public static void print(String content) throws WriterException {
        BitMatrix m = new QRCodeWriter().encode(
                content, BarcodeFormat.QR_CODE, 0, 0,
                Map.of(EncodeHintType.MARGIN, 2,
                       EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));

        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < m.getHeight(); y += 2) {
            for (int x = 0; x < m.getWidth(); x++) {
                boolean topLight = !m.get(x, y);
                boolean bottomLight = (y + 1 >= m.getHeight()) || !m.get(x, y + 1);
                if (topLight && bottomLight) sb.append('\u2588');      // █
                else if (topLight)           sb.append('\u2580');      // ▀
                else if (bottomLight)        sb.append('\u2584');      // ▄
                else                         sb.append(' ');
            }
            sb.append('\n');
        }
        System.out.print(sb);
    }
}
