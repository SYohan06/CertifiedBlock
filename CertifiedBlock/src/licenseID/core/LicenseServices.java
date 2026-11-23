package licenseID.core;

import core.Block;
import core.BlockChain;
import java.security.PublicKey;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import utils.Conversion;
import utils.SecurityUtils;

/**
 * Serviço central das licenças: responde às perguntas sobre a cadeia
 * (estado de uma licença, emissores acreditados, cadeia válida) e, mais
 * tarde, escreve nela (emitir, renovar, revogar, acreditar).
 *
 * Feito até agora (leitura): verificar, validarCadeia, isAcreditado,
 * getChaveEmissor. A verificação segue a ordem de docs/REGRAS.md, secção 4:
 * a primeira verificação que falha decide o resultado.
 *
 * Por fazer (escrita, ver REGRAS.md 4.1): emitir, renovar, revogar, acreditar,
 * getUltimoRegisto, getHistorico.
 */
public class LicenseServices {

    /** Ficheiro da chave pública do MASTER, a âncora de confiança. */
    public static final String MASTER_KEY = "MASTER";

    private static final DateTimeFormatter DATA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    /** Estado + frase explicativa, para mostrar ao verificador. */
    public static class Resultado {

        private final LicenseStatus estado;
        private final String motivo;

        Resultado(LicenseStatus estado, String motivo) {
            this.estado = estado;
            this.motivo = motivo;
        }

        public LicenseStatus getEstado() { return estado; }
        public String getMotivo() { return motivo; }

        @Override
        public String toString() {
            return estado + ": " + motivo;
        }
    }

    /** A cadeia foi adulterada: nenhum resultado é fiável (REGRAS.md, secção 5). */
    public static class CadeiaInvalidaException extends Exception {
        public CadeiaInvalidaException(String msg) {
            super(msg);
        }
    }

    // ---------------------------------------------------------------- ACREDITAÇÃO

    /** A chave está acreditada pelo MASTER em algum ponto da cadeia? */
    public static boolean isAcreditado(PublicKey chaveEmissor, BlockChain bc) throws Exception {
        return getAcreditacao(chaveEmissor, bc) != null;
    }

    /**
     * Chave pública de um emissor acreditado, pelo nome da entidade
     * (ex: "Ordem dos Engenheiros"). Devolve null se não estiver acreditado.
     * A chave vem sempre da CADEIA, nunca de dentro de uma credencial.
     */
    public static PublicKey getChaveEmissor(String nomeEntidade, BlockChain bc) throws Exception {
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        List<Posicionado<AccreditationRecord>> acreditacoes = new ArrayList<>();
        lerRegistos(bc.getChain(), master, acreditacoes, new ArrayList<>());
        for (Posicionado<AccreditationRecord> a : acreditacoes) {
            if (a.valor.getNomeEntidade().equalsIgnoreCase(nomeEntidade)) {
                return a.valor.getPublicKey();
            }
        }
        return null;
    }

    /** Registo de acreditação desta chave (útil para obter o nome da entidade), ou null. */
    public static AccreditationRecord getAcreditacao(PublicKey chaveEmissor, BlockChain bc) throws Exception {
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        List<Posicionado<AccreditationRecord>> acreditacoes = new ArrayList<>();
        lerRegistos(bc.getChain(), master, acreditacoes, new ArrayList<>());
        Posicionado<AccreditationRecord> a = procurarAcreditacao(acreditacoes, chaveEmissor);
        return (a == null) ? null : a.valor;
    }

    // ---------------------------------------------------------------- VERIFICAÇÃO

    /** Versão para a interface: lê a chave do MASTER do ficheiro e usa a hora atual. */
    public static Resultado verificar(LicenseCredential c, BlockChain bc) throws Exception {
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        return verificar(c, bc.getChain(), master, System.currentTimeMillis());
    }

