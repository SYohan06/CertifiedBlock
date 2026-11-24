/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package licenseID.core;

/**
 * Resultado da verificação de uma credencial (ver docs/REGRAS.md, secção 3).
 * O estado diz O QUÊ; o motivo detalhado (quem, quando) vem no
 * LicenseVerifier.Resultado.
 */
public enum LicenseStatus {
    VALIDA("A licença é válida."),
    REVOGADA("A licença foi revogada pelo emissor."),
    CADUCADA("A data de validade da licença já passou."),
    SUBSTITUIDA("Existe uma versão mais recente desta licença (foi renovada)."),
    EMISSOR_NAO_ACREDITADO("A entidade que assinou não está acreditada pelo MASTER."),
    ADULTERADA("Os dados da credencial não correspondem ao que foi registado."),
    DESCONHECIDA("Esta licença não existe na blockchain.");

    private final String descricao;

    LicenseStatus(String descricao) {
        this.descricao = descricao;
    }

    public String getDescricao() {
        return descricao;
    }

    public boolean isValida() {
        return this == VALIDA;
    }
}
