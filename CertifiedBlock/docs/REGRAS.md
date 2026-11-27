# REGRAS: Certificação de Licenças Profissionais (Blockchain ID)

Documento de regras do serviço. Serve de base ao `LicenseServices` e ao relatório.
Tudo o que está marcado **(proposta)** ainda precisa de confirmação do grupo.

## 1. Quem pode emitir licenças (acreditação)

**Decisão: opção A.** A acreditação dos emissores fica escrita na própria blockchain.

- A única chave em que se confia à partida é a do **MASTER** (âncora de confiança).
- O MASTER assina um registo `ACREDITACAO` por cada emissor aceite.
- Uma licença só é válida se tiver sido assinada por uma chave com `ACREDITACAO` válida na cadeia.
- A chave que vem dentro da credencial **nunca** é confiada por si só: só serve para procurar o emissor na lista de acreditados.
- O registo de acreditação inclui a lista de tipos de licença que a entidade pode emitir, assinada pelo MASTER.
- Cada tipo de licença pertence a uma só entidade: o serviço recusa acreditar um tipo que já pertença a outra.
- O emitir e o renovar recusam tipos para os quais o emissor não está acreditado; na verificação, uma credencial de um tipo não acreditado dá EMISSOR_NAO_ACREDITADO.
**Porquê:** permite acreditar emissores novos ao vivo, sem recomeçar a cadeia nem alterar o bloco génese; fica tudo auditável. A opção B (lista no génese) obrigava a recomeçar a cadeia sempre que a lista mudasse; a opção C (lista em ficheiro ou código) podia ser alterada sem deixar rasto.

**Consequências no código:**
- Novo valor `ACREDITACAO` em `RecordType`.
- O registo de acreditação precisa de transportar a chave pública do emissor acreditado (a definir: campo extra ou classe própria).
- Na demo criamos 2 ou 3 emissores de exemplo ao arrancar.

## 2. Estado de uma licença

O estado calcula-se a partir de **todos** os registos com o mesmo `idLicenca`. Nada se edita nem se apaga: só se acrescentam registos. O histórico mantém-se sempre.

Regras:
1. **Ordem dos registos:** conta a posição na cadeia, não o `timestamp` (o timestamp é escrito pelo emissor, a posição na cadeia não pode ser forjada).
2. **Quem pode mexer numa licença:** só o emissor que fez a `EMISSAO`. Registos de renovação ou revogação assinados por outra chave são ignorados.
3. **Renovação:** a credencial nova substitui a anterior. Só a credencial cujo hash coincide com o do último registo (emissão ou renovação) é aceite.
4. **Revogação é definitiva:** depois de um registo `REVOGACAO` válido, a licença fica revogada para sempre. Registos posteriores (por exemplo uma renovação) são ignorados. Para repor, o emissor faz uma **emissão nova**, com outro `idLicenca`.
5. **Emissão duplicada:** se houver mais de um registo `EMISSAO` com o mesmo `idLicenca`, conta só o **primeiro**; os seguintes são ignorados. O serviço também recusa acrescentar uma emissão cujo id já exista. Isto evita que alguém, com outra chave acreditada, se apodere de uma licença existente.
6. **Caducidade:** a data de validade está dentro da credencial (não no registo da cadeia). Por isso a verificação precisa sempre da credencial, não basta o `idLicenca`.
7. **Renovação ou revogação sem emissão:** um registo `RENOVACAO` ou `REVOGACAO` para um `idLicenca` que não tem `EMISSAO` é ignorado, e o serviço recusa escrevê-lo.

Que tipos de registo podem usar um `idLicenca` já existente:

| Tipo | Id já existente? |
|---|---|
| `EMISSAO` | Não (cria uma licença nova, o id tem de ser novo) |
| `RENOVACAO` | Sim, e tem de existir (só se renova o que existe) |
| `REVOGACAO` | Sim, e tem de existir (só se revoga o que existe) |

Resumo dos cenários:

| Registos (por ordem) | Estado |
|---|---|
| EMISSAO | VALIDA |
| EMISSAO, RENOVACAO | VALIDA (credencial antiga: SUBSTITUIDA) |
| EMISSAO, REVOGACAO | REVOGADA |
| EMISSAO, REVOGACAO, RENOVACAO | REVOGADA (a renovação é ignorada) |
| só REVOGACAO | DESCONHECIDA |
| só RENOVACAO | DESCONHECIDA |
| EMISSAO, validade passada | CADUCADA |
| EMISSAO assinada por chave não acreditada | EMISSOR_NAO_ACREDITADO |

## 3. Estados (`LicenseStatus`)

