package gabicake;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import com.gabicake.api.security.Perfis;
import com.gabicake.api.security.RegrasDeAcesso;

/**
 * A matriz de autorização não pode ser contornada mudando só a "forma" do caminho.
 * O Spring MVC ignora ";parametros", decodifica %XX e junta barras repetidas, então a checagem
 * de perfil precisa enxergar o mesmo caminho que o controller enxerga.
 */
class RegrasDeAcessoTest {

    private static final Set<String> SO_GERENTE = Set.of(Perfis.GERENTE);

    @Test
    void financeiroEhSoDoGerente() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro/acesso"));
    }

    @Test
    void financeiroContinuaSoDoGerenteComParametroDeCaminho() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro/acesso;x=1"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro;a=b/acesso"));
    }

    @Test
    void financeiroContinuaSoDoGerenteComPercentEncoding() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro/%61cesso"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/%66inanceiro/acesso"));
    }

    @Test
    void financeiroContinuaSoDoGerenteComBarrasRepetidasEPontosNoCaminho() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "//financeiro//acesso"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro/./acesso"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/pedidos/../financeiro/acesso"));
    }

    @Test
    void cadastroDeUsuarioEhSoDoGerenteComEsmeroTambem() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("POST", "/usuarios/cadastro"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("POST", "/usuarios/cadastro;x=1"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("POST", "/usuarios/%63adastro"));
    }

    @Test
    void caminhoQueNaoDaParaInterpretarFicaRestritoAoGerente() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/financeiro/ace sso"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", ""));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", null));
    }

    @Test
    void rotasComunsContinuamLiberadasParaOsDoisPerfis() {
        assertTrue(RegrasDeAcesso.perfisPermitidos("GET", "/pedidos/consulta").contains(Perfis.FUNCIONARIO));
        assertTrue(RegrasDeAcesso.perfisPermitidos("PATCH", "/pedidos/12").contains(Perfis.FUNCIONARIO));
        assertTrue(RegrasDeAcesso.perfisPermitidos("GET", "/listar/produtos").contains(Perfis.FUNCIONARIO));
    }

    @Test
    void soOLoginEAsRotasTecnicasSaoPublicas() {
        assertTrue(RegrasDeAcesso.rotaPublica("POST", "/auth/login"));
        assertTrue(RegrasDeAcesso.rotaPublica("OPTIONS", "/qualquer/coisa"));
        assertTrue(RegrasDeAcesso.rotaPublica("GET", "/actuator/health"));
        assertTrue(RegrasDeAcesso.rotaPublica("GET", "/swagger-ui/index.html"));
        assertTrue(RegrasDeAcesso.rotaPublica("GET", "/v3/api-docs"));

        assertFalse(RegrasDeAcesso.rotaPublica("GET", "/auth/login"));
        assertFalse(RegrasDeAcesso.rotaPublica("POST", "/auth/logout"));
        assertFalse(RegrasDeAcesso.rotaPublica("GET", "/financeiro/acesso"));
    }

    @Test
    void prefixoDeRotaPublicaNaoAbreOutrasRotas() {
        assertFalse(RegrasDeAcesso.rotaPublica("GET", "/actuator/../financeiro/acesso"));
        assertFalse(RegrasDeAcesso.rotaPublica("GET", "/actuatorx/financeiro"));
        assertFalse(RegrasDeAcesso.rotaPublica("GET", "/swagger-ui/../financeiro/acesso"));
        assertFalse(RegrasDeAcesso.rotaPublica("POST", "/auth/login/../logout"));
    }

    @Test
    void excluirClienteEhSoDoGerenteMasConsultarContinuaLiberado() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("DELETE", "/clientes/5"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("DELETE", "/clientes/5;x=1"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("DELETE", "/clientes/%35"));
        assertTrue(RegrasDeAcesso.perfisPermitidos("GET", "/clientes/5").contains(Perfis.FUNCIONARIO));
        assertTrue(RegrasDeAcesso.perfisPermitidos("GET", "/clientes/busca").contains(Perfis.FUNCIONARIO));
    }

    @Test
    void rotaForaDaMatrizNasceRestritaAoGerente() {
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("GET", "/rota-nova"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("DELETE", "/pedidos/1"));
        assertEquals(SO_GERENTE, RegrasDeAcesso.perfisPermitidos("PUT", "/pedidos/1"));
    }
}