/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package license.core;

/**
 *
 * @author yohan
 */
public enum LicenseStatus {
    VALIDA("A licença é válida"),
    REVOGADA("A licença foi revogada pelo emissor"),
    SUSPENSA("A licença está suspensa"),
    CADUCADA("A licença expirou"),
    EMISSOR_DESCONHECIDO("O emissor não está registado na rede"),
    ASSINATURA_INVALIDA("A assinatura da credencial não é válida"),
    HASH_NAO_ENCONTRADO("Esta credencial não existe na blockchain");

    private final String message;

    LicenseStatus(String message) {
        this.message = message;
    }

    public String getMessage() {
        return message;
    }

    public boolean isValid() {
        return this == VALIDA;
    }
}
