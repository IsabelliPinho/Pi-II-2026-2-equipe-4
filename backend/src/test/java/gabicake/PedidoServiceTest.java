package gabicake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;
import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.service.Geocodificador;
import com.gabicake.api.service.RegrasPedido;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import com.gabicake.api.dto.VerificacaoEntregaDTO;
import com.gabicake.api.entity.ClienteEntity;
import com.gabicake.api.entity.PedidoEntity;
import com.gabicake.api.entity.ProdutoEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.model.ItemPedido;
import com.gabicake.api.model.Pedido;
import com.gabicake.api.repository.ClienteRepository;
import com.gabicake.api.repository.PedidoRepository;
import com.gabicake.api.repository.ProdutoRepository;
import com.gabicake.api.service.PedidoService;

/**
 * Regras do PedidoService sem banco e sem Spring. O banco tem constraints (ck_pedido_gerente,
 * ck_pedido_cep...) que o H2 dos outros testes não reproduz; aqui garantimos que o serviço
 * barra o dado antes, devolvendo 400/409 em vez de deixar o PostgreSQL recusar (HTTP 500).
 */
class PedidoServiceTest {

    private PedidoRepository pedidos;
    private ClienteRepository clientes;
    private ProdutoRepository produtos;
    private PedidoService service;
    private final ConfiguracaoLojaRepository lojas = mock(ConfiguracaoLojaRepository.class);
    private final Geocodificador geo = mock(Geocodificador.class);
    private final RegrasPedido regras = new RegrasPedido(lojas, geo, Set.of(5));

    @BeforeEach
    void preparar() {
        pedidos = mock(PedidoRepository.class);
        clientes = mock(ClienteRepository.class);
        produtos = mock(ProdutoRepository.class);

        when(pedidos.saveAndFlush(any(PedidoEntity.class))).thenAnswer(invocacao -> {
            PedidoEntity entidade = invocacao.getArgument(0);
            if (entidade.getId() == null) {
                ReflectionTestUtils.setField(entidade, "id", 99);
            }
            return entidade;
        });

        service = new PedidoService(pedidos, clientes, produtos, regras);
    }

    // ---------- confirmação: ck_pedido_gerente ----------

    @Test
    void confirmarPreencheOGerenteResponsavelDoUsuarioLogado() {
        PedidoEntity pedido = pedidoExistente(1, "PENDENTE", "RETIRADA", "Gabriela");

        Pedido resposta = service.atualizar(1L, alteracao("confirmado"), 3);

        assertEquals("CONFIRMADO", resposta.getStatusPedido());
        assertEquals(3, pedido.getGerenteId());
    }

