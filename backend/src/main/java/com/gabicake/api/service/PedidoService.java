package com.gabicake.api.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gabicake.api.dto.PedidoConsultaResponseDTO;
import com.gabicake.api.dto.VerificacaoEntregaDTO;
import com.gabicake.api.entity.ClienteEntity;
import com.gabicake.api.entity.ItemPedidoEntity;
import com.gabicake.api.entity.PedidoEntity;
import com.gabicake.api.entity.ProdutoEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.model.ItemPedido;
import com.gabicake.api.model.Pedido;
import com.gabicake.api.repository.ClienteRepository;
import com.gabicake.api.repository.PedidoRepository;
import com.gabicake.api.repository.ProdutoRepository;
import java.time.LocalTime;

@Service
@Transactional(readOnly = true)
public class PedidoService {

    private static final List<String> STATUS_VALIDOS =
            List.of("PENDENTE", "CONFIRMADO", "EM_PRODUCAO", "PRONTO", "ENTREGUE", "ATENDIDO", "CANCELADO");

    // Pedido encerrado não volta atrás (ex.: um CANCELADO não pode ser "ressuscitado")
    private static final Set<String> STATUS_FINAIS = Set.of("CANCELADO", "ATENDIDO", "ENTREGUE");

    private static final Set<String> FORMAS_ENTREGA = Set.of("ENTREGA", "RETIRADA");

    // Mesmo formato exigido pelo banco (ck_pedido_cep)
    private static final Pattern CEP = Pattern.compile("^\\d{5}-\\d{3}$");

    private static final String FORA_DA_AREA =
            "Endereço fora da área de entrega. Selecione a retirada na loja.";
    private final RegrasPedido regras;
    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;

    public PedidoService(
            PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            RegrasPedido regras
    ) {
        this.regras = regras;
        this.pedidoRepository = pedidoRepository;
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
    }

    private static String validarFiltro(String status) {
        String valor = status.trim().toUpperCase(Locale.ROOT);
        if (!STATUS_VALIDOS.contains(valor)) {
            throw ApiException.validacao("Status inválido. Use " + String.join(", ", STATUS_VALIDOS) + ".");
        }
        return valor;
    }

    public List<PedidoConsultaResponseDTO> consultarPedidosResumidos(String status) {
        return consultarPedidosResumidos(status, null, null);
    }

    public List<PedidoConsultaResponseDTO> consultarPedidosResumidos(String status, String inicio, String fim) {
        String filtro = status == null || status.isBlank() ? null : validarFiltro(status);
        LocalDate primeiro = inicio == null ? null : data(inicio);
        LocalDate ultimo = fim == null ? null : data(fim);
        if (primeiro != null && ultimo != null && primeiro.isAfter(ultimo)) {
            throw ApiException.validacao("A data de início não pode ser posterior ao fim.");
        }
        LocalDateTime dataInicio = (primeiro == null)
                ? LocalDateTime.of(1970, 1, 1, 0, 0)
                : primeiro.atStartOfDay();
        LocalDateTime dataFim = (ultimo == null)
                ? LocalDateTime.of(2999, 12, 31, 23, 59, 59)
                : ultimo.plusDays(1).atStartOfDay();

        List<PedidoEntity> pedidos = pedidoRepository.consultarResumos(filtro, dataInicio, dataFim);

        return pedidos.stream()
                .map(p -> {
                    PedidoConsultaResponseDTO dto = new PedidoConsultaResponseDTO();
                    dto.setId(p.getId().longValue());
                    dto.setIdCliente(
                            p.getCliente() != null
                                    ? p.getCliente().getId().longValue()
                                    : null
                    );
                    dto.setNomeCliente(nomeCliente(p));
                    dto.setNomeGerente(p.getNomeGerente());
                    dto.setDataPedido(p.getDataPedido());
                    dto.setDataPrevista(p.getDataPrevista());
                    dto.setStatusPedido(p.getStatusPedido());
                    dto.setFormaEntrega(p.getFormaEntrega());
                    return dto;
                })
                .toList();
    }

    public Pedido buscarUm(Long id) {
        PedidoEntity entity = pedidoRepository.findById(idDePedido(id))
                .orElseThrow(
                        () -> ApiException.naoEncontrado("Pedido não encontrado.")
                );

        return converterParaModelo(entity);
    }

