package br.edu.ifgoiano.contasreceber.dto;

/**
 * Representacao enxuta de uma referencia dentro da resposta de uma conta:
 * so id e nome, como no monolito.
 */
public record ResumoDto(Long id, String nome) {

    /** A forma de pagamento so existe depois da quitacao; antes disso, sai nula e some do JSON. */
    public static ResumoDto de(Long id, String nome) {
        return id == null ? null : new ResumoDto(id, nome);
    }
}