    /** Versão completa (útil para testes: cadeia, MASTER e "agora" explícitos). */
    public static Resultado verificar(LicenseCredential c, List<Block> cadeia,
            PublicKey chaveMaster, long agora) throws Exception {

        // 1. A cadeia está íntegra?
        validarCadeia(cadeia);

        // Lê os registos da cadeia, já filtrados pelas assinaturas
        List<Posicionado<AccreditationRecord>> acreditacoes = new ArrayList<>();
        List<Posicionado<LicenseRecord>> registos = new ArrayList<>();
        lerRegistos(cadeia, chaveMaster, acreditacoes, registos);

        // 2. O emissor está acreditado?
        // A chave que vem na credencial só serve para PROCURAR o emissor na lista.
        PublicKey chaveCredencial = Conversion.stringToObject(c.getPkEmissor());
        Posicionado<AccreditationRecord> acred = procurarAcreditacao(acreditacoes, chaveCredencial);
        if (acred == null) {
            return new Resultado(LicenseStatus.EMISSOR_NAO_ACREDITADO,
                    "A chave que assinou esta credencial não está acreditada pelo MASTER. "
                    + "A credencial diz ser de \"" + c.getEntidadeEmissora()
                    + "\", mas isso não pode ser confirmado.");
        }
        String emissor = acred.valor.getNomeEntidade();
        PublicKey chaveEmissor = acred.valor.getPublicKey();   // vem da CADEIA

        // 3. A assinatura bate certo com a chave desse emissor?
        if (!c.verifySignature(chaveEmissor)) {
            return new Resultado(LicenseStatus.ADULTERADA,
                    "A assinatura não corresponde aos dados: a credencial foi alterada "
                    + "depois de ser emitida por " + emissor + ".");
        }

        // 4. O idLicenca existe na cadeia? (conta só a PRIMEIRA emissão)
        Posicionado<LicenseRecord> emissao = null;
        for (Posicionado<LicenseRecord> r : registos) {
            if (r.valor.getTipo() == RecordType.EMISSAO
                    && r.valor.getIdLicenca().equals(c.getIdLicenca())) {
                emissao = r;
                break;
            }
        }
        if (emissao == null) {
            return new Resultado(LicenseStatus.DESCONHECIDA,
                    "Não existe nenhuma emissão com o id " + c.getIdLicenca() + " na blockchain.");
        }

        // 4a. A emissão foi feita pelo MESMO emissor que assinou a credencial?
        PublicKey chaveDaEmissao = Conversion.stringToObject(emissao.valor.getPkEmissor());
        if (!mesmaChave(chaveDaEmissao, chaveEmissor)) {
            return new Resultado(LicenseStatus.ADULTERADA,
                    "Esta licença foi registada por outra entidade, e não por " + emissor + ".");
        }

        // 4b. O emissor já estava acreditado quando registou a emissão?
        if (acred.posicao > emissao.posicao) {
            return new Resultado(LicenseStatus.EMISSOR_NAO_ACREDITADO,
                    emissor + " ainda não estava acreditado quando registou esta licença.");
        }

        // Percorre os registos desta licença, por ordem da cadeia
        String hashAtual = emissao.valor.getHashCredencial();
        Set<String> hashesAnteriores = new HashSet<>();
        Posicionado<LicenseRecord> revogacao = null;
        Posicionado<LicenseRecord> ultimaRenovacao = null;

        for (Posicionado<LicenseRecord> r : registos) {
            LicenseRecord reg = r.valor;
            if (r.posicao <= emissao.posicao || !reg.getIdLicenca().equals(c.getIdLicenca())) {
                continue;
            }
            // só o emissor original pode mexer na licença
            PublicKey chaveReg = Conversion.stringToObject(reg.getPkEmissor());
            if (!mesmaChave(chaveReg, chaveEmissor)) {
                continue;
            }
            if (reg.getTipo() == RecordType.REVOGACAO) {
                revogacao = r;
                break;                       // revogação é definitiva: o resto é ignorado
            }
            if (reg.getTipo() == RecordType.RENOVACAO) {
                hashesAnteriores.add(hashAtual);
                hashAtual = reg.getHashCredencial();
                ultimaRenovacao = r;
            }
            // EMISSAO repetida: ignorada
        }

        // 5. Existe revogação?
        if (revogacao != null) {
            return new Resultado(LicenseStatus.REVOGADA,
                    "Revogada por " + emissor + " em "
                    + DATA.format(Instant.ofEpochMilli(revogacao.valor.getTimestamp())) + ".");
        }

        // 6. O hash é o do último registo?
        String hashCredencial = c.getHash();
        if (!hashCredencial.equals(hashAtual)) {
            if (hashesAnteriores.contains(hashCredencial)) {
                return new Resultado(LicenseStatus.SUBSTITUIDA,
                        "Esta credencial é uma versão antiga. A licença foi renovada por "
                        + emissor + " em "
                        + DATA.format(Instant.ofEpochMilli(ultimaRenovacao.valor.getTimestamp()))
                        + "; peça ao titular a credencial atual.");
            }
            return new Resultado(LicenseStatus.ADULTERADA,
                    "A credencial não corresponde a nenhum registo desta licença na blockchain.");
        }

        // 7. Já caducou?
        String validade = DATA.format(Instant.ofEpochMilli(c.getDataValidade()));
        if (c.isExpired(agora)) {
            return new Resultado(LicenseStatus.CADUCADA,
                    "Emitida por " + emissor + ", mas caducou em " + validade + ".");
        }

        return new Resultado(LicenseStatus.VALIDA,
                "Emitida por " + emissor + ", válida até " + validade + ".");
    }

