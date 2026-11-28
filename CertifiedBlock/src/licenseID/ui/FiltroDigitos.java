/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package licenseID.ui;

import java.awt.Toolkit;
import javax.swing.text.AbstractDocument;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.DocumentFilter;
import javax.swing.text.DocumentFilter.FilterBypass;
import javax.swing.text.JTextComponent;

/**
 *
 * @author yohan
 */


/**
 * Só deixa escrever dígitos (0-9), até um número máximo de caracteres.
 * Se se colar texto com outros caracteres, esses caracteres são retirados.
 *
 * Uso: FiltroDigitos.aplicar(txtCedula, 6);
 */
public class FiltroDigitos extends DocumentFilter {
    private final int maximo;

    private FiltroDigitos(int maximo) {
        this.maximo = maximo;
    }

    public static void aplicar(JTextComponent campo, int maximo) {
        ((AbstractDocument) campo.getDocument()).setDocumentFilter(new FiltroDigitos(maximo));
    }

    @Override
    public void insertString(FilterBypass fb, int offset, String texto, AttributeSet attr)
            throws BadLocationException {
        replace(fb, offset, 0, texto, attr);
    }

    @Override
    public void replace(FilterBypass fb, int offset, int length, String texto, AttributeSet attrs)
            throws BadLocationException {
        if (texto == null) {
            texto = "";
        }
        String limpo = texto.replaceAll("[^0-9]", "");
        int espaco = maximo - (fb.getDocument().getLength() - length);   // quanto ainda cabe
        if (limpo.length() > espaco) {
            limpo = limpo.substring(0, Math.max(espaco, 0));
        }
        if (!limpo.equals(texto)) {
            Toolkit.getDefaultToolkit().beep();   // avisa que alguma tecla foi ignorada
        }
        super.replace(fb, offset, length, limpo, attrs);
    }
}
