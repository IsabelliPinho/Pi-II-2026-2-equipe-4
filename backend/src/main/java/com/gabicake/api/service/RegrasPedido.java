package com.gabicake.api.service;

import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.gabicake.api.entity.ConfiguracaoLojaEntity;
import com.gabicake.api.entity.ItemPedidoEntity;
import com.gabicake.api.entity.PedidoEntity;
import com.gabicake.api.exception.ApiException;
import com.gabicake.api.repository.ConfiguracaoLojaRepository;

@Service
public class RegrasPedido {
    private static final Set<String> BAIRROS = Set.of("centro", "planalto", "fatima i", "sao vicente");
    private final ConfiguracaoLojaRepository lojas;
    private final Geocodificador geocodificador;
    private final Set<Integer> produtosComPrazo;

    public RegrasPedido(ConfiguracaoLojaRepository lojas, Geocodificador geocodificador,
                        @Value("${APP_PRODUTOS_ANTECEDENCIA:}") Set<Integer> produtosComPrazo) {
        this.lojas = lojas;
        this.geocodificador = geocodificador;
        this.produtosComPrazo = produtosComPrazo;
    }

    public void validarPrazo(PedidoEntity pedido, LocalDateTime agora) {
        LocalDateTime prevista = pedido.getDataPrevista();
        if (prevista == null || prevista.getYear() > 9999 || prevista.isBefore(agora)) {
            throw ApiException.validacao("Informe data e horário previstos válidos, a partir de agora.");
        }
        if (pedido.getItens().stream().noneMatch(this::exigePreparo)) return;
        int horas = lojas.buscarConfiguracao().map(ConfiguracaoLojaEntity::getAntecedenciaMinimaHoras).orElse(0);
        if (prevista.isBefore(agora.plusHours(horas))) {
            throw ApiException.conflito("Este pedido exige antecedência mínima de " + horas + " hora(s).");
        }
    }

    private boolean exigePreparo(ItemPedidoEntity i) {
        return produtosComPrazo.contains(i.getProduto().getId()) || i.getPeso() != null
                || informado(i.getTema()) || informado(i.getTipoMassa()) || informado(i.getTipoRecheio())
                || informado(i.getAndar()) || informado(i.getCobertura()) || informado(i.getDecoracao())
                || informado(i.getRestricoes());
    }

    private static boolean informado(String texto) {
        return texto != null && !texto.isBlank();
    }

    public boolean atende(String rua, String numero, String bairro, String cep) {
        if (rua == null || numero == null || bairro == null || cep == null) {
            throw ApiException.validacao("Informe rua, número, bairro e CEP para entrega.");
        }
        var loja = lojas.buscarConfiguracao().orElse(null);
        if (loja == null || loja.getLatitude() == null) {
            String nome = Normalizer.normalize(bairro, Normalizer.Form.NFD)
                    .replaceAll("\\p{M}+", "").replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
            // Sem geocodificação, restringir a área à faixa local e aos bairros da loja.
            // Um bairro homônimo em outro CEP não comprova cobertura.
            return cep.matches("63700-[0-9]{3}") && BAIRROS.contains(nome.trim());
        }
        var destino = geocodificador.localizar(rua, numero, bairro, cep);
        double distancia = distanciaKm(loja.getLatitude().doubleValue(), loja.getLongitude().doubleValue(), destino);
        return distancia <= loja.getRaioEntregaKm().doubleValue();
    }

    // Fórmula de Haversine. A decisão usa a distância em linha reta sem arredondamento.
    private static double distanciaKm(double latitude, double longitude, Geocodificador.Ponto destino) {
        double meiaLat = Math.toRadians(destino.latitude() - latitude) / 2;
        double meiaLon = Math.toRadians(destino.longitude() - longitude) / 2;
        double a = Math.pow(Math.sin(meiaLat), 2) + Math.cos(Math.toRadians(latitude))
                * Math.cos(Math.toRadians(destino.latitude())) * Math.pow(Math.sin(meiaLon), 2);
        return 2 * 6371.0088 * Math.asin(Math.sqrt(Math.min(1, a)));
    }
}
