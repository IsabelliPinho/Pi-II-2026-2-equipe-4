import { estaPendente } from "./Pedidos";
import { obterSessao } from "../services/auth";

// RF008: avisar quando faltar 48 horas ou menos
export const LEMBRETE_HORAS = 48;

// A chave antiga era compartilhada e não identifica quem leu o aviso.
const chaveLidos = (id) => `gabicake.alertasLidos.v2.${id}`;
const memoria = new Map();

export const EVENTO_LEMBRETES = "gabicake:lembretes-lidos";

// horas de agora até a data prevista (negativo = atrasado)
export const horasAte = (iso) => (new Date(iso) - new Date()) / 3600000;

// Cada pedido guarda apenas o último prazo lido por esta conta.
export function lerLidos() {
    const id = obterSessao()?.id;
    if (id == null) return new Map();
    if (memoria.has(id)) return new Map(memoria.get(id));

    try {
        return new Map(JSON.parse(localStorage.getItem(chaveLidos(id)) ?? "[]"));
    } catch {
        return new Map();
    }
}

export function salvarLidos(lidos) {
    const id = obterSessao()?.id;
    if (id == null) return;

    try {
        localStorage.setItem(chaveLidos(id), JSON.stringify([...lidos]));
        memoria.delete(id);
    } catch {
        memoria.set(id, new Map(lidos));
    }

    window.dispatchEvent(new Event(EVENTO_LEMBRETES));
}

export const naoLido = (pedido, lidos) =>
    lidos.get(pedido.id) !== pedido.dataPrevista;

// Pedidos não atendidos a 48 h (ou menos) do prazo, incluindo os atrasados
export const pedidosProximos = (pedidos) =>
    pedidos.filter(
        (p) =>
            p.dataPrevista &&
            estaPendente(p.statusPedido) &&
            horasAte(p.dataPrevista) <= LEMBRETE_HORAS
    );