    /**
     * Confirma que nenhum bloco foi alterado, removido ou reordenado:
     * cada bloco é válido (hash e prova de trabalho) e aponta para o anterior.
     */
    public static void validarCadeia(List<Block> cadeia) throws CadeiaInvalidaException {
        if (cadeia == null || cadeia.isEmpty()) {
            throw new CadeiaInvalidaException("A blockchain está vazia.");
        }
        for (int i = 0; i < cadeia.size(); i++) {
            Block b = cadeia.get(i);
            if (!b.isValid()) {
                throw new CadeiaInvalidaException("O bloco " + i + " foi alterado "
                        + "(hash ou prova de trabalho inválidos).");
            }
            if (i > 0 && !b.getPreviousHash().equals(cadeia.get(i - 1).getCurrentHash())) {
                throw new CadeiaInvalidaException("O bloco " + i
                        + " não está ligado ao bloco anterior.");
            }
        }
    }

    // ---------------------------------------------------------------- auxiliares

    /** Um registo e a posição (índice do bloco) em que aparece na cadeia. */
    private static class Posicionado<T> {
        final T valor;
        final int posicao;

        Posicionado(T valor, int posicao) {
            this.valor = valor;
            this.posicao = posicao;
        }
    }

    /**
     * Separa os blocos por tipo. Ignora: o génese do professor (Transaction),
     * registos com assinatura inválida e acreditações que não são do MASTER.
     */
    private static void lerRegistos(List<Block> cadeia, PublicKey chaveMaster,
            List<Posicionado<AccreditationRecord>> acreditacoes,
            List<Posicionado<LicenseRecord>> registos) {
        for (int i = 0; i < cadeia.size(); i++) {
            Object obj;
            try {
                obj = Conversion.stringToObject(cadeia.get(i).getData());
            } catch (Exception ex) {
                continue;   // não é um objeto nosso
            }
            if (obj instanceof AccreditationRecord a && a.isSignatureValid(chaveMaster)) {
                acreditacoes.add(new Posicionado<>(a, i));
            } else if (obj instanceof LicenseRecord r && r.isSignatureValid()) {
                registos.add(new Posicionado<>(r, i));
            }
        }
    }

    /** Primeira acreditação (válida) desta chave. */
    private static Posicionado<AccreditationRecord> procurarAcreditacao(
            List<Posicionado<AccreditationRecord>> acreditacoes, PublicKey chave) throws Exception {
        for (Posicionado<AccreditationRecord> a : acreditacoes) {
            if (mesmaChave(a.valor.getPublicKey(), chave)) {
                return a;
            }
        }
        return null;
    }

    /** Compara chaves pelo conteúdo (não pela forma como foram serializadas). */
    private static boolean mesmaChave(PublicKey a, PublicKey b) {
        return a != null && b != null && Arrays.equals(a.getEncoded(), b.getEncoded());
    }
}
