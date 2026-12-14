package gabicake;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.Set;
import com.gabicake.api.model.Cliente;
import com.gabicake.api.model.Pedido;
import com.gabicake.api.model.ItemPedido;
import com.gabicake.api.service.PedidoService;
import com.gabicake.api.controller.ConfiguracaoLojaController;
import com.gabicake.api.controller.ConfiguracaoLojaController.Configuracao;
import com.gabicake.api.controller.FinanceiroController;
import com.gabicake.api.service.ClienteService;
import com.gabicake.api.exception.ApiException;
import static org.junit.jupiter.api.Assertions.assertThrows;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.gabicake.api.ApiApplication;
import com.gabicake.api.entity.ClienteEntity;
import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.entity.ItemPedidoEntity;
import com.gabicake.api.entity.PedidoEntity;
import com.gabicake.api.entity.ProdutoEntity;
import com.gabicake.api.entity.SessaoEntity;
import com.gabicake.api.entity.UsuarioEntity;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;
import com.gabicake.api.repository.ItemPedidoRepository;
import com.gabicake.api.repository.PedidoRepository;
import com.gabicake.api.repository.SessaoRepository;
import com.gabicake.api.repository.UsuarioRepository;

import jakarta.persistence.EntityManager;

@SpringBootTest(classes = ApiApplication.class, properties = {
    "spring.datasource.url=${PG_TEST_URL:jdbc:h2:mem:essenciais;MODE=PostgreSQL;DB_CLOSE_DELAY=-1}",
    "spring.datasource.driver-class-name=${PG_TEST_DRIVER:org.h2.Driver}",
    "spring.jpa.database-platform=${PG_TEST_DIALECT:org.hibernate.dialect.H2Dialect}",
    "spring.jpa.show-sql=false"
})
@Transactional
class PersistenciaEssencialTest {

    // Nunca recriar o esquema de um banco externo ao iniciar a suíte.
    @DynamicPropertySource
    static void esquemaDeTeste(DynamicPropertyRegistry registry) {
        String url = System.getProperty("PG_TEST_URL", System.getenv("PG_TEST_URL"));
        registry.add("spring.jpa.hibernate.ddl-auto",
                () -> url == null || url.startsWith("jdbc:h2:mem:") ? "create-drop" : "validate");
    }

    @Autowired
    EntityManager em;

    @Autowired
    ClienteService clientes;

    @Test
    void telefonesMantemOrdemNaBuscaPorAdicionalENoDetalhe() {
        Cliente c = new Cliente();
        c.setNome("Contato " + UUID.randomUUID());
        c.setRua("Rua A");
        c.setNumCasa("12");
        c.setBairro("Centro");
        c.setCep("63000-000");
        var lista = List.of("(88) 98888-0001", "(88) 3222-1234", "(88) 97777-0002");
        c.setTelefones(lista);
        Long id = clientes.cadastrar(c).getId();
        em.clear();
        assertEquals(lista, clientes.buscarPorId(id).getTelefones());
        em.clear();
        var encontrados = clientes.buscar("8832221234").stream()
                .filter(item -> id.equals(item.id())).toList();
        assertEquals(1, encontrados.size());
        assertEquals(lista, encontrados.getFirst().telefones());
        assertTrue(clientes.buscar("+55 (88) 3222.1234").stream().anyMatch(item -> id.equals(item.id())));
        clientes.deletar(id);
        em.clear();
        assertTrue(clientes.buscar("8832221234").stream().noneMatch(item -> id.equals(item.id())));
    }

    @Test
    void rejeitaTelefoneRepetidoOuInvalidoMesmoForaDaPrimeiraPosicao() {
        Cliente c = new Cliente();
        c.setNome("Contato");
        c.setRua("A");
        c.setNumCasa("1");
        c.setBairro("A");
        c.setCep("63540-000");
        for (String adicional : List.of("(88) 98888-0001", "invalido")) {
            c.setTelefones(List.of("(88) 98888-0001", adicional));
            assertEquals(400, assertThrows(ApiException.class,
                    () -> clientes.cadastrar(c)).getStatus().value());
        }
    }

    @Autowired
    PedidoRepository pedidos;

    @Autowired
    ItemPedidoRepository itens;

    @Autowired
    ConfiguracaoLojaRepository configuracoes;

    @Autowired
    SessaoRepository sessoes;

    @Autowired
    UsuarioRepository usuarios;

