package gabicake;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.junit.jupiter.api.Test;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.service.Geocodificador;

import tools.jackson.databind.json.JsonMapper;

class GeocodificadorTest {
    private final JsonMapper mapper = JsonMapper.builder().build();

    @Test
    void exigeUmUnicoResultadoPreciso() {
        String resposta = """
            {"status":"OK","results":[{"partial_match":false,"geometry":{
              "location_type":"ROOFTOP","location":{"lat":-6.3,"lng":-39.2}}}]}
            """;
        assertEquals(new Geocodificador.Ponto(-6.3, -39.2), Geocodificador.interpretar(mapper.readTree(resposta)));
        rejeita(422, resposta.replace("false", "true"));
        rejeita(422, resposta.replace("ROOFTOP", "APPROXIMATE"));
        rejeita(422, "{\"status\":\"ZERO_RESULTS\"}");
        rejeita(422, "{\"status\":\"OK\",\"results\":[{},{}]}");
        rejeita(503, resposta.replace("-6.3", "100"));
        rejeita(503, "{\"status\":\"REQUEST_DENIED\"}");
        rejeita(503, "{}");
    }

    @Test
    void semChaveNaoConsultaProvedorNemAprovaEntrega() {
        var geo = new Geocodificador(mapper, "");
        var erro = assertThrows(ApiException.class, () -> geo.localizar("Rua A", "1", "Centro", "63000-000"));
        assertEquals(503, erro.getStatus().value());
    }

    private void rejeita(int codigo, String json) {
        var erro = assertThrows(ApiException.class, () -> Geocodificador.interpretar(mapper.readTree(json)));
        assertEquals(codigo, erro.getStatus().value());
    }
}
