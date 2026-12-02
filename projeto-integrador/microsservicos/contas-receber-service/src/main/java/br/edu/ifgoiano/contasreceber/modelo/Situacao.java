package br.edu.ifgoiano.contasreceber.modelo;

/**
 * Situacoes de uma conta a receber.
 *
 * No monolito havia um enum so, com PAGA e RECEBIDA juntas, e o servico de
 * contas a receber precisava recusar o filtro PAGA com uma regra. Aqui cada
 * servico tem o proprio modelo: PAGA simplesmente nao existe neste enum.
 *
 * VENCIDA nunca e gravada: a conta permanece ABERTA e a situacao e derivada
 * na leitura.
 */
public enum Situacao {
    ABERTA,
    RECEBIDA,
    VENCIDA,
    CANCELADA
}
