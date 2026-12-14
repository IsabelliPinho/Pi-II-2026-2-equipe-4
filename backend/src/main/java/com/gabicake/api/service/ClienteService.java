package com.gabicake.api.service;

import java.sql.SQLException;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;

import org.hibernate.JDBCException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.gabicake.api.dto.ClienteBuscaResponseDTO;
import com.gabicake.api.entity.ClienteEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.model.Cliente;
import com.gabicake.api.repository.ClienteRepository;

@Service
public class ClienteService {

    private static final Pattern TELEFONE = Pattern.compile("\\(\\d{2}\\) \\d{4,5}-\\d{4}");
    private final ClienteRepository repository;

    public ClienteService(ClienteRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ClienteBuscaResponseDTO> buscar(String busca) {
        Sort ordem = Sort.by("id");
        List<ClienteEntity> clientes;

        if (busca == null || busca.isBlank()) {
            clientes = repository.findAll(ordem);
        } else if (busca.trim().length() < 3) {
            throw ApiException.validacao(
                "A busca deve possuir pelo menos 3 caracteres."
            );
        } else {
            String termo = busca.trim();

            String nome = termo.replace("!", "!!").replace("%", "!%").replace("_", "!_");
            String numeros = termo.replaceAll("[().\\s-]", "");
            if (numeros.startsWith("+55")) numeros = numeros.substring(3);
            if (numeros.matches("55[0-9]{10,11}")) numeros = numeros.substring(2);
            String filtro = numeros.matches("[0-9]{3,}") ? "%" + numeros + "%" : null;
            clientes = repository.buscar("%" + nome + "%", filtro, ordem);
        }

        return clientes.stream()
            .map(c -> new ClienteBuscaResponseDTO(
                c.getId().longValue(),
                c.getNome(),
                c.getTelefones()
            ))
            .toList();
    }

    @Transactional(readOnly = true)
    public Cliente buscarPorId(Long id) {
        if (id == null || id <= 0) {
            throw ApiException.validacao("O ID do cliente deve ser maior que zero.");
        }

        ClienteEntity entity = repository.findById(idDeCliente(id))
            .orElseThrow(() -> ApiException.naoEncontrado("Cliente não encontrado."));

        return converterParaModelo(entity);
    }

    public Cliente cadastrar(Cliente clienteDto) {
        if (clienteDto == null) {
            throw ApiException.validacao(
                "Os dados do cliente são obrigatórios."
            );
        }

        if (clienteDto.getNome() == null
                || clienteDto.getNome().isBlank()) {
            throw ApiException.validacao(
                "O nome do cliente é obrigatório."
            );
        }

        if (clienteDto.getTelefones() == null || clienteDto.getTelefones().isEmpty()) {
            throw ApiException.validacao("Informe ao menos um telefone válido.");
        }
        var numeros = new LinkedHashSet<String>();
        for (String telefone : clienteDto.getTelefones()) {
            if (telefone == null || !TELEFONE.matcher(telefone.trim()).matches()) {
                throw ApiException.validacao("Use (XX) XXXX-XXXX ou (XX) XXXXX-XXXX em cada telefone.");
            }
            if (!numeros.add(telefone.trim())) {
                throw ApiException.validacao("Informe cada telefone uma única vez.");
            }
        }

        if (clienteDto.getRua() == null
                || clienteDto.getRua().isBlank()
                || clienteDto.getNumCasa() == null
                || clienteDto.getNumCasa().isBlank()
                || clienteDto.getBairro() == null
                || clienteDto.getBairro().isBlank()
                || clienteDto.getCep() == null
                || clienteDto.getCep().isBlank()) {
            throw ApiException.validacao(
                "Rua, número da casa, bairro e CEP são obrigatórios."
            );
        }

        if (!clienteDto.getCep().trim().matches("[0-9]{5}-[0-9]{3}")) {
            throw ApiException.validacao("Use o formato 00000-000 para o CEP.");
        }
        if (clienteDto.getNome().trim().length() > 120 || clienteDto.getRua().trim().length() > 120
                || clienteDto.getBairro().trim().length() > 80 || clienteDto.getNumCasa().trim().length() > 10) {
            throw ApiException.validacao("Nome e rua aceitam até 120 caracteres, bairro até 80 e número até 10.");
        }

        ClienteEntity entity = new ClienteEntity();

        entity.setNome(clienteDto.getNome().trim());
        entity.setTelefones(List.copyOf(numeros));
        entity.setRua(clienteDto.getRua().trim());
        entity.setNumCasa(clienteDto.getNumCasa().trim());
        entity.setBairro(clienteDto.getBairro().trim());
        entity.setCep(clienteDto.getCep().trim());

        try {
            return converterParaModelo(repository.saveAndFlush(entity));
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violacao
                    && "uq_cliente_nome_normalizado_telefone".equals(violacao.getConstraintName())) {
                throw ApiException.duplicado("Cliente já registrado no sistema.");
            }
            if (e.getCause() instanceof JDBCException falhaBanco
                    && ("23514".equals(falhaBanco.getSQLState()) || "22001".equals(falhaBanco.getSQLState()))) {
                throw ApiException.validacao("Verifique os dados informados no cadastro do cliente.");
            }
            throw e;
        }
    }
    @Transactional
    public void deletar(Long id) {
        if (id == null || id <= 0) {
            throw ApiException.validacao("O ID do cliente deve ser maior que zero.");
        }

        ClienteEntity entity = repository.findById(idDeCliente(id))
            .orElseThrow(() -> ApiException.naoEncontrado("Cliente não encontrado."));

        try {
            repository.delete(entity);
            repository.flush();
        } catch (DataIntegrityViolationException e) {
            if (possuiViolacaoDeChaveEstrangeira(e)) {
                throw ApiException.conflito(
                    "Não é possível excluir o cliente pois existem pedidos vinculados a ele."
                );
            }
            throw e;
        }
    }

    // Long -> Integer sem truncar: antes, DELETE /clientes/4294967297 apagava o cliente 1.
    private static int idDeCliente(Long id) {
        if (id > Integer.MAX_VALUE) {
            throw ApiException.naoEncontrado("Cliente não encontrado.");
        }
        return id.intValue();
    }

    private Cliente converterParaModelo(ClienteEntity entity) {
        Cliente clienteRetorno = new Cliente();
        clienteRetorno.setId(entity.getId().longValue());
        clienteRetorno.setNome(entity.getNome());
        clienteRetorno.setTelefones(entity.getTelefones());
        clienteRetorno.setRua(entity.getRua());
        clienteRetorno.setNumCasa(entity.getNumCasa());
        clienteRetorno.setBairro(entity.getBairro());
        clienteRetorno.setCep(entity.getCep());
        return clienteRetorno;
    }

    /**
     * @param throwable
     * @return
     */
    private boolean possuiViolacaoDeChaveEstrangeira(Throwable throwable) {
        Throwable atual = throwable;
        while (atual != null) {
            if (atual instanceof JDBCException jdbcEx && "23503".equals(jdbcEx.getSQLState())) {
                return true;
            }
            if (atual instanceof SQLException sqlEx && "23503".equals(sqlEx.getSQLState())) {
                return true;
            }
            atual = atual.getCause();
        }
        return false;
    }
}
