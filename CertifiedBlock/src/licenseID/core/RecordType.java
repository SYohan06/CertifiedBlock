package licenseID.core;

/**
 * Tipos de registo que ficam ancorados na blockchain.
 * O estado atual de uma licença é decidido pelo registo VÁLIDO mais recente
 * com o mesmo idLicenca (não se "edita" nada, só se acrescentam registos).
 */
public enum RecordType {
    EMISSAO,    // nova licença
    RENOVACAO,  // mesma licença, nova validade (o titular recebe uma credencial nova)
    REVOGACAO   // a licença deixa de ser válida
}
