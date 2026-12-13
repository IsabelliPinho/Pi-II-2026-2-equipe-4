package com.gabicake.api.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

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

    // Implementação provisória do raio de entrega (sem espaços sobrando: "Fátima I " nunca casava)
    private static final List<String> BAIRROS_ATENDIDOS =
            List.of("Centro", "Planalto", "Fátima I", "São vicente");

    private final PedidoRepository pedidoRepository;
    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;

    public PedidoService(
            PedidoRepository pedidoRepository,
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository
    ) {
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
        List<PedidoEntity> pedidos = (status == null || status.isBlank())
                ? pedidoRepository.findAll(Sort.by("id"))
                : pedidoRepository.findByStatusPedido(
                        validarFiltro(status),
                        Sort.by("id")
                );

        return pedidos.stream()
                .map(p -> {
                    PedidoConsultaResponseDTO dto = new PedidoConsultaResponseDTO();
                    dto.setId(p.getId().longValue());
                    dto.setIdCliente(
                            p.getCliente() != null
                                    ? p.getCliente().getId().longValue()
                                    : null
                    );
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

        String forma = pedidoDto.getFormaEntrega().trim().toUpperCase(Locale.ROOT);

        if (!FORMAS_ENTREGA.contains(forma)) {
            throw ApiException.validacao(
                    "formaEntrega deve ser ENTREGA ou RETIRADA."
            );
        }

        // Texto em branco vira "não informado"; tamanho e CEP são conferidos aqui para dar 400
        // com mensagem clara, em vez de deixar o banco recusar e a API responder 500.
        String nomeGerente = textoOpcional(pedidoDto.getNomeGerente(), "nomeGerente", 120);
        String entregaBairro = textoOpcional(pedidoDto.getEntregaBairro(), "entregaBairro", 80);
        String entregaRua = textoOpcional(pedidoDto.getEntregaRua(), "entregaRua", 120);
        String entregaNumCasa = textoOpcional(pedidoDto.getEntregaNumCasa(), "entregaNumCasa", 10);
        String entregaCep = textoOpcional(pedidoDto.getEntregaCep(), "entregaCep", 9);
        validarCep(entregaCep);

        if ("ENTREGA".equals(forma)
                && (entregaBairro == null
                || entregaRua == null
                || entregaNumCasa == null
                || entregaCep == null)) {
            throw ApiException.validacao(
                    "entregaBairro, entregaRua, entregaNumCasa e entregaCep são obrigatórios quando formaEntrega for ENTREGA."
            );
        }

        LocalDate hoje = LocalDate.now();

        if (pedidoDto.getDataPrevista().toLocalDate().isBefore(hoje)) {
            throw ApiException.validacao(
                    "A data prevista não pode ser anterior à data atual."
            );
        }

        validarItens(pedidoDto.getItens());

        ClienteEntity cliente = clienteRepository
                .findById(idDeCliente(pedidoDto.getIdCliente()))
                .orElseThrow(
                        () -> ApiException.naoEncontrado("Cliente não encontrado.")
                );

        PedidoEntity entity = new PedidoEntity();
        entity.setCliente(cliente);
        entity.setDesconto(pedidoDto.getDesconto());
        entity.setNomeGerente(nomeGerente);
        // A data do pedido é sempre a do servidor: o cliente não escolhe (nem falsifica) esse dado.
        entity.setDataPedido(hoje);
        entity.setDataPrevista(pedidoDto.getDataPrevista());
        entity.setStatusPedido("PENDENTE");
        entity.setFormaEntrega(forma);
        entity.setEntregaBairro(entregaBairro);
        entity.setEntregaRua(entregaRua);
        entity.setEntregaNumCasa(entregaNumCasa);
        entity.setEntregaCep(entregaCep);

        List<ItemPedidoEntity> itensEntity = pedidoDto.getItens().stream()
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
                    itemEntity.setPedido(entity);
                    itemEntity.setProduto(produto);
                    itemEntity.setQuantidade(dtoItem.getQuantidade());
                    itemEntity.setTipoMassa(dtoItem.getTipoMassa());
                    itemEntity.setTema(dtoItem.getTema());
                    itemEntity.setPeso(dtoItem.getPeso());
                    itemEntity.setTipoRecheio(dtoItem.getTipoRecheio());

                    itemEntity.setAndar(textoOpcional(dtoItem.getAndar(), "andar", 40));
                    itemEntity.setCobertura(textoOpcional(dtoItem.getCobertura(), "cobertura", 100));
                    itemEntity.setDecoracao(textoOpcional(dtoItem.getDecoracao(), "decoracao", 1000));
                    itemEntity.setRestricoes(textoOpcional(dtoItem.getRestricoes(), "restricoes", 1000));
                    return itemEntity;
                })
                .toList();

        entity.setItens(itensEntity);

        PedidoEntity salvo = pedidoRepository.saveAndFlush(entity);
        return converterParaModelo(salvo);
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

        PedidoEntity existente = pedidoRepository.findById(idDePedido(id))
                .orElseThrow(
                        () -> ApiException.naoEncontrado("Pedido não encontrado.")
                );

        if (alteracoes.getDesconto() != null) {
            validarDesconto(alteracoes.getDesconto());
            existente.setDesconto(alteracoes.getDesconto());
        }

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

            existente.setStatusPedido(novoStatus);
        }

        if (alteracoes.getDataPrevista() != null) {
            // Só barra data no passado quando o DIA mudou: reenviar a data que o pedido já tem
            // (ex.: editar só o desconto de um pedido atrasado) continua funcionando.
            boolean mudouODia = !alteracoes.getDataPrevista().toLocalDate()
                    .equals(existente.getDataPrevista().toLocalDate());
            if (mudouODia && alteracoes.getDataPrevista().toLocalDate().isBefore(LocalDate.now())) {
                throw ApiException.validacao(
                        "A data prevista não pode ser anterior à data atual."
                );
            }
            existente.setDataPrevista(alteracoes.getDataPrevista());
        }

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

        if ("ENTREGA".equalsIgnoreCase(existente.getFormaEntrega())
                && (existente.getEntregaBairro() == null
                || existente.getEntregaRua() == null
                || existente.getEntregaNumCasa() == null
                || existente.getEntregaCep() == null)) {
            throw ApiException.validacao(
                    "entregaBairro, entregaRua, entregaNumCasa e entregaCep são obrigatórios quando formaEntrega for ENTREGA."
            );
        }

        existente.setAtualizadoEm(LocalDateTime.now());

        PedidoEntity atualizado = pedidoRepository.saveAndFlush(existente);
        return converterParaModelo(atualizado);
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

            textoOpcional(item.getTipoMassa(), "tipoMassa", 60);
            textoOpcional(item.getTema(), "tema", 80);
            textoOpcional(item.getTipoRecheio(), "tipoRecheio", 60);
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

    public Map<String, Object> consultarAgenda(String dataStr) {
        LocalDate dia;

        try {
            dia = LocalDate.parse(dataStr == null ? "" : dataStr.trim());
        } catch (DateTimeParseException e) {
            throw ApiException.validacao("Data inválida. Use o formato AAAA-MM-DD.");
        }

        List<PedidoEntity> pedidos = pedidoRepository.buscarAtivosNoPeriodo(
                dia.atStartOfDay(),
                dia.plusDays(1).atStartOfDay()
        );

        List<Map<String, Object>> listaPedidos = pedidos.stream()
                .map(p -> {
                    Map<String, Object> dto = new HashMap<>();
                    dto.put("id", p.getId());
                    dto.put(
                            "nomeCliente",
                            p.getCliente() != null
                                    ? p.getCliente().getNome()
                                    : "Desconhecido"
                    );
                    dto.put("formaEntrega", p.getFormaEntrega());
                    dto.put("statusPedido", p.getStatusPedido());
                    return dto;
                })
                .collect(Collectors.toList());

        Map<String, Object> resposta = new HashMap<>();
        resposta.put("data", dataStr);
        resposta.put("pedidos", listaPedidos);

        return resposta;
    }

    public List<Map<String, Object>> listarPedidosProximos(int diasLimite) {
        if (diasLimite < 0 || diasLimite > 365) {
            throw ApiException.validacao("O parâmetro dias deve estar entre 0 e 365.");
        }

        LocalDate hoje = LocalDate.now();
        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime limite = agora.plusDays(diasLimite);

        List<PedidoEntity> pedidos = pedidoRepository.buscarProximosDoPrazo(
                agora,
                limite
        );

        return pedidos.stream()
                .filter(p -> {
                    if (p.getDataPrevista() == null) {
                        return false;
                    }

                    LocalDate dataPrevista = p.getDataPrevista().toLocalDate();

                    return !dataPrevista.isBefore(hoje)
                            && !dataPrevista.isAfter(limite.toLocalDate());
                })
                .map(p -> {
                    LocalDate dataPrevista = p.getDataPrevista().toLocalDate();
                    long diasRestantes = ChronoUnit.DAYS.between(
                            hoje,
                            dataPrevista
                    );

                    Map<String, Object> dto = new HashMap<>();
                    dto.put("id", p.getId());
                    dto.put(
                            "nomeCliente",
                            p.getCliente() != null
                                    ? p.getCliente().getNome()
                                    : "Desconhecido"
                    );
                    dto.put("dataPrevista", p.getDataPrevista().toString());
                    dto.put("diasRestantes", (int) diasRestantes);

                    return dto;
                })
                .collect(Collectors.toList());
    }

    public Map<String, Object> verificarRaioEntrega(
            VerificacaoEntregaDTO endereco
    ) {
        String bairro = endereco == null ? null : endereco.getBairro();

        boolean dentroDoRaio = bairro != null
                && BAIRROS_ATENDIDOS.stream().anyMatch(
                        b -> b.equalsIgnoreCase(bairro.trim())
                );

        Map<String, Object> resposta = new HashMap<>();

        if (dentroDoRaio) {
            resposta.put("disponivel", true);
            resposta.put("mensagem", "A entrega é possível para este endereço.");
        } else {
            resposta.put("disponivel", false);
            resposta.put(
                    "mensagem",
                    "A distância ultrapassa o limite estabelecido. Recomenda-se a retirada na loja."
            );
        }

        return resposta;
    }
}
