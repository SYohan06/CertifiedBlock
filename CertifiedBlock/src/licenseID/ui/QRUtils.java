/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package licenseID.ui;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.Result;
import com.google.zxing.ResultMetadataType;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import javax.imageio.ImageIO;
import licenseID.core.LicenseCredential;

/**
 * Classe que transforma a credencial num código QR
 * @author yohan
 */
public class QRUtils {
    
    /**
     * Devolve a imagem do QR
     * 1. Converte a credencial em bytes.
     * 2. Comprime os bytes com o comprimir (de ~2200 para ~1400)
     * 3. Prepara as opções do QR (hints).
     * 4. O QRCodeWriter calcula a matriz de quadrados.
     * 5. O MatrixToImageWriter transforma essa matriz numa imagem (BufferedImage),
     * com o tamanho em píxeis.
     * @param c
     * @param tamanho
     * @return
     * @throws Exception 
     */
     public static BufferedImage gerarQR(LicenseCredential c, int tamanho) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(c.toBase64());
        String conteudo = new String(comprimir(bytes), StandardCharsets.ISO_8859_1);

        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.CHARACTER_SET, "ISO-8859-1");
        hints.put(EncodeHintType.MARGIN, 4);

        BitMatrix matriz = new QRCodeWriter().encode(conteudo, BarcodeFormat.QR_CODE,
                tamanho, tamanho, hints);
        return MatrixToImageWriter.toBufferedImage(matriz);
    }

    
    /**
     * Grava o QR num ficheiro PNG
     * @param c
     * @param destino
     * @throws Exception 
     */
    public static void guardarQR(LicenseCredential c, File destino) throws Exception {
        ImageIO.write(gerarQR(c, 1000), "png", destino);
    }

    /**
     * Devolve a credencial
     * @param imagem
     * @return
     * @throws Exception 
     */
    public static LicenseCredential lerQR(File imagem) throws Exception {
        BufferedImage img = ImageIO.read(imagem);
        if (img == null) {
            throw new IllegalArgumentException("O ficheiro não é uma imagem.");
        }
        BinaryBitmap bmp = new BinaryBitmap(
                new HybridBinarizer(new BufferedImageLuminanceSource(img)));

        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, List.of(BarcodeFormat.QR_CODE));
        hints.put(DecodeHintType.CHARACTER_SET, "ISO-8859-1");

        Result r;
        try {
            // 1.ª tentativa: procurar o QR em qualquer parte da imagem
            r = new MultiFormatReader().decode(bmp, hints);
        } catch (NotFoundException ex) {
            // 2.ª tentativa: a imagem é só o QR (como as que o titular exporta)
            hints.put(DecodeHintType.PURE_BARCODE, Boolean.TRUE);
            try {
                r = new MultiFormatReader().decode(bmp, hints);
            } catch (NotFoundException ex2) {
                throw new IllegalArgumentException("Não foi encontrado nenhum QR code na imagem.");
            }
        }
        byte[] bytes = descomprimir(bytesDoResultado(r));
        return LicenseCredential.fromBase64(Base64.getEncoder().encodeToString(bytes));
    }

    /**
     * Busca os bytes originais que o ZXing guarda à parte. 
     * @param r
     * @return 
     */
    private static byte[] bytesDoResultado(Result r) {
        Map<ResultMetadataType, Object> meta = r.getResultMetadata();
        Object seg = (meta == null) ? null : meta.get(ResultMetadataType.BYTE_SEGMENTS);
        if (seg instanceof List<?> lista) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (Object parte : lista) {
                out.writeBytes((byte[]) parte);
            }
            return out.toByteArray();
        }
        return r.getText().getBytes(StandardCharsets.ISO_8859_1);
    }
    
    
    /**
     * Comprime os bytes com GZIP.
     * @param dados
     * @return
     * @throws IOException 
     */
    private static byte[] comprimir(byte[] dados) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
            gz.write(dados);
        }
        return out.toByteArray();
    }

    /**
     * Recebe os bytes comprimidos e devolve os originais.
     * @param dados
     * @return
     * @throws IOException 
     */
    private static byte[] descomprimir(byte[] dados) throws IOException {
        try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(dados))) {
            return gz.readAllBytes();
        }
    }
}
