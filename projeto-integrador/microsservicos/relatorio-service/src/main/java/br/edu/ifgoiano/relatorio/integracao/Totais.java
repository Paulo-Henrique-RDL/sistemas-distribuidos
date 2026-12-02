package br.edu.ifgoiano.relatorio.integracao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Totais de um servico de contas, no formato que o endpoint /totais devolve.
 *
 * A situacao chega como texto, e nao como enum: cada servico de contas tem o
 * proprio conjunto de situacoes (PAGA de um lado, RECEBIDA do outro), e o
 * relatorio so repassa o que recebeu, sem precisar conhecer nenhum dos dois.
 */
public record Totais(
        LocalDate de,
        LocalDate ate,
        List<PorSituacao> porSituacao,
        BigDecimal totalEmAberto,
        BigDecimal totalVencido,
        BigDecimal totalQuitado) {

    public record PorSituacao(String situacao, long quantidade, BigDecimal valor) {
    }

    /** O que ainda vai entrar ou sair: aberto mais vencido. */
    public BigDecimal totalPendente() {
        return totalEmAberto.add(totalVencido);
    }
}
