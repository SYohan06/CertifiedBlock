package licenseID.core;

import core.Block;
import core.BlockChain;
import java.security.PrivateKey;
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
 * Serviço central das licenças: responde às perguntas sobre a cadeia (estado de
 * uma licença, emissores acreditados, cadeia válida) e escreve nela (emitir,
 * renovar, revogar, acreditar), sempre depois de confirmar as regras.
 *
 * Feito até agora (leitura): verificar, validarCadeia, isAcreditado,
 * getChaveEmissor. A verificação segue a ordem de docs/REGRAS.md, secção 4: a
 * primeira verificação que falha decide o resultado.
 *
 * Por fazer (escrita, ver REGRAS.md 4.1): emitir, renovar, revogar, acreditar,
 * getUltimoRegisto, getHistorico.
 */
public class LicenseServices {

    /**
     * Ficheiro da chave pública do MASTER, a âncora de confiança.
     */
    public static final String MASTER_KEY = "MASTER";

    private static final DateTimeFormatter DATA
            = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    /**
     * Estado + frase explicativa, para mostrar ao verificador.
     */
    public static class Resultado {

        private final LicenseStatus estado;
        private final String motivo;

        Resultado(LicenseStatus estado, String motivo) {
            this.estado = estado;
            this.motivo = motivo;
        }

        public LicenseStatus getEstado() {
            return estado;
        }

        public String getMotivo() {
            return motivo;
        }

        @Override
        public String toString() {
            return estado + ": " + motivo;
        }
    }

    /**
     * A cadeia foi adulterada: nenhum resultado é fiável (REGRAS.md, secção 5).
     */
    public static class CadeiaInvalidaException extends Exception {

        public CadeiaInvalidaException(String msg) {
            super(msg);
        }
    }

    /**
     * As regras não permitem a operação (REGRAS.md, secção 4.1); a mensagem diz
     * porquê.
     */
    public static class OperacaoRecusadaException extends Exception {

        public OperacaoRecusadaException(String msg) {
            super(msg);
        }
    }

    // ---------------------------------------------------------------- ACREDITAÇÃO
    /**
     * A chave está acreditada pelo MASTER em algum ponto da cadeia?
     */
    public static boolean isAcreditado(PublicKey chaveEmissor, BlockChain bc) throws Exception {
        return getAcreditacao(chaveEmissor, bc) != null;
    }

    /**
     * Chave pública de um emissor acreditado, pelo nome da entidade (ex: "Ordem
     * dos Engenheiros"). Devolve null se não estiver acreditado. A chave vem
     * sempre da CADEIA, nunca de dentro de uma credencial.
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

    /**
     * Registo de acreditação desta chave (útil para obter o nome da entidade),
     * ou null.
     */
    public static AccreditationRecord getAcreditacao(PublicKey chaveEmissor, BlockChain bc) throws Exception {
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        List<Posicionado<AccreditationRecord>> acreditacoes = new ArrayList<>();
        lerRegistos(bc.getChain(), master, acreditacoes, new ArrayList<>());
        Posicionado<AccreditationRecord> a = procurarAcreditacao(acreditacoes, chaveEmissor);
        return (a == null) ? null : a.valor;
    }

    // ---------------------------------------------------------------- VERIFICAÇÃO
    /**
     * Versão para a interface: lê a chave do MASTER do ficheiro e usa a hora
     * atual.
     */
    public static Resultado verificar(LicenseCredential c, BlockChain bc) throws Exception {
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        return verificar(c, bc.getChain(), master, System.currentTimeMillis());
    }

    /**
     * Versão completa (útil para testes: cadeia, MASTER e "agora" explícitos).
     */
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

        // 3a. O emissor está acreditado para ESTE tipo de licença?
        if (!acred.valor.podeEmitir(c.getTipoLicenca())) {
            return new Resultado(LicenseStatus.EMISSOR_NAO_ACREDITADO,
                    emissor + " não está acreditada para emitir licenças de \""
                    + c.getTipoLicenca() + "\".");
        }

