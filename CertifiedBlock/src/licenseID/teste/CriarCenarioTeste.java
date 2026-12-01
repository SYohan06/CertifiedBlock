package licenseID.teste;

import core.Block;
import core.BlockChain;
import core.MinerPOW;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.List;
import licenseID.core.AccreditationRecord;
import licenseID.core.LicenseCredential;
import licenseID.core.LicenseRecord;
import licenseID.core.LicenseStatus;
import licenseID.core.LicenseServices;
import utils.SecurityUtils;

/**
 * Cria uma blockchain de teste com todos os casos do REGRAS.md e gera um
 * ficheiro .lic por caso na pasta "testes_verificacao/". No fim, verifica cada
 * um e diz se o resultado é o esperado.
 *
 * ATENÇÃO: substitui o blockchain.bc da pasta do projeto (o antigo fica
 * guardado como blockchain.bc.bak). Correr com Run File.
 */
public class CriarCenarioTeste {

    private static final long DIA = 24L * 3600 * 1000;
    private static final List<String> TIPOS_ENGENHEIROS = List.of("Engenharia Civil",
            "Engenharia Eletrotécnica", "Engenharia Química", "Engenharia Mecânica", "Engenharia Informática");

    private static final List<String> TIPOS_MEDICOS = List.of("Medicina",
            "Medicina Geral e Familiar", "Pediatria", "Cardiologia", "Psiquiatria");

    private static final File PASTA = new File("testes_verificacao");

