/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

package com.gabicake.api.controller;

/**
 *
 * @author Sanara Carvalho
 */

import com.gabicake.api.dto.PedidoAtualizacaoResponseDTO;
import com.gabicake.api.dto.PedidoConsultaResponseDTO;
import com.gabicake.api.dto.VerificacaoEntregaDTO;
import com.gabicake.api.model.Pedido;
import com.gabicake.api.service.PedidoService;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.security.AuthInterceptor;
import com.gabicake.api.security.UsuarioAutenticado;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

import org.springframework.web.bind.annotation.*;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.List;


@RestController

public class PedidoController {

    private final PedidoService service;

    public PedidoController(PedidoService service) {
        this.service = service;
    }

    @Operation(summary = "Consultar pedidos por status e período de entrega ou retirada",
            description = "Os filtros são opcionais e cumulativos. Os dois dias estão incluídos. "
                    + "Ordenação por dataPrevista e id.")
    @GetMapping("/pedidos/consulta")
    public List<PedidoConsultaResponseDTO> buscar(
            @Parameter(example = "PENDENTE") @RequestParam(required = false) String status,
            @Parameter(example = "2027-08-01") @RequestParam(required = false) String inicio,
            @Parameter(example = "2027-08-31") @RequestParam(required = false) String fim) {
        return service.consultarPedidosResumidos(status, inicio, fim);
    }

    // GET /pedidos/{id}
    @GetMapping("/pedidos/{id}")
    public Pedido buscarUm(@PathVariable Long id) {
        return service.buscarUm(id);
    }

    @Operation(summary = "Cadastrar pedido pendente",
            description = "Informe idCliente, nomeGerente, dataPrevista, formaEntrega e itens. "
                    + "ENTREGA exige os quatro campos de endereço. Valida a antecedência e a área da loja.")
    @PostMapping("/pedidos/cadastro")
    @ResponseStatus(HttpStatus.CREATED)
    public Pedido registrar(@RequestBody Pedido pedido) {
        return service.registrar(pedido);
    }

    @Operation(summary = "Atualizar os campos informados do pedido",
            description = "itens substitui a lista inteira. RETIRADA remove o endereço. "
                    + "Só o gerente cancela pedidos pendentes. A confirmação exige responsável e prazo válido.")
    @PatchMapping("/pedidos/{id}")
    public PedidoAtualizacaoResponseDTO atualizar(@PathVariable Long id, @RequestBody Pedido alteracoes,
                                                  HttpServletRequest request) {
        // Matriz R005: cancelar pedido é exclusivo do gerente (funcionário pode alterar e marcar atendido).
        Object quem = request.getAttribute(AuthInterceptor.ATRIBUTO_USUARIO);
        boolean cancelando = "CANCELADO".equalsIgnoreCase(alteracoes.getStatusPedido());
        if (cancelando && quem instanceof UsuarioAutenticado u && !u.ehGerente()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Somente o gerente pode cancelar um pedido.");
        }
        // O gerente_id do pedido é preenchido a partir do gerente ligado ao usuário logado (ver PedidoService).
        Integer gerenteId = quem instanceof UsuarioAutenticado u && u.ehGerente() ? u.gerenteId() : null;
        Pedido atualizado = service.atualizar(id, alteracoes, gerenteId);
        return new PedidoAtualizacaoResponseDTO(
                atualizado.getId(),
                atualizado.getStatusPedido(),
                atualizado.getAtualizadoEm()
        );
    }

    @Operation(summary = "Consultar a agenda do dia (AAAA-MM-DD) com horários e sem pedidos encerrados")
    @GetMapping("/agenda")  
    public PedidoService.Agenda consultarAgenda(@RequestParam("data") String data) {
        return service.consultarAgenda(data);
    }

    @Operation(summary = "Listar pedidos ativos até o limite de dias informado (0 a 365)")
    @GetMapping("/lembretes/pedidos-proximos")
    public List<PedidoService.Lembrete> pedidosProximos(@RequestParam("dias") int dias) {
        return service.listarPedidosProximos(dias);
    }

    @Operation(summary = "Verificar a entrega por rua, numCasa, bairro e cep antes de salvar")
    @PostMapping("/verificar/entrega")
    public PedidoService.VerificacaoEntrega verificarEntrega(@RequestBody VerificacaoEntregaDTO endereco) {
        return service.verificarRaioEntrega(endereco);
    }
}
