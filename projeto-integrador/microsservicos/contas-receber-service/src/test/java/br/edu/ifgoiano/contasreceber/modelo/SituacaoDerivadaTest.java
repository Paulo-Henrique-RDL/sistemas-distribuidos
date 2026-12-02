package br.edu.ifgoiano.contasreceber.modelo;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Testes de unidade da situacao VENCIDA derivada, a mesma regra do monolito.
 * Nao sobem o Spring nem tocam no banco: a regra vive inteira na entidade.
 */
class SituacaoDerivadaTest {

    @Test
    @DisplayName("Conta aberta com vencimento no passado e devolvida como VENCIDA, mas gravada como ABERTA")
    void contaAbertaVencidaViraVencida() {
        ContaReceber conta = new ContaReceber();
        conta.setSituacao(Situacao.ABERTA);
        conta.setDataVencimento(LocalDate.now().minusDays(1));

        assertThat(conta.getSituacaoAtual()).isEqualTo(Situacao.VENCIDA);
        assertThat(conta.getSituacao()).isEqualTo(Situacao.ABERTA);
    }

    @Test
    @DisplayName("Conta que vence hoje ainda e ABERTA")
    void contaQueVenceHojeContinuaAberta() {
        ContaReceber conta = new ContaReceber();
        conta.setSituacao(Situacao.ABERTA);
        conta.setDataVencimento(LocalDate.now());

        assertThat(conta.getSituacaoAtual()).isEqualTo(Situacao.ABERTA);
    }

    @Test
    @DisplayName("Conta recebida com vencimento no passado permanece RECEBIDA")
    void contaRecebidaNaoViraVencida() {
        ContaReceber conta = new ContaReceber();
        conta.setSituacao(Situacao.RECEBIDA);
        conta.setDataVencimento(LocalDate.now().minusMonths(2));

        assertThat(conta.getSituacaoAtual()).isEqualTo(Situacao.RECEBIDA);
    }

    @Test
    @DisplayName("Conta cancelada com vencimento no passado permanece CANCELADA")
    void contaCanceladaNaoViraVencida() {
        ContaReceber conta = new ContaReceber();
        conta.setSituacao(Situacao.CANCELADA);
        conta.setDataVencimento(LocalDate.now().minusDays(30));

        assertThat(conta.getSituacaoAtual()).isEqualTo(Situacao.CANCELADA);
    }
}
