package br.edu.ifgoiano.relatorio.controlador;

import br.edu.ifgoiano.relatorio.dto.ResumoFinanceiroDto;
import br.edu.ifgoiano.relatorio.servico.RelatorioServico;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/relatorios")
public class RelatorioControlador {

    private final RelatorioServico servico;

    public RelatorioControlador(RelatorioServico servico) {
        this.servico = servico;
    }

    /** Resumo financeiro por periodo de vencimento. Sem datas, considera todas as contas. */
    @GetMapping("/resumo")
    public ResponseEntity<ResumoFinanceiroDto> resumo(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate) {
        return ResponseEntity.ok(servico.resumo(de, ate));
    }
}
