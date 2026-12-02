package br.edu.ifgoiano.contaspagar.modelo;

/**
 * Situacoes de uma conta a pagar.
 *
 * No monolito havia um enum so, com PAGA e RECEBIDA juntas, e o servico de
 * contas a pagar precisava recusar o filtro RECEBIDA com uma regra. Aqui cada
 * servico tem o proprio modelo: RECEBIDA simplesmente nao existe neste enum.
 *
 * VENCIDA nunca e gravada: a conta permanece ABERTA e a situacao e derivada
 * na leitura.
 */
public enum Situacao {
    ABERTA,
    PAGA,
    VENCIDA,
    CANCELADA
}
