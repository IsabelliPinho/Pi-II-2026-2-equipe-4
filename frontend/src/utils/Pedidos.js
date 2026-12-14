// Regras compartilhadas entre as telas de pedidos.

export const STATUS_ATENDIDO = "ATENDIDO";

// Status aceitos pelo sistema: texto e classe CSS.
export const STATUS = {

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

// A API fornece data local, com horário nos prazos de entrega e retirada.
export function formatarData(iso) {
    if (!iso) return "—";
    const dia = `${iso.slice(8, 10)}/${iso.slice(5, 7)}/${iso.slice(0, 4)}`;
    return iso.includes("T") ? `${dia} às ${iso.slice(11, 16)}` : dia;
}

// A data combinada com a loja é enviada sem conversão para UTC.
const relogioLoja = new Intl.DateTimeFormat("pt-BR", {
    timeZone: "America/Fortaleza", year: "numeric", month: "2-digit", day: "2-digit",
    hour: "2-digit", minute: "2-digit", hourCycle: "h23"
});

export function agoraNaLoja() {
    const partes = Object.fromEntries(
        relogioLoja.formatToParts(new Date()).map(({ type, value }) => [type, value])
    );
    return `${partes.year}-${partes.month}-${partes.day}T${partes.hour}:${partes.minute}`;
}

export const moeda = (centavos) =>
    (centavos / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });

// Valores em centavos. Itens já gravados preservam o valor calculado pela API.
export function valorDaLinha(item, produtos) {
    if (item.valorItem != null) return Math.round(Number(item.valorItem) * 100);
    const produto = produtos ? produtos[item.idProduto] : item;
    if (produto?.preco == null || !["KG", "UN", "CENTO"].includes(produto.unidade)) return NaN;
    const centavos = Math.round(Number(produto.preco) * 100);
    const quantidade = Number(item.quantidade ?? 1);
    // Pedidos antigos sem peso registrado usam uma unidade de preço por item.
    const gramas = produto.unidade === "KG" ? Math.round(Number(item.peso ?? 1) * 1000) : 1000;
    if (!Number.isInteger(quantidade) || quantidade < 1 || gramas < 1) return NaN;
    const valor = centavos * quantidade * gramas;
    return Number.isSafeInteger(valor) ? Math.round(valor / 1000) : NaN;
}

export function calcularValores(itens, desconto, produtos) {
    let subtotal = 0;
    for (const item of itens) {
        const linha = valorDaLinha(item, produtos);
        if (!Number.isSafeInteger(linha) || linha < 0 || !Number.isSafeInteger(subtotal + linha)) {
            return { erro: "Valor indisponível. Confira o preço e a quantidade dos itens." };
        }
        subtotal += linha;
    }

    const valor = String(desconto ?? "").trim() || "0";
    if (!/^\d{1,8}([,.]\d{1,2})?$/.test(valor)) {
        return { subtotal, erro: "Informe um desconto em reais, como 10,50." };
    }
    const centavos = Math.round(Number(valor.replace(",", ".")) * 100);
    if (centavos > subtotal) {
        return { subtotal, erro: "O desconto não pode ser maior que o subtotal." };
    }

    return { subtotal, desconto: centavos, total: subtotal - centavos };
}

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