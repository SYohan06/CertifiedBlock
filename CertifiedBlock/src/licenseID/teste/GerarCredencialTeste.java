/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package licenseID.teste;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import licenseID.core.LicenseCredential;
import licenseID.ui.QRUtils;


/**
 *
 * @author yohan
 */
public class GerarCredencialTeste {
    public static void main(String[] args) throws Exception {
        KeyPair emissor = utils.SecurityUtils.generateKeyPair(2048);
        KeyPair titular = utils.SecurityUtils.generateKeyPair(2048);
        long agora = System.currentTimeMillis();
        LicenseCredential c = new LicenseCredential("Ana Silva", "12345", "Engenheiro Civil",
                "Ordem dos Engenheiros", agora, agora + 365L * 24 * 3600 * 1000,
                emissor.getPublic(), titular.getPublic());
        c.sign(emissor.getPrivate());
        Files.writeString(Path.of("teste.lic"), c.toBase64());
        System.out.println("Gerado teste.lic (" + c.toBase64().length() + " caracteres)");
        QRUtils.guardarQR(c, new java.io.File("teste_qr.png"));
    }
}
