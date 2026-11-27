/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/GUIForms/JFrame.java to edit this template
 */
package licenseID.ui;

import core.BlockChain;
import java.awt.Color;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutionException;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import javax.swing.SwingWorker;
import licenseID.core.AccreditationRecord;
import licenseID.core.LicenseCredential;
import licenseID.core.LicenseRecord;
import licenseID.core.LicenseServices;
import utils.SecurityUtils;

/**
 *
 * @author yohan
 */
public class EmissorUI extends javax.swing.JFrame {
    
    private static final java.util.logging.Logger logger = java.util.logging.Logger.getLogger(EmissorUI.class.getName());
    private static final String EMISSOR_POR_DEFEITO = "OrdemEngenheiros";
    private static final String PASSWORD_POR_DEFEITO = "123qwe";

    private static final DateTimeFormatter FORMATO_DATA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy").withZone(ZoneId.systemDefault());
    
    private PublicKey chavePublica;           // do emissor que está a usar a janela
    private PrivateKey chavePrivada;
    private LicenseCredential licencaEscolhida;
    
    /**
     * Creates new form EmissorUI
     */
    public EmissorUI() {
        initComponents();
        configurarJanela();
        entrarComoEmissor(EMISSOR_POR_DEFEITO, PASSWORD_POR_DEFEITO);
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
    }
    
    private void entrarComoEmissor(String ficheiro, String password) {
        lblEmissor.setText("A carregar o emissor...");
        btnEscolherCred.setEnabled(false);
        btnRevogar.setEnabled(false);
        new SwingWorker<String, Void>() {
            private PublicKey pub;
            private PrivateKey priv;

            @Override
            protected String doInBackground() throws Exception {
                pub = SecurityUtils.loadPublicKey(ficheiro);
                priv = SecurityUtils.loadPrivateKey(ficheiro, password);
                AccreditationRecord acred = LicenseServices.getAcreditacao(pub, new BlockChain());
                return (acred == null) ? null : acred.getNomeEntidade();
            }

            @Override
            protected void done() {
                try {
                    String nome = get();
                    chavePublica = pub;
                    chavePrivada = priv;
                    lblEmissor.setText(nome != null ? nome + " (acreditada)"
                            : ficheiro + " (não acreditado pelo MASTER)");
                    btnEscolherCred.setEnabled(true);
                    mostrarEstado("Pronto.", Color.DARK_GRAY);
                } catch (ExecutionException ex) {
                    lblEmissor.setText("Nenhum emissor");
                    Throwable causa = ex.getCause();
                    if (causa instanceof NoSuchFileException) {
                        mostrarEstado("Não existem as chaves " + ficheiro
                                + ".pub/.priv. Corra primeiro o CriarCenarioTeste.", Color.RED);
                    } else {
                        mostrarEstado("Não foi possível entrar como " + ficheiro
                                + " (password errada ou chave inválida).", Color.RED);
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
    
    /** Botão "Escolher credencial": abre um .lic e mostra de quem é. */
    private void escolherLicenca() {
        JFileChooser fc = new JFileChooser(new File("testes_verificacao").isDirectory()
                ? new File("testes_verificacao") : new File("."));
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
    
    /** Escreve a revogação na blockchain numa thread à parte (minerar demora). */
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
    
    private void mostrarEstado(String texto, Color cor) {
        lblEstado.setText(texto);
        lblEstado.setForeground(cor);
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
        jComboBox1 = new javax.swing.JComboBox<>();
        cbTipo = new javax.swing.JLabel();
        lblDataValidade = new javax.swing.JLabel();
        txtValidade = new javax.swing.JFormattedTextField();
        txtNome = new javax.swing.JTextField();
        txtCedula = new javax.swing.JTextField();
        lblChaveTitular = new javax.swing.JLabel();
        btnChaveTitular = new javax.swing.JButton();
        lblChave = new javax.swing.JLabel();
        jButton1 = new javax.swing.JButton();
        abaRenovar = new javax.swing.JPanel();
        abaRevogar = new javax.swing.JPanel();
        btnEscolherCred = new javax.swing.JButton();
        btnRevogar = new javax.swing.JButton();
        lblEstado = new javax.swing.JLabel();
        jScrollPane1 = new javax.swing.JScrollPane();
        txtCredencial = new javax.swing.JTextArea();
        abaConsultar = new javax.swing.JPanel();
        lblEmissor = new javax.swing.JLabel();

        setDefaultCloseOperation(javax.swing.WindowConstants.EXIT_ON_CLOSE);
        setTitle("Emissor - Início");

        tabAcoesEmissor.setPreferredSize(new java.awt.Dimension(520, 330));

        abaEmitir.setBorder(javax.swing.BorderFactory.createBevelBorder(javax.swing.border.BevelBorder.RAISED));

        lblNome.setText("Nome do titular:");

        lblNCedula.setText("Nº Cédula");

        jComboBox1.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Item 1", "Item 2", "Item 3", "Item 4" }));

        cbTipo.setText("Tipo de Licença");

        lblDataValidade.setText("Data de validade");

        txtValidade.setFormatterFactory(new javax.swing.text.DefaultFormatterFactory(new javax.swing.text.DateFormatter()));

        lblChaveTitular.setText("Chave do Titular:");

        btnChaveTitular.setText("Escolher chave...");

        lblChave.setText("jLabel1");

        jButton1.setText("Emitir licença");

        javax.swing.GroupLayout abaEmitirLayout = new javax.swing.GroupLayout(abaEmitir);
        abaEmitir.setLayout(abaEmitirLayout);
        abaEmitirLayout.setHorizontalGroup(
            abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(14, 14, 14)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(cbTipo, javax.swing.GroupLayout.PREFERRED_SIZE, 95, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblNome, javax.swing.GroupLayout.PREFERRED_SIZE, 112, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblNCedula, javax.swing.GroupLayout.PREFERRED_SIZE, 64, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(lblDataValidade)
                    .addComponent(lblChaveTitular))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.RELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addComponent(jComboBox1, 0, 162, Short.MAX_VALUE)
                    .addComponent(txtCedula)
                    .addComponent(txtNome)
                    .addComponent(txtValidade))
                .addGap(118, 118, 118))
            .addGroup(abaEmitirLayout.createSequentialGroup()
                .addGap(132, 132, 132)
                .addComponent(btnChaveTitular)
                .addGap(18, 18, 18)
                .addComponent(lblChave)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaEmitirLayout.createSequentialGroup()
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE)
                .addComponent(jButton1, javax.swing.GroupLayout.PREFERRED_SIZE, 155, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(134, 134, 134))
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
                    .addComponent(jComboBox1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE)
                    .addComponent(cbTipo))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblDataValidade)
                    .addComponent(txtValidade, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addGroup(abaEmitirLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.BASELINE)
                    .addComponent(lblChaveTitular)
                    .addComponent(btnChaveTitular)
                    .addComponent(lblChave))
                .addGap(27, 27, 27)
                .addComponent(jButton1)
                .addContainerGap(42, Short.MAX_VALUE))
        );

        tabAcoesEmissor.addTab("Emitir", abaEmitir);

        javax.swing.GroupLayout abaRenovarLayout = new javax.swing.GroupLayout(abaRenovar);
        abaRenovar.setLayout(abaRenovarLayout);
        abaRenovarLayout.setHorizontalGroup(
            abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 416, Short.MAX_VALUE)
        );
        abaRenovarLayout.setVerticalGroup(
            abaRenovarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 307, Short.MAX_VALUE)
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
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, abaRevogarLayout.createSequentialGroup()
                .addGap(0, 0, Short.MAX_VALUE)
                .addComponent(btnRevogar, javax.swing.GroupLayout.PREFERRED_SIZE, 91, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(139, 139, 139))
            .addGroup(abaRevogarLayout.createSequentialGroup()
                .addGroup(abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
                    .addGroup(abaRevogarLayout.createSequentialGroup()
                        .addGap(118, 118, 118)
                        .addComponent(btnEscolherCred))
                    .addGroup(abaRevogarLayout.createSequentialGroup()
                        .addGap(80, 80, 80)
                        .addComponent(jScrollPane1, javax.swing.GroupLayout.PREFERRED_SIZE, javax.swing.GroupLayout.DEFAULT_SIZE, javax.swing.GroupLayout.PREFERRED_SIZE))
                    .addGroup(abaRevogarLayout.createSequentialGroup()
                        .addGap(55, 55, 55)
                        .addComponent(lblEstado, javax.swing.GroupLayout.PREFERRED_SIZE, 123, javax.swing.GroupLayout.PREFERRED_SIZE)))
                .addContainerGap(98, Short.MAX_VALUE))
        );
        abaRevogarLayout.setVerticalGroup(
            abaRevogarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(abaRevogarLayout.createSequentialGroup()
                .addGap(27, 27, 27)
                .addComponent(btnEscolherCred)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(jScrollPane1, javax.swing.GroupLayout.DEFAULT_SIZE, 87, Short.MAX_VALUE)
                .addGap(18, 18, 18)
                .addComponent(btnRevogar, javax.swing.GroupLayout.PREFERRED_SIZE, 38, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(18, 18, 18)
                .addComponent(lblEstado)
                .addGap(64, 64, 64))
        );

        tabAcoesEmissor.addTab("Revogar", abaRevogar);

        javax.swing.GroupLayout abaConsultarLayout = new javax.swing.GroupLayout(abaConsultar);
        abaConsultar.setLayout(abaConsultarLayout);
        abaConsultarLayout.setHorizontalGroup(
            abaConsultarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 416, Short.MAX_VALUE)
        );
        abaConsultarLayout.setVerticalGroup(
            abaConsultarLayout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGap(0, 307, Short.MAX_VALUE)
        );