        // 4. O idLicenca existe na cadeia? (conta só a PRIMEIRA emissão)
        LicencaNaCadeia lic = analisarLicenca(c.getIdLicenca(), registos);
        if (lic == null) {
            return new Resultado(LicenseStatus.DESCONHECIDA,
                    "Não existe nenhuma emissão com o id " + c.getIdLicenca() + " na blockchain.");
        }

        // 4a. A emissão foi feita pelo MESMO emissor que assinou a credencial?
        if (!mesmaChave(lic.chaveEmissor, chaveEmissor)) {
            return new Resultado(LicenseStatus.ADULTERADA,
                    "Esta licença foi registada por outra entidade, e não por " + emissor + ".");
        }

        // 4b. O emissor já estava acreditado quando registou a emissão?
        if (acred.posicao > lic.emissao.posicao) {
            return new Resultado(LicenseStatus.EMISSOR_NAO_ACREDITADO,
                    emissor + " ainda não estava acreditado quando registou esta licença.");
        }

        // 5. Existe revogação?
        if (lic.revogacao != null) {
            return new Resultado(LicenseStatus.REVOGADA,
                    "Revogada por " + emissor + " em "
                    + DATA.format(Instant.ofEpochMilli(lic.revogacao.valor.getTimestamp())) + ".");
        }

