package licenseID.core;

import java.io.IOException;
import java.io.Serializable;
import java.security.PrivateKey;
import java.security.PublicKey;
import utils.Conversion;
import utils.SecurityUtils;

/**
 * Registo ON-CHAIN: é o que vai dentro do campo "data" de um Block.
 * Só tem identificadores e hashes, nenhum dado pessoal (RGPD):
 *  - idLicenca: UUID aleatório
 *  - hashCredencial: impressão digital da credencial off-chain
 *  - pkEmissor / assinatura: de uma entidade, não de uma pessoa
 *  - timestamp: sozinho não identifica ninguém
 */
public class LicenseRecord implements Serializable {

    private static final String SEP = "|";

    private final RecordType tipo;
    private final String idLicenca;
    private final String hashCredencial;  // vazio na REVOGACAO
    private final long timestamp;         // epoch em milissegundos
    private final String pkEmissor;       // chave pública do emissor (Base64)
    private final String assinatura;      // assinatura do emissor sobre dataToSign()

    public LicenseRecord(RecordType tipo, String idLicenca, String hashCredencial,
            PublicKey pkEmissor, PrivateKey chavePrivadaEmissor) throws Exception {
        this.tipo = tipo;
        this.idLicenca = idLicenca;
        this.hashCredencial = (hashCredencial == null) ? "" : hashCredencial;
        this.timestamp = System.currentTimeMillis();
        this.pkEmissor = Conversion.objectToString(pkEmissor);
        byte[] sign = SecurityUtils.sign(dataToSign().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                chavePrivadaEmissor);
        this.assinatura = Conversion.objectToString(sign);
    }

    // fábricas: tornam o código que chama mais legível e evitam enganos nos parâmetros
    public static LicenseRecord emissao(LicenseCredential c, PublicKey pk, PrivateKey sk) throws Exception {
        return new LicenseRecord(RecordType.EMISSAO, c.getIdLicenca(), c.getHash(), pk, sk);
    }

    public static LicenseRecord renovacao(LicenseCredential nova, PublicKey pk, PrivateKey sk) throws Exception {
        return new LicenseRecord(RecordType.RENOVACAO, nova.getIdLicenca(), nova.getHash(), pk, sk);
    }

    public static LicenseRecord revogacao(String idLicenca, PublicKey pk, PrivateKey sk) throws Exception {
        return new LicenseRecord(RecordType.REVOGACAO, idLicenca, null, pk, sk);
    }

    private String dataToSign() {
        return tipo + SEP + idLicenca + SEP + hashCredencial + SEP + timestamp + SEP + pkEmissor;
    }

    /**
     * A assinatura bate certo com a chave que vem no próprio registo?
     * Isto só garante integridade. Falta ainda perguntar se essa chave pertence
     * a uma entidade acreditada (isso é trabalho do LicenseServices).
     */
    public boolean isSignatureValid() {
        try {
            byte[] sign = Conversion.stringToObject(assinatura);
            PublicKey pub = Conversion.stringToObject(pkEmissor);
            return SecurityUtils.verifySign(dataToSign().getBytes(java.nio.charset.StandardCharsets.UTF_8), sign, pub);
        } catch (Exception ex) {
            return false;
        }
    }

    public String toBase64() throws IOException {
        return Conversion.objectToString(this);
    }

    public static LicenseRecord fromBase64(String txt) throws Exception {
        return (LicenseRecord) Conversion.stringToObject(txt);
    }

    @Override
    public String toString() {
        return tipo + " " + idLicenca + " hash=" + hashCredencial + " t=" + timestamp
                + " assinatura " + (isSignatureValid() ? "OK" : "INVÁLIDA");
    }

    public RecordType getTipo() { return tipo; }
    public String getIdLicenca() { return idLicenca; }
    public String getHashCredencial() { return hashCredencial; }
    public long getTimestamp() { return timestamp; }
    public String getPkEmissor() { return pkEmissor; }
    public String getAssinatura() { return assinatura; }

    private static final long serialVersionUID = 202611121001L;
}
