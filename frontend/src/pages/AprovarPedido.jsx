import { useEffect, useState } from "react";
import "../styles/AprovarPedido.css";
import ItensPedido from "../components/ItensPedido";
import {
    atualizarPedido,
    buscarClientes,
    buscarPedido,
    listarProdutos
} from "../services/api";
import { calcularValores, formatarData, moeda } from "../utils/Pedidos";
import { obterPerfil } from "../services/auth";
import { podeAcessarTela, podeCancelarPedido } from "../utils/Permissoes";

// Aprovar = PENDENTE -> CONFIRMADO | Cancelar = PENDENTE -> CANCELADO
function AprovarPedido({ idPedido, voltar }) {
    const [pedido, setPedido] = useState(null);
    const [cliente, setCliente] = useState(null);
    const [produtos, setProdutos] = useState({});
    const [carregando, setCarregando] = useState(Boolean(idPedido));
    const [salvando, setSalvando] = useState(false);
    const [erro, setErro] = useState("");
    const [sucesso, setSucesso] = useState("");

    useEffect(() => {
        if (!idPedido) return;

        setCarregando(true);
        setErro("");

        Promise.all([buscarPedido(idPedido), buscarClientes(""), listarProdutos()])
            .then(([ped, clientes, lista]) => {
                setPedido(ped);
                setCliente(clientes.find((c) => c.id === ped.idCliente) ?? null);

                const mapa = {};
                lista.forEach((p) => {
                    mapa[p.id ?? p.idProduto] = p;
                });
                setProdutos(mapa);
            })
            .catch((e) => setErro(e.message))
            .finally(() => setCarregando(false));
    }, [idPedido]);

    const itens = pedido?.itens ?? [];

    const valores = calcularValores(itens, pedido?.desconto, produtos);

    const pendente = pedido?.statusPedido === "PENDENTE";
    const numero = idPedido ? String(idPedido).padStart(3, "0") : "—";

    async function mudarStatus(novoStatus, mensagem) {
        setSalvando(true);
        setErro("");

        try {
            await atualizarPedido(idPedido, { statusPedido: novoStatus });
            setSucesso(mensagem);
            setPedido((atual) => ({ ...atual, statusPedido: novoStatus }));
        } catch (e) {
            setErro(e.message);
        } finally {
            setSalvando(false);
        }
    }

    function aprovar() {
        if (!pendente || salvando || valores.erro) return;
        if (!podeAcessarTela(obterPerfil(), "aprovarPedido")) {
            setErro("A aprovação deve ser feita pela gerente.");
            return;
        }
        mudarStatus("CONFIRMADO", `Pedido ${numero} aprovado.`);
    }

    function cancelar() {
        if (!window.confirm(`Cancelar o pedido ${numero}?`)) return;
        mudarStatus("CANCELADO", `Pedido ${numero} cancelado.`);
    }

    if (!idPedido) {
        return (
            <main className="aprovar-main">
                <p className="aprovar-aviso">Nenhum pedido selecionado.</p>
                <button className="aprovar-voltar" onClick={voltar}>Voltar</button>
            </main>
        );
    }

    return (
        <main className="aprovar-main">
            <h1 className="aprovar-titulo">Pedido Nº {numero}</h1>

            {carregando && <p className="aprovar-aviso">Carregando pedido...</p>}
            {erro && <p className="aprovar-erro" role="alert">{erro}</p>}
            {sucesso && <p className="aprovar-sucesso" role="status">{sucesso}</p>}

            {!carregando && pedido && (
                <div className="aprovar-grade">
                    <div className="aprovar-coluna">
                        <section className="aprovar-card">
                            <h2>Cliente</h2>
                            <input readOnly value={cliente?.nome ?? ""} placeholder="Nome" />
                            <input
                                readOnly
                                value={cliente?.telefones?.[0] ?? ""}
                                placeholder="Telefone"
                            />
                        </section>

                        <input
                            className="aprovar-campo"
                            readOnly
                            value={pedido.dataPedido ? `Data do pedido: ${formatarData(pedido.dataPedido)}` : ""}
                        />

                        <ItensPedido
                            itens={itens}
                            produtos={produtos}
                            observacoes={pedido.observacoes || pedido.observacao}
                        />

                        <section className="aprovar-card">
                            <h2>Valores do pedido</h2>
                            {valores.erro ? (
                                <p className="aprovar-erro" role="alert">{valores.erro}</p>
                            ) : (
                                <>
                                    <div>Subtotal de {moeda(valores.subtotal)}</div>
                                    <div>Desconto de {moeda(valores.desconto)}</div>
                                    <strong>Total a pagar {moeda(valores.total)}</strong>
                                </>
                            )}
                        </section>
                    </div>

                    <div className="aprovar-coluna">
                        <section className="aprovar-card">
                            <h2>Tipo</h2>
                            <div className="aprovar-tipo">
                                <label>
                                    <input
                                        type="checkbox"
                                        checked={pedido.formaEntrega === "RETIRADA"}
                                        readOnly
                                        disabled
                                    />
                                    Retirada
                                </label>
                                <label>
                                    <input
                                        type="checkbox"
                                        checked={pedido.formaEntrega === "ENTREGA"}
                                        readOnly
                                        disabled
                                    />
                                    Entrega
                                </label>
                            </div>
                        </section>

                        <input
                            className="aprovar-campo"
                            readOnly
                            value={
                                pedido.dataPrevista
                                    ? `${pedido.formaEntrega === "ENTREGA" ? "Entrega" : "Retirada"}: ${formatarData(pedido.dataPrevista)}`
                                    : ""
                            }
                        />

                        {!pendente && (
                            <p className="aprovar-aviso">
                                Este pedido já está {pedido.statusPedido.toLowerCase().replace("_", " ")}.
                            </p>
                        )}

                        <div className="aprovar-acoes">
                            <button
                                className="aprovar-botao aprovar-botao-ok"
                                onClick={aprovar}
                                disabled={!pendente || salvando || Boolean(valores.erro)}
                            >
                                {salvando ? "Salvando..." : "Aprovar Pedido"}
                            </button>

                    {podeCancelarPedido(obterPerfil()) && (
                                <button
                                    className="aprovar-botao aprovar-botao-cancelar"
                                    onClick={cancelar}
                                    disabled={!pendente || salvando}
                                >
                                    Cancelar
                                </button>
                            )}
                        </div>

                        <button className="aprovar-voltar" onClick={voltar}>
                            Voltar para pendentes
                        </button>
                    </div>
                </div>
            )}
        </main>
    );
}

export default AprovarPedido;