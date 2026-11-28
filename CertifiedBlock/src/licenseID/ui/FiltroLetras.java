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
import javax.swing.text.JTextComponent;

/**
 *
 * @author yohan
 */

/**
 * Só deixa escrever letras (incluindo acentuadas: á, ç, ñ...) e espaços.
 * Se se colar texto com outros caracteres, esses caracteres são retirados.
 *
 * Uso: FiltroLetras.aplicar(txtNome);
 */
public class FiltroLetras extends DocumentFilter{
    // \p{L} = qualquer letra Unicode. Para aceitar também hífen e apóstrofo
    // (Ana-Rita, D'Almeida), trocar por "[^\\p{L} '\\-]"
    private static final String PROIBIDOS = "[^\\p{L} ]";

    public static void aplicar(JTextComponent campo) {
        ((AbstractDocument) campo.getDocument()).setDocumentFilter(new FiltroLetras());
    }

    @Override
    public void insertString(FilterBypass fb, int offset, String texto, AttributeSet attr)
            throws BadLocationException {
        super.insertString(fb, offset, limpar(texto), attr);
    }

    @Override
    public void replace(FilterBypass fb, int offset, int length, String texto, AttributeSet attrs)
            throws BadLocationException {
        super.replace(fb, offset, length, limpar(texto), attrs);
    }

    private static String limpar(String texto) {
        if (texto == null) {
            return null;
        }
        String limpo = texto.replaceAll(PROIBIDOS, "");
        if (!limpo.equals(texto)) {
            Toolkit.getDefaultToolkit().beep();   // avisa que alguma tecla foi ignorada
        }
        return limpo;
    }
}
