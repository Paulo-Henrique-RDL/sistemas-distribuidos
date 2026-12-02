package br.edu.ifgoiano.contaspagar.modelo;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

/**
 * Conta a pagar: uma obrigacao com um fornecedor.
 *
 * A grande diferenca para o monolito esta nas referencias. La, fornecedor,
 * categoria e forma de pagamento eram objetos ligados por chave estrangeira.
 * Aqui eles pertencem ao servico de cadastros, em outro banco, e o que fica
 * gravado e o id de cada um mais uma copia do nome no momento do lancamento.
 *
 * A copia do nome tem dois motivos. O primeiro: consultar uma conta nao
 * depende do servico de cadastros estar no ar. O segundo: a conta registra
 * com quem a obrigacao foi assumida, e esse registro nao deve mudar se o
 * cadastro for renomeado depois, assim como uma nota fiscal antiga nao muda.
 */
@Entity
@Table(name = "conta_pagar")
public class ContaPagar {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String descricao;

    @Column(name = "numero_documento", length = 40)
    private String numeroDocumento;

    // Apenas o id: nao ha chave estrangeira possivel para uma tabela de outro banco.
    @Column(name = "fornecedor_id", nullable = false)
    private Long fornecedorId;

    @Column(name = "fornecedor_nome", nullable = false, length = 120)
    private String fornecedorNome;

    @Column(name = "categoria_id", nullable = false)
    private Long categoriaId;

    @Column(name = "categoria_nome", nullable = false, length = 80)
    private String categoriaNome;

    // BigDecimal e nao double: dinheiro exige precisao exata.
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    @Column(name = "data_emissao", nullable = false)
    private LocalDate dataEmissao;

    @Column(name = "data_vencimento", nullable = false)
    private LocalDate dataVencimento;

    @Column(name = "data_pagamento")
    private LocalDate dataPagamento;

    @Column(name = "valor_pago", precision = 15, scale = 2)
    private BigDecimal valorPago;

    @Column(name = "forma_pagamento_id")
    private Long formaPagamentoId;

    @Column(name = "forma_pagamento_nome", length = 60)
    private String formaPagamentoNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Situacao situacao = Situacao.ABERTA;

    @Column(length = 500)
    private String observacao;

    @CreationTimestamp
    @Column(name = "data_cadastro", nullable = false, updatable = false)
    private LocalDateTime dataCadastro;

    @UpdateTimestamp
    @Column(name = "data_atualizacao")
    private LocalDateTime dataAtualizacao;

    public ContaPagar() {
    }

    /**
     * Situacao mostrada ao usuario. VENCIDA nao fica gravada: e calculada aqui,
     * comparando o vencimento com a data de hoje, igual ao monolito.
     */
    public Situacao getSituacaoAtual() {
        if (situacao == Situacao.ABERTA && dataVencimento != null && dataVencimento.isBefore(LocalDate.now())) {
            return Situacao.VENCIDA;
        }
        return situacao;
    }

    public boolean estaQuitada() {
        return situacao == Situacao.PAGA;
    }

    public boolean estaCancelada() {
        return situacao == Situacao.CANCELADA;
    }

    /** Registra a quitacao. As regras sao validadas no servico antes da chamada. */
    public void registrarPagamento(LocalDate data, BigDecimal valor, Long formaId, String formaNome) {
        this.dataPagamento = data;
        this.valorPago = valor;
        this.formaPagamentoId = formaId;
        this.formaPagamentoNome = formaNome;
        this.situacao = Situacao.PAGA;
    }

    public void cancelar() {
        this.situacao = Situacao.CANCELADA;
    }

    public void definirFornecedor(Long id, String nome) {
        this.fornecedorId = id;
        this.fornecedorNome = nome;
    }

    public void definirCategoria(Long id, String nome) {
        this.categoriaId = id;
        this.categoriaNome = nome;
    }

    public Long getId() {
        return id;
    }

    public String getDescricao() {
        return descricao;
    }

    public void setDescricao(String descricao) {
        this.descricao = descricao;
    }

    public String getNumeroDocumento() {
        return numeroDocumento;
    }

    public void setNumeroDocumento(String numeroDocumento) {
        this.numeroDocumento = numeroDocumento;
    }

    public Long getFornecedorId() {
        return fornecedorId;
    }

    public String getFornecedorNome() {
        return fornecedorNome;
    }

    public Long getCategoriaId() {
        return categoriaId;
    }

    public String getCategoriaNome() {
        return categoriaNome;
    }

    public BigDecimal getValor() {
        return valor;
    }

    public void setValor(BigDecimal valor) {
        this.valor = valor;
    }

    public LocalDate getDataEmissao() {
        return dataEmissao;
    }

    public void setDataEmissao(LocalDate dataEmissao) {
        this.dataEmissao = dataEmissao;
    }

    public LocalDate getDataVencimento() {
        return dataVencimento;
    }

    public void setDataVencimento(LocalDate dataVencimento) {
        this.dataVencimento = dataVencimento;
    }

    public LocalDate getDataPagamento() {
        return dataPagamento;
    }

    public BigDecimal getValorPago() {
        return valorPago;
    }

    public Long getFormaPagamentoId() {
        return formaPagamentoId;
    }

    public String getFormaPagamentoNome() {
        return formaPagamentoNome;
    }

    public Situacao getSituacao() {
        return situacao;
    }

    public void setSituacao(Situacao situacao) {
        this.situacao = situacao;
    }

    public String getObservacao() {
        return observacao;
    }

    public void setObservacao(String observacao) {
        this.observacao = observacao;
    }

    public LocalDateTime getDataCadastro() {
        return dataCadastro;
    }

    public LocalDateTime getDataAtualizacao() {
        return dataAtualizacao;
    }
}
