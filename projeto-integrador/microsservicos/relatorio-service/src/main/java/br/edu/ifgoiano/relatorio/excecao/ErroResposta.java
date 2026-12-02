package br.edu.ifgoiano.relatorio.excecao;

import java.time.LocalDateTime;

/**
 * Corpo de erro no mesmo formato dos outros servicos, para quem consome a API
 * tratar falhas de todos do mesmo jeito. Sem o campo "campos": este servico
 * nao recebe corpo de requisicao, entao nao ha validacao campo a campo.
 */
public record ErroResposta(
        LocalDateTime momento,
        int status,
        String erro,
        String mensagem,
        String caminho) {

    public ErroResposta(int status, String erro, String mensagem, String caminho) {
        this(LocalDateTime.now(), status, erro, mensagem, caminho);
    }
}
