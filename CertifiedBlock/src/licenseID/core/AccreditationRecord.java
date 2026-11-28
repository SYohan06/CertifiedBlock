package licenseID.core;

import java.io.IOException;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.List;
import utils.Conversion;
import utils.SecurityUtils;

/**
 * Registo ON-CHAIN de acreditação (REGRAS.md, secção 1, opção A).
 *
 * O MASTER (âncora de confiança) declara: "a chave pkEmissor pertence à
 * entidade nomeEntidade e pode emitir licenças". Vai no campo "data" de um
 * Block, tal como o LicenseRecord.
 *
 * PROPOSTA: o REGRAS.md deixa o formato "a definir" (campo extra no
 * LicenseRecord ou classe própria). Esta é a versão "classe própria", para
 * não alterar o LicenseRecord. Confirmar com o grupo.
 */
public class AccreditationRecord implements Serializable {

    private static final String SEP = "|";

    private final String nomeEntidade;   // ex: "Ordem dos Engenheiros" (não é dado pessoal)
    private final String pkEmissor;      // chave pública acreditada (Base64)
    private final long timestamp;        // epoch em milissegundos
    private final String assinatura;     // assinatura do MASTER sobre dataToSign()
    private final String[] tiposLicenca; // tipos de licença que cada entidade pode emitir 

    /** Só o MASTER cria acreditações: assina com a chave privada dele. */
    public AccreditationRecord(String nomeEntidade, PublicKey pkEmissor, List<String> tiposLicenca,
            PrivateKey chavePrivadaMaster) throws Exception {
        this.nomeEntidade = nomeEntidade;
        this.pkEmissor = Conversion.objectToString(pkEmissor);
        this.tiposLicenca = tiposLicenca.toArray(new String[0]);
        this.timestamp = System.currentTimeMillis();
        byte[] sign = SecurityUtils.sign(dataToSign().getBytes(StandardCharsets.UTF_8),
                chavePrivadaMaster);
        this.assinatura = Conversion.objectToString(sign);
    }

    private String dataToSign() {
        return "ACREDITACAO" + SEP + nomeEntidade + SEP + pkEmissor + SEP
                + String.join(";", tiposLicenca) + SEP + timestamp;
    }

    /**
     * Foi mesmo o MASTER que assinou? A chave do MASTER vem de fora (ficheiro
     * MASTER.pub), nunca de dentro do registo.
     */
    public boolean isSignatureValid(PublicKey chaveMaster) {
        try {
            byte[] sign = Conversion.stringToObject(assinatura);
            return SecurityUtils.verifySign(dataToSign().getBytes(StandardCharsets.UTF_8),
                    sign, chaveMaster);
        } catch (Exception ex) {
            return false;
        }
    }

    public PublicKey getPublicKey() throws Exception {
        return Conversion.stringToObject(pkEmissor);
    }

    public String toBase64() throws IOException {
        return Conversion.objectToString(this);
    }

    @Override
    public String toString() {
        return "ACREDITACAO " + nomeEntidade + " t=" + timestamp;
    }
    
    public boolean podeEmitir(String tipoLicenca){
        return getTiposLicenca().contains(tipoLicenca);
    }

    public String getNomeEntidade() { return nomeEntidade; }
    public String getPkEmissor() { return pkEmissor; }
    public long getTimestamp() { return timestamp; }
    public String getAssinatura() { return assinatura; }
    public List<String> getTiposLicenca() { return List.of(tiposLicenca); }

    private static final long serialVersionUID = 202611271000L;
}