    private PedidoEntity pedido(LocalDateTime data, String status) {
        ClienteEntity cliente = new ClienteEntity();
        cliente.setNome("Cliente teste " + UUID.randomUUID());
        cliente.setTelefone("(88) 99999-1111");
        cliente.setRua("Rua A");
        cliente.setNumCasa("10");
        cliente.setBairro("Centro");
        cliente.setCep("63000-000");
        em.persist(cliente);

        PedidoEntity pedido = new PedidoEntity();
        pedido.setCliente(cliente);
        pedido.setNomeGerente("Gerente teste");
        pedido.setDataPrevista(data);
        pedido.setFormaEntrega("RETIRADA");
        pedido.setStatusPedido(status);
        pedido.setDesconto(new BigDecimal("5.50"));

        return pedido;
    }

    @Test
    void preservaHorarioDescontoMetadadosEItensAposRecarregar() {
        LocalDateTime data = LocalDateTime.of(2027, 3, 10, 15, 45);
        PedidoEntity pedido = pedido(data, "PENDENTE");

        em.createNativeQuery(
                "insert into produto(nome, preco, unidade) values ('Bolo teste', 80.00, 'KG')"
        ).executeUpdate();

        ProdutoEntity produto = em.createQuery(
                "select p from ProdutoEntity p where p.nome = 'Bolo teste'",
                ProdutoEntity.class
        ).getSingleResult();

        ItemPedidoEntity item = new ItemPedidoEntity();
        item.setProduto(produto);
        item.setQuantidade(2);
        item.setAndar("2 andares");
        item.setCobertura("Ganache");
        item.setDecoracao("Flores");
        item.setRestricoes("Sem leite");
        item.setPeso(new BigDecimal("2.125"));

        pedido.setItens(List.of(item));
        pedidos.saveAndFlush(pedido);

        Integer id = pedido.getId();
        em.clear();

        PedidoEntity salvo = pedidos.findById(id).orElseThrow();

        var primeiro = salvo.getItens().getFirst();
        assertEquals("2 andares", primeiro.getAndar());
        assertEquals("Ganache", primeiro.getCobertura());
        assertEquals("Flores", primeiro.getDecoracao());
        assertEquals("Sem leite", primeiro.getRestricoes());
        assertEquals(data, salvo.getDataPrevista());
        assertEquals("Gerente teste", salvo.getNomeGerente());
        assertEquals(new BigDecimal("5.50"), salvo.getDesconto());
        assertNotNull(salvo.getDataPedido());
        assertNotNull(salvo.getAtualizadoEm());

        assertEquals(
                new BigDecimal("2.125"),
                salvo.getItens().getFirst().getPeso()
        );

        assertEquals(
                id,
                itens.findByPedidoIdOrderById(id)
                        .getFirst()
                        .getPedido()
                        .getId()
        );

        salvo.setItens(List.of());
        pedidos.flush();
        em.clear();

        assertTrue(itens.findByPedidoIdOrderById(id).isEmpty());
    }

    @Test
    void agendaEPendentesExcluemFinalizadosEOrdenamPorHorario() {
        LocalDateTime inicio = LocalDateTime.of(2027, 3, 10, 0, 0);

        PedidoEntity depois = pedidos.save(
                pedido(inicio.plusHours(15), "PENDENTE")
        );

        PedidoEntity antes = pedidos.save(
                pedido(inicio.plusHours(8), "PENDENTE")
        );

        PedidoEntity cancelado = pedidos.save(pedido(inicio.plusHours(9), "CANCELADO"));

        PedidoEntity atendido = pedidos.save(
                pedido(inicio.plusHours(10), "ATENDIDO")
        );

        PedidoEntity amanha = pedidos.save(pedido(inicio.plusDays(1), "PENDENTE"));

        pedidos.flush();
        em.clear();

        // A base PostgreSQL pode conter pedidos do seed e de outros dias.
        var ids = Set.of(antes.getId(), depois.getId(), atendido.getId(), cancelado.getId(), amanha.getId());
        assertEquals(
                List.of(antes.getId(), depois.getId()),
                pedidos.buscarAtivosNoPeriodo(inicio, inicio.plusDays(1))
                        .stream()
                        .map(PedidoEntity::getId).filter(ids::contains)
                        .toList()
        );

        var esperados = List.of(antes.getId(), depois.getId(), amanha.getId());
        assertEquals(esperados, pedidos.buscarPendentes().stream()
                .map(PedidoEntity::getId).filter(ids::contains).toList());
        assertEquals(esperados, pedidos.buscarProximosDoPrazo(inicio, inicio.plusDays(1)).stream()
                .map(PedidoEntity::getId).filter(ids::contains).toList());

        assertNotNull(
                pedidos.findById(atendido.getId())
                        .orElseThrow()
                        .getDataEntrega()
        );
    }