    public List<Pedido> buscar(String status) {
        List<PedidoEntity> pedidos = (status == null || status.isBlank())
                ? pedidoRepository.findAll(Sort.by("id"))
                : pedidoRepository.findByStatusPedido(
                        validarFiltro(status),
                        Sort.by("id")
                );

        return pedidos.stream()
                .map(this::converterParaModelo)
                .toList();
    }

    @Transactional
    public Pedido registrar(Pedido pedidoDto) {
        if (pedidoDto == null) {
            throw ApiException.validacao("Os dados do pedido são obrigatórios.");
        }

        if (pedidoDto.getDesconto() == null) {
            pedidoDto.setDesconto(BigDecimal.ZERO);
        }

        validarDesconto(pedidoDto.getDesconto());

        if (pedidoDto.getIdCliente() == null
                || pedidoDto.getNomeGerente() == null
                || pedidoDto.getNomeGerente().isBlank()
                || pedidoDto.getDataPrevista() == null
                || pedidoDto.getFormaEntrega() == null
                || pedidoDto.getItens() == null
                || pedidoDto.getItens().isEmpty()) {
            throw ApiException.validacao(
                    "idCliente, nomeGerente, dataPrevista, formaEntrega e itens são obrigatórios."
            );
        }

        LocalDateTime agora = LocalDateTime.now();
        PedidoEntity entity = new PedidoEntity();
        entity.setCliente(cliente(pedidoDto.getIdCliente()));
        entity.setDesconto(pedidoDto.getDesconto());
        entity.setNomeGerente(textoOpcional(pedidoDto.getNomeGerente(), "nomeGerente", 120));
        entity.setDataPedido(agora.toLocalDate());
        entity.setDataPrevista(pedidoDto.getDataPrevista());
        entity.setStatusPedido("PENDENTE");
        entity.setItens(converterItens(pedidoDto.getItens()));
        conferirSubtotal(entity);
        regras.validarPrazo(entity, agora);
        validarHorario(entity.getDataPrevista());
        aplicarEntrega(entity, pedidoDto);
        return converterParaModelo(pedidoRepository.saveAndFlush(entity));
    }

    private ClienteEntity cliente(Long id) {
        return clienteRepository.findById(idDeCliente(id))
                .orElseThrow(() -> ApiException.naoEncontrado("Cliente não encontrado."));
    }

    private List<ItemPedidoEntity> converterItens(List<ItemPedido> itens) {
        if (itens.isEmpty()) throw ApiException.validacao("Informe ao menos um item.");
        validarItens(itens);
        return itens.stream()
                .map(dtoItem -> {
                    ProdutoEntity produto = produtoRepository
                            .findById(idDeProduto(dtoItem.getIdProduto()))
                            .orElseThrow(
                                    () -> ApiException.naoEncontrado(
                                            "Produto com ID "
                                                    + dtoItem.getIdProduto()
                                                    + " não encontrado."
                                    )
                            );

                    ItemPedidoEntity itemEntity = new ItemPedidoEntity();
                    itemEntity.setProduto(produto);
                    itemEntity.setQuantidade(dtoItem.getQuantidade());
                    itemEntity.setTipoMassa(textoOpcional(dtoItem.getTipoMassa(), "tipoMassa", 60));
                    itemEntity.setTema(textoOpcional(dtoItem.getTema(), "tema", 80));
                    boolean porKg = "KG".equals(produto.getUnidade());
                    if (porKg && dtoItem.getPeso() == null) {
                        throw ApiException.validacao("Informe o peso em kg de " + produto.getNome() + ".");
                    }
                    if (!porKg && dtoItem.getPeso() != null) {
                        throw ApiException.validacao("Informe apenas a quantidade para " + produto.getNome() + ".");
                    }
                    itemEntity.setPeso(dtoItem.getPeso());
                    // O preço e a unidade vêm do catálogo, nunca do corpo da requisição.
                    itemEntity.setValorItem(valorDaLinha(itemEntity));
                    itemEntity.setTipoRecheio(textoOpcional(dtoItem.getTipoRecheio(), "tipoRecheio", 60));

                    itemEntity.setAndar(textoOpcional(dtoItem.getAndar(), "andar", 40));
                    itemEntity.setCobertura(textoOpcional(dtoItem.getCobertura(), "cobertura", 100));
                    itemEntity.setDecoracao(textoOpcional(dtoItem.getDecoracao(), "decoracao", 1000));
                    itemEntity.setRestricoes(textoOpcional(dtoItem.getRestricoes(), "restricoes", 1000));
                    return itemEntity;
                })
                .toList();
    }

