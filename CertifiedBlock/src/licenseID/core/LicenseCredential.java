package licenseID.core;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.Serializable;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import utils.Conversion;
import utils.SecurityUtils;

/**
 * Credencial OFF-CHAIN: é o "cartão" que o titular guarda e mostra ao
 * verificador (ficheiro ou QR code). Contém dados pessoais, por isso NUNCA vai
 * para a blockchain; na cadeia só fica o hash (ver LicenseRecord).
 *
 * Fluxo: o emissor cria -> sign(chave privada) -> getHash() vai para a cadeia.
 */
public class LicenseCredential implements Serializable {

    // separador para evitar ambiguidades ("ab"+"c" != "a"+"bc") ao assinar
    private static final String SEP = "|";

    private final String idLicenca;         // UUID aleatório, NUNCA sequencial
    private final String nomeTitular;       // dado pessoal -> só off-chain
    private final String numeroCedula;      // dado pessoal -> só off-chain
    private final String tipoLicenca;       // ex: "Engenheiro Eletrotécnico"
    private final String entidadeEmissora;  // nome, para mostrar na GUI
    private final long dataEmissao;         // epoch em milissegundos
    private final long dataValidade;        // epoch em milissegundos
    private final String pkEmissor;         // chave pública do emissor (Base64)
    private final String pkTitular;         // chave pública do titular (Base64)
    private String assinatura;              // assinatura do emissor (Base64)

    /**
     * Licença nova: gera um idLicenca aleatório.
     */
    public LicenseCredential(String nomeTitular, String numeroCedula, String tipoLicenca,
            String entidadeEmissora, long dataEmissao, long dataValidade,
            PublicKey pkEmissor, PublicKey pkTitular) throws IOException {
        this(UUID.randomUUID().toString(), nomeTitular, numeroCedula, tipoLicenca,
                entidadeEmissora, dataEmissao, dataValidade, pkEmissor, pkTitular);
    }

    /**
     * Renovação: mantém o idLicenca e muda as datas.
     */
    public LicenseCredential(String idLicenca, String nomeTitular, String numeroCedula,
            String tipoLicenca, String entidadeEmissora, long dataEmissao, long dataValidade,
            PublicKey pkEmissor, PublicKey pkTitular) throws IOException {
        this.idLicenca = idLicenca;
        this.nomeTitular = nomeTitular;
        this.numeroCedula = numeroCedula;
        this.tipoLicenca = tipoLicenca;
        this.entidadeEmissora = entidadeEmissora;
        this.dataEmissao = dataEmissao;
        this.dataValidade = dataValidade;
        this.pkEmissor = Conversion.objectToString(pkEmissor);
        this.pkTitular = Conversion.objectToString(pkTitular);
    }

    /**
     * Tudo o que é assinado (todos os campos menos a própria assinatura).
     */
    private String dataToSign() {
        return idLicenca + SEP + nomeTitular + SEP + numeroCedula + SEP + tipoLicenca + SEP
                + entidadeEmissora + SEP + dataEmissao + SEP + dataValidade + SEP
                + pkEmissor + SEP + pkTitular;
    }

    /**
     * O emissor assina a credencial com a sua chave privada.
     */
    public void sign(PrivateKey chavePrivadaEmissor) throws Exception {
        byte[] sign = SecurityUtils.sign(dataToSign().getBytes(StandardCharsets.UTF_8), chavePrivadaEmissor);
        this.assinatura = Conversion.objectToString(sign);
    }

    /**
     * Verifica a assinatura com a chave que lhe passarem. ATENÇÃO: o parâmetro
     * deve ser a chave do emissor ACREDITADO obtida na blockchain, e não a
     * pkEmissor que vem dentro da credencial. Se usarem a que vem na
     * credencial, só provam que ela é coerente consigo própria (qualquer pessoa
     * gera um par de chaves e assina o que quiser).
     */
    public boolean verifySignature(PublicKey chaveEmissor) throws Exception {
        if (assinatura == null) {
            return false;
        }
        byte[] sign = Conversion.stringToObject(assinatura);
        return SecurityUtils.verifySign(dataToSign().getBytes(StandardCharsets.UTF_8), sign, chaveEmissor);
    }

    /**
     * Hash que vai para a blockchain. Inclui a assinatura, por isso identifica
     * exatamente esta credencial assinada: mudar uma vírgula muda o hash.
     */
    public String getHash() {
        if (assinatura == null) {
            throw new IllegalStateException("Credencial ainda não foi assinada");
        }
        return SecurityUtils.getHash(dataToSign() + SEP + assinatura);
    }

    /**
     * Já passou a data de validade? (a blockchain não sabe disto, calcula-se
     * aqui)
     */
    public boolean isExpired(long agora) {
        return agora > dataValidade;
    }

    // conversão para texto (para ficheiro / QR), no mesmo estilo do exemplo do prof
    public String toBase64() throws IOException {
        return Conversion.objectToString(this);
    }

    /**
     * Lê uma credencial a partir de texto Base64 vindo de FORA (ficheiro .lic
     * ou QR). Usa um filtro de desserialização: só aceita LicenseCredential e
     * String, e limita o tamanho. Qualquer outro objeto é rejeitado antes de
     * ser construído.
     */
    public static LicenseCredential fromBase64(String txt) throws Exception {
        byte[] bytes = Base64.getDecoder().decode(txt);
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
            in.setObjectInputFilter(ObjectInputFilter.Config.createFilter(
                    "licenseID.core.LicenseCredential;java.lang.String;maxbytes=20000;maxdepth=5;!*"));
            Object obj = in.readObject();
            if (!(obj instanceof LicenseCredential c)) {
                throw new IOException("O conteúdo não é uma credencial.");
            }
            return c;
        }
    }

    @Override
    public String toString() {
        return "Licença " + tipoLicenca + " [" + idLicenca + "]\n"
                + "Titular: " + nomeTitular + " | Cédula: " + numeroCedula + "\n"
                + "Emitida por: " + entidadeEmissora + "\n"
                + "Emissão: " + Instant.ofEpochMilli(dataEmissao)
                + " | Validade: " + Instant.ofEpochMilli(dataValidade);
    }

    public String getIdLicenca() {
        return idLicenca;
    }

    public String getNomeTitular() {
        return nomeTitular;
    }

    public String getNumeroCedula() {
        return numeroCedula;
    }

    public String getTipoLicenca() {
        return tipoLicenca;
    }

    public String getEntidadeEmissora() {
        return entidadeEmissora;
    }

    public long getDataEmissao() {
        return dataEmissao;
    }

    public long getDataValidade() {
        return dataValidade;
    }

    public String getPkEmissor() {
        return pkEmissor;
    }

    public String getPkTitular() {
        return pkTitular;
    }

    public String getAssinatura() {
        return assinatura;
    }

    private static final long serialVersionUID = 202611121000L;
}
