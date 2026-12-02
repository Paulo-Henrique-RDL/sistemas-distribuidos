package br.edu.ifgoiano.contasreceber.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.springframework.data.domain.Persistable;

/**
 * Registro de uma requisicao ja executada, identificada pela chave que o
 * cliente mandou no cabecalho Idempotency-Key.
 *
 * O problema que isto resolve so existe em rede: o cliente manda "criar conta",
 * a conta e criada, mas a resposta se perde no caminho. Sem saber se deu certo,
 * o cliente repete. Sem esta tabela, a repeticao criaria uma segunda conta igual.
 * Com ela, a segunda chamada encontra a chave, nao executa nada de novo e
 * devolve a conta que a primeira criou.
 *
 * A chave e a chave primaria da tabela: se duas repeticoes chegarem ao mesmo
 * tempo, o banco aceita so uma, e a outra e desfeita inteira.
 *
 * Implementa Persistable porque a chave vem preenchida de fora. Sem isso, o
 * Spring Data trataria o registro como ja existente e faria um merge, que
 * atualizaria a linha de outra requisicao em vez de falhar na duplicata.
 */
@Entity
@Table(name = "requisicao_processada")
public class RequisicaoProcessada implements Persistable<String> {

    public enum Operacao {
        CRIAR,
        RECEBER
    }

    @Id
    @Column(length = 100)
    private String chave;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Operacao operacao;

    @Column(name = "conta_id", nullable = false)
    private Long contaId;

    @CreationTimestamp
    @Column(name = "data_registro", nullable = false, updatable = false)
    private LocalDateTime dataRegistro;

    @Transient
    private boolean novo = true;

    protected RequisicaoProcessada() {
    }

    public RequisicaoProcessada(String chave, Operacao operacao, Long contaId) {
        this.chave = chave;
        this.operacao = operacao;
        this.contaId = contaId;
    }

    @Override
    public String getId() {
        return chave;
    }

    @Override
    public boolean isNew() {
        return novo;
    }

    @PostLoad
    @PostPersist
    void marcarComoGravado() {
        this.novo = false;
    }

    public Operacao getOperacao() {
        return operacao;
    }

    public Long getContaId() {
        return contaId;
    }
}
