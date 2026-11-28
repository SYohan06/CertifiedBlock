/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package licenseID.ui;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.SwingConstants;

/**
 *
 * @author yohan
 */

/**
 * Calendário simples que abre por baixo de um campo de texto.
 * Os dias antes de "minimo" aparecem desativados e não se pode recuar
 * para meses anteriores ao do mínimo.
 *
 * Uso: CalendarioPopup.mostrar(campo, LocalDate.now().plusDays(1), dataAtual, d -> ...);
 */
public class CalendarioPopup extends JPopupMenu{
    private static final DateTimeFormatter FORMATO_MES =
            DateTimeFormatter.ofPattern("MMMM yyyy", Locale.forLanguageTag("pt-PT"));
    private static final String[] DIAS_SEMANA = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};

    private final LocalDate minimo;
    private final LocalDate selecionada;
    private final Consumer<LocalDate> aoEscolher;
    private YearMonth mes;

    private final JLabel lblMes = new JLabel("", SwingConstants.CENTER);
    private final JButton btnAnoAnterior = botaoNavegar("«", "Ano anterior");
    private final JButton btnMesAnterior = botaoNavegar("‹", "Mês anterior");
    private final JButton btnMesSeguinte = botaoNavegar("›", "Mês seguinte");
    private final JButton btnAnoSeguinte = botaoNavegar("»", "Ano seguinte");
    private final JPanel grelha = new JPanel(new GridLayout(0, 7, 2, 2));

    private CalendarioPopup(LocalDate minimo, LocalDate selecionada, Consumer<LocalDate> aoEscolher) {
        this.minimo = minimo;
        this.selecionada = selecionada;
        this.aoEscolher = aoEscolher;
        this.mes = YearMonth.from(selecionada != null && !selecionada.isBefore(minimo) ? selecionada : minimo);

        lblMes.setFont(lblMes.getFont().deriveFont(Font.BOLD));
        JPanel esquerda = new JPanel(new GridLayout(1, 2));
        esquerda.add(btnAnoAnterior);
        esquerda.add(btnMesAnterior);
        JPanel direita = new JPanel(new GridLayout(1, 2));
        direita.add(btnMesSeguinte);
        direita.add(btnAnoSeguinte);
        JPanel topo = new JPanel(new BorderLayout(4, 0));
        topo.add(esquerda, BorderLayout.WEST);
        topo.add(lblMes, BorderLayout.CENTER);
        topo.add(direita, BorderLayout.EAST);

        btnAnoAnterior.addActionListener(e -> mudarMes(-12));
        btnMesAnterior.addActionListener(e -> mudarMes(-1));
        btnMesSeguinte.addActionListener(e -> mudarMes(1));
        btnAnoSeguinte.addActionListener(e -> mudarMes(12));

        JPanel conteudo = new JPanel(new BorderLayout(0, 6));
        conteudo.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
        conteudo.add(topo, BorderLayout.NORTH);
        conteudo.add(grelha, BorderLayout.CENTER);
        setLayout(new BorderLayout());
        add(conteudo);
        desenhar();
    }

    /** Abre o calendário por baixo do campo. */
    public static void mostrar(JComponent campo, LocalDate minimo, LocalDate selecionada,
            Consumer<LocalDate> aoEscolher) {
        new CalendarioPopup(minimo, selecionada, aoEscolher).show(campo, 0, campo.getHeight());
    }

    private void mudarMes(int meses) {
        YearMonth novo = mes.plusMonths(meses);
        YearMonth primeiro = YearMonth.from(minimo);
        mes = novo.isBefore(primeiro) ? primeiro : novo;   // nunca antes do mês do mínimo
        desenhar();
    }

    private void desenhar() {
        String nomeMes = FORMATO_MES.format(mes);
        lblMes.setText(Character.toUpperCase(nomeMes.charAt(0)) + nomeMes.substring(1));
        boolean podeRecuar = mes.isAfter(YearMonth.from(minimo));
        btnAnoAnterior.setEnabled(podeRecuar);
        btnMesAnterior.setEnabled(podeRecuar);

        grelha.removeAll();
        for (String d : DIAS_SEMANA) {
            JLabel l = new JLabel(d, SwingConstants.CENTER);
            l.setForeground(Color.GRAY);
            grelha.add(l);
        }
        // espaços vazios até ao dia da semana do dia 1 (segunda = 1)
        int vazios = mes.atDay(1).getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
        for (int i = 0; i < vazios; i++) {
            grelha.add(new JLabel());
        }
        for (int dia = 1; dia <= mes.lengthOfMonth(); dia++) {
            LocalDate data = mes.atDay(dia);
            JButton b = new JButton(String.valueOf(dia));
            b.setMargin(new Insets(2, 4, 2, 4));
            b.setFocusable(false);
            b.setEnabled(!data.isBefore(minimo));
            if (data.equals(selecionada)) {
                b.setFont(b.getFont().deriveFont(Font.BOLD));
                b.setForeground(new Color(0, 90, 180));
            }
            b.addActionListener(e -> {
                setVisible(false);
                aoEscolher.accept(data);
            });
            grelha.add(b);
        }
        grelha.revalidate();
        grelha.repaint();
        pack();
    }

    private static JButton botaoNavegar(String texto, String dica) {
        JButton b = new JButton(texto);
        b.setMargin(new Insets(1, 6, 1, 6));
        b.setFocusable(false);
        b.setToolTipText(dica);
        return b;
    }
}