    @Test
    void configuracaoUnicaPersisteCamposDaLoja() {
        ConfiguracaoLojaEntity config = new ConfiguracaoLojaEntity();
        config.setEnderecoLoja("Rua da loja, 100");
        config.setLatitude(new BigDecimal("-7.230000"));
        config.setLongitude(new BigDecimal("-39.410000"));
        config.setRaioEntregaKm(new BigDecimal("5.500"));
        config.setAntecedenciaMinimaHoras(48);
        config.setUrlPlanilhaFinanceira(
                "https://docs.google.com/spreadsheets/d/teste/edit"
        );

        configuracoes.saveAndFlush(config);
        em.clear();

        ConfiguracaoLojaEntity salvo =
                configuracoes.buscarConfiguracao().orElseThrow();

        assertEquals(
                new BigDecimal("5.500"),
                salvo.getRaioEntregaKm()
        );

        assertEquals(48, salvo.getAntecedenciaMinimaHoras());

        assertEquals(
                config.getUrlPlanilhaFinanceira(),
                salvo.getUrlPlanilhaFinanceira()
        );

        salvo.setRaioEntregaKm(new BigDecimal("6.000"));
        configuracoes.flush();
        em.clear();

        assertEquals(1, configuracoes.count());

        assertEquals(
                new BigDecimal("6.000"),
                configuracoes.buscarConfiguracao()
                        .orElseThrow()
                        .getRaioEntregaKm()
        );
    }

    @Test
    void sessoesFiltramExpiracaoRevogacaoInatividadeEUsuarioInativo() {
        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setLogin("teste");
        usuario.setNome("Teste");
        usuario.setSenhaHash(
                "$2a$10$8qCKy6OgZyFtylNBpbezyeoYlKXKfdEf3YZMQmATeeOz6x/r9c2ae"
        );
        usuario.setTentativasFalhas(3);

        LocalDateTime agora = LocalDateTime.of(2027, 3, 10, 12, 0);
        usuario.setBloqueadoAte(agora.plusMinutes(5));
        usuarios.saveAndFlush(usuario);

        SessaoEntity sessao = new SessaoEntity();
        sessao.setUsuario(usuario);
        sessao.setTokenHash("a".repeat(64));
        sessao.setCriadaEm(agora.minusHours(1));
        sessao.setUltimoAcessoEm(agora);
        sessao.setExpiraEm(agora.plusHours(1));

        sessoes.saveAndFlush(sessao);
        em.clear();

        assertEquals(
                3,
                usuarios.buscarParaAutenticacao("teste")
                        .orElseThrow()
                        .getTentativasFalhas()
        );

        assertEquals(
                agora.plusMinutes(5),
                usuarios.findById(usuario.getId())
                        .orElseThrow()
                        .getBloqueadoAte()
        );

        assertTrue(
                sessoes.buscarValida(
                        "a".repeat(64), agora, agora.minusMinutes(30)
                ).isPresent()
        );

        assertTrue(
                sessoes.buscarValida(
                        "a".repeat(64),
                        agora.plusHours(1),
                        agora.minusMinutes(30)
                ).isEmpty()
        );

        assertTrue(
                sessoes.buscarValida(
                        "a".repeat(64), agora, agora
                ).isEmpty()
        );

        assertTrue(
                sessoes.buscarValida(
                        "b".repeat(64), agora, agora.minusMinutes(30)
                ).isEmpty()
        );

        SessaoEntity salvo = sessoes.findById(sessao.getId()).orElseThrow();
        salvo.setRevogadaEm(agora);
        sessoes.flush();

        assertTrue(
                sessoes.buscarValida(
                        "a".repeat(64), agora, agora.minusMinutes(30)
                ).isEmpty()
        );

        salvo.setRevogadaEm(null);
        salvo.getUsuario().setAtivo(false);
        sessoes.flush();

        assertTrue(
                sessoes.buscarValida(
                        "a".repeat(64), agora, agora.minusMinutes(30)
                ).isEmpty()
        );
    }