    public static void main(String[] args) throws Exception {
        long agora = System.currentTimeMillis();
        PASTA.mkdirs();

        // credenciais e carteiras de um cenário anterior ficam inválidas (cadeia e chaves novas):
        // apagam-se para a demo começar do zero
        apagarPasta(Path.of("credenciais_emitidas"));
        apagarPasta(Path.of("carteira"));

        // 0. Começar de uma cadeia nova (guardando a antiga)
        Path bc = Path.of(BlockChain.FILENAME);
        if (Files.exists(bc)) {
            Files.move(bc, Path.of(BlockChain.FILENAME + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        BlockChain cadeia = new BlockChain();   // cria o bloco génese (precisa de MASTER.priv)

        PrivateKey master = SecurityUtils.loadPrivateKey("MASTER", "123qwe");

        // Emissores e titulares de teste (as chaves são guardadas em ficheiro para as interfaces)
        KeyPair engenheiros = SecurityUtils.generateKeyPair(2048);
        KeyPair medicos = SecurityUtils.generateKeyPair(2048);
        KeyPair impostor = SecurityUtils.generateKeyPair(2048);   // nunca acreditado
        KeyPair titular = SecurityUtils.generateKeyPair(2048);

        // Guardar as chaves da Ordem dos Engenheiros e Medicos em ficheiro, para o EmissorUI
        SecurityUtils.savePublicKey(engenheiros.getPublic(), "OrdemEngenheiros");
        SecurityUtils.savePrivateKey(engenheiros.getPrivate(), "OrdemEngenheiros", "123qwe");

        SecurityUtils.savePublicKey(medicos.getPublic(), "OrdemMedicos");
        SecurityUtils.savePrivateKey(medicos.getPrivate(), "OrdemMedicos", "123qwe");

        //chave publica de um titular de teste 
        SecurityUtils.savePublicKey(titular.getPublic(), "TitularTeste");
        SecurityUtils.savePrivateKey(titular.getPrivate(), "TitularTeste", "123qwe");

        // segundo titular, Ana
        KeyPair ana = SecurityUtils.generateKeyPair(2048);
        SecurityUtils.savePublicKey(ana.getPublic(), "AnaSilva");
        SecurityUtils.savePrivateKey(ana.getPrivate(), "AnaSilva", "123qwe");

        // terceiro titular, Bruno 
        KeyPair bruno = SecurityUtils.generateKeyPair(2048);
        SecurityUtils.savePublicKey(bruno.getPublic(), "BrunoCosta");
        SecurityUtils.savePrivateKey(bruno.getPrivate(), "BrunoCosta", "123qwe");

        // cópia das chaves PÚBLICAS dos titulares para a pasta que o EmissorUI abre
        // (representa as chaves que os titulares entregaram à Ordem)
        Files.createDirectories(Path.of("chaves_titulares"));
        SecurityUtils.savePublicKey(titular.getPublic(), "chaves_titulares/TitularTeste");
        SecurityUtils.savePublicKey(ana.getPublic(), "chaves_titulares/AnaSilva");
        SecurityUtils.savePublicKey(bruno.getPublic(), "chaves_titulares/BrunoCosta");

        // 1. O MASTER acredita dois emissores
        cadeia.addData(new AccreditationRecord("Ordem dos Engenheiros", engenheiros.getPublic(),
                TIPOS_ENGENHEIROS, master).toBase64());
        cadeia.addData(new AccreditationRecord("Ordem dos Médicos", medicos.getPublic(),
                TIPOS_MEDICOS, master).toBase64());

        // 2. VALIDA: emitida e nada mais
        LicenseCredential valida = credencial("Ana Silva", "Engenharia Civil", "Ordem dos Engenheiros",
                agora, agora + 365 * DIA, engenheiros, titular);
        cadeia.addData(LicenseRecord.emissao(valida, engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        guardar(valida, "valida.lic");

        // 3. REVOGADA: emitida e depois revogada
        LicenseCredential revogada = credencial("Bruno Costa", "Engenharia Eletrotécnica", "Ordem dos Engenheiros",
                agora, agora + 365 * DIA, engenheiros, titular);
        cadeia.addData(LicenseRecord.emissao(revogada, engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        cadeia.addData(LicenseRecord.revogacao(revogada.getIdLicenca(), engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        guardar(revogada, "revogada.lic");

        // 4. CADUCADA: validade já passou
        LicenseCredential caducada = credencial("Carla Dias", "Engenharia Química", "Ordem dos Engenheiros",
                agora - 400 * DIA, agora - 35 * DIA, engenheiros, titular);
        cadeia.addData(LicenseRecord.emissao(caducada, engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        guardar(caducada, "caducada.lic");

        // 5. SUBSTITUIDA: renovada; a credencial antiga deixa de valer, a nova vale
        LicenseCredential antiga = credencial("Diogo Reis", "Medicina", "Ordem dos Médicos",
                agora - 400 * DIA, agora - 35 * DIA, medicos, titular);
        cadeia.addData(LicenseRecord.emissao(antiga, medicos.getPublic(), medicos.getPrivate()).toBase64());
        LicenseCredential nova = new LicenseCredential(antiga.getIdLicenca(), "Diogo Reis", antiga.getNumeroCedula(),
                "Medicina", "Ordem dos Médicos", agora, agora + 365 * DIA, medicos.getPublic(), titular.getPublic());
        nova.sign(medicos.getPrivate());
        cadeia.addData(LicenseRecord.renovacao(nova, medicos.getPublic(), medicos.getPrivate()).toBase64());
        guardar(antiga, "renovada_versao_antiga.lic");
        guardar(nova, "renovada_versao_atual.lic");

        // 6. EMISSOR_NAO_ACREDITADO: um "emissor" que o MASTER nunca acreditou
        LicenseCredential falsa = credencial("Eva Lima", "Engenharia Civil", "Ordem dos Engenheiros",
                agora, agora + 365 * DIA, impostor, titular);
        cadeia.addData(LicenseRecord.emissao(falsa, impostor.getPublic(), impostor.getPrivate()).toBase64());
        guardar(falsa, "emissor_nao_acreditado.lic");

        // 7. DESCONHECIDA: assinada por um emissor acreditado mas nunca registada
        LicenseCredential naoRegistada = credencial("Filipe Rocha", "Engenharia Mecânica", "Ordem dos Engenheiros",
                agora, agora + 365 * DIA, engenheiros, titular);
        guardar(naoRegistada, "desconhecida.lic");

        // 8. ADULTERADA: outro emissor acreditado (Médicos) "apropria-se" do id da licença válida
        LicenseCredential roubada = new LicenseCredential(valida.getIdLicenca(), "Ana Silva", valida.getNumeroCedula(),
                "Medicina", "Ordem dos Médicos", agora, agora + 365 * DIA, medicos.getPublic(), titular.getPublic());
        roubada.sign(medicos.getPrivate());
        guardar(roubada, "adulterada_outro_emissor.lic");

        // 9. Licença que vai ser revogada pelo LicenseServices.revogar (no fim do teste)
        LicenseCredential aRevogar = credencial("Gil Matos", "Engenharia Civil", "Ordem dos Engenheiros",
                agora, agora + 365 * DIA, engenheiros, titular);
        cadeia.addData(LicenseRecord.emissao(aRevogar, engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        guardar(aRevogar, "revogada_pelo_servico.lic");

        System.out.println("\nBlockchain criada com " + cadeia.getChain().size() + " blocos.");
        System.out.println("Credenciais de teste em: " + PASTA.getAbsolutePath() + "\n");

        // ---- Verificar cada caso
        BlockChain lida = new BlockChain();   // relê do ficheiro, como a interface faz
        int falhas = 0;
        falhas += confirmar("valida.lic", LicenseStatus.VALIDA, lida);
        falhas += confirmar("revogada.lic", LicenseStatus.REVOGADA, lida);
        falhas += confirmar("caducada.lic", LicenseStatus.CADUCADA, lida);
        falhas += confirmar("renovada_versao_antiga.lic", LicenseStatus.SUBSTITUIDA, lida);
        falhas += confirmar("renovada_versao_atual.lic", LicenseStatus.VALIDA, lida);
        falhas += confirmar("emissor_nao_acreditado.lic", LicenseStatus.EMISSOR_NAO_ACREDITADO, lida);
        falhas += confirmar("desconhecida.lic", LicenseStatus.DESCONHECIDA, lida);
        falhas += confirmar("adulterada_outro_emissor.lic", LicenseStatus.ADULTERADA, lida);

        // ---- Cadeia adulterada: trocar os dados de um bloco tem de ser detetado
        List<Block> copia = new ArrayList<>(lida.getChain());
        Block original = copia.get(3);
        copia.set(3, new Block(original.getPreviousHash(), original.getData() + "x",
                original.getNonce(), original.getDificulty(), original.getCurrentHash()));
        try {
            LicenseServices.validarCadeia(copia);
            System.out.println("FALHOU  cadeia adulterada não foi detetada");
            falhas++;
        } catch (LicenseServices.CadeiaInvalidaException ex) {
            System.out.println("OK      cadeia adulterada -> " + ex.getMessage());
        }

        // ---- Cadeia com um bloco de dificuldade errada (dificuldade 1 em vez de 3)
        List<Block> copia2 = new ArrayList<>(lida.getChain());
        Block orig2 = copia2.get(copia2.size() - 1);
        String prev2 = orig2.getPreviousHash();
        String dados2 = orig2.getData();
        int nonce2 = MinerPOW.getNonce(prev2 + dados2 + 1, 1);
        String hash2 = SecurityUtils.getHash(prev2 + dados2 + 1 + nonce2);
        copia2.set(copia2.size() - 1, new Block(prev2, dados2, nonce2, 1, hash2));
        try {
            LicenseServices.validarCadeia(copia2);
            System.out.println("FALHOU  dificuldade errada não foi detetada");
            falhas++;
        } catch (LicenseServices.CadeiaInvalidaException ex) {
            System.out.println("OK      dificuldade errada -> " + ex.getMessage());
        }

        // ---- Emissores acreditados
        falhas += confirmarBool("Ordem dos Engenheiros acreditada",
                LicenseServices.isAcreditado(engenheiros.getPublic(), lida), true);
        falhas += confirmarBool("impostor não acreditado",
                LicenseServices.isAcreditado(impostor.getPublic(), lida), false);
        PublicKey chaveMedicos = LicenseServices.getChaveEmissor("Ordem dos Médicos", lida);
        falhas += confirmarBool("chave da Ordem dos Médicos obtida da cadeia",
                chaveMedicos != null && java.util.Arrays.equals(
                        chaveMedicos.getEncoded(), medicos.getPublic().getEncoded()), true);

        // ---- LicenseServices.revogar
        System.out.println();
        String idRevogar = aRevogar.getIdLicenca();
        falhas += confirmarVerificar("antes de revogar", "revogada_pelo_servico.lic", LicenseStatus.VALIDA);
        falhas += confirmarRecusa("revogar com outro emissor (Médicos)",
                () -> LicenseServices.revogar(idRevogar, medicos.getPublic(), medicos.getPrivate(), new BlockChain()));
        falhas += confirmarRecusa("revogar um id que não existe",
                () -> LicenseServices.revogar("id-que-nao-existe", engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        falhas += confirmarRecusa("revogar com chave privada de outro par",
                () -> LicenseServices.revogar(idRevogar, engenheiros.getPublic(), impostor.getPrivate(), new BlockChain()));
        falhas += confirmarRecusa("revogar uma licença já revogada (revogada.lic)",
                () -> LicenseServices.revogar(revogada.getIdLicenca(), engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        int blocosAntes = new BlockChain().getChain().size();
        LicenseServices.revogar(idRevogar, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain());
        falhas += confirmarBool("revogação aceite e escrita num bloco novo",
                new BlockChain().getChain().size() == blocosAntes + 1, true);
        falhas += confirmarVerificar("depois de revogar", "revogada_pelo_servico.lic", LicenseStatus.REVOGADA);
        falhas += confirmarRecusa("revogar a mesma licença outra vez",
                () -> LicenseServices.revogar(idRevogar, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        falhas += confirmarVerificar("as outras licenças não mudaram", "valida.lic", LicenseStatus.VALIDA);

        // ---- LicenseServices.emitir
        System.out.println();
// credencial nova, AINDA SEM ASSINAR (é o emitir que a assina)
        LicenseCredential nova2 = new LicenseCredential("Hugo Pinto", "12345", "Engenharia Informática",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());

// 1. emissão aceite: escreve um bloco novo
        int blocosAntesEmitir = new BlockChain().getChain().size();
        LicenseServices.emitir(nova2, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain());
        falhas += confirmarBool("emissão aceite e escrita num bloco novo",
                new BlockChain().getChain().size() == blocosAntesEmitir + 1, true);

// 2. a credencial emitida tem de ser VÁLIDA
        guardar(nova2, "emitida_pelo_servico.lic");
        falhas += confirmarVerificar("depois de emitir", "emitida_pelo_servico.lic", LicenseStatus.VALIDA);

// 3. emitir a mesma credencial outra vez tem de ser recusado
        falhas += confirmarRecusa("emitir um id que já existe",
                () -> LicenseServices.emitir(nova2, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        // emitir com um emissor NÃO acreditado
        LicenseCredential doImpostor = new LicenseCredential("Rui Costa", "54321", "Engenharia Civil",
                "Ordem Falsa", agora, agora + 365 * DIA,
                impostor.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("emitir com emissor não acreditado",
                () -> LicenseServices.emitir(doImpostor, impostor.getPublic(), impostor.getPrivate(), new BlockChain()));

        // ---- LicenseServices.renovar
        System.out.println();

// 1. renovação aceite: mesmo id da licença emitida há pouco, datas novas
        LicenseCredential rnOk = new LicenseCredential(nova2.getIdLicenca(), "Hugo Pinto", nova2.getNumeroCedula(),
                "Engenharia Informática", "Ordem dos Engenheiros", agora, agora + 730 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        int blocosAntesRenovar = new BlockChain().getChain().size();
        LicenseServices.renovar(rnOk, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain());
        falhas += confirmarBool("renovação aceite e escrita num bloco novo",
                new BlockChain().getChain().size() == blocosAntesRenovar + 1, true);
        guardar(rnOk, "renovada_pelo_servico.lic");
        falhas += confirmarVerificar("depois de renovar (nova)", "renovada_pelo_servico.lic", LicenseStatus.VALIDA);
        falhas += confirmarVerificar("depois de renovar (antiga)", "emitida_pelo_servico.lic", LicenseStatus.SUBSTITUIDA);

// 2. outro emissor (Médicos, que está acreditado) tenta renovar a licença dos Engenheiros
        LicenseCredential rnOutro = new LicenseCredential(nova2.getIdLicenca(), "Hugo Pinto", nova2.getNumeroCedula(),
                "Engenharia Informática", "Ordem dos Médicos", agora, agora + 730 * DIA,
                medicos.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar com outro emissor (Médicos)",
                () -> LicenseServices.renovar(rnOutro, medicos.getPublic(), medicos.getPrivate(), new BlockChain()));

// 3. renovar uma licença que não existe (id novo)
        LicenseCredential rnNaoExiste = new LicenseCredential("Ana Lopes", "99999", "Engenharia Civil",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar um id que não existe",
                () -> LicenseServices.renovar(rnNaoExiste, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));

// 4. emissor não acreditado
        LicenseCredential rnImpostor = new LicenseCredential(nova2.getIdLicenca(), "Hugo Pinto", nova2.getNumeroCedula(),
                "Engenharia Informática", "Ordem Falsa", agora, agora + 730 * DIA,
                impostor.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar com emissor não acreditado",
                () -> LicenseServices.renovar(rnImpostor, impostor.getPublic(), impostor.getPrivate(), new BlockChain()));

// 5. licença revogada não pode ser renovada
        LicenseCredential rnRevogada = new LicenseCredential(revogada.getIdLicenca(), "Maria Sousa", revogada.getNumeroCedula(),
                "Engenharia Informática", "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar uma licença revogada",
                () -> LicenseServices.renovar(rnRevogada, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));

// 6. licença caducada PODE ser renovada
        LicenseCredential rnCaducada = new LicenseCredential(caducada.getIdLicenca(), "Rui Mota", caducada.getNumeroCedula(),
                "Engenharia Informática", "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        LicenseServices.renovar(rnCaducada, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain());
        guardar(rnCaducada, "caducada_renovada.lic");
        falhas += confirmarVerificar("renovar uma caducada (nova)", "caducada_renovada.lic", LicenseStatus.VALIDA);
//7. credencial que diz ser de um emissor, mas é submetida com as chaves de outro (acreditado)
        System.out.println();
        LicenseCredential mkEmitir = new LicenseCredential("Pedro Alves", "11111", "Engenharia Informática",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("emitir com chaves diferentes das da credencial",
                () -> LicenseServices.emitir(mkEmitir, medicos.getPublic(), medicos.getPrivate(), new BlockChain()));

        LicenseCredential mkRenovar = new LicenseCredential(nova2.getIdLicenca(), "Hugo Pinto", nova2.getNumeroCedula(),
                "Engenharia Informática", "Ordem dos Engenheiros", agora, agora + 730 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar com chaves diferentes das da credencial",
                () -> LicenseServices.renovar(mkRenovar, medicos.getPublic(), medicos.getPrivate(), new BlockChain()));

        // ---- LicenseServices.acreditar
        System.out.println();
        KeyPair arquitetos = SecurityUtils.generateKeyPair(2048);

// 1. acreditação aceite: o MASTER acredita uma entidade nova
        falhas += confirmarBool("antes de acreditar, Arquitetos não está acreditada",
                !LicenseServices.isAcreditado(arquitetos.getPublic(), new BlockChain()), true);
        int blocosAntesAcreditar = new BlockChain().getChain().size();
        LicenseServices.acreditar("Ordem dos Arquitetos", arquitetos.getPublic(), List.of("Arquitetura"), master, new BlockChain());
        falhas += confirmarBool("acreditação aceite e escrita num bloco novo",
                new BlockChain().getChain().size() == blocosAntesAcreditar + 1, true);
        falhas += confirmarBool("depois de acreditar, Arquitetos está acreditada",
                LicenseServices.isAcreditado(arquitetos.getPublic(), new BlockChain()), true);

// 2. a mesma chave outra vez
        falhas += confirmarRecusa("acreditar uma chave já acreditada",
                () -> LicenseServices.acreditar("Outro Nome", arquitetos.getPublic(), List.of("Paisagismo"), master, new BlockChain()));

// 3. um nome já em uso, com chave diferente
        KeyPair outraChave = SecurityUtils.generateKeyPair(2048);
        falhas += confirmarRecusa("acreditar um nome já em uso",
                () -> LicenseServices.acreditar("Ordem dos Engenheiros", outraChave.getPublic(), List.of("Paisagismo"), master, new BlockChain()));

// 4. quem não é o MASTER não pode acreditar (assina com a chave do impostor)
        falhas += confirmarRecusa("acreditar sem ser o MASTER",
                () -> LicenseServices.acreditar("Ordem dos Veterinários", outraChave.getPublic(), List.of("Veterinária"), impostor.getPrivate(), new BlockChain()));

// 5. quem acaba de ser acreditado já pode emitir
        LicenseCredential daArq = new LicenseCredential("Sofia Neves", "77777", "Arquitetura",
                "Ordem dos Arquitetos", agora, agora + 365 * DIA,
                arquitetos.getPublic(), titular.getPublic());
        LicenseServices.emitir(daArq, arquitetos.getPublic(), arquitetos.getPrivate(), new BlockChain());
        guardar(daArq, "arquitetos.lic");
        falhas += confirmarVerificar("emitida por uma entidade acreditada depois", "arquitetos.lic", LicenseStatus.VALIDA);

        // ---- tipos de licença na acreditação
        System.out.println();
        falhas += confirmarRecusa("acreditar sem tipos de licença",
                () -> LicenseServices.acreditar("Ordem dos Veterinários", outraChave.getPublic(), List.of(), master, new BlockChain()));
        falhas += confirmarRecusa("acreditar com tipos repetidos",
                () -> LicenseServices.acreditar("Ordem dos Veterinários", outraChave.getPublic(),
                        List.of("Veterinária", "Veterinária"), master, new BlockChain()));
        falhas += confirmarRecusa("acreditar um tipo que já é de outra entidade",
                () -> LicenseServices.acreditar("Ordem dos Veterinários", outraChave.getPublic(),
                        List.of("Veterinária", "Medicina"), master, new BlockChain()));
        falhas += confirmarBool("tipos da Ordem dos Engenheiros lidos da cadeia",
                LicenseServices.getAcreditacao(engenheiros.getPublic(), new BlockChain())
                        .getTiposLicenca().equals(TIPOS_ENGENHEIROS), true);
        falhas += confirmarBool("tipos da Ordem dos Médicos lidos da cadeia",
                LicenseServices.getAcreditacao(medicos.getPublic(), new BlockChain())
                        .getTiposLicenca().equals(TIPOS_MEDICOS), true);
        LicenseCredential tipoErrado = new LicenseCredential("Tiago Reis", "30003", "Medicina",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA, engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("emitir um tipo para o qual não está acreditada",
                () -> LicenseServices.emitir(tipoErrado, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        LicenseCredential renovarTipoErrado = new LicenseCredential(nova2.getIdLicenca(), "Hugo Pinto",
                nova2.getNumeroCedula(), "Medicina", "Ordem dos Engenheiros", agora, agora + 730 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        falhas += confirmarRecusa("renovar mudando para um tipo não acreditado",
                () -> LicenseServices.renovar(renovarTipoErrado, engenheiros.getPublic(), engenheiros.getPrivate(), new BlockChain()));
        // registo escrito à mão (sem passar pelo emitir): o verificador tem de o apanhar
        tipoErrado.sign(engenheiros.getPrivate());
        new BlockChain().addData(LicenseRecord.emissao(tipoErrado, engenheiros.getPublic(), engenheiros.getPrivate()).toBase64());
        guardar(tipoErrado, "tipo_nao_acreditado.lic");
        falhas += confirmarVerificar("emissão de um tipo não acreditado", "tipo_nao_acreditado.lic",
                LicenseStatus.EMISSOR_NAO_ACREDITADO);

        // ---- filtro de desserialização: um objeto que NÃO é uma credencial tem de ser rejeitado
        System.out.println();
        String estranho = utils.Conversion.objectToString(new java.util.ArrayList<String>());
        boolean rejeitou = false;
        try {
            LicenseCredential.fromBase64(estranho);
        } catch (java.io.InvalidClassException ex) {
            rejeitou = true;   // o filtro barrou o ArrayList antes de o construir
        }
        falhas += confirmarBool("ler um objeto que não é credencial (filtro)", rejeitou, true);

        // ---- duas cópias desatualizadas da cadeia: nenhum bloco se pode perder
        System.out.println();
        BlockChain copiaA = new BlockChain();
        BlockChain copiaB = new BlockChain();   // lida ANTES de A gravar
        LicenseCredential credA = new LicenseCredential("Ana Dias", "20001", "Engenharia Civil",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        LicenseCredential credB = new LicenseCredential("Bruno Reis", "20002", "Engenharia Civil",
                "Ordem dos Engenheiros", agora, agora + 365 * DIA,
                engenheiros.getPublic(), titular.getPublic());
        LicenseServices.emitir(credA, engenheiros.getPublic(), engenheiros.getPrivate(), copiaA);
        LicenseServices.emitir(credB, engenheiros.getPublic(), engenheiros.getPrivate(), copiaB);
        guardar(credA, "concorrencia_A.lic");
        guardar(credB, "concorrencia_B.lic");
        falhas += confirmarVerificar("cópia desatualizada: licença A não se perdeu", "concorrencia_A.lic", LicenseStatus.VALIDA);
        falhas += confirmarVerificar("cópia desatualizada: licença B", "concorrencia_B.lic", LicenseStatus.VALIDA);

        System.out.println(falhas == 0 ? "\nTodos os casos deram o resultado esperado."
                : "\n" + falhas + " caso(s) com resultado inesperado.");
    }

    private static LicenseCredential credencial(String nome, String tipo, String entidade,
            long emissao, long validade, KeyPair emissor, KeyPair titular) throws Exception {
        String cedula = String.valueOf(10000 + (int) (Math.random() * 90000));
        LicenseCredential c = new LicenseCredential(nome, cedula, tipo, entidade,
                emissao, validade, emissor.getPublic(), titular.getPublic());
        c.sign(emissor.getPrivate());
        return c;
    }

    private static void guardar(LicenseCredential c, String nome) throws Exception {
        Files.writeString(new File(PASTA, nome).toPath(), c.toBase64());
    }

    private static int confirmar(String ficheiro, LicenseStatus esperado, BlockChain bc) throws Exception {
        LicenseCredential c = LicenseCredential.fromBase64(
                Files.readString(new File(PASTA, ficheiro).toPath()).trim());
        LicenseServices.Resultado r = LicenseServices.verificar(c, bc);
        boolean ok = r.getEstado() == esperado;
        System.out.printf("%-7s %-30s -> %s%n", ok ? "OK" : "FALHOU", ficheiro, r);
        return ok ? 0 : 1;
    }

    /**
     * Uma operação que as regras têm de recusar.
     */
    private interface Operacao {

        void executar() throws Exception;
    }

    private static int confirmarRecusa(String descricao, Operacao op) {
        try {
            op.executar();
            System.out.printf("%-7s %s -> foi aceite, mas devia ser recusada%n", "FALHOU", descricao);
            return 1;
        } catch (LicenseServices.OperacaoRecusadaException ex) {
            System.out.printf("%-7s %s -> recusada: %s%n", "OK", descricao, ex.getMessage());
            return 0;
        } catch (Exception ex) {
            System.out.printf("%-7s %s -> erro inesperado: %s%n", "FALHOU", descricao, ex);
            return 1;
        }
    }

    /**
     * Verifica um .lic contra a cadeia acabada de ler do ficheiro.
     */
    private static int confirmarVerificar(String descricao, String ficheiro, LicenseStatus esperado) throws Exception {
        System.out.print("(" + descricao + ") ");
        return confirmar(ficheiro, esperado, new BlockChain());
    }

    private static int confirmarBool(String descricao, boolean obtido, boolean esperado) {
        boolean ok = obtido == esperado;
        System.out.printf("%-7s %s%n", ok ? "OK" : "FALHOU", descricao);
        return ok ? 0 : 1;
    }

    /**
     * Apaga uma pasta e tudo o que está dentro (se existir).
     */
    private static void apagarPasta(Path pasta) throws IOException {
        if (!Files.exists(pasta)) {
            return;
        }
        try (var caminhos = Files.walk(pasta)) {
            // primeiro os ficheiros, depois as pastas (de dentro para fora)
            caminhos.sorted(java.util.Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        }
    }
}
