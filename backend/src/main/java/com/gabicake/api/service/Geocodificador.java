package com.gabicake.api.service;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.gabicake.api.exception.ApiException;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class Geocodificador {
    public record Ponto(double latitude, double longitude) {}

    private final HttpClient cliente = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final ObjectMapper mapper;
    private final String chave;

    public Geocodificador(ObjectMapper mapper, @Value("${APP_GEOCODING_KEY:}") String chave) {
        this.mapper = mapper;
        this.chave = chave;
    }

    public Ponto localizar(String rua, String numero, String bairro, String cep) {
        if (chave.isBlank()) throw indisponivel();
        String endereco = rua + ", " + numero + ", " + bairro;
        String url = "https://maps.googleapis.com/maps/api/geocode/json?address=" + codificar(endereco)
                + "&components=" + codificar("country:BR|postal_code:" + cep) + "&key=" + codificar(chave);
        HttpRequest pedido = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(5)).GET().build();
        try {
            var resposta = cliente.send(pedido, HttpResponse.BodyHandlers.ofString());
            if (resposta.statusCode() != 200) throw indisponivel();
            return interpretar(mapper.readTree(resposta.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw indisponivel();
        } catch (IOException | JacksonException e) {
            throw indisponivel();
        }
    }

    public static Ponto interpretar(JsonNode resposta) {
        if (resposta == null) throw indisponivel();
        String status = resposta.path("status").asString("");
        if ("ZERO_RESULTS".equals(status)) throw impreciso();
        if (!"OK".equals(status)) throw indisponivel();
        var resultados = resposta.path("results");
        if (!resultados.isArray() || resultados.size() != 1) throw impreciso();
        var resultado = resultados.get(0);
        var geometria = resultado.path("geometry");
        String tipo = geometria.path("location_type").asString("");
        if (resultado.path("partial_match").asBoolean(false)
                || !("ROOFTOP".equals(tipo) || "RANGE_INTERPOLATED".equals(tipo))) throw impreciso();
        var ponto = geometria.path("location");
        double lat = ponto.path("lat").asDouble(Double.NaN);
        double lon = ponto.path("lng").asDouble(Double.NaN);
        if (!Double.isFinite(lat) || Math.abs(lat) > 90 || !Double.isFinite(lon) || Math.abs(lon) > 180) {
            throw indisponivel();
        }
        return new Ponto(lat, lon);
    }

    private static String codificar(String valor) {
        return URLEncoder.encode(valor, StandardCharsets.UTF_8);
    }

    private static ApiException impreciso() {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "ENDERECO_IMPRECISO",
                "Confira o endereço ou selecione a retirada na loja.");
    }

    private static ApiException indisponivel() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "LOCALIZACAO_INDISPONIVEL",
                "Não foi possível verificar a distância. Tente novamente ou selecione a retirada.");
    }
}
