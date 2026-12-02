import { estaPendente } from "./Pedidos";

// RF008: avisar quando faltar 48 horas ou menos
export const LEMBRETE_HORAS = 48;

const CHAVE_LIDOS = "gabicake.alertasLidos";

export const EVENTO_LEMBRETES = "gabicake:lembretes-lidos";

// horas de agora até a data prevista (negativo = atrasado)
export const horasAte = (iso) => (new Date(iso) - new Date()) / 3600000;

export function lerLidos() {
    try {
        return new Set(JSON.parse(localStorage.getItem(CHAVE_LIDOS) ?? "[]"));
    } catch {
        return new Set();
    }
}

export function salvarLidos(conjunto) {
    try {
        localStorage.setItem(CHAVE_LIDOS, JSON.stringify([...conjunto]));
    } catch {
        // sem localStorage: os lidos valem só até recarregar a página
    }

    // avisa a barra de navegação para recalcular o contador do sino
    window.dispatchEvent(new Event(EVENTO_LEMBRETES));
}

// Pedidos não atendidos a 48 h (ou menos) do prazo, incluindo os atrasados
export const pedidosProximos = (pedidos) =>
    pedidos.filter(
        (p) =>
            p.dataPrevista &&
            estaPendente(p.statusPedido) &&
            horasAte(p.dataPrevista) <= LEMBRETE_HORAS
    );