    @Transactional
    public Pedido atualizar(Long id, Pedido alteracoes) {
        return atualizar(id, alteracoes, null);
    }

    /**
     * @param gerenteResponsavelId id do gerente (tabela gerente) ligado ao usuário logado, ou null.
     *        O banco só aceita um pedido fora de PENDENTE/CANCELADO se ele tiver gerente_id
     *        (ck_pedido_gerente); é daqui que esse campo é preenchido na confirmação.
     */
    @Transactional
    public Pedido atualizar(Long id, Pedido alteracoes, Integer gerenteResponsavelId) {
        if (alteracoes == null) {
            throw ApiException.validacao("Os dados da alteração são obrigatórios.");
        }

        PedidoEntity existente = pedidoRepository.buscarParaAtualizar(idDePedido(id))
                .orElseThrow(
                        () -> ApiException.naoEncontrado("Pedido não encontrado.")
                );

        if (STATUS_FINAIS.contains(existente.getStatusPedido())) {
            throw ApiException.conflito("Pedido encerrado. Os dados estão disponíveis apenas para consulta.");
        }

        boolean enderecoInformado = alteracoes.getFormaEntrega() != null || alteracoes.getEntregaRua() != null
                || alteracoes.getEntregaNumCasa() != null || alteracoes.getEntregaBairro() != null
                || alteracoes.getEntregaCep() != null;
        if (!enderecoInformado && alteracoes.getDesconto() == null && alteracoes.getStatusPedido() == null
                && alteracoes.getDataPrevista() == null && alteracoes.getIdCliente() == null
                && alteracoes.getItens() == null && alteracoes.getNomeGerente() == null) {
            throw ApiException.validacao("Informe ao menos um campo editável do pedido.");
        }
        if (alteracoes.getIdCliente() != null) existente.setCliente(cliente(alteracoes.getIdCliente()));
        if (alteracoes.getNomeGerente() != null) {
            String nome = textoOpcional(alteracoes.getNomeGerente(), "nomeGerente", 120);
            if (nome == null) throw ApiException.validacao("Informe o nome do gerente.");
            existente.setNomeGerente(nome);
        }
        if (alteracoes.getItens() != null) existente.setItens(converterItens(alteracoes.getItens()));
        if (alteracoes.getDesconto() != null) {
            validarDesconto(alteracoes.getDesconto());
            existente.setDesconto(alteracoes.getDesconto());
        }

        if (alteracoes.getItens() != null || alteracoes.getDesconto() != null) {
            conferirSubtotal(existente);
        }

        boolean confirmando = false;
        if (alteracoes.getStatusPedido() != null) {
            String novoStatus = alteracoes.getStatusPedido().toUpperCase(Locale.ROOT);

            if (!STATUS_VALIDOS.contains(novoStatus)) {
                throw ApiException.validacao(
                        "Status inválido. Use " + String.join(", ", STATUS_VALIDOS) + "."
                );
            }

            validarTransicaoDeStatus(
                    existente.getStatusPedido(),
                    novoStatus
            );

            exigirGerenteResponsavel(existente, novoStatus, gerenteResponsavelId);

            confirmando = "PENDENTE".equals(existente.getStatusPedido())
                    && Set.of("CONFIRMADO", "EM_PRODUCAO", "PRONTO").contains(novoStatus);
            existente.setStatusPedido(novoStatus);
        }

        boolean reagendando = alteracoes.getDataPrevista() != null
                && !alteracoes.getDataPrevista().equals(existente.getDataPrevista());
        if (reagendando) existente.setDataPrevista(alteracoes.getDataPrevista());
        if (reagendando || confirmando || alteracoes.getItens() != null) {
            regras.validarPrazo(existente, LocalDateTime.now());
            validarHorario(existente.getDataPrevista());
        }
        if (enderecoInformado || confirmando || reagendando || alteracoes.getIdCliente() != null
                || alteracoes.getItens() != null || alteracoes.getDesconto() != null
                || alteracoes.getNomeGerente() != null) {
            aplicarEntrega(existente, alteracoes);
        }
        existente.setAtualizadoEm(LocalDateTime.now());
        return converterParaModelo(pedidoRepository.saveAndFlush(existente));
    }
    // adicionando filtro de horário faltante 
    private static void validarHorario(LocalDateTime dataPrevista) {
        LocalTime hora = dataPrevista.toLocalTime();
        LocalTime abertura = LocalTime.of(7, 0);
        LocalTime fechamento = LocalTime.of(21, 0);

        if (hora.isBefore(abertura) || hora.isAfter(fechamento)) {
            throw ApiException.validacao(
                    "O horário previsto para entrega ou retirada deve ser entre 07:00 e 21:00."
            );
        }
    }
   
