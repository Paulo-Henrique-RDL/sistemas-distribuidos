package br.edu.ifgoiano.cadastro.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Forma usada para quitar uma conta: dinheiro, PIX, boleto, cartao, transferencia.
 * A mesma tabela atende contas a pagar e a receber.
 */
@Entity
@Table(name = "forma_pagamento")
public class FormaPagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 60)
    private String nome;

    // Exclusao logica: o registro sai de uso, mas continua existindo. As contas
    // ficam em outros servicos e guardam este id; apagar a linha deixaria essas
    // contas apontando para algo que nao existe mais.
    @Column(nullable = false)
    private boolean ativo = true;

    public FormaPagamento() {
    }

    public FormaPagamento(String nome) {
        this.nome = nome;
    }

    public Long getId() {
        return id;
    }

    public String getNome() {
        return nome;
    }

    public void setNome(String nome) {
        this.nome = nome;
    }

    public boolean isAtivo() {
        return ativo;
    }

    public void inativar() {
        this.ativo = false;
    }
}