    @Test
    void limpezaApagaSoSessoesEncerradasHaMaisDeSeteDias() {
        UsuarioEntity usuario = new UsuarioEntity();
        usuario.setLogin("limpeza");
        usuario.setNome("Limpeza");
        usuario.setSenhaHash(
                "$2a$10$8qCKy6OgZyFtylNBpbezyeoYlKXKfdEf3YZMQmATeeOz6x/r9c2ae"
        );
        usuarios.saveAndFlush(usuario);

        LocalDateTime agora = LocalDateTime.now();
        long antes = sessoes.count();

        // vencida há 20 dias
        sessoes.save(sessao(usuario, "c", agora.minusDays(20), agora.minusDays(20), null));
        // revogada há 20 dias
        sessoes.save(sessao(usuario, "d", agora.minusDays(20), agora.minusDays(20),
                agora.minusDays(20).plusHours(1)));
        // sessão de hoje, ativa
        sessoes.save(sessao(usuario, "e", agora.minusHours(1), agora, null));
        sessoes.flush();

        assertEquals(antes + 3, sessoes.count());

        int apagadas = sessoes.apagarEncerradasAntes(agora.minusDays(7));
        em.clear();

        assertEquals(2, apagadas);
        assertEquals(antes + 1, sessoes.count());
        assertTrue(
                sessoes.buscarValida(
                        "e".repeat(64), agora, agora.minusMinutes(30)
                ).isPresent()
        );
    }

    private SessaoEntity sessao(
            UsuarioEntity usuario, String letra,
            LocalDateTime criadaEm, LocalDateTime ultimoAcessoEm, LocalDateTime revogadaEm
    ) {
        SessaoEntity sessao = new SessaoEntity();
        sessao.setUsuario(usuario);
        sessao.setTokenHash(letra.repeat(64));
        sessao.setCriadaEm(criadaEm);
        sessao.setUltimoAcessoEm(ultimoAcessoEm);
        sessao.setExpiraEm(criadaEm.plusHours(8));
        sessao.setRevogadaEm(revogadaEm);
        return sessao;
    }

    @Autowired PedidoService servico;
    @Autowired ConfiguracaoLojaController configuracao;
    @Autowired FinanceiroController financeiro;

    @Test
    void consultaIncluiOsDoisDiasFiltraStatusEAgendaTrazHorario() {
        LocalDateTime inicio = LocalDateTime.of(2050, 5, 1, 0, 0);
        var a = pedidos.save(pedido(inicio, "PENDENTE"));
        var b = pedidos.save(pedido(inicio.plusDays(2).minusSeconds(1), "PENDENTE"));
        var c = pedidos.save(pedido(inicio.plusDays(2), "PENDENTE"));
        var d = pedidos.save(pedido(inicio.plusHours(5), "CANCELADO"));
        pedidos.flush();
        em.clear();
        var lista = servico.consultarPedidosResumidos("pendente", "2050-05-01", "2050-05-02");
        assertEquals(List.of(a.getId().longValue(), b.getId().longValue()),
                lista.stream().map(p -> p.getId()).toList());
        assertEquals(a.getCliente().getNome(), lista.getFirst().getNomeCliente());
        assertTrue(servico.consultarPedidosResumidos(null, "2050-05-03", null).stream()
                .anyMatch(p -> p.getId().equals(c.getId().longValue())));
        assertTrue(servico.consultarPedidosResumidos(null, null, "2050-05-01").stream()
                .anyMatch(p -> p.getId().equals(d.getId().longValue())));
        var agenda = servico.consultarAgenda("2050-05-01").pedidos();
        assertEquals(1, agenda.size());
        assertEquals(inicio, agenda.getFirst().dataPrevista());
    }

