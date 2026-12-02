import "../styles/PedidoRealizado.css";

function formatarQuando(iso) {
    if (!iso) return "";

    const data = new Date(iso);
    if (Number.isNaN(data.getTime())) return "";

    const dia = data.toLocaleDateString("pt-BR");
    const hora = data.toLocaleTimeString("pt-BR", {
        hour: "2-digit",
        minute: "2-digit"
    });

    return `${dia} às ${hora}`;
}

function PedidoRealizado({ pedido, voltarPedido }) {
    const numero = pedido?.id ? `#${String(pedido.id).padStart(3, "0")}` : "";
    const quando = formatarQuando(pedido?.dataPrevista);
    const ehEntrega = pedido?.formaEntrega === "ENTREGA";

    return (
        <div className="pedido-realizado-container">
            <header className="pedido-realizado-header">
                <button
                    type="button"
                    className="botao-fechar-realizado"
                    onClick={voltarPedido}
                    aria-label="Fechar"
                >
                    ×
                </button>
            </header>

            <main className="pedido-realizado-conteudo">
                <div className="pedido-realizado-coluna">
                    <div className="circulo-pedido-realizado">
                        <h1>Pedido Realizado!</h1>
                        <h2>Aguardar Confirmação</h2>
                    </div>

                    <section className="pedido-realizado-resumo" role="status">
                        <p className="pedido-realizado-destaque">
                            {numero ? `Pedido ${numero}` : "Pedido"} registrado com sucesso.
                        </p>

                        {quando && (
                            <p>
                                {ehEntrega ? "Entrega" : "Retirada"} prevista para {quando}.
                            </p>
                        )}

                        <p>A Gabriela vai confirmar o seu pedido.</p>

                        <button
                            type="button"
                            className="pedido-realizado-novo"
                            onClick={voltarPedido}
                        >
                            Fazer novo pedido
                        </button>
                    </section>
                </div>
            </main>
        </div>
    );
}

export default PedidoRealizado;