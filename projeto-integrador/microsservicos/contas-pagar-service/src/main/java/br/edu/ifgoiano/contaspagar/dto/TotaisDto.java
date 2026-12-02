package br.edu.ifgoiano.contaspagar.dto;

import br.edu.ifgoiano.contaspagar.modelo.Situacao;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Totais das contas a pagar de um periodo de vencimento.
 *
 * E o que o servico de relatorios consome. A soma e feita aqui, perto dos
 * dados, e so o resultado viaja pela rede: mandar todas as contas para o
 * relatorio somar seria trafegar muito mais para chegar ao mesmo numero.
 *
 * totalQuitado soma o valor efetivamente pago, que pode diferir do valor da conta.
 */
public record TotaisDto(
        LocalDate de,
        LocalDate ate,
        List<PorSituacao> porSituacao,
        BigDecimal totalEmAberto,
        BigDecimal totalVencido,
        BigDecimal totalQuitado) {

    public record PorSituacao(Situacao situacao, long quantidade, BigDecimal valor) {
    }
}