    @Test
    void patchSubstituiItensETrocaClienteSemManterEnderecoDeEntrega() {
        var data = LocalDateTime.now().plusYears(2);
        var p = pedido(data, "PENDENTE");
        var outro = pedido(data, "PENDENTE").getCliente();
        p.setFormaEntrega("ENTREGA");
        p.setEntregaRua("Rua A");
        p.setEntregaBairro("Centro");
        p.setEntregaNumCasa("10");
        p.setEntregaCep("63000-000");
        em.createNativeQuery("insert into produto(nome, preco, unidade) values ('Produto para edição', 20, 'UN')").executeUpdate();
        var produto = em.createQuery("from ProdutoEntity where nome = 'Produto para edição'", ProdutoEntity.class)
                .getSingleResult();
        var antigo = new ItemPedidoEntity();
        antigo.setProduto(produto);
        antigo.setQuantidade(1);
        p.setItens(List.of(antigo));
        pedidos.saveAndFlush(p);
        em.clear();
        var alteracao = new Pedido();
        alteracao.setFormaEntrega("RETIRADA");
        alteracao.setIdCliente(outro.getId().longValue());
        var novo = new ItemPedido();
        novo.setIdProduto(produto.getId().longValue());
        novo.setQuantidade(3);
        novo.setTema("  Flores  ");
        alteracao.setItens(List.of(novo));
        servico.atualizar(p.getId().longValue(), alteracao);
        em.clear();
        var salvo = servico.buscarUm(p.getId().longValue());
        assertEquals(alteracao.getIdCliente(), salvo.getIdCliente());
        assertEquals(1, salvo.getItens().size());
        assertEquals("Flores", salvo.getItens().getFirst().getTema());
        assertEquals(3, salvo.getItens().getFirst().getQuantidade());
        assertEquals(new BigDecimal("60.00"), salvo.getItens().getFirst().getValorItem());
        assertTrue(salvo.getEntregaRua() == null && salvo.getEntregaBairro() == null
                && salvo.getEntregaCep() == null && salvo.getEntregaNumCasa() == null);
        assertEquals(new BigDecimal("5.50"), salvo.getDesconto());
    }

    @Test
    void configuracaoValidaCoordenadasPrazoEUrlFinanceira() {
        for (var dados : List.of(
                new Configuracao("Loja", null, null, BigDecimal.ONE, -1, null),
                new Configuracao("Loja", BigDecimal.ZERO, null, BigDecimal.ONE, 12, null),
                new Configuracao("Loja", null, null, BigDecimal.ZERO, 12, null),
                new Configuracao("Loja", null, null, BigDecimal.ONE, 12, "http://example.org"),
                new Configuracao("Loja", null, null, BigDecimal.ONE, 12, "https://example.org/EXEMPLO-ID/"))) {
            assertEquals(400, assertThrows(ApiException.class, () -> configuracao.salvar(dados)).getStatus().value());
        }
        var url = "https://example.org/planilha-teste";
        configuracao.salvar(new Configuracao("Loja", null, null, BigDecimal.ONE, 24, url));
        em.clear();
        assertEquals(24, configuracao.consultar().antecedenciaMinimaHoras());
        assertEquals(url, financeiro.acessarPlanilha().get("url"));
        configuracao.salvar(new Configuracao("Loja", null, null, BigDecimal.ONE, 24, null));
        assertEquals(404, assertThrows(ApiException.class, financeiro::acessarPlanilha).getStatus().value());
    }

    @Autowired org.springframework.web.context.WebApplicationContext contexto;
    @Autowired tools.jackson.databind.ObjectMapper mapper;

    @Test
    void swaggerDocumentaFiltrosRespostasEPermissoes() throws Exception {
        var mvc = org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup(contexto).build();
        var resposta = mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/v3/api-docs")).andReturn().getResponse();
        assertEquals(200, resposta.getStatus());
        var api = mapper.readTree(resposta.getContentAsByteArray());
        var rotas = api.path("paths");
        assertTrue(rotas.path("/auth/login").path("post").path("security").isEmpty());
        assertTrue(rotas.path("/pedidos/{id}").path("get").path("security").isArray());
        assertTrue(!rotas.path("/pedidos/{id}").path("get").path("responses").has("403"));
        assertTrue(rotas.path("/configuracao/loja").path("put").path("responses").has("403"));
        assertEquals(3, rotas.path("/pedidos/consulta").path("get").path("parameters").size());
        var schemas = api.path("components").path("schemas");
        assertTrue(schemas.has("Erro"));
        assertTrue(schemas.path("Compromisso").path("properties").has("dataPrevista"));
    }

    @Test
    void rejeitaIdentificadoresQuantidadesEHorasFracionarios() {
        assertThrows(tools.jackson.core.JacksonException.class,
                () -> mapper.readValue("{\"idCliente\":1.7}", Pedido.class));
        assertThrows(tools.jackson.core.JacksonException.class,
                () -> mapper.readValue("{\"quantidade\":2.7}", ItemPedido.class));
        assertThrows(tools.jackson.core.JacksonException.class,
                () -> mapper.readValue("{\"antecedenciaMinimaHoras\":1.8}", Configuracao.class));
    }
}