    @Test
    void confirmarSemGerenteVinculadoDa409EmVezDeErroDoBanco() {
        pedidoExistente(2, "PENDENTE", "RETIRADA", "Gabriela");

        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(2L, alteracao("CONFIRMADO"), null));
    }

    @Test
    void funcionarioPodeMarcarAtendidoPorqueOBancoAceitaONomeDoGerente() {
        pedidoExistente(3, "PENDENTE", "RETIRADA", "Gabriela");

        Pedido resposta = service.atualizar(3L, alteracao("ATENDIDO"), null);

        assertEquals("ATENDIDO", resposta.getStatusPedido());
    }

    @Test
    void atendidoSemNomeDeGerenteENemGerenteIdDa409() {
        pedidoExistente(4, "PENDENTE", "RETIRADA", null);

        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(4L, alteracao("ATENDIDO"), null));
    }

    @Test
    void pedidoJaConfirmadoPodeSerAtendidoSemNovoGerente() {
        PedidoEntity pedido = pedidoExistente(5, "CONFIRMADO", "RETIRADA", null);
        pedido.setGerenteId(7);

        Pedido resposta = service.atualizar(5L, alteracao("ATENDIDO"), null);

        assertEquals("ATENDIDO", resposta.getStatusPedido());
    }

    // ---------- transições ----------

    @Test
    void cancelarPedidoPendenteContinuaFuncionando() {
        pedidoExistente(6, "PENDENTE", "RETIRADA", null);

        assertEquals("CANCELADO", service.atualizar(6L, alteracao("CANCELADO"), null).getStatusPedido());
    }

    @Test
    void pedidoCanceladoNaoVoltaAPendente() {
        pedidoExistente(7, "CANCELADO", "RETIRADA", null);

        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(7L, alteracao("PENDENTE"), null));
    }

    @Test
    void pedidoAtendidoNaoVoltaAConfirmado() {
        PedidoEntity pedido = pedidoExistente(8, "ATENDIDO", "RETIRADA", "G");
        pedido.setGerenteId(1);

        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(8L, alteracao("CONFIRMADO"), 1));
    }

    @Test
    void naoEPossivelCancelarPedidoConfirmado() {
        PedidoEntity pedido = pedidoExistente(9, "CONFIRMADO", "RETIRADA", "G");
        pedido.setGerenteId(1);

        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(9L, alteracao("CANCELADO"), 1));
    }

    @Test
    void mensagemDeStatusInvalidoListaOsStatusAceitosDeVerdade() {
        pedidoExistente(10, "PENDENTE", "RETIRADA", "G");

        ApiException erro = assertThrows(ApiException.class,
                () -> service.atualizar(10L, alteracao("INEXISTENTE"), 1));

        assertEquals(HttpStatus.BAD_REQUEST, erro.getStatus());
        assertTrue(erro.getMessage().contains("CONFIRMADO"));
    }

    // ---------- forma de entrega, CEP e data ----------

    @Test
    void formaDeEntregaInvalidaNoPatchDa400() {
        pedidoExistente(11, "PENDENTE", "RETIRADA", "G");
        Pedido alteracao = new Pedido();
        alteracao.setFormaEntrega("VOADOR");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(11L, alteracao, null));
    }

    @Test
    void trocarParaEntregaSemEnderecoDa400() {
        pedidoExistente(12, "PENDENTE", "RETIRADA", "G");
        Pedido alteracao = new Pedido();
        alteracao.setFormaEntrega("entrega");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(12L, alteracao, null));
    }

    @Test
    void cepForaDoFormatoNoPatchDa400() {
        pedidoExistente(13, "PENDENTE", "ENTREGA", "G");
        Pedido alteracao = new Pedido();
        alteracao.setEntregaCep("123");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(13L, alteracao, null));
    }

    @Test
    void naoEPossivelApagarARuaDeUmPedidoParaEntrega() {
        pedidoExistente(14, "PENDENTE", "ENTREGA", "G");
        Pedido alteracao = new Pedido();
        alteracao.setEntregaRua("   ");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(14L, alteracao, null));
    }

    @Test
    void reenviarADataAtrasadaQueOPedidoJaTemContinuaFuncionando() {
        PedidoEntity pedido = pedidoExistente(15, "PENDENTE", "RETIRADA", "G");
        pedido.setDataPrevista(LocalDateTime.now().minusDays(5));
        Pedido alteracao = new Pedido();
        alteracao.setDataPrevista(pedido.getDataPrevista());
        var linha = new com.gabicake.api.entity.ItemPedidoEntity();
        linha.setValorItem(BigDecimal.TEN);
        pedido.setItens(List.of(linha));
        alteracao.setDesconto(new BigDecimal("5.00"));

        assertNotNull(service.atualizar(15L, alteracao, null));
        assertEquals(new BigDecimal("5.00"), pedido.getDesconto());
    }

    @Test
    void mudarADataParaOPassadoDa400() {
        pedidoExistente(16, "PENDENTE", "RETIRADA", "G");
        Pedido alteracao = new Pedido();
        alteracao.setDataPrevista(LocalDateTime.now().minusDays(1));

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(16L, alteracao, null));
    }

    // ---------- ids que não cabem em int ----------

    @Test
    void idGiganteNaoViraOPedidoUm() {
        assertStatus(HttpStatus.NOT_FOUND, () -> service.buscarUm(4294967297L));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.atualizar(4294967297L, alteracao("CANCELADO"), null));
        verify(pedidos, never()).buscarParaAtualizar(anyInt());
    }

    @Test
    void idZeroOuNegativoDa404() {
        assertStatus(HttpStatus.NOT_FOUND, () -> service.buscarUm(0L));
        assertStatus(HttpStatus.NOT_FOUND, () -> service.buscarUm(-3L));
    }

    // ---------- cadastro de pedido ----------

    @Test
    void cadastroNormalizaOsDadosEUsaADataDoServidor() {
        Pedido novo = pedidoNovo();
        novo.setDataPedido(LocalDate.of(2001, 1, 1));

        service.registrar(novo);

        org.mockito.ArgumentCaptor<PedidoEntity> capturado = org.mockito.ArgumentCaptor.forClass(PedidoEntity.class);
        verify(pedidos).saveAndFlush(capturado.capture());
        PedidoEntity salvo = capturado.getValue();

        assertEquals("Gabriela", salvo.getNomeGerente());
        assertEquals("RETIRADA", salvo.getFormaEntrega());
        assertEquals(LocalDate.now(), salvo.getDataPedido());
        assertEquals("PENDENTE", salvo.getStatusPedido());
    }

    @Test
    void cadastroParaEntregaComCampoEmBrancoDa400() {
        Pedido novo = pedidoNovo();
        novo.setFormaEntrega("ENTREGA");
        novo.setEntregaBairro("  ");
        novo.setEntregaRua("Rua A");
        novo.setEntregaNumCasa("10");
        novo.setEntregaCep("63540-000");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(novo));
    }

    @Test
    void cadastroComCepForaDoFormatoDa400() {
        Pedido novo = pedidoNovo();
        novo.setEntregaCep("63540000");

        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(novo));
    }

    @Test
    void cadastroComTextosMaioresQueAsColunasDa400() {
        Pedido gerenteLongo = pedidoNovo();
        gerenteLongo.setNomeGerente("x".repeat(121));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(gerenteLongo));

        Pedido temaLongo = pedidoNovo();
        temaLongo.getItens().get(0).setTema("t".repeat(81));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(temaLongo));
    }

    @Test
    void cadastroComPesoQueNaoCabeEmNumeric63Da400() {
        Pedido muitasCasas = pedidoNovo();
        muitasCasas.getItens().get(0).setPeso(new BigDecimal("1.2345"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(muitasCasas));

        Pedido muitoPesado = pedidoNovo();
        muitoPesado.getItens().get(0).setPeso(new BigDecimal("1000"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(muitoPesado));

        Pedido valido = pedidoNovo();
        when(produtos.findById(2).orElseThrow().getUnidade()).thenReturn("KG");
        valido.getItens().get(0).setPeso(new BigDecimal("1.250"));
        assertNotNull(service.registrar(valido));
    }

    @Test
    void cadastroComIdsGigantesDa404() {
        Pedido clienteGigante = pedidoNovo();
        clienteGigante.setIdCliente(4294967297L);
        assertStatus(HttpStatus.NOT_FOUND, () -> service.registrar(clienteGigante));

        Pedido produtoGigante = pedidoNovo();
        produtoGigante.getItens().get(0).setIdProduto(4294967297L);
        assertStatus(HttpStatus.NOT_FOUND, () -> service.registrar(produtoGigante));
    }

    @Test
    void cadastroSemCorpoDa400() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(null));
    }

    // ---------- agenda, lembretes e raio de entrega ----------

    @Test
    void agendaComDataForaDoFormatoDa400() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.consultarAgenda("32/13/2026"));
        assertNotNull(service.consultarAgenda("2026-12-12"));
    }

    @Test
    void lembretesAceitamSoDiasEntreZeroE365() {
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.listarPedidosProximos(-1));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.listarPedidosProximos(366));
        assertNotNull(service.listarPedidosProximos(0));
        assertNotNull(service.listarPedidosProximos(2));
    }

    private VerificacaoEntregaDTO endereco() {
        var dto = new VerificacaoEntregaDTO();
        dto.setBairro("Centro");
        dto.setRua("Rua A");
        dto.setCep("63700-615");
        dto.setNumCasa("1");
        return dto;
    }

    @Test
    void bairroFatimaIEAtendidoMesmoComEspacosECaixaDiferente() {
        VerificacaoEntregaDTO endereco = endereco();
        endereco.setBairro("  fátima i ");

        assertEquals(true, service.verificarRaioEntrega(endereco).disponivel());
    }

    @Test
    void bairroForaDoRaioENullNaoEstouram() {
        VerificacaoEntregaDTO longe = endereco();
        longe.setBairro("Bairro Distante");

        assertEquals(false, service.verificarRaioEntrega(longe).disponivel());
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.verificarRaioEntrega(new VerificacaoEntregaDTO()));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.verificarRaioEntrega(null));
    }

    @Test
    void etapasDoBancoAteEntregaEEncerramento() {
        PedidoEntity p = pedidoExistente(33, "PENDENTE", "ENTREGA", "G");
        for (String status : List.of("CONFIRMADO", "EM_PRODUCAO", "PRONTO", "ENTREGUE")) {
            assertEquals(status, service.atualizar(33L, alteracao(status), 1).getStatusPedido());
        }
        assertEquals(1, p.getGerenteId());
        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(33L, alteracao("PRONTO"), 1));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.consultarPedidosResumidos("INEXISTENTE"));
    }

    @Test
    void personalizacoesChegamNaRespostaSemTruncarRestricoes() {
        Pedido pedido = pedidoNovo();
        ItemPedido item = pedido.getItens().getFirst();
        item.setRestricoes("Sem leite");
        item.setAndar("2 andares");
        item.setCobertura("Ganache");
        item.setDecoracao("Flores");
        ItemPedido salvo = service.registrar(pedido).getItens().getFirst();
        assertEquals("Sem leite", salvo.getRestricoes());
        assertEquals("2 andares", salvo.getAndar());
        assertEquals("Ganache", salvo.getCobertura());
        assertEquals("Flores", salvo.getDecoracao());
        item.setRestricoes("x".repeat(1001));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(pedido));
    }

    @Test
    void protegeCadastroEEdicaoMesmoSemChamarAPrevia() {
        var p = pedidoNovo();
        p.setFormaEntrega("ENTREGA");
        p.setEntregaRua("Rua A");
        p.setEntregaNumCasa("1");
        p.setEntregaCep("63540-000");
        p.setEntregaBairro("Distante");
        assertStatus(HttpStatus.CONFLICT, () -> service.registrar(p));
        pedidoExistente(40, "PENDENTE", "ENTREGA", "Gerente");
        var mudanca = new Pedido();
        mudanca.setEntregaBairro("Distante");
        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(40L, mudanca));
        verify(pedidos, never()).saveAndFlush(any());
    }

    @Test
    void raioEmKmPrevaleceSobreBairroQuandoLojaTemCoordenadas() {
        var loja = new ConfiguracaoLojaEntity();
        loja.setLatitude(BigDecimal.ZERO);
        loja.setLongitude(BigDecimal.ZERO);
        loja.setRaioEntregaKm(BigDecimal.ONE);
        when(lojas.buscarConfiguracao()).thenReturn(Optional.of(loja));
        when(geo.localizar("Rua A", "1", "Centro", "63700-615"))
                .thenReturn(new Geocodificador.Ponto(0, 0.008), new Geocodificador.Ponto(0, 0.010));
        assertEquals(true, service.verificarRaioEntrega(endereco()).disponivel());
        assertEquals(false, service.verificarRaioEntrega(endereco()).disponivel());
    }

    @Test
    void validaAntecedenciaNoCadastroReagendamentoEConfirmacao() {
        var loja = new ConfiguracaoLojaEntity();
        loja.setAntecedenciaMinimaHoras(72);
        when(lojas.buscarConfiguracao()).thenReturn(Optional.of(loja));
        var p = pedidoNovo();
        assertNotNull(service.registrar(p));
        p.getItens().getFirst().setTema("Festa");
        assertStatus(HttpStatus.CONFLICT, () -> service.registrar(p));
        var existente = pedidoExistente(41, "PENDENTE", "RETIRADA", "Gerente");
        var item = new com.gabicake.api.entity.ItemPedidoEntity();
        item.setProduto(produtos.findById(2).orElseThrow());
        item.setTema("Festa");
        existente.setItens(List.of(item));
        LocalDateTime base = LocalDateTime.now();
        existente.setDataPrevista(base.plusHours(72));
        regras.validarPrazo(existente, base);
        assertStatus(HttpStatus.CONFLICT, () -> regras.validarPrazo(existente, base.plusSeconds(1)));
        var alteracao = new Pedido();
        alteracao.setDataPrevista(base.plusHours(1));
        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(41L, alteracao));
        existente.setDataPrevista(base.plusHours(1));
        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(41L, alteracao("CONFIRMADO"), 3));
    }

    @Test
    void produtoComPrazoMesmoSemPersonalizacao() {
        var loja = new ConfiguracaoLojaEntity();
        loja.setAntecedenciaMinimaHoras(120);
        when(lojas.buscarConfiguracao()).thenReturn(Optional.of(loja));
        var p = pedidoNovo();
        ProdutoEntity produto = mock(ProdutoEntity.class);
        when(produto.getId()).thenReturn(5);
        when(produto.getUnidade()).thenReturn("UN");
        when(produto.getPreco()).thenReturn(BigDecimal.TEN);
        when(produtos.findById(5)).thenReturn(Optional.of(produto));
        p.getItens().getFirst().setIdProduto(5L);
        assertStatus(HttpStatus.CONFLICT, () -> service.registrar(p));
    }

    @Test
    void patchVazioItemInvalidoEPeriodoInvalidoDao400() {
        pedidoExistente(42, "PENDENTE", "RETIRADA", "Gerente");
        var alteracao = new Pedido();
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(42L, alteracao));
        alteracao.setItens(List.of());
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(42L, alteracao));
        alteracao.setItens(java.util.Collections.singletonList(null));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.atualizar(42L, alteracao));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.consultarPedidosResumidos(null, "2026-02-29", null));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.consultarPedidosResumidos(null, "2027-01-01", "2026-12-31"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.consultarAgenda("+999999999-12-31"));
    }

    // ---------- apoio ----------

    private PedidoEntity pedidoExistente(int id, String status, String forma, String nomeGerente) {
        PedidoEntity pedido = new PedidoEntity();
        ReflectionTestUtils.setField(pedido, "id", id);
        pedido.setStatusPedido(status);
        pedido.setFormaEntrega(forma);
        pedido.setNomeGerente(nomeGerente);
        pedido.setDataPedido(LocalDate.now());
        pedido.setDataPrevista(LocalDateTime.now().plusDays(3));
        pedido.setDesconto(BigDecimal.ZERO);

        if ("ENTREGA".equals(forma)) {
            pedido.setEntregaRua("Rua A");
            pedido.setEntregaNumCasa("1");
            pedido.setEntregaBairro("Centro");
            pedido.setEntregaCep("63700-615");
        }

        when(pedidos.buscarParaAtualizar(id)).thenReturn(Optional.of(pedido));
        return pedido;
    }

    private Pedido pedidoNovo() {
        ClienteEntity cliente = mock(ClienteEntity.class);
        when(cliente.getId()).thenReturn(1);
        when(clientes.findById(1)).thenReturn(Optional.of(cliente));

        ProdutoEntity produto = mock(ProdutoEntity.class);
        when(produto.getId()).thenReturn(2);
        when(produto.getUnidade()).thenReturn("UN");
        when(produto.getPreco()).thenReturn(new BigDecimal("85.00"));
        when(produtos.findById(2)).thenReturn(Optional.of(produto));

        ItemPedido item = new ItemPedido();
        item.setIdProduto(2L);
        item.setQuantidade(1);

        Pedido pedido = new Pedido();
        pedido.setIdCliente(1L);
        pedido.setNomeGerente("  Gabriela ");
        pedido.setDataPrevista(LocalDateTime.now().plusDays(2));
        pedido.setFormaEntrega("retirada");
        pedido.setItens(List.of(item));
        return pedido;
    }

    @Test
    void protegeHistoricoMesmoSemAlteracaoDeStatus() {
        for (String status : List.of("ATENDIDO", "ENTREGUE", "CANCELADO")) {
            var encerrado = pedidoExistente(50, status, "RETIRADA", "G");
            var data = encerrado.getDataPrevista();
            var patch = new Pedido();
            patch.setDataPrevista(data.plusDays(1));
            patch.setDesconto(BigDecimal.ONE);
            assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(50L, patch));
            assertEquals(data, encerrado.getDataPrevista());
            assertEquals(BigDecimal.ZERO, encerrado.getDesconto());
        }
        verify(pedidos, never()).saveAndFlush(any());
    }

    @Test
    void centroDeOutraCidadeNaoPassaNaPreviaNemNaGravacao() {
        var destino = endereco();
        destino.setCep("01001-000");
        assertEquals(false, service.verificarRaioEntrega(destino).disponivel());
        var p = pedidoNovo();
        p.setFormaEntrega("ENTREGA");
        p.setEntregaRua("Rua A");
        p.setEntregaNumCasa("1");
        p.setEntregaBairro("Centro");
        p.setEntregaCep(destino.getCep());
        assertStatus(HttpStatus.CONFLICT, () -> service.registrar(p));
        pedidoExistente(51, "PENDENTE", "ENTREGA", "G");
        var patch = new Pedido();
        patch.setEntregaCep(destino.getCep());
        assertStatus(HttpStatus.CONFLICT, () -> service.atualizar(51L, patch));
        verify(pedidos, never()).saveAndFlush(any());
    }

    @Test
    void cobraPesoVezesQuantidadeERejeitaDescontoExcessivo() {
        var dto = pedidoNovo();
        var item = dto.getItens().getFirst();
        when(produtos.findById(2).orElseThrow().getUnidade()).thenReturn("KG");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(dto));
        item.setPeso(new BigDecimal("3"));
        item.setValorItem(BigDecimal.ONE);
        dto.setDesconto(new BigDecimal("10.50"));
        var salvo = service.registrar(dto);
        assertEquals(new BigDecimal("244.50"), salvo.getItens().getFirst().getValorItem().subtract(salvo.getDesconto()));
        item.setQuantidade(2);
        item.setPeso(new BigDecimal("1.251"));
        assertEquals(new BigDecimal("212.67"), service.registrar(dto).getItens().getFirst().getValorItem());
        dto.setDesconto(new BigDecimal("212.68"));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(dto));
    }

    @Test
    void cobraPorUnidadeOuCentoSemPeso() {
        var dto = pedidoNovo();
        var item = dto.getItens().getFirst();
        var produto = produtos.findById(2).orElseThrow();
        for (String unidade : List.of("UN", "CENTO")) {
            when(produto.getUnidade()).thenReturn(unidade);
            item.setQuantidade(3);
            item.setPeso(null);
            assertEquals(new BigDecimal("255.00"), service.registrar(dto).getItens().getFirst().getValorItem());
            item.setPeso(BigDecimal.TEN);
            assertStatus(HttpStatus.BAD_REQUEST, () -> service.registrar(dto));
        }
    }

    private static Pedido alteracao(String status) {
        Pedido alteracao = new Pedido();
        alteracao.setStatusPedido(status);
        return alteracao;
    }

    private static void assertStatus(HttpStatus esperado, Executable acao) {
        ApiException erro = assertThrows(ApiException.class, acao);
        assertEquals(esperado, erro.getStatus());
    }
}