| Estado | Quando se usa |
|---|---|
| `VALIDA` | Emissor acreditado, assinatura certa, hash igual ao do último registo, sem revogação, dentro do prazo |
| `REVOGADA` | Existe um registo de revogação válido do emissor original |
| `CADUCADA` | A data de validade da credencial já passou |
| `SUBSTITUIDA` | O hash da credencial não é o do último registo (existe uma versão mais recente) |
| `EMISSOR_NAO_ACREDITADO` | A chave que assinou não está acreditada pelo MASTER |
| `ADULTERADA` | A assinatura da credencial não bate certo (dados alterados) |
| `DESCONHECIDA` | O `idLicenca` não existe na cadeia |

## 4. Ordem das verificações

A primeira que falha decide o resultado. A ordem importa.

| # | Verificação | Se falhar |
|---|---|---|
| 1 | A cadeia está íntegra? | ver ponto 5 |
| 2 | O emissor está acreditado? | `EMISSOR_NAO_ACREDITADO` |
| 3 | A assinatura bate certo com a chave desse emissor? | `ADULTERADA` |
| 4 | O `idLicenca` existe na cadeia? | `DESCONHECIDA` |
| 5 | Existe revogação (do emissor original)? | `REVOGADA` |
| 6 | O hash é o do último registo? | `SUBSTITUIDA` |
| 7 | Já caducou? | `CADUCADA` |
| | Passou tudo | `VALIDA` |

**Razões da ordem:**
- 1 primeiro: com a cadeia adulterada nenhuma resposta é fiável.
- 2 e 3 antes de olhar para o conteúdo: só se confia nos dados depois de saber quem assinou e que ninguém os alterou.
- 4 depois da assinatura: se alguém mudar o `idLicenca` no ficheiro, o resultado é `ADULTERADA` (a causa real) e não `DESCONHECIDA`.
- 5 antes de 6 e 7: a revogação é definitiva e a informação mais importante.
- 6 antes de 7: uma credencial antiga e caducada deve remeter para a versão nova.
- 7 no fim: a caducidade só interessa se o resto estiver bem.

Mensagens para o utilizador (a refinar na interface): mostrar sempre o **motivo** (por exemplo "Revogada pelo emissor X em 12/11"), nunca só "inválida".

## 4.1 Verificações antes de escrever na cadeia

As verificações da secção 4 são para quem **verifica** uma credencial. Antes de **escrever** um registo, o serviço faz estas:

| Operação | Verificações |
|---|---|
| **Emitir** | cadeia íntegra; emissor acreditado; `idLicenca` **não** existe |
| **Renovar** | cadeia íntegra; emissor acreditado; `idLicenca` existe; **mesmo emissor** da emissão (comparar as `pkEmissor`); licença **não** revogada |
| **Revogar** | cadeia íntegra; `idLicenca` existe; **mesmo emissor** da emissão; licença **não** revogada |

Decisões:
- **Revogar não exige emissor acreditado:** um emissor que perdeu a acreditação pode sempre cancelar o que emitiu (é uma ação protetora). O "mesmo emissor" impede abusos.
- **Renovar uma licença caducada é permitido:** é o caso típico de renovação. A verificação de caducidade não se aplica; o titular recebe uma credencial nova e a antiga passa a `SUBSTITUIDA`.
- Na emissão e na renovação não se confirma a assinatura da credencial: acabou de ser assinada pelo próprio emissor.
- Na revogação não há credencial: o método recebe só o `idLicenca`.

## 5. Cadeia inválida (decisão pendente)

"Cadeia inválida" significa que algum bloco foi alterado: o hash recalculado não coincide, falha a prova de trabalho, ou o `previousHash` não bate com o bloco anterior. Nesse caso nenhum resultado é fiável.

**(proposta)** O `LicenseServices` **lança uma exceção** (a cadeia corrompida é uma falha do sistema e não um estado de uma licença); a interface mostra uma mensagem de erro própria.
Alternativa: acrescentar um estado `CADEIA_INVALIDA` ao enum.

## 6. Pressupostos

- Cada tipo de licença tem uma só entidade emissora.
- O `idLicenca` é um UUID aleatório (colisões praticamente impossíveis, os duplicados só surgem por erro ou má-fé).
- A chave do MASTER é a âncora de confiança e é conhecida pelo verificador.
- Dados pessoais só existem na credencial (off-chain); na cadeia ficam só ids, hashes, chaves públicas e assinaturas.

## 7. Em aberto

- Retirar a acreditação a um emissor: o que acontece às licenças que ele já emitiu?
- Formato exato do registo `ACREDITACAO`.
- Formato compacto da credencial (para caber num QR code).
- Decisão final sobre a cadeia inválida (ponto 5).
