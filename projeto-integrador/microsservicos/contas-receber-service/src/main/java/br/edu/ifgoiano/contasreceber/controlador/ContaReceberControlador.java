package br.edu.ifgoiano.contasreceber.controlador;

import br.edu.ifgoiano.contasreceber.dto.ContaReceberDto;
import br.edu.ifgoiano.contasreceber.dto.TotaisDto;
import br.edu.ifgoiano.contasreceber.modelo.Situacao;
import br.edu.ifgoiano.contasreceber.servico.ContaReceberServico;
import br.edu.ifgoiano.contasreceber.servico.ContaReceberServico.Resultado;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.LocalDate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Endpoints de conta a receber: os mesmos caminhos do monolito, para que quem
 * usava a API antiga so precise trocar o endereco do servidor.
 *
 * Duas novidades: o cabecalho opcional Idempotency-Key, que torna seguro
 * repetir a criacao e o recebimento, e o endpoint /totais, consumido pelo
 * servico de relatorios.
 */
@RestController
@RequestMapping("/api/contas-receber")
public class ContaReceberControlador {

    static final String CABECALHO_CHAVE = "Idempotency-Key";
    static final String CABECALHO_REPETIDA = "Idempotency-Replayed";

    private final ContaReceberServico servico;

    public ContaReceberControlador(ContaReceberServico servico) {
        this.servico = servico;
    }

    /**
     * 201 na primeira vez. Se a mesma chave chegar de novo, 200 com a mesma conta
     * e o cabecalho Idempotency-Replayed, indicando que nada novo foi criado.
     */
    @PostMapping
    public ResponseEntity<ContaReceberDto.Resposta> criar(
            @RequestHeader(name = CABECALHO_CHAVE, required = false) String chave,
            @RequestBody @Valid ContaReceberDto.Requisicao requisicao) {
        Resultado resultado = servico.criar(requisicao, chave);
        if (resultado.repetida()) {
            return ResponseEntity.ok().header(CABECALHO_REPETIDA, "true").body(resultado.conta());
        }
        return ResponseEntity.created(URI.create("/api/contas-receber/" + resultado.conta().id()))
                .body(resultado.conta());
    }

    @GetMapping
    public ResponseEntity<Page<ContaReceberDto.Resposta>> buscar(
            @RequestParam(required = false) Situacao situacao,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(required = false) Long clienteId,
            @RequestParam(required = false) Long categoriaId,
            @PageableDefault(size = 20, sort = "dataVencimento", direction = Sort.Direction.ASC) Pageable paginacao) {
        return ResponseEntity.ok(servico.buscar(situacao, de, ate, clienteId, categoriaId, paginacao));
    }

    /** Totais por situacao no periodo de vencimento. Consumido pelo relatorio-service. */
    @GetMapping("/totais")
    public ResponseEntity<TotaisDto> totais(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return ResponseEntity.ok(servico.totais(de, ate));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ContaReceberDto.Resposta> buscarPorId(@PathVariable Long id) {
        return ResponseEntity.ok(servico.buscarPorId(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ContaReceberDto.Resposta> atualizar(@PathVariable Long id,
                                                            @RequestBody @Valid ContaReceberDto.Requisicao requisicao) {
        return ResponseEntity.ok(servico.atualizar(id, requisicao));
    }

    @PostMapping("/{id}/receber")
    public ResponseEntity<ContaReceberDto.Resposta> receber(
            @PathVariable Long id,
            @RequestHeader(name = CABECALHO_CHAVE, required = false) String chave,
            @RequestBody @Valid ContaReceberDto.Recebimento recebimento) {
        Resultado resultado = servico.receber(id, recebimento, chave);
        ResponseEntity.BodyBuilder resposta = ResponseEntity.ok();
        if (resultado.repetida()) {
            resposta.header(CABECALHO_REPETIDA, "true");
        }
        return resposta.body(resultado.conta());
    }

    @PostMapping("/{id}/cancelar")
    public ResponseEntity<ContaReceberDto.Resposta> cancelar(@PathVariable Long id) {
        return ResponseEntity.ok(servico.cancelar(id));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        servico.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
