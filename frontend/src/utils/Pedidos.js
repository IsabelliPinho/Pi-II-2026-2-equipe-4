// Regras compartilhadas entre as telas de pedidos.

export const STATUS_ATENDIDO = "ATENDIDO";

// Status aceitos pelo sistema: texto e classe CSS.
export const STATUS = {

    PENDENTE: { rotulo: "Pendente", classe: "status-pendente" },
    CONFIRMADO: { rotulo: "Confirmado", classe: "status-pendente" },
    EM_PRODUCAO: { rotulo: "Em produção", classe: "status-pendente" },
    PRONTO: { rotulo: "Pronto", classe: "status-pendente" },
    ENTREGUE: { rotulo: "Entregue", classe: "status-entregue" },
    ATENDIDO: {rotulo: "Atendido", classe: "status-entregue"},
    CANCELADO: { rotulo: "Cancelado", classe: "status-cancelado" },

    PENDENTE: {
        rotulo: "Pendente",
        classe: "status-pendente"
    },

    CONFIRMADO: {
        rotulo: "Confirmado",
        classe: "status-pendente"
    },

    EM_PRODUCAO: {
        rotulo: "Em produção",
        classe: "status-pendente"
    },

    PRONTO: {
        rotulo: "Pronto",
        classe: "status-pendente"
    },

    ENTREGUE: {
        rotulo: "Entregue",
        classe: "status-entregue"
    },

    ATENDIDO: {
        rotulo: "Atendido",
        classe: "status-entregue"
    },

    CANCELADO: {
        rotulo: "Cancelado",
        classe: "status-cancelado"
    }
};

// Status que não devem aparecer como pedidos pendentes.
const STATUS_FINALIZADOS = new Set([
    "ATENDIDO",
    "ENTREGUE",
    "CANCELADO"
]);

// RF007: verifica se o pedido ainda está pendente.
export const estaPendente = (status) =>
    !STATUS_FINALIZADOS.has(status);

// "2026-09-25T15:00:00" -> "25/09"
export const formatarDia = (iso) =>
    iso
        ? `${iso.slice(8, 10)}/${iso.slice(5, 7)}`
        : "—";

// "2026-09-25T15:00:00" -> "25/09/2026"
export const formatarData = (iso) =>
    iso
        ? `${iso.slice(8, 10)}/${iso.slice(5, 7)}/${iso.slice(0, 4)}`
        : "—";

// Calcula quantos dias faltam até a data prevista.
// Resultado negativo significa que o pedido está atrasado.
export function diasAte(iso) {
    if (!iso) return null;

    const hoje = new Date();
    hoje.setHours(0, 0, 0, 0);

    const alvo = new Date(
        iso.slice(0, 10) + "T00:00:00"
    );

    return Math.round(
        (alvo - hoje) / 86400000
    );
}

// RF008: identifica pedidos próximos do prazo (48 horas ou menos).
export const rotuloPrazo = (dias) => {
    if (dias === null) return "";

    if (dias < 0) return "Atrasado";
    if (dias === 0) return "Hoje";
    if (dias === 1) return "Amanhã";
    if (dias === 2) return "2 dias";

    return "";
};