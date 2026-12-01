package licenseID.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Frame;
import java.awt.GridLayout;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;

/**
 * Janela de arranque do executável: escolhe-se o papel (ou criar o cenário de
 * teste) e cada um abre num PROCESSO à parte.
 *
 * Porquê processos separados e não chamar o main de cada janela aqui dentro?
 * As janelas fecham o programa ao sair (EXIT_ON_CLOSE): no mesmo processo,
 * fechar o Emissor fechava também o Titular e o Verificador. Assim cada papel
 * é um programa independente, como seria na realidade (a Ordem, o titular e
 * o verificador não partilham o mesmo computador).
 */
public class Arranque extends JFrame {

    private final JLabel lblEstado = new JLabel("Corra primeiro o cenário de teste (só é preciso uma vez).",
            SwingConstants.CENTER);
    private final JButton btnCenario = new JButton("1. Criar cenário de teste");

    public Arranque() {
        super("CertifiedBlock");
        setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);

        JLabel titulo = new JLabel("CertifiedBlock", SwingConstants.CENTER);
        titulo.setFont(titulo.getFont().deriveFont(Font.BOLD, 22f));
        JLabel subtitulo = new JLabel("Licenças profissionais verificáveis na blockchain", SwingConstants.CENTER);

        JPanel topo = new JPanel(new GridLayout(2, 1));
        topo.add(titulo);
        topo.add(subtitulo);

        JButton btnEmissor = new JButton("Emissor (Ordem profissional)");
        JButton btnTitular = new JButton("Titular (carteira)");
        JButton btnVerificador = new JButton("Verificador");

        btnCenario.addActionListener(e -> criarCenario());
        btnEmissor.addActionListener(e -> abrir("licenseID.ui.EmissorUI"));
        btnTitular.addActionListener(e -> abrir("licenseID.ui.TitularUI"));
        btnVerificador.addActionListener(e -> abrir("licenseID.ui.VerificadorUI"));

        JPanel botoes = new JPanel(new GridLayout(4, 1, 8, 8));
        botoes.add(btnCenario);
        botoes.add(btnEmissor);
        botoes.add(btnTitular);
        botoes.add(btnVerificador);

        JPanel conteudo = new JPanel(new BorderLayout(10, 15));
        conteudo.setBorder(BorderFactory.createEmptyBorder(20, 30, 20, 30));
        conteudo.add(topo, BorderLayout.NORTH);
        conteudo.add(botoes, BorderLayout.CENTER);
        conteudo.add(lblEstado, BorderLayout.SOUTH);
        setContentPane(conteudo);

        setSize(420, 380);
        setLocationRelativeTo(null);
    }

    /** Prepara um processo Java novo que corre a classe indicada, com o mesmo classpath deste. */
    private static ProcessBuilder processo(String classe) {
        String java = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
        String classpath = System.getProperty("java.class.path");
        ProcessBuilder pb = new ProcessBuilder(List.of(java, "-cp", classpath, classe));
        pb.redirectErrorStream(true);   // erros e texto normal no mesmo sítio
        return pb;
    }

    /** Quantas janelas (Emissor, Titular, Verificador) estão abertas neste momento. */
    private int abertas = 0;

    /**
     * Abre uma das janelas (Emissor, Titular ou Verificador) e minimiza o
     * arranque, para só se ver a janela do papel escolhido. O arranque fica na
     * barra de tarefas (para abrir outro papel durante a demo) e volta a
     * aparecer sozinho quando todas as janelas forem fechadas.
     */
    private void abrir(String classe) {
        Process p;
        try {
            // o texto que a janela escreve na consola é deitado fora (ninguém o lê)
            p = processo(classe).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException ex) {
            mostrarEstado("Não foi possível abrir: " + ex.getMessage(), new Color(190, 0, 0));
            return;
        }
        abertas++;
        setState(Frame.ICONIFIED);   // minimiza o arranque

        // quando o processo terminar (a janela foi fechada), volta à thread da interface
        p.onExit().thenRun(() -> javax.swing.SwingUtilities.invokeLater(() -> {
            abertas--;
            if (abertas == 0) {
                setState(Frame.NORMAL);   // já não há nenhuma janela aberta: o arranque volta
                toFront();
            }
        }));
    }

    /**
     * Corre o CriarCenarioTeste (cadeia nova, chaves de teste e casos de teste).
     * Demora porque minera vários blocos: corre num SwingWorker.
     */
    private void criarCenario() {
        btnCenario.setEnabled(false);
        mostrarEstado("A criar o cenário (minera vários blocos, pode demorar)...", Color.DARK_GRAY);

        new SwingWorker<Boolean, Void>() {
            @Override
            protected Boolean doInBackground() throws Exception {
                Process p = processo("licenseID.teste.CriarCenarioTeste").start();
                String saida = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                p.waitFor();
                return saida.contains("Todos os casos deram o resultado esperado");
            }

            @Override
            protected void done() {
                try {
                    if (get()) {
                        mostrarEstado("Cenário criado: todos os testes deram o resultado esperado.",
                                new Color(0, 140, 0));
                    } else {
                        mostrarEstado("O cenário foi criado, mas algum teste falhou.", new Color(190, 0, 0));
                    }
                } catch (Exception ex) {
                    mostrarEstado("Erro ao criar o cenário: " + ex.getMessage(), new Color(190, 0, 0));
                } finally {
                    btnCenario.setEnabled(true);
                }
            }
        }.execute();
    }

    private void mostrarEstado(String texto, Color cor) {
        lblEstado.setText(texto);
        lblEstado.setForeground(cor);
        lblEstado.setToolTipText(texto);
    }

    public static void main(String[] args) {
        try {
            for (javax.swing.UIManager.LookAndFeelInfo info : javax.swing.UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    javax.swing.UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ex) {
            // fica com o aspeto por defeito
        }
        java.awt.EventQueue.invokeLater(() -> new Arranque().setVisible(true));
    }
}