    private void aplicarEntrega(PedidoEntity existente, Pedido alteracoes) {
        if (alteracoes.getFormaEntrega() != null) {
            String forma = alteracoes.getFormaEntrega().trim().toUpperCase(Locale.ROOT);
            if (!FORMAS_ENTREGA.contains(forma)) {
                throw ApiException.validacao(
                        "formaEntrega deve ser ENTREGA ou RETIRADA."
                );
            }
            existente.setFormaEntrega(forma);
        }

        if (alteracoes.getEntregaRua() != null) {
            existente.setEntregaRua(
                    textoOpcional(alteracoes.getEntregaRua(), "entregaRua", 120));
        }

        if (alteracoes.getEntregaNumCasa() != null) {
            existente.setEntregaNumCasa(
                    textoOpcional(alteracoes.getEntregaNumCasa(), "entregaNumCasa", 10));
        }

        if (alteracoes.getEntregaBairro() != null) {
            existente.setEntregaBairro(
                    textoOpcional(alteracoes.getEntregaBairro(), "entregaBairro", 80));
        }

        if (alteracoes.getEntregaCep() != null) {
            String cep = textoOpcional(alteracoes.getEntregaCep(), "entregaCep", 9);
            validarCep(cep);
            existente.setEntregaCep(cep);
        }

        if ("RETIRADA".equals(existente.getFormaEntrega())) {
            existente.setEntregaBairro(null);
            existente.setEntregaRua(null);
            existente.setEntregaNumCasa(null);
            existente.setEntregaCep(null);
        } else if (!regras.atende(existente.getEntregaRua(), existente.getEntregaNumCasa(),
                existente.getEntregaBairro(), existente.getEntregaCep())) {
            throw ApiException.conflito(FORA_DA_AREA);
        }
    }

    private void validarItens(List<ItemPedido> itens) {
        for (ItemPedido item : itens) {
            if (item == null) {
                throw ApiException.validacao("O item do pedido não pode ser nulo.");
            }
            if (item.getIdProduto() == null) {
                throw ApiException.validacao(
                        "idProduto é obrigatório em cada item."
                );
            }

            if (item.getQuantidade() == null) {
                item.setQuantidade(1);
            } else if (item.getQuantidade() <= 0) {
                throw ApiException.validacao(
                        "quantidade de cada item deve ser maior que zero."
                );
            }

            if (item.getPeso() != null
                    && item.getPeso().compareTo(BigDecimal.ZERO) <= 0) {
                throw ApiException.validacao(
                        "peso de cada item, quando informado, deve ser maior que zero."
                );
            }

            // NUMERIC(6,3) no banco: até 999,999 kg, com no máximo 3 casas decimais
            if (item.getPeso() != null
                    && (item.getPeso().stripTrailingZeros().scale() > 3
                    || item.getPeso().compareTo(new BigDecimal("1000")) >= 0)) {
                throw ApiException.validacao(
                        "peso de cada item deve ser menor que 1000 kg e ter até 3 casas decimais."
                );
            }
        }
    }

    private void validarTransicaoDeStatus(String statusAtual, String novoStatus) {
        if ("CANCELADO".equalsIgnoreCase(novoStatus)
                && !"PENDENTE".equalsIgnoreCase(statusAtual)) {
            throw ApiException.conflito(
                    "Só é possível cancelar um pedido que ainda esteja PENDENTE."
            );
        }

        if (statusAtual != null && STATUS_VALIDOS.contains(statusAtual) && !STATUS_FINAIS.contains(statusAtual)
                && STATUS_VALIDOS.indexOf(novoStatus) < STATUS_VALIDOS.indexOf(statusAtual)) {
            throw ApiException.conflito("O pedido não pode voltar a uma etapa anterior.");
        }

        if (statusAtual != null
                && STATUS_FINAIS.contains(statusAtual.toUpperCase(Locale.ROOT))
                && !statusAtual.equalsIgnoreCase(novoStatus)) {
            throw ApiException.conflito(
                    "Um pedido " + statusAtual + " não pode mais mudar de status."
            );
        }
    }

    /**
     * ck_pedido_gerente: fora de PENDENTE/CANCELADO o banco exige gerente_id (ou, só para ATENDIDO,
     * o nome do gerente). Antes ninguém preenchia gerente_id, então confirmar um pedido estourava
     * a constraint e a API respondia 500.
     */
    private void exigirGerenteResponsavel(
            PedidoEntity pedido, String novoStatus, Integer gerenteResponsavelId
    ) {
        boolean precisaDeGerente = !"PENDENTE".equals(novoStatus) && !"CANCELADO".equals(novoStatus);

        if (!precisaDeGerente || pedido.getGerenteId() != null) {
            return;
        }

        if (gerenteResponsavelId != null) {
            pedido.setGerenteId(gerenteResponsavelId);
            return;
        }

        boolean temNomeDeGerente = pedido.getNomeGerente() != null
                && !pedido.getNomeGerente().isBlank();

        if ("ATENDIDO".equals(novoStatus) && temNomeDeGerente) {
            return;
        }

        throw ApiException.conflito(
                "Este pedido ainda não tem gerente responsável. "
                        + "Só um gerente cadastrado na lista de gerentes pode confirmá-lo."
        );
    }

    private static String textoOpcional(String valor, String campo, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }

        String limpo = valor.trim();

        if (limpo.length() > maximo) {
            throw ApiException.validacao(
                    campo + " deve ter no máximo " + maximo + " caracteres."
            );
        }

        return limpo;
    }

    private static void validarCep(String cep) {
        if (cep != null && !CEP.matcher(cep).matches()) {
            throw ApiException.validacao("entregaCep deve estar no formato 00000-000.");
        }
    }

    // Long -> Integer sem truncar: antes, o id 4294967297 virava 1 e devolvia o pedido errado.
    private static int idDePedido(Long id) {
        if (id == null || id <= 0 || id > Integer.MAX_VALUE) {
            throw ApiException.naoEncontrado("Pedido não encontrado.");
        }
        return id.intValue();
    }

    private static int idDeCliente(Long id) {
        if (id == null || id <= 0 || id > Integer.MAX_VALUE) {
            throw ApiException.naoEncontrado("Cliente não encontrado.");
        }
        return id.intValue();
    }

    private static int idDeProduto(Long id) {
        if (id == null || id <= 0 || id > Integer.MAX_VALUE) {
            throw ApiException.naoEncontrado("Produto com ID " + id + " não encontrado.");
        }
        return id.intValue();
    }

    private static BigDecimal valorDaLinha(ItemPedidoEntity item) {
        if (item.getValorItem() != null) return item.getValorItem();
        ProdutoEntity produto = item.getProduto();
        BigDecimal valor = produto.getPreco().multiply(BigDecimal.valueOf(item.getQuantidade()));
        // Para pedidos antigos sem peso registrado, considerar uma unidade de preço por item.
        if ("KG".equals(produto.getUnidade()) && item.getPeso() != null) {
            valor = valor.multiply(item.getPeso());
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    private static void conferirSubtotal(PedidoEntity pedido) {
        BigDecimal subtotal = pedido.getItens().stream()
                .map(PedidoService::valorDaLinha)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (pedido.getDesconto().compareTo(subtotal) > 0) {
            throw ApiException.validacao("O desconto não pode ser maior que o subtotal.");
        }
    }

    private void validarDesconto(BigDecimal desconto) {
        if (desconto == null
                || desconto.signum() < 0
                || desconto.scale() > 2
                || desconto.compareTo(new BigDecimal("99999999.99")) > 0) {
            throw ApiException.validacao(
                    "desconto deve ser um valor não negativo com até duas casas decimais."
            );
        }
    }

    private Pedido converterParaModelo(PedidoEntity entity) {
        Pedido p = new Pedido();
        p.setId(entity.getId().longValue());
        p.setDesconto(entity.getDesconto());

        if (entity.getCliente() != null) {
            p.setIdCliente(entity.getCliente().getId().longValue());
        }

        p.setNomeGerente(entity.getNomeGerente());
        p.setDataPedido(entity.getDataPedido());
        p.setDataPrevista(entity.getDataPrevista());
        p.setStatusPedido(entity.getStatusPedido());
        p.setFormaEntrega(entity.getFormaEntrega());
        p.setEntregaBairro(entity.getEntregaBairro());
        p.setEntregaRua(entity.getEntregaRua());
        p.setEntregaNumCasa(entity.getEntregaNumCasa());
        p.setEntregaCep(entity.getEntregaCep());
        p.setAtualizadoEm(entity.getAtualizadoEm());

        if (entity.getItens() != null) {
            List<ItemPedido> itensModel = entity.getItens().stream()
                    .map(ie -> {
                        ItemPedido item = new ItemPedido();

                        if (ie.getProduto() != null) {
                            item.setIdProduto(
                                    ie.getProduto().getId().longValue()
                            );
                        }

                        item.setValorItem(ie.getValorItem());
                        item.setQuantidade(ie.getQuantidade());
                        item.setTipoMassa(ie.getTipoMassa());
                        item.setTema(ie.getTema());
                        item.setPeso(ie.getPeso());
                        item.setTipoRecheio(ie.getTipoRecheio());

                        item.setAndar(ie.getAndar());
                        item.setCobertura(ie.getCobertura());
                        item.setDecoracao(ie.getDecoracao());
                        item.setRestricoes(ie.getRestricoes());
                        return item;
                    })
                    .toList();

            p.setItens(itensModel);
        }

        return p;
    }

    private static LocalDate data(String valor) {
        if (valor != null && valor.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            try {
                LocalDate dia = LocalDate.parse(valor);
                if (dia.getYear() > 0) return dia;
            } catch (DateTimeParseException ignored) {
                // Mesma resposta para formato incorreto e dia inexistente.
            }
        }
        throw ApiException.validacao("Data inválida. Use o formato AAAA-MM-DD.");
    }

    public record Agenda(LocalDate data, List<Compromisso> pedidos) {}
    public record Compromisso(Integer id, String nomeCliente, LocalDateTime dataPrevista,
                              String formaEntrega, String statusPedido) {}
    public record Lembrete(Integer id, String nomeCliente, LocalDateTime dataPrevista, int diasRestantes) {}
    public record VerificacaoEntrega(boolean disponivel, String mensagem) {}

    private static String nomeCliente(PedidoEntity pedido) {
        return pedido.getCliente() == null ? "Desconhecido" : pedido.getCliente().getNome();
    }

    public Agenda consultarAgenda(String dataStr) {
        LocalDate dia = data(dataStr);
        var pedidos = pedidoRepository.buscarAtivosNoPeriodo(dia.atStartOfDay(), dia.plusDays(1).atStartOfDay())
                .stream().map(p -> new Compromisso(p.getId(), nomeCliente(p), p.getDataPrevista(),
                        p.getFormaEntrega(), p.getStatusPedido())).toList();
        return new Agenda(dia, pedidos);
    }

    public List<Lembrete> listarPedidosProximos(int diasLimite) {
        if (diasLimite < 0 || diasLimite > 365) {
            throw ApiException.validacao("O parâmetro dias deve estar entre 0 e 365.");
        }
        LocalDateTime agora = LocalDateTime.now();
        return pedidoRepository.buscarProximosDoPrazo(agora, agora.plusDays(diasLimite)).stream()
                .map(p -> new Lembrete(p.getId(), nomeCliente(p), p.getDataPrevista(),
                        (int) ChronoUnit.DAYS.between(agora.toLocalDate(), p.getDataPrevista().toLocalDate())))
                .toList();
    }

    public VerificacaoEntrega verificarRaioEntrega(VerificacaoEntregaDTO endereco) {
        if (endereco == null) throw ApiException.validacao("Informe o endereço de entrega.");
        String cep = textoOpcional(endereco.getCep(), "cep", 9);
        validarCep(cep);
        boolean disponivel = regras.atende(textoOpcional(endereco.getRua(), "rua", 120),
                textoOpcional(endereco.getNumCasa(), "numCasa", 10),
                textoOpcional(endereco.getBairro(), "bairro", 80), cep);
        return new VerificacaoEntrega(disponivel,
                disponivel ? "A entrega é possível para este endereço." : FORA_DA_AREA);
    }
}