        tabAcoesEmissor.addTab("Consultar", abaConsultar);

        lblEmissor.setText("Nome do emissor aqui");

        javax.swing.GroupLayout layout = new javax.swing.GroupLayout(getContentPane());
        getContentPane().setLayout(layout);
        layout.setHorizontalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(layout.createSequentialGroup()
                .addComponent(tabAcoesEmissor, javax.swing.GroupLayout.PREFERRED_SIZE, 416, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addGap(0, 0, Short.MAX_VALUE))
            .addGroup(layout.createSequentialGroup()
                .addContainerGap()
                .addComponent(lblEmissor, javax.swing.GroupLayout.PREFERRED_SIZE, 134, javax.swing.GroupLayout.PREFERRED_SIZE)
                .addContainerGap(javax.swing.GroupLayout.DEFAULT_SIZE, Short.MAX_VALUE))
        );
        layout.setVerticalGroup(
            layout.createParallelGroup(javax.swing.GroupLayout.Alignment.LEADING)
            .addGroup(javax.swing.GroupLayout.Alignment.TRAILING, layout.createSequentialGroup()
                .addGap(0, 15, Short.MAX_VALUE)
                .addComponent(lblEmissor)
                .addPreferredGap(javax.swing.LayoutStyle.ComponentPlacement.UNRELATED)
                .addComponent(tabAcoesEmissor, javax.swing.GroupLayout.PREFERRED_SIZE, 342, javax.swing.GroupLayout.PREFERRED_SIZE))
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
        java.awt.EventQueue.invokeLater(() -> new EmissorUI().setVisible(true));
    }

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JPanel abaConsultar;
    private javax.swing.JPanel abaEmitir;
    private javax.swing.JPanel abaRenovar;
    private javax.swing.JPanel abaRevogar;
    private javax.swing.JButton btnChaveTitular;
    private javax.swing.JButton btnEscolherCred;
    private javax.swing.JButton btnRevogar;
    private javax.swing.JLabel cbTipo;
    private javax.swing.JButton jButton1;
    private javax.swing.JComboBox<String> jComboBox1;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JLabel lblChave;
    private javax.swing.JLabel lblChaveTitular;
    private javax.swing.JLabel lblDataValidade;
    private javax.swing.JLabel lblEmissor;
    private javax.swing.JLabel lblEstado;
    private javax.swing.JLabel lblNCedula;
    private javax.swing.JLabel lblNome;
    private javax.swing.JTabbedPane tabAcoesEmissor;
    private javax.swing.JTextField txtCedula;
    private javax.swing.JTextArea txtCredencial;
    private javax.swing.JTextField txtNome;
    private javax.swing.JFormattedTextField txtValidade;
    // End of variables declaration//GEN-END:variables
}
