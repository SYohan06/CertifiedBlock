/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package licenseID.ui;

import core.BlockChain;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.RowFilter;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import licenseID.core.AccreditationRecord;
import licenseID.core.LicenseCredential;
import licenseID.core.LicenseRecord;
import licenseID.core.LicenseServices;
import licenseID.core.LicenseStatus;
import utils.Conversion;
import utils.SecurityUtils;

/**
 *
 * @author yohan
 */
public class EmissorUI extends javax.swing.JFrame {

    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(EmissorUI.class.getName());
    private static final String[] EMISSORES = {"OrdemEngenheiros", "OrdemMedicos"};

    private static final DateTimeFormatter FORMATO_DATA
            = DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());

    private PublicKey chavePublica;           // do emissor que está a usar a janela
    private PrivateKey chavePrivada;
    private LicenseCredential licencaEscolhida;

    // ---- aba Emitir
    private static final DateTimeFormatter FORMATO_VALIDADE
            = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT);
    private static final String PASTA_EMITIDAS = "credenciais_emitidas";
    
    private static final String PASTA_CHAVES_TITULARES = "chaves_titulares";   // .pub entregues pelos titulares

    // ---- aba Renovar
    private LicenseCredential licencaRenovar;   // a licença escolhida (só se puder ser renovada)
    private LocalDate novaValidade;             // escolhida no calendário

    private String nomeEmissor;               // nome da entidade, lido da acreditação na cadeia
    private PublicKey chaveTitular;           // chave pública do titular (ficheiro .pub)

    private LocalDate dataValidade;

    // ---- aba Consultar
    private TableRowSorter<DefaultTableModel> ordenador;   // ordena e filtra a tabela

    /**
     * Creates new form EmissorUI
     */
    public EmissorUI() {
        initComponents();
        configurarJanela();

        // um pouco mais larga do que o tamanho calculado, para as mensagens e a tabela caberem com margem
        setSize(600, 460);
        setLocationRelativeTo(null);   // volta a centrar com o tamanho novo

        // pede o login só depois de a janela aparecer (o main faz setVisible a seguir)
        SwingUtilities.invokeLater(this::pedirLogin);
    }

    private void configurarJanela() {
        txtCredencial.setEditable(false);
        txtCredencial.setLineWrap(true);
        txtCredencial.setWrapStyleWord(true);
        txtCredencial.setText("Nenhuma credencial escolhida.");
        lblEmissor.setText("A carregar o emissor...");
        lblEstado.setText(" ");

        // só ficam ativos quando fizer sentido
        btnEscolherCred.setEnabled(false);
        btnRevogar.setEnabled(false);

        btnEscolherCred.addActionListener(e -> escolherLicenca());
        btnRevogar.addActionListener(e -> revogar());
        setLocationRelativeTo(null);

        // ---- aba Emitir--------
        cbTipo.setModel(new DefaultComboBoxModel<>());   // os tipos vêm da acreditação
        FiltroLetras.aplicar(txtNome);                  // o nome só aceita letras e espaços
        FiltroDigitos.aplicar(txtCedula, 6);
        // a validade escolhe-se num calendário (clicar no campo)
        txtValidade.setFormatterFactory(null);
        txtValidade.setEditable(false);
        txtValidade.setBackground(java.awt.Color.WHITE);
        txtValidade.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        txtValidade.setToolTipText("Clique para escolher a data");
        txtValidade.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                abrirCalendario();
            }
        });
        lblChaveEscolhida.setText("Nenhuma chave escolhida.");
        lblEstadoEmitir.setText(" ");
        btnChaveTitular.setEnabled(false);
        btnEmitir.setEnabled(false);
        btnChaveTitular.addActionListener(e -> escolherChaveTitular());
        btnEmitir.addActionListener(e -> emitir());
        btnSair.addActionListener(e -> sair());

        configurarTabela();
        configurarRenovar();

        setLocationRelativeTo(null);
    }

    /**
     * Pede o emissor e a password. Se cancelar, fecha a janela.
     */
    private void pedirLogin() {
        JComboBox<String> cbEmissor = new JComboBox<>(EMISSORES);
        JPasswordField txtPassword = new JPasswordField();

        JPanel painel = new JPanel(new java.awt.GridLayout(0, 1, 5, 5));
        painel.add(new JLabel("Emissor:"));
        painel.add(cbEmissor);
        painel.add(new JLabel("Password:"));
        painel.add(txtPassword);

        int resposta = JOptionPane.showConfirmDialog(null, painel, "Entrar como emissor",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (resposta != JOptionPane.OK_OPTION) {
            dispose();          // cancelou: fecha o Emissor
            return;
        }
        String ficheiro = (String) cbEmissor.getSelectedItem();
        String password = new String(txtPassword.getPassword());
        entrarComoEmissor(ficheiro, password);
    }
    
    /**
     * Botão "Sair": termina a sessão deste emissor e volta ao login.
     * Não deixa sair a meio de uma mineração (o bloco ainda está a ser escrito).
     */
    private void sair() {
        boolean aMinerar = lblEstadoEmitir.getText().startsWith("A minerar")
                || lblEstadoRenovar.getText().startsWith("A minerar")
                || lblEstado.getText().startsWith("A minerar");
        if (aMinerar) {
            JOptionPane.showMessageDialog(this, "Espere que a operação em curso termine.",
                    "Sair", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int resposta = JOptionPane.showConfirmDialog(this,
                "Terminar a sessão de " + (nomeEmissor != null ? nomeEmissor : "este emissor") + "?",
                "Sair", JOptionPane.YES_NO_OPTION);
        if (resposta != JOptionPane.YES_OPTION) {
            return;
        }

        // esquecer as chaves e tudo o que era deste emissor
        chavePublica = null;
        chavePrivada = null;
        nomeEmissor = null;

        // aba Emitir
        limparFormulario();
        cbTipo.setModel(new DefaultComboBoxModel<>());
        btnChaveTitular.setEnabled(false);
        btnEmitir.setEnabled(false);
        mostrarEstadoEmitir(" ", Color.DARK_GRAY);
        // aba Renovar
        limparRenovar();
        btnEscolherRenovar.setEnabled(false);
        // aba Revogar
        licencaEscolhida = null;
        txtCredencial.setText("Nenhuma credencial escolhida.");
        btnEscolherCred.setEnabled(false);
        btnRevogar.setEnabled(false);
        mostrarEstado(" ", Color.DARK_GRAY);
        // aba Consultar
        ((DefaultTableModel) tblLicencas.getModel()).setRowCount(0);
        txtPesquisa.setText("");
        cbFiltroEstado.setSelectedIndex(0);
        lblEstadoConsultar.setText(" ");

        tabAcoesEmissor.setSelectedIndex(0);   // da próxima vez abre no Emitir
        lblEmissor.setText("A carregar o emissor...");
        setVisible(false);                     // esconde a janela...
        pedirLogin();                          // ...e volta ao login (se cancelar, fecha)
    }

    /**
     * Carrega as chaves do emissor e vai buscar a acreditação dele à
     * blockchain.
     */
    private void entrarComoEmissor(String ficheiro, String password) {
        lblEmissor.setText("A carregar o emissor...");
        btnEscolherCred.setEnabled(false);
        btnRevogar.setEnabled(false);
        btnEscolherRenovar.setEnabled(false);
        btnChaveTitular.setEnabled(false);
        btnEmitir.setEnabled(false);
        new SwingWorker<AccreditationRecord, Void>() {
            private PublicKey pub;
            private PrivateKey priv;

            @Override
            protected AccreditationRecord doInBackground() throws Exception {
                pub = SecurityUtils.loadPublicKey(ficheiro);
                priv = SecurityUtils.loadPrivateKey(ficheiro, password);
                return LicenseServices.getAcreditacao(pub, new BlockChain());
            }

            @Override
            protected void done() {
                try {
                    AccreditationRecord acred = get();
                    chavePublica = pub;
                    chavePrivada = priv;
                    btnEscolherCred.setEnabled(true);
                    if (acred != null) {
                        nomeEmissor = acred.getNomeEntidade();
                        lblEmissor.setText(nomeEmissor + " (acreditada)");
                        // só os tipos para que o MASTER acreditou este emissor
                        cbTipo.setModel(new DefaultComboBoxModel<>(
                                acred.getTiposLicenca().toArray(new String[0])));
                        btnChaveTitular.setEnabled(true);
                        btnEmitir.setEnabled(true);
                        btnEscolherRenovar.setEnabled(true);
                        mostrarEstadoEmitir(" ", Color.DARK_GRAY);
                    } else {
                        nomeEmissor = null;
                        lblEmissor.setText(ficheiro + " (não acreditado pelo MASTER)");
                        cbTipo.setModel(new DefaultComboBoxModel<>());
                        mostrarEstadoEmitir("Este emissor não está acreditado: não pode emitir licenças.",
                                new Color(190, 0, 0));
                    }
                    mostrarEstado("Pronto.", Color.DARK_GRAY);
                    setVisible(true);       // login feito: só agora a janela aparece
                } catch (ExecutionException ex) {
                    lblEmissor.setText("Nenhum emissor");
                    Throwable causa = ex.getCause();
                    // a mensagem fica numa variável: as labels põem-lhe HTML à volta,
                    // por isso não se pode copiar o texto de uma label para a caixa de erro
                    String msg = (causa instanceof NoSuchFileException)
                            ? "Não existem as chaves " + ficheiro + ".pub/.priv. Corra primeiro o CriarCenarioTeste."
                            : "Não foi possível entrar como " + ficheiro + " (password errada ou chave inválida).";
                    mostrarEstado(msg, Color.RED);
                    JOptionPane.showMessageDialog(null, msg, "Login falhou", JOptionPane.ERROR_MESSAGE);
                    pedirLogin();           // volta a pedir
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }

    /**
     * -------------------------- ABA EMITIR -----------------------------
     */
    /**
     * Botão "Escolher chave...": a chave pública do titular (ficheiro .pub).
     */
    private void escolherChaveTitular() {
        // abre logo na pasta das chaves dos titulares (se ainda não existir, na pasta do projeto)
        File pasta = new File(PASTA_CHAVES_TITULARES);
        JFileChooser fc = new JFileChooser(pasta.isDirectory() ? pasta : new File("."));
        fc.setDialogTitle("Escolher a chave pública do titular");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Chaves públicas (*.pub)", "pub"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selecionarChaveTitular(fc.getSelectedFile());
        }
    }

    private void selecionarChaveTitular(File f) {
        try {
            chaveTitular = SecurityUtils.loadPublicKey(f.getPath());
            lblChaveEscolhida.setText(f.getName());
            mostrarEstadoEmitir(" ", Color.DARK_GRAY);
        } catch (Exception ex) {
            chaveTitular = null;
            lblChaveEscolhida.setText("Nenhuma chave escolhida.");
            mostrarEstadoEmitir("O ficheiro " + f.getName() + " não é uma chave pública válida.",
                    new Color(190, 0, 0));
        }
    }

    /**
     * Botão "Emitir licença": valida o formulário e cria a credencial.
     */
    private void emitir() {
        String nome = txtNome.getText().trim();
        String cedula = txtCedula.getText().trim();
        String tipo = (String) cbTipo.getSelectedItem();
        String textoData = txtValidade.getText().trim();

        if (nome.isEmpty() || cedula.isEmpty()) {
            mostrarEstadoEmitir("Preencha o nome e o número de cédula.", new Color(190, 0, 0));
            return;
        }
        if (nome.contains("|") || cedula.contains("|")) {
            mostrarEstadoEmitir("O nome e a cédula não podem ter o carácter '|'.", new Color(190, 0, 0));
            return;
        }
        if (tipo == null) {
            mostrarEstadoEmitir("Escolha o tipo de licença.", new Color(190, 0, 0));
            return;
        }
        if (!cedula.matches("[1-9][0-9]{4,5}")) {
            mostrarEstadoEmitir("A cédula tem de ter 5 ou 6 algarismos e não pode começar por 0.",
                    new Color(190, 0, 0));
            return;
        }
        LocalDate data;
        try {
            data = LocalDate.parse(textoData, FORMATO_VALIDADE);
        } catch (DateTimeParseException ex) {
            mostrarEstadoEmitir("Data de validade inválida. Use o formato dd/mm/aaaa.", new Color(190, 0, 0));
            return;
        }
        if (!data.isAfter(LocalDate.now())) {
            mostrarEstadoEmitir("A data de validade tem de ser depois de hoje.", new Color(190, 0, 0));
            return;
        }
        if (chaveTitular == null) {
            mostrarEstadoEmitir("Escolha a chave pública do titular.", new Color(190, 0, 0));
            return;
        }

        long agora = System.currentTimeMillis();
        // válida até ao fim do dia escolhido
        long validade = data.plusDays(1).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli() - 1;

        LicenseCredential c;
        try {
            c = new LicenseCredential(nome, cedula, tipo, nomeEmissor,
                    agora, validade, chavePublica, chaveTitular);
        } catch (Exception ex) {
            mostrarEstadoEmitir("Não foi possível criar a credencial: " + ex.getMessage(), new Color(190, 0, 0));
            return;
        }
        executarEmissao(c);
    }

    /**
     * Escreve a emissão na blockchain numa thread à parte (minerar demora).
     */
    private void executarEmissao(LicenseCredential c) {
        btnEmitir.setEnabled(false);
        btnChaveTitular.setEnabled(false);
        mostrarEstadoEmitir("A minerar o bloco da emissão...", Color.DARK_GRAY);

        new SwingWorker<LicenseRecord, Void>() {
            @Override
            protected LicenseRecord doInBackground() throws Exception {
                // o emitir assina a credencial: só depois dele é que se grava o .lic
                return LicenseServices.emitir(c, chavePublica, chavePrivada, new BlockChain());
            }

            @Override
            protected void done() {
                try {
                    get();
                    try {
                        Path ficheiro = guardarCredencial(c);
                        mostrarEstadoEmitir("Licença emitida. Credencial gravada em " + ficheiro,
                                new Color(0, 140, 0));
                        limparFormulario();
                    } catch (Exception ex) {
                        mostrarEstadoEmitir("A licença foi emitida na blockchain, mas não foi possível "
                                + "gravar o .lic: " + ex.getMessage(), new Color(190, 0, 0));
                    }
                } catch (ExecutionException ex) {
                    Throwable causa = ex.getCause();
                    if (causa instanceof LicenseServices.OperacaoRecusadaException) {
                        mostrarEstadoEmitir("Emissão recusada: " + causa.getMessage(), new Color(190, 0, 0));
                    } else if (causa instanceof LicenseServices.CadeiaInvalidaException) {
                        mostrarEstadoEmitir("A blockchain está corrompida: " + causa.getMessage(), new Color(190, 0, 0));
                    } else {
                        mostrarEstadoEmitir("Erro ao emitir: " + causa.getMessage(), new Color(190, 0, 0));
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    btnEmitir.setEnabled(true);
                    btnChaveTitular.setEnabled(true);
                }
            }
        }.execute();
    }

    /**
     * Grava a credencial (já assinada) em
     * credenciais_emitidas/Nome_xxxxxxxx.lic
     */
    private Path guardarCredencial(LicenseCredential c) throws Exception {
        Path pasta = Path.of(PASTA_EMITIDAS);
        Files.createDirectories(pasta);
        String nomeFicheiro = c.getNomeTitular().replaceAll("[^\\p{L}\\p{N}]+", "_")
                + "_" + c.getIdLicenca().substring(0, 8) + ".lic";
        Path ficheiro = pasta.resolve(nomeFicheiro);
        Files.writeString(ficheiro, c.toBase64());
        return ficheiro;
    }

    private void limparFormulario() {
        txtNome.setText("");
        txtCedula.setText("");
        txtValidade.setValue(null);
        chaveTitular = null;
        lblChaveEscolhida.setText("Nenhuma chave escolhida.");
    }

    /**
     * Escreve uma mensagem de estado numa label. O texto completo fica também
     * no tooltip (passar o rato por cima), para o caso de não caber.
     */
    private static void escreverEstado(javax.swing.JLabel lbl, String texto, Color cor) {
        lbl.setText(texto);
        lbl.setForeground(cor);
        lbl.setToolTipText(texto.isBlank() ? null : texto);
    }

    private void mostrarEstadoEmitir(String texto, Color cor) {
        escreverEstado(lblEstadoEmitir, texto, cor);
    }

    //-----------------------------ABA RENOVAR ------------------------------
    private void configurarRenovar() {
        txtDadosRenovar.setEditable(false);
        txtDadosRenovar.setLineWrap(true);
        txtDadosRenovar.setWrapStyleWord(true);
        txtDadosRenovar.setText("Nenhuma credencial escolhida.");
        lblEstadoRenovar.setText(" ");

        // a nova validade escolhe-se no calendário (clicar no campo)
        txtNovaValidade.setEditable(false);
        txtNovaValidade.setBackground(Color.WHITE);
        txtNovaValidade.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        txtNovaValidade.setToolTipText("Clique para escolher a nova data de validade");
        txtNovaValidade.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                abrirCalendarioRenovar();
            }
        });

        btnEscolherRenovar.setEnabled(false);   // só depois de o emissor entrar
        btnRenovar.setEnabled(false);           // só com uma licença que se possa renovar
        btnEscolherRenovar.addActionListener(e -> escolherCredencialRenovar());
        btnRenovar.addActionListener(e -> renovar());
    }

    /**
     * Botão "Escolher credencial..." da aba Renovar.
     */
    private void escolherCredencialRenovar() {
        File pasta = new File(PASTA_EMITIDAS).isDirectory() ? new File(PASTA_EMITIDAS) : new File(".");
        JFileChooser fc = new JFileChooser(pasta);
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Credenciais (*.lic)", "lic"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selecionarRenovar(fc.getSelectedFile());
        }
    }

    /**
     * Lê o .lic e pergunta à blockchain o estado da licença, para saber logo se
     * pode ser renovada (sem esperar pela mineração para dar erro).
     */
    private void selecionarRenovar(File f) {
        LicenseCredential c;
        try {
            c = LicenseCredential.fromBase64(Files.readString(f.toPath()).trim());
        } catch (Exception ex) {
            limparRenovar();
            mostrarEstadoRenovar("O ficheiro " + f.getName() + " não é uma credencial válida.", new Color(190, 0, 0));
            return;
        }
        limparRenovar();
        txtDadosRenovar.setText("A consultar a blockchain...");
        btnEscolherRenovar.setEnabled(false);

        new SwingWorker<LicenseStatus, Void>() {
            @Override
            protected LicenseStatus doInBackground() throws Exception {
                PublicKey chaveDoEmissor = Conversion.stringToObject(c.getPkEmissor());
                if (!Arrays.equals(chaveDoEmissor.getEncoded(), chavePublica.getEncoded())) {
                    return null;   // foi emitida por outra entidade
                }
                return LicenseServices.verificar(c, new BlockChain()).getEstado();
            }

            @Override
            protected void done() {
                btnEscolherRenovar.setEnabled(true);
                LicenseStatus estado;
                try {
                    estado = get();
                } catch (ExecutionException ex) {
                    txtDadosRenovar.setText("Nenhuma credencial escolhida.");
                    mostrarEstadoRenovar("Erro ao consultar a blockchain: " + ex.getCause().getMessage(),
                            new Color(190, 0, 0));
                    return;
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    return;
                }
                if (estado == null) {
                    txtDadosRenovar.setText("Nenhuma credencial escolhida.");
                    mostrarEstadoRenovar("Esta licença foi emitida por outra entidade: só ela a pode renovar.",
                            new Color(190, 0, 0));
                    return;
                }
                mostrarDadosRenovar(c, estado);
                switch (estado) {
                    case VALIDA, CADUCADA -> {
                        licencaRenovar = c;
                        btnRenovar.setEnabled(true);
                        mostrarEstadoRenovar("Escolha a nova data de validade e carregue em Renovar.",
                                Color.DARK_GRAY);
                    }
                    case REVOGADA ->
                        mostrarEstadoRenovar("Esta licença foi revogada e a revogação é "
                                + "definitiva. Para repor, emita uma licença nova.", new Color(190, 0, 0));
                    case SUBSTITUIDA ->
                        mostrarEstadoRenovar("Este ficheiro é uma versão antiga da "
                                + "licença: escolha a credencial mais recente.", new Color(190, 0, 0));
                    default ->
                        mostrarEstadoRenovar("Esta licença não pode ser renovada: "
                                + textoEstado(estado) + ".", new Color(190, 0, 0));
                }
            }
        }.execute();
    }

    private void mostrarDadosRenovar(LicenseCredential c, LicenseStatus estado) {
        txtDadosRenovar.setText("Titular:   " + c.getNomeTitular() + "\n"
                + "Cédula:    " + c.getNumeroCedula() + "\n"
                + "Tipo:      " + c.getTipoLicenca() + "\n"
                + "Validade:  " + FORMATO_DATA.format(Instant.ofEpochMilli(c.getDataValidade())) + "\n"
                + "Estado:    " + textoEstado(estado));
        txtDadosRenovar.setCaretPosition(0);
    }

    /**
     * A nova validade tem de ser depois de hoje e depois da validade atual
     * (senão a renovação encurtava a licença). Numa caducada, é a partir de
     * amanhã.
     */
    private LocalDate minimoRenovacao() {
        LocalDate amanha = LocalDate.now().plusDays(1);
        LocalDate diaDepoisDaAtual = Instant.ofEpochMilli(licencaRenovar.getDataValidade())
                .atZone(ZoneId.systemDefault()).toLocalDate().plusDays(1);
        return diaDepoisDaAtual.isAfter(amanha) ? diaDepoisDaAtual : amanha;
    }

    private void abrirCalendarioRenovar() {
        if (licencaRenovar == null || !btnRenovar.isEnabled()) {
            return;   // ainda não há licença escolhida, ou está a minerar
        }
        CalendarioPopup.mostrar(txtNovaValidade, minimoRenovacao(), novaValidade, d -> {
            novaValidade = d;
            txtNovaValidade.setText(FORMATO_VALIDADE.format(d));
        });
    }

    /**
     * Botão "Renovar licença".
     */
    private void renovar() {
        if (licencaRenovar == null) {
            mostrarEstadoRenovar("Escolha primeiro a credencial a renovar.", new Color(190, 0, 0));
            return;
        }
        if (novaValidade == null) {
            mostrarEstadoRenovar("Escolha a nova data de validade.", new Color(190, 0, 0));
            return;
        }
        if (novaValidade.isBefore(minimoRenovacao())) {   // pode ter mudado o dia com a janela aberta
            mostrarEstadoRenovar("A nova validade tem de ser depois de hoje e depois da validade atual.",
                    new Color(190, 0, 0));
            return;
        }
        LicenseCredential antiga = licencaRenovar;
        long agora = System.currentTimeMillis();
        long validade = novaValidade.plusDays(1).atStartOfDay(ZoneId.systemDefault())
                .toInstant().toEpochMilli() - 1;   // válida até ao fim do dia escolhido

        LicenseCredential nova;
        try {
            // mesmo idLicenca, titular, cédula, tipo e chave do titular; datas novas
            nova = new LicenseCredential(antiga.getIdLicenca(), antiga.getNomeTitular(),
                    antiga.getNumeroCedula(), antiga.getTipoLicenca(), nomeEmissor,
                    agora, validade, chavePublica,
                    Conversion.<PublicKey>stringToObject(antiga.getPkTitular()));
        } catch (Exception ex) {
            mostrarEstadoRenovar("Não foi possível criar a credencial nova: " + ex.getMessage(),
                    new Color(190, 0, 0));
            return;
        }
        executarRenovacao(nova);
    }

    /**
     * Escreve a renovação na blockchain numa thread à parte (minerar demora).
     */
    private void executarRenovacao(LicenseCredential nova) {
        btnRenovar.setEnabled(false);
        btnEscolherRenovar.setEnabled(false);
        mostrarEstadoRenovar("A minerar o bloco da renovação...", Color.DARK_GRAY);

        new SwingWorker<LicenseRecord, Void>() {
            @Override
            protected LicenseRecord doInBackground() throws Exception {
                // o renovar assina a credencial nova: só depois dele é que se grava o .lic
                return LicenseServices.renovar(nova, chavePublica, chavePrivada, new BlockChain());
            }

            @Override
            protected void done() {
                try {
                    get();
                    licencaRenovar = nova;
                    novaValidade = null;
                    txtNovaValidade.setText("");
                    mostrarDadosRenovar(nova, LicenseStatus.VALIDA);
                    try {
                        // mesmo nome de ficheiro: substitui a versão antiga na pasta
                        Path ficheiro = guardarCredencial(nova);
                        mostrarEstadoRenovar("Licença renovada. Credencial nova gravada em " + ficheiro,
                                new Color(0, 140, 0));
                    } catch (Exception ex) {
                        mostrarEstadoRenovar("A licença foi renovada na blockchain, mas não foi possível "
                                + "gravar o .lic: " + ex.getMessage(), new Color(190, 0, 0));
                    }
                } catch (ExecutionException ex) {
                    Throwable causa = ex.getCause();
                    if (causa instanceof LicenseServices.OperacaoRecusadaException) {
                        mostrarEstadoRenovar("Renovação recusada: " + causa.getMessage(), new Color(190, 0, 0));
                    } else if (causa instanceof LicenseServices.CadeiaInvalidaException) {
                        mostrarEstadoRenovar("A blockchain está corrompida: " + causa.getMessage(), new Color(190, 0, 0));
                    } else {
                        mostrarEstadoRenovar("Erro ao renovar: " + causa.getMessage(), new Color(190, 0, 0));
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    btnRenovar.setEnabled(licencaRenovar != null);
                    btnEscolherRenovar.setEnabled(true);
                }
            }
        }.execute();
    }

    private void limparRenovar() {
        licencaRenovar = null;
        novaValidade = null;
        txtNovaValidade.setText("");
        txtDadosRenovar.setText("Nenhuma credencial escolhida.");
        btnRenovar.setEnabled(false);
        mostrarEstadoRenovar(" ", Color.DARK_GRAY);
    }

    private void mostrarEstadoRenovar(String texto, Color cor) {
        escreverEstado(lblEstadoRenovar, texto, cor);
    }

    /**
     * -------------------------- ABA REVOGAR -----------------------------
     */
    /**
     * Botão "Escolher credencial": abre um .lic e mostra de quem é.
     */
    private void escolherLicenca() {
        // abre na pasta das credenciais emitidas (se ainda não existir, na pasta do projeto)
        File pasta = new File(PASTA_EMITIDAS);
        JFileChooser fc = new JFileChooser(pasta.isDirectory() ? pasta : new File("."));
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("Credenciais (*.lic)", "lic"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selecionarLicenca(fc.getSelectedFile());
        }
    }

    private void selecionarLicenca(File f) {
        try {
            licencaEscolhida = LicenseCredential.fromBase64(Files.readString(f.toPath()).trim());
        } catch (Exception ex) {
            licencaEscolhida = null;
            txtCredencial.setText("Nenhuma credencial escolhida.");
            btnRevogar.setEnabled(false);
            mostrarEstado("O ficheiro " + f.getName() + " não é uma credencial válida.", Color.RED);
            return;
        }
        LicenseCredential c = licencaEscolhida;
        txtCredencial.setText("Titular:   " + c.getNomeTitular() + "\n"
                + "Cédula:    " + c.getNumeroCedula() + "\n"
                + "Tipo:      " + c.getTipoLicenca() + "\n"
                + "Validade:  " + FORMATO_DATA.format(Instant.ofEpochMilli(c.getDataValidade())) + "\n"
                + "Id:        " + c.getIdLicenca());
        btnRevogar.setEnabled(true);
        mostrarEstado("Credencial escolhida: " + f.getName(), Color.DARK_GRAY);
    }

    private void revogar() {
        if (licencaEscolhida == null) {
            return;
        }
        int resposta = JOptionPane.showConfirmDialog(this,
                "Revogar a licença de " + licencaEscolhida.getNomeTitular()
                + " (" + licencaEscolhida.getTipoLicenca() + ")?\n"
                + "A revogação é definitiva e não pode ser desfeita.",
                "Confirmar revogação", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (resposta == JOptionPane.YES_OPTION) {
            executarRevogacao();
        }
    }

    /**
     * Escreve a revogação na blockchain numa thread à parte (minerar demora).
     */
    private void executarRevogacao() {
        String id = licencaEscolhida.getIdLicenca();
        btnRevogar.setEnabled(false);
        btnEscolherCred.setEnabled(false);
        mostrarEstado("A minerar o bloco da revogação...", Color.DARK_GRAY);

        new SwingWorker<LicenseRecord, Void>() {
            @Override
            protected LicenseRecord doInBackground() throws Exception {
                return LicenseServices.revogar(id, chavePublica, chavePrivada, new BlockChain());
            }

            @Override
            protected void done() {
                try {
                    get();
                    mostrarEstado("Licença revogada com sucesso.", new Color(0, 140, 0));
                } catch (ExecutionException ex) {
                    Throwable causa = ex.getCause();
                    if (causa instanceof LicenseServices.OperacaoRecusadaException) {
                        mostrarEstado("Revogação recusada: " + causa.getMessage(), new Color(190, 0, 0));
                    } else if (causa instanceof LicenseServices.CadeiaInvalidaException) {
                        mostrarEstado("A blockchain está corrompida: " + causa.getMessage(), new Color(190, 0, 0));
                    } else {
                        mostrarEstado("Erro ao revogar: " + causa.getMessage(), new Color(190, 0, 0));
                    }
                    btnRevogar.setEnabled(true);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } finally {
                    btnEscolherCred.setEnabled(true);
                }
            }
        }.execute();
    }

    /**
     * -------------------------- AUXILIARES (calendário do Emitir, estado do Revogar) ----------
     */
    private void abrirCalendario() {
        if (!btnEmitir.isEnabled()) {
            return;   // emissor não acreditado ou a minerar
        }
        CalendarioPopup.mostrar(txtValidade, LocalDate.now().plusDays(1), dataValidade, d -> {
            dataValidade = d;
            txtValidade.setText(FORMATO_VALIDADE.format(d));
        });
    }

    private void mostrarEstado(String texto, Color cor) {
        escreverEstado(lblEstado, texto, cor);
    }

    // -------------------------- ABA CONSULTAR --------------------------------
    /**
     * Prepara a tabela: colunas, ordenação e cores do estado.
     */
    private void configurarTabela() {
        tblLicencas.setModel(new DefaultTableModel(
                new String[]{"Titular", "Cédula", "Tipo", "Emitida em", "Validade", "Estado"}, 0) {
            @Override
            public boolean isCellEditable(int linha, int coluna) {
                return false;   // só para consulta
            }

            @Override
            public Class<?> getColumnClass(int coluna) {
                // datas como LocalDate para ordenarem bem (e não como texto)
                return switch (coluna) {
                    case 3, 4 ->
                        LocalDate.class;
                    case 5 ->
                        LicenseStatus.class;
                    default ->
                        String.class;
                };
            }
        });
        ordenador = new TableRowSorter<>((DefaultTableModel) tblLicencas.getModel());
        tblLicencas.setRowSorter(ordenador);               // clicar no cabeçalho ordena; também filtra
        tblLicencas.getTableHeader().setReorderingAllowed(false);
        tblLicencas.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        // larguras: estreitas para a cédula e as datas, mais larga para o tipo
        int[] larguras = {110, 60, 190, 90, 90, 100};
        for (int i = 0; i < larguras.length; i++) {
            tblLicencas.getColumnModel().getColumn(i).setPreferredWidth(larguras[i]);
        }
        // texto completo ao passar o rato (para nomes ou tipos compridos)
        tblLicencas.setDefaultRenderer(String.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object valor) {
                super.setValue(valor);
                setToolTipText(valor == null ? null : valor.toString());
            }
        });

        // datas em dd/MM/yyyy
        tblLicencas.setDefaultRenderer(LocalDate.class, new DefaultTableCellRenderer() {
            @Override
            protected void setValue(Object valor) {
                setText(valor == null ? "" : FORMATO_VALIDADE.format((LocalDate) valor));
            }
        });
        // estado com texto legível e cor
        tblLicencas.setDefaultRenderer(LicenseStatus.class, new DefaultTableCellRenderer() {
            @Override
            public Component getTableCellRendererComponent(JTable t, Object valor, boolean sel,
                    boolean foco, int linha, int coluna) {
                super.getTableCellRendererComponent(t, valor, sel, foco, linha, coluna);
                LicenseStatus e = (LicenseStatus) valor;
                setText(textoEstado(e));
                if (!sel) {
                    setForeground(e == LicenseStatus.VALIDA ? new Color(0, 140, 0)
                            : e == LicenseStatus.SUBSTITUIDA || e == LicenseStatus.CADUCADA
                                    ? new Color(170, 110, 0) : new Color(190, 0, 0));
                }
                return this;
            }
        });
        lblEstadoConsultar.setText(" ");

        // pesquisa (filtra enquanto se escreve), filtro por estado e botão Atualizar
        txtPesquisa.setToolTipText("Nome ou nº de cédula");
        txtPesquisa.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                aplicarFiltro();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                aplicarFiltro();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                aplicarFiltro();
            }
        });
        cbFiltroEstado.setModel(new DefaultComboBoxModel<>(FILTROS_ESTADO));
        cbFiltroEstado.addActionListener(e -> aplicarFiltro());
        btnAtualizar.addActionListener(e -> carregarLicencas());

        // sempre que se abre a aba Consultar, a lista é atualizada
        tabAcoesEmissor.addChangeListener(e -> {
            if (tabAcoesEmissor.getSelectedComponent() == abaConsultar) {
                carregarLicencas();
            }
        });
    }

    private static String textoEstado(LicenseStatus e) {
        return switch (e) {
            case VALIDA ->
                "Válida";
            case REVOGADA ->
                "Revogada";
            case CADUCADA ->
                "Caducada";
            case SUBSTITUIDA ->
                "Substituída (renovada)";
            case ADULTERADA ->
                "Adulterada";
            case DESCONHECIDA ->
                "Não está na blockchain";
            case EMISSOR_NAO_ACREDITADO ->
                "Emissor não acreditado";
        };
    }

    /**
     * Opções da combo; a posição de cada uma corresponde a ESTADOS_FILTRO.
     */
    private static final String[] FILTROS_ESTADO
            = {"Todos", "Válidas", "Revogadas", "Caducadas", "Substituídas"};
    private static final LicenseStatus[] ESTADOS_FILTRO
            = {null, LicenseStatus.VALIDA, LicenseStatus.REVOGADA, LicenseStatus.CADUCADA, LicenseStatus.SUBSTITUIDA};

    /**
     * Mostra só as linhas que batem com a pesquisa (nome ou cédula) e com o
     * estado escolhido. Não volta a ler a blockchain: filtra o que já está na
     * tabela.
     */
    private void aplicarFiltro() {
        String pesquisa = semAcentos(txtPesquisa.getText().trim());
        int escolha = Math.max(cbFiltroEstado.getSelectedIndex(), 0);
        LicenseStatus estado = ESTADOS_FILTRO[escolha];

        if (pesquisa.isEmpty() && estado == null) {
            ordenador.setRowFilter(null);   // sem filtro: mostra tudo
        } else {
            ordenador.setRowFilter(new RowFilter<DefaultTableModel, Integer>() {
                @Override
                public boolean include(Entry<? extends DefaultTableModel, ? extends Integer> linha) {
                    String nome = semAcentos((String) linha.getValue(0));
                    String cedula = (String) linha.getValue(1);
                    boolean bateTexto = pesquisa.isEmpty()
                            || nome.contains(pesquisa) || cedula.contains(pesquisa);
                    boolean bateEstado = estado == null || linha.getValue(5) == estado;
                    return bateTexto && bateEstado;
                }
            });
        }
        mostrarContagem();
    }

    /**
     * "11 licença(s) emitida(s)." ou, com filtro, "2 de 11 licença(s)."
     */
    private void mostrarContagem() {
        int total = tblLicencas.getModel().getRowCount();
        int visiveis = tblLicencas.getRowCount();
        if (total == 0) {
            lblEstadoConsultar.setText("Ainda não há licenças emitidas por esta entidade.");
        } else if (visiveis == total) {
            lblEstadoConsultar.setText(total + " licença(s) emitida(s).");
        } else {
            lblEstadoConsultar.setText(visiveis + " de " + total + " licença(s).");
        }
        lblEstadoConsultar.setForeground(Color.DARK_GRAY);
    }

    /**
     * "Sílva" -> "silva": a pesquisa ignora acentos e maiúsculas.
     */
    private static String semAcentos(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase();
    }

    /**
     * Lê os .lic de credenciais_emitidas/ deste emissor e pergunta à blockchain
     * o estado de cada um (como faz o Verificador). Os dados pessoais vêm do
     * ficheiro; o estado vem sempre da cadeia.
     */
    private void carregarLicencas() {
        if (chavePublica == null) {
            return;   // ainda não entrou nenhum emissor
        }
        PublicKey minhaChave = chavePublica;
        lblEstadoConsultar.setText("A ler as licenças...");
        lblEstadoConsultar.setForeground(Color.DARK_GRAY);

        new SwingWorker<List<Object[]>, Void>() {
            @Override
            protected List<Object[]> doInBackground() throws Exception {
                List<Object[]> linhas = new ArrayList<>();
                File[] ficheiros = new File(PASTA_EMITIDAS).listFiles((d, n) -> n.endsWith(".lic"));
                if (ficheiros == null) {
                    return linhas;   // a pasta ainda não existe: nada emitido
                }
                BlockChain bc = new BlockChain();   // lida uma vez para todas
                ZoneId zona = ZoneId.systemDefault();
                for (File f : ficheiros) {
                    LicenseCredential c;
                    try {
                        c = LicenseCredential.fromBase64(Files.readString(f.toPath()).trim());
                    } catch (Exception ex) {
                        continue;   // ficheiro estragado: ignora
                    }
                    PublicKey chaveDoEmissor = Conversion.stringToObject(c.getPkEmissor());
                    if (!Arrays.equals(chaveDoEmissor.getEncoded(), minhaChave.getEncoded())) {
                        continue;   // foi emitida por outra entidade
                    }
                    LicenseStatus estado = LicenseServices.verificar(c, bc).getEstado();
                    linhas.add(new Object[]{
                        c.getNomeTitular(),
                        c.getNumeroCedula(),
                        c.getTipoLicenca(),
                        Instant.ofEpochMilli(c.getDataEmissao()).atZone(zona).toLocalDate(),
                        Instant.ofEpochMilli(c.getDataValidade()).atZone(zona).toLocalDate(),
                        estado});
                }
                // as mais recentes primeiro
                linhas.sort((a, b) -> ((LocalDate) b[3]).compareTo((LocalDate) a[3]));
                return linhas;
            }

            @Override
            protected void done() {
                DefaultTableModel modelo = (DefaultTableModel) tblLicencas.getModel();
                modelo.setRowCount(0);
                try {
                    List<Object[]> linhas = get();
                    for (Object[] l : linhas) {
                        modelo.addRow(l);
                    }
                    lblEstadoConsultar.setText(linhas.isEmpty()
                            ? "Ainda não há licenças emitidas por esta entidade."
                            : linhas.size() + " licença(s) emitida(s).");
                    lblEstadoConsultar.setForeground(Color.DARK_GRAY);
                } catch (ExecutionException ex) {
                    Throwable causa = ex.getCause();
                    lblEstadoConsultar.setText(causa instanceof LicenseServices.CadeiaInvalidaException
                            ? "A blockchain está corrompida: " + causa.getMessage()
                            : "Erro ao ler as licenças: " + causa.getMessage());
                    lblEstadoConsultar.setForeground(new Color(190, 0, 0));
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
    
    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        tabAcoesEmissor = new javax.swing.JTabbedPane();
        abaEmitir = new javax.swing.JPanel();
        lblNome = new javax.swing.JLabel();
        lblNCedula = new javax.swing.JLabel();
        cbTipo = new javax.swing.JComboBox<>();
        lblTipo = new javax.swing.JLabel();
        lblDataValidade = new javax.swing.JLabel();
        txtValidade = new javax.swing.JFormattedTextField();
        txtNome = new javax.swing.JTextField();
        txtCedula = new javax.swing.JTextField();
        lblChaveTitular = new javax.swing.JLabel();
        btnChaveTitular = new javax.swing.JButton();
        lblChaveEscolhida = new javax.swing.JLabel();
        btnEmitir = new javax.swing.JButton();
        lblEstadoEmitir = new javax.swing.JLabel();
        abaRenovar = new javax.swing.JPanel();
        btnEscolherRenovar = new javax.swing.JButton();
        btnRenovar = new javax.swing.JButton();
        jScrollPane3 = new javax.swing.JScrollPane();
        txtDadosRenovar = new javax.swing.JTextArea();
        lblNovaValidade = new javax.swing.JLabel();
        txtNovaValidade = new javax.swing.JFormattedTextField();
        lblEstadoRenovar = new javax.swing.JLabel();
        abaRevogar = new javax.swing.JPanel();
        btnEscolherCred = new javax.swing.JButton();
        btnRevogar = new javax.swing.JButton();
        lblEstado = new javax.swing.JLabel();
        jScrollPane1 = new javax.swing.JScrollPane();
        txtCredencial = new javax.swing.JTextArea();
        abaConsultar = new javax.swing.JPanel();
        lblEstadoConsultar = new javax.swing.JLabel();
        jScrollPane2 = new javax.swing.JScrollPane();
        tblLicencas = new javax.swing.JTable();
        lblProcurar = new javax.swing.JLabel();
        txtPesquisa = new javax.swing.JTextField();
        btnAtualizar = new javax.swing.JButton();
        cbFiltroEstado = new javax.swing.JComboBox<>();
        lblEstadoCb = new javax.swing.JLabel();
        lblEmissor = new javax.swing.JLabel();
        btnSair = new javax.swing.JButton();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Emissor - Início");

        tabAcoesEmissor.setPreferredSize(new java.awt.Dimension(520, 330));

        abaEmitir.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));

        lblNome.setText("Nome do titular:");

        lblNCedula.setText("Nº Cédula");

        cbTipo.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Item 1", "Item 2", "Item 3", "Item 4" }));

        lblTipo.setText("Tipo de Licença");

        lblDataValidade.setText("Data de validade");

        txtValidade.setFormatterFactory(new javax.swing.text.DefaultFormatterFactory(new javax.swing.text.DateFormatter()));
        txtValidade.setText("dd/mm/yyyy");

        lblChaveTitular.setText("Chave do Titular:");

        btnChaveTitular.setText("Escolher chave...");

        lblChaveEscolhida.setText("jLabel1");

        btnEmitir.setText("Emitir licença");

        lblEstadoEmitir.setFont(new java.awt.Font("Leelawadee UI Semilight", 1, 14)); // NOI18N
        lblEstadoEmitir.setText("jLabel1");

        javax.swing.GroupLayout abaEmitirLayout = new javax.swing.GroupLayout(abaEmitir);
        abaEmitir.setLayout(abaEmitirLayout);
        abaEmitirLayout.setHorizontalGroup(
            abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(132, 132, 132)
                .addComponent(btnChaveTitular)
                .addGap(18, 18, 18)
                .addComponent(lblChaveEscolhida, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(14, 14, 14)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(lblTipo, javax.swing.GroupLayout.PREFERRED_SIZE, 95, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblNome, javax.swing.GroupLayout.PREFERRED_SIZE, 112, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblNCedula, javax.swing.GroupLayout.PREFERRED_SIZE, 64, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblDataValidade)
                    .addComponent(lblChaveTitular))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(cbTipo, 0, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                    .addComponent(txtCedula)
                    .addComponent(txtNome)
                    .addComponent(txtValidade))
                .addGap(118, 118, 118))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaEmitirLayout.createSequentialGroup()
                .addContainerGap(20, Short.MAX_VALUE)
                .addComponent(lblEstadoEmitir, javax.swing.GroupLayout.PREFERRED_SIZE, 492, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap())
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(182, 182, 182)
                .addComponent(btnEmitir, javax.swing.GroupLayout.PREFERRED_SIZE, 155, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        abaEmitirLayout.setVerticalGroup(
            abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(22, 22, 22)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblNome)
                    .addComponent(txtNome, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(txtCedula, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblNCedula))
                .addGap(18, 18, 18)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(cbTipo, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblTipo))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblDataValidade)
                    .addComponent(txtValidade, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblChaveTitular)
                    .addComponent(btnChaveTitular)
                    .addComponent(lblChaveEscolhida))
                .addGap(27, 27, 27)
                .addComponent(btnEmitir)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(lblEstadoEmitir)
                .addContainerGap(132, Short.MAX_VALUE))
        );

        tabAcoesEmissor.addTab("Emitir", abaEmitir);

        btnEscolherRenovar.setText("Escolher licença");

        btnRenovar.setText("Renovar");

        txtDadosRenovar.setColumns(20);
        txtDadosRenovar.setRows(5);
        jScrollPane3.setViewportView(txtDadosRenovar);

        lblNovaValidade.setText("Nova validade:");

        txtNovaValidade.setText("dd/mm/yyyy");

        lblEstadoRenovar.setText("jLabel1");

        javax.swing.GroupLayout abaRenovarLayout = new javax.swing.GroupLayout(abaRenovar);
        abaRenovar.setLayout(abaRenovarLayout);
        abaRenovarLayout.setHorizontalGroup(
            abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaRenovarLayout.createSequentialGroup()
                .addGap(60, 60, 60)
                .addGroup(abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(abaRenovarLayout.createSequentialGroup()
                        .addComponent(jScrollPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 285, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(18, 18, 18)
                        .addGroup(abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                            .addComponent(lblNovaValidade, javax.swing.GroupLayout.PREFERRED_SIZE, 86, javax.swing.GroupLayout.PREFERRED_SIZE)
                            .addComponent(txtNovaValidade, javax.swing.GroupLayout.PREFERRED_SIZE, 130, javax.swing.GroupLayout.PREFERRED_SIZE)))
                    .addGroup(abaRenovarLayout.createSequentialGroup()
                        .addComponent(btnEscolherRenovar, javax.swing.GroupLayout.PREFERRED_SIZE, 128, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(31, 31, 31)
                        .addComponent(btnRenovar, javax.swing.GroupLayout.PREFERRED_SIZE, 129, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(29, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaRenovarLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblEstadoRenovar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        abaRenovarLayout.setVerticalGroup(
            abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaRenovarLayout.createSequentialGroup()
                .addGroup(abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(abaRenovarLayout.createSequentialGroup()
                        .addGap(36, 36, 36)
                        .addComponent(jScrollPane3, javax.swing.GroupLayout.PREFERRED_SIZE, 207, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(abaRenovarLayout.createSequentialGroup()
                        .addGap(55, 55, 55)
                        .addComponent(lblNovaValidade)
                        .addGap(18, 18, 18)
                        .addComponent(txtNovaValidade, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addGap(18, 18, 18)
                .addGroup(abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(btnEscolherRenovar)
                    .addComponent(btnRenovar))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(lblEstadoRenovar)
                .addContainerGap(113, Short.MAX_VALUE))
        );

        tabAcoesEmissor.addTab("Renovar", abaRenovar);

        btnEscolherCred.setText("Escolher credencial");

        btnRevogar.setText("Revogar");

        lblEstado.setText("Estado");

        txtCredencial.setColumns(20);
        txtCredencial.setRows(5);
        jScrollPane1.setViewportView(txtCredencial);

        javax.swing.GroupLayout abaRevogarLayout = new javax.swing.GroupLayout(abaRevogar);
        abaRevogar.setLayout(abaRevogarLayout);
        abaRevogarLayout.setHorizontalGroup(
            abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaRevogarLayout.createSequentialGroup()
                .addGroup(abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(abaRevogarLayout.createSequentialGroup()
                        .addContainerGap()
                        .addComponent(lblEstado, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                    .addGroup(abaRevogarLayout.createSequentialGroup()
                        .addGap(80, 80, 80)
                        .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 337, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addGap(0, 0, Short.MAX_VALUE)))
                .addContainerGap())
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaRevogarLayout.createSequentialGroup()
                .addGap(0, 89, Short.MAX_VALUE)
                .addComponent(btnEscolherCred)
                .addGap(46, 46, 46)
                .addComponent(btnRevogar, javax.swing.GroupLayout.PREFERRED_SIZE, 134, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(117, 117, 117))
        );
        abaRevogarLayout.setVerticalGroup(
            abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaRevogarLayout.createSequentialGroup()
                .addGap(31, 31, 31)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, 178, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(btnRevogar, javax.swing.GroupLayout.DEFAULT_SIZE, 140, Short.MAX_VALUE)
                    .addComponent(btnEscolherCred, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(lblEstado)
                .addGap(52, 52, 52))
        );

        tabAcoesEmissor.addTab("Revogar", abaRevogar);

        abaConsultar.setPreferredSize(new java.awt.Dimension(508, 360));

        lblEstadoConsultar.setText("jLabel1");

        tblLicencas.setModel(new javax.swing.table.DefaultTableModel(
            new Object [][] {
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null},
                {null, null, null, null, null, null}
            },
            new String [] {
                "Titular", "Cédula", "Tipo", "Data de emissão", "Validade", "Estado"
            }
        ) {
            Class[] types = new Class [] {
                java.lang.String.class, java.lang.Integer.class, java.lang.String.class, java.lang.Object.class, java.lang.Object.class, java.lang.Object.class
            };
            boolean[] canEdit = new boolean [] {
                false, false, false, false, false, false
            };

            public Class getColumnClass(int columnIndex) {
                return types [columnIndex];
            }

            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return canEdit [columnIndex];
            }
        });
        jScrollPane2.setViewportView(tblLicencas);
        if (tblLicencas.getColumnModel().getColumnCount() > 0) {
            tblLicencas.getColumnModel().getColumn(0).setResizable(false);
            tblLicencas.getColumnModel().getColumn(1).setResizable(false);
            tblLicencas.getColumnModel().getColumn(2).setResizable(false);
            tblLicencas.getColumnModel().getColumn(3).setResizable(false);
            tblLicencas.getColumnModel().getColumn(4).setResizable(false);
            tblLicencas.getColumnModel().getColumn(5).setResizable(false);
        }

        lblProcurar.setText("Procurar:");

        btnAtualizar.setText("Atualizar");

        cbFiltroEstado.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Item 1", "Item 2", "Item 3", "Item 4" }));

        lblEstadoCb.setText("Estado:");

        javax.swing.GroupLayout abaConsultarLayout = new javax.swing.GroupLayout(abaConsultar);
        abaConsultar.setLayout(abaConsultarLayout);
        abaConsultarLayout.setHorizontalGroup(
            abaConsultarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaConsultarLayout.createSequentialGroup()
                .addGap(18, 18, 18)
                .addComponent(lblProcurar, javax.swing.GroupLayout.PREFERRED_SIZE, 62, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(txtPesquisa, javax.swing.GroupLayout.PREFERRED_SIZE, 157, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(lblEstadoCb, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(cbFiltroEstado, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(btnAtualizar)
                .addGap(42, 42, 42))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaConsultarLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(jScrollPane2)
                .addContainerGap())
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaConsultarLayout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblEstadoConsultar, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addContainerGap())
        );
        abaConsultarLayout.setVerticalGroup(
            abaConsultarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaConsultarLayout.createSequentialGroup()
                .addGap(10, 10, 10)
                .addGroup(abaConsultarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblProcurar)
                    .addComponent(txtPesquisa, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(btnAtualizar)
                    .addComponent(cbFiltroEstado, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblEstadoCb))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane2, javax.swing.GroupLayout.DEFAULT_SIZE, 352, Short.MAX_VALUE)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(lblEstadoConsultar)
                .addContainerGap())
        );

        tabAcoesEmissor.addTab("Consultar", abaConsultar);

        lblEmissor.setText("Nome do emissor aqui");

        btnSair.setText("Sair");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(tabAcoesEmissor, javax.swing.GroupLayout.DEFAULT_SIZE, 541, Short.MAX_VALUE)
                        .addContainerGap())
                    .addGroup(layout.createSequentialGroup()
                        .addComponent(lblEmissor, javax.swing.GroupLayout.PREFERRED_SIZE, 282, javax.swing.GroupLayout.PREFERRED_SIZE)
                        .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED, javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                        .addComponent(btnSair)
                        .addGap(60, 60, 60))))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                .addGap(9, 9, 9)
                .addGroup(layout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblEmissor)
                    .addComponent(btnSair))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addComponent(tabAcoesEmissor, javax.swing.GroupLayout.DEFAULT_SIZE, 464, Short.MAX_VALUE))
        );

        pack();
    }// </editor-fold>//GEN-END:initComponents

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        /* Set the Nimbus look and feel */
        //<editor-fold defaultstate="collapsed" desc=" Look and feel setting code (optional) ">
        /* If Nimbus (introduced in Java SE 6) is not available, stay with the default look and feel.
         * For details see http://download.oracle.com/javase/tutorial/uiswing/lookandfeel/plaf.html 
         */
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (ReflectiveOperationException | javax.swing.UnsupportedLookAndFeelException ex) {
            logger.log(java.util.logging.Level.SEVERE, null, ex);
        }
        //</editor-fold>

        /* Create and display the form */
        java.awt.EventQueue.invokeLater(() -> new EmissorUI());   // só aparece depois do login
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel abaConsultar;
    private javax.swing.JPanel abaEmitir;
    private javax.swing.JPanel abaRenovar;
    private javax.swing.JPanel abaRevogar;
    private javax.swing.JButton btnAtualizar;
    private javax.swing.JButton btnChaveTitular;
    private javax.swing.JButton btnEmitir;
    private javax.swing.JButton btnEscolherCred;
    private javax.swing.JButton btnEscolherRenovar;
    private javax.swing.JButton btnRenovar;
    private javax.swing.JButton btnRevogar;
    private javax.swing.JButton btnSair;
    private javax.swing.JComboBox<String> cbFiltroEstado;
    private javax.swing.JComboBox<String> cbTipo;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JScrollPane jScrollPane2;
    private javax.swing.JScrollPane jScrollPane3;
    private javax.swing.JLabel lblChaveEscolhida;
    private javax.swing.JLabel lblChaveTitular;
    private javax.swing.JLabel lblDataValidade;
    private javax.swing.JLabel lblEmissor;
    private javax.swing.JLabel lblEstado;
    private javax.swing.JLabel lblEstadoCb;
    private javax.swing.JLabel lblEstadoConsultar;
    private javax.swing.JLabel lblEstadoEmitir;
    private javax.swing.JLabel lblEstadoRenovar;
    private javax.swing.JLabel lblNCedula;
    private javax.swing.JLabel lblNome;
    private javax.swing.JLabel lblNovaValidade;
    private javax.swing.JLabel lblProcurar;
    private javax.swing.JLabel lblTipo;
    private javax.swing.JTabbedPane tabAcoesEmissor;
    private javax.swing.JTable tblLicencas;
    private javax.swing.JTextField txtCedula;
    private javax.swing.JTextArea txtCredencial;
    private javax.swing.JTextArea txtDadosRenovar;
    private javax.swing.JTextField txtNome;
    private javax.swing.JFormattedTextField txtNovaValidade;
    private javax.swing.JTextField txtPesquisa;
    private javax.swing.JFormattedTextField txtValidade;
    // End of variables declaration//GEN-END:variables
}
