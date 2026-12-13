package gabicake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import com.gabicake.api.exception.ApiException;
import com.gabicake.api.repository.ClienteRepository;
import com.gabicake.api.service.ClienteService;

class ClienteServiceTest {

    @Test
    void excluirClienteComIdGiganteNaoApagaOutroCliente() {
        ClienteRepository repo = mock(ClienteRepository.class);
        ClienteService service = new ClienteService(repo);

        // 4294967297 = 2^32 + 1: truncado para int virava 1 e apagava o cliente 1
        ApiException erro = assertThrows(ApiException.class, () -> service.deletar(4294967297L));

        assertEquals(HttpStatus.NOT_FOUND, erro.getStatus());
        verify(repo, never()).findById(anyInt());
        verify(repo, never()).delete(any());
    }

    @Test
    void consultarClienteComIdGiganteDa404SemConsultarOBanco() {
        ClienteRepository repo = mock(ClienteRepository.class);
        ClienteService service = new ClienteService(repo);

        ApiException erro = assertThrows(ApiException.class, () -> service.buscarPorId(4294967297L));

        assertEquals(HttpStatus.NOT_FOUND, erro.getStatus());
        verify(repo, never()).findById(anyInt());
    }
}