        // 6. O hash é o do último registo?
        String hashCredencial = c.getHash();
        if (!hashCredencial.equals(lic.hashAtual)) {
            if (lic.hashesAnteriores.contains(hashCredencial)) {
                return new Resultado(LicenseStatus.SUBSTITUIDA,
                        "Esta credencial é uma versão antiga. A licença foi renovada por "
                        + emissor + " em "
                        + DATA.format(Instant.ofEpochMilli(lic.ultimaRenovacao.valor.getTimestamp()))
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

    // ------------------- REVOGAÇÃO -------------------------------------------
    /**
     * Revoga uma licença: escreve um registo REVOGACAO na cadeia.
     *
     * Verificações (REGRAS.md 4.1): cadeia íntegra; a licença existe; quem
     * revoga é o emissor da emissão; a licença ainda não foi revogada. NÃO
     * exige que o emissor continue acreditado (revogar é uma ação protetora:
     * quem perdeu a acreditação pode sempre cancelar o que emitiu).
     *
     * ATENÇÃO: minera um bloco (demora). Nas interfaces, chamar dentro de um
     * SwingWorker. Passar uma BlockChain acabada de ler (new BlockChain()).
     *
     * @return o registo escrito na cadeia
     * @throws OperacaoRecusadaException se as regras não permitirem
     * @throws CadeiaInvalidaException se a cadeia estiver adulterada
     */
    public static LicenseRecord revogar(String idLicenca, PublicKey pkEmissor,
            PrivateKey skEmissor, BlockChain bc) throws Exception {
        List<Block> cadeia = bc.getChain();

        // 1. cadeia íntegra
        validarCadeia(cadeia);

        // 2. a licença existe?
        List<Posicionado<LicenseRecord>> registos = new ArrayList<>();
        lerRegistos(cadeia, null, new ArrayList<>(), registos);   // aqui não interessam as acreditações
        LicencaNaCadeia lic = analisarLicenca(idLicenca, registos);
        if (lic == null) {
            throw new OperacaoRecusadaException("Não existe nenhuma licença com o id " + idLicenca + ".");
        }

        // 3. quem revoga é o emissor original?
        if (!mesmaChave(lic.chaveEmissor, pkEmissor)) {
            throw new OperacaoRecusadaException("Só a entidade que emitiu esta licença a pode revogar.");
        }

        // 4. ainda não foi revogada?
        if (lic.revogacao != null) {
            throw new OperacaoRecusadaException("Esta licença já foi revogada em "
                    + DATA.format(Instant.ofEpochMilli(lic.revogacao.valor.getTimestamp())) + ".");
        }

        // cria o registo assinado e confirma que as duas chaves são do mesmo par
        LicenseRecord registo = LicenseRecord.revogacao(idLicenca, pkEmissor, skEmissor);
        if (!registo.isSignatureValid()) {
            throw new OperacaoRecusadaException(
                    "A chave privada não corresponde à chave pública do emissor.");
        }

        bc.addData(registo.toBase64());   // minera e grava
        return registo;
    }

    // ------------------- EMISSÃO ---------------------------------------------
    /**
     * Emite uma licença: assina a credencial e escreve um registo EMISSAO na
     * cadeia (só o hash da credencial e a chave do emissor; os dados pessoais
     * ficam fora da cadeia, na credencial).
     *
     * Verificações (REGRAS.md 4.1): cadeia íntegra; emissor acreditado pelo
     * MASTER; ainda não existe nenhuma licença com este id.
     *
     * Este método assina a credencial, por isso deve chegar por assinar.
     *
     * ATENÇÃO: minera um bloco (demora). Nas interfaces, chamar dentro de um
     * SwingWorker. Passar uma BlockChain acabada de ler (new BlockChain()).
     *
     * @return o registo escrito na cadeia
     * @throws OperacaoRecusadaException se as regras não permitirem
     * @throws CadeiaInvalidaException se a cadeia estiver adulterada
     */
    public static LicenseRecord emitir(LicenseCredential c, PublicKey pkEmissor,
            PrivateKey skEmissor, BlockChain bc) throws Exception {
        List<Block> cadeia = bc.getChain();

        // 1. cadeia íntegra
        validarCadeia(cadeia);

        // 2. o emissor está acreditado?
        if (!isAcreditado(pkEmissor, bc)) {
            throw new OperacaoRecusadaException("Emissor não acreditado pelo MASTER.");
        }
        // a credencial diz ser deste emissor?
        PublicKey chaveNaCredencial = Conversion.stringToObject(c.getPkEmissor());
        if (!mesmaChave(chaveNaCredencial, pkEmissor)) {
            throw new OperacaoRecusadaException(
                    "A chave do emissor indicada na credencial não é a que está a ser usada.");
        }
        // o emissor está acreditado para este tipo de licença?
        exigirTipoAcreditado(pkEmissor, c.getTipoLicenca(), bc);

        // 3. o idLicenca ainda não existe?
        List<Posicionado<LicenseRecord>> registos = new ArrayList<>();
        lerRegistos(cadeia, null, new ArrayList<>(), registos);
        LicencaNaCadeia existente = analisarLicenca(c.getIdLicenca(), registos);
        if (existente != null) {
            throw new OperacaoRecusadaException("Já existe uma licença com o id " + c.getIdLicenca() + ".");
        }

        // 4. o emissor assina a credencial
        c.sign(skEmissor);

        // 5. cria o registo assinado e confirma que as duas chaves são do mesmo par
        LicenseRecord registo = LicenseRecord.emissao(c, pkEmissor, skEmissor);
        if (!registo.isSignatureValid()) {
            throw new OperacaoRecusadaException(
                    "A chave privada não corresponde à chave pública do emissor.");
        }

        bc.addData(registo.toBase64());   // minera e grava
        return registo;
    }

    // ------------------- RENOVAÇÃO -------------------------------------------
    /**
     * Renova uma licença: escreve um registo RENOVACAO na cadeia com o hash da
     * credencial nova. A credencial antiga passa a SUBSTITUIDA.
     *
     * Verificações (REGRAS.md 4.1): cadeia íntegra; emissor acreditado; a
     * licença existe; quem renova é o emissor da emissão; a licença não foi
     * revogada. Uma licença CADUCADA pode ser renovada (é para isso que serve).
     *
     * A credencial nova traz o mesmo idLicenca e as datas atualizadas. É este
     * método que a assina (como no emitir), por isso deve chegar por assinar.
     *
     * ATENÇÃO: minera um bloco (demora). Nas interfaces, chamar dentro de um
     * SwingWorker. Passar uma BlockChain acabada de ler (new BlockChain()).
     *
     * @return o registo escrito na cadeia
     * @throws OperacaoRecusadaException se as regras não permitirem
     * @throws CadeiaInvalidaException se a cadeia estiver adulterada
     */
    public static LicenseRecord renovar(LicenseCredential nova, PublicKey pkEmissor,
            PrivateKey skEmissor, BlockChain bc) throws Exception {
        List<Block> cadeia = bc.getChain();

        // 1. cadeia íntegra
        validarCadeia(cadeia);

        // 2. emissor acreditado (o mesmo método que o emitir usa)
        if (!isAcreditado(pkEmissor, bc)) {
            throw new OperacaoRecusadaException("Emissor não acreditado pelo MASTER.");
        }
        // 2b. a credencial diz ser deste emissor?
        PublicKey chaveNaCredencial = Conversion.stringToObject(nova.getPkEmissor());
        if (!mesmaChave(chaveNaCredencial, pkEmissor)) {
            throw new OperacaoRecusadaException(
                    "A chave do emissor indicada na credencial não é a que está a ser usada.");
        }
        // 2c. o emissor está acreditado para este tipo de licença?
        exigirTipoAcreditado(pkEmissor, nova.getTipoLicenca(), bc);

        // 3. a licença existe?
        List<Posicionado<LicenseRecord>> registos = new ArrayList<>();
        lerRegistos(cadeia, null, new ArrayList<>(), registos);   // aqui não interessam as acreditações
        LicencaNaCadeia lic = analisarLicenca(nova.getIdLicenca(), registos);
        if (lic == null) {
            throw new OperacaoRecusadaException("Não existe nenhuma licença com o id "
                    + nova.getIdLicenca() + ".");
        }

        // 4. quem renova é o emissor original?
        if (!mesmaChave(lic.chaveEmissor, pkEmissor)) {
            throw new OperacaoRecusadaException("Só a entidade que emitiu esta licença a pode renovar.");
        }

        // 5. ainda não foi revogada? (caducada pode renovar)
        if (lic.revogacao != null) {
            throw new OperacaoRecusadaException("Esta licença foi revogada e não pode ser renovada.");
        }

        // 6. assina a credencial nova e cria o registo assinado; confirma que
        //    as duas chaves são do mesmo par
        nova.sign(skEmissor);
        LicenseRecord registo = LicenseRecord.renovacao(nova, pkEmissor, skEmissor);
        if (!registo.isSignatureValid()) {
            throw new OperacaoRecusadaException(
                    "A chave privada não corresponde à chave pública do emissor.");
        }

        bc.addData(registo.toBase64());   // minera e grava
        return registo;
    }
    
    // ------------------- ACREDITAÇÃO -----------------------------------------

    /**
     * Acredita um emissor: o MASTER escreve na cadeia um registo ACREDITACAO a
     * declarar que a chave pkEmissor pertence a nomeEntidade e pode emitir
     * licenças dos tipos indicados.
     *
     * Verificações: cadeia íntegra; os tipos são válidos (pelo menos um, sem
     * repetidos, vazios, ";" ou "|"); a chave ainda não está acreditada; o nome
     * ainda não está em uso por outra chave; nenhum dos tipos é já emitido por
     * outra entidade (REGRAS.md: cada tipo de licença tem uma só entidade
     * emissora); a chave privada é a do MASTER (a assinatura do registo
     * confere com o ficheiro MASTER.pub).
     *
     * ATENÇÃO: minera um bloco (demora). Nas interfaces, chamar dentro de um
     * SwingWorker. Passar uma BlockChain acabada de ler (new BlockChain()).
     *
     * @return o registo escrito na cadeia
     * @throws OperacaoRecusadaException se as regras não permitirem
     * @throws CadeiaInvalidaException se a cadeia estiver adulterada
     */
    public static AccreditationRecord acreditar(String nomeEntidade, PublicKey pkEmissor,
            List<String> tiposLicenca, PrivateKey skMaster, BlockChain bc) throws Exception {

        // 1. cadeia íntegra
        validarCadeia(bc.getChain());

        // 1b. os tipos de licença são válidos?
        if (tiposLicenca == null || tiposLicenca.isEmpty()) {
            throw new OperacaoRecusadaException("Indique pelo menos um tipo de licença.");
        }
        for (String tipo : tiposLicenca) {
            if (tipo == null || tipo.isBlank()) {
                throw new OperacaoRecusadaException("Há um tipo de licença vazio.");
            }
            if (tipo.contains(";") || tipo.contains("|")) {
                throw new OperacaoRecusadaException("O tipo \"" + tipo + "\" não pode conter \";\" nem \"|\".");
            }
        }
        if (new HashSet<>(tiposLicenca).size() != tiposLicenca.size()) {
            throw new OperacaoRecusadaException("Há tipos de licença repetidos.");
        }

        // 2. esta chave já está acreditada?
        if (isAcreditado(pkEmissor, bc)) {
            throw new OperacaoRecusadaException("Esta chave já está acreditada.");
        }

        // 3. este nome já está em uso por outra chave?
        if (getChaveEmissor(nomeEntidade, bc) != null) {
            throw new OperacaoRecusadaException("O nome \"" + nomeEntidade + "\" já está acreditado.");
        }

        // 3b. cada tipo de licença tem uma só entidade emissora
        for (AccreditationRecord outra : lerAcreditacoes(bc.getChain())) {
            for (String tipo : tiposLicenca) {
                if (outra.podeEmitir(tipo)) {
                    throw new OperacaoRecusadaException("O tipo \"" + tipo + "\" já é emitido por "
                            + outra.getNomeEntidade() + ".");
                }
            }
        }

        // 4. cria o registo e confirma que quem assinou foi o MASTER
        AccreditationRecord registo = new AccreditationRecord(nomeEntidade, pkEmissor, tiposLicenca, skMaster);
        PublicKey master = SecurityUtils.loadPublicKey(MASTER_KEY);
        if (!registo.isSignatureValid(master)) {
            throw new OperacaoRecusadaException("Só o MASTER pode acreditar emissores.");
        }

        bc.addData(registo.toBase64());   // minera e grava
        return registo;
    }

    /**
     * Confirma que nenhum bloco foi alterado, removido ou reordenado: cada
     * bloco é válido (hash e prova de trabalho) e aponta para o anterior.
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
            if (b.getDificulty() != BlockChain.DIFICULTY) {
                throw new CadeiaInvalidaException("O bloco " + i + " tem dificuldade "
                        + b.getDificulty() + " em vez de " + BlockChain.DIFICULTY + ".");
            }
            if (i > 0 && !b.getPreviousHash().equals(cadeia.get(i - 1).getCurrentHash())) {
                throw new CadeiaInvalidaException("O bloco " + i
                        + " não está ligado ao bloco anterior.");
            }
        }
    }

    // ---------------------------------------------------------------- auxiliares
    // Para a revogação
    private static class LicencaNaCadeia {

        Posicionado<LicenseRecord> emissao;          // a PRIMEIRA emissão com este id
        PublicKey chaveEmissor;                      // quem a emitiu (só ele pode mexer nela)
        Posicionado<LicenseRecord> revogacao;        // null se não foi revogada
        Posicionado<LicenseRecord> ultimaRenovacao;  // null se nunca foi renovada
        String hashAtual;                            // hash da credencial em vigor
        Set<String> hashesAnteriores = new HashSet<>();
    }

    /**
     * Percorre os registos de uma licença por ordem da cadeia. Devolve null se
     * não houver emissão. Ignora registos de outras chaves, emissões repetidas
     * e tudo o que vier depois de uma revogação (que é definitiva).
     */
    private static LicencaNaCadeia analisarLicenca(String idLicenca,
            List<Posicionado<LicenseRecord>> registos) throws Exception {
        LicencaNaCadeia lic = null;
        for (Posicionado<LicenseRecord> r : registos) {
            LicenseRecord reg = r.valor;
            if (!reg.getIdLicenca().equals(idLicenca)) {
                continue;
            }
            if (lic == null) {
                if (reg.getTipo() == RecordType.EMISSAO) {
                    lic = new LicencaNaCadeia();
                    lic.emissao = r;
                    lic.chaveEmissor = Conversion.stringToObject(reg.getPkEmissor());
                    lic.hashAtual = reg.getHashCredencial();
                }
                continue;   // renovações/revogações antes da emissão são ignoradas
            }
            // só o emissor original pode mexer na licença
            PublicKey chaveReg = Conversion.stringToObject(reg.getPkEmissor());
            if (!mesmaChave(chaveReg, lic.chaveEmissor)) {
                continue;
            }
            if (reg.getTipo() == RecordType.REVOGACAO) {
                lic.revogacao = r;
                break;      // revogação é definitiva: o resto é ignorado
            }
            if (reg.getTipo() == RecordType.RENOVACAO) {
                lic.hashesAnteriores.add(lic.hashAtual);
                lic.hashAtual = reg.getHashCredencial();
                lic.ultimaRenovacao = r;
            }
            // EMISSAO repetida: ignorada
        }
        return lic;
    }

    /**
     * Um registo e a posição (índice do bloco) em que aparece na cadeia.
     */
    private static class Posicionado<T> {

        final T valor;
        final int posicao;

        Posicionado(T valor, int posicao) {
            this.valor = valor;
            this.posicao = posicao;
        }
    }

    /** Todas as acreditações válidas (assinadas pelo MASTER) da cadeia. */
    private static List<AccreditationRecord> lerAcreditacoes(List<Block> cadeia) throws Exception {
        List<Posicionado<AccreditationRecord>> acreditacoes = new ArrayList<>();
        lerRegistos(cadeia, SecurityUtils.loadPublicKey(MASTER_KEY), acreditacoes, new ArrayList<>());
        List<AccreditationRecord> resultado = new ArrayList<>();
        for (Posicionado<AccreditationRecord> a : acreditacoes) {
            resultado.add(a.valor);
        }
        return resultado;
    }

    /** Recusa a operação se o emissor não estiver acreditado para este tipo de licença. */
    private static void exigirTipoAcreditado(PublicKey pkEmissor, String tipoLicenca,
            BlockChain bc) throws Exception {
        AccreditationRecord acred = getAcreditacao(pkEmissor, bc);
        if (acred == null || !acred.podeEmitir(tipoLicenca)) {
            String nome = (acred == null) ? "O emissor" : acred.getNomeEntidade();
            throw new OperacaoRecusadaException(nome + " não está acreditada para emitir licenças de \""
                    + tipoLicenca + "\".");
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

    /**
     * Primeira acreditação (válida) desta chave.
     */
    private static Posicionado<AccreditationRecord> procurarAcreditacao(
            List<Posicionado<AccreditationRecord>> acreditacoes, PublicKey chave) throws Exception {
        for (Posicionado<AccreditationRecord> a : acreditacoes) {
            if (mesmaChave(a.valor.getPublicKey(), chave)) {
                return a;
            }
        }
        return null;
    }

    /**
     * Compara chaves pelo conteúdo (não pela forma como foram serializadas).
     */
    private static boolean mesmaChave(PublicKey a, PublicKey b) {
        return a != null && b != null && Arrays.equals(a.getEncoded(), b.getEncoded());
    }
}
