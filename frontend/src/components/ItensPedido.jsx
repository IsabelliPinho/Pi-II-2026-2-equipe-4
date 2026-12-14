import "../styles/ItensPedido.css";

function Personalizacao({ item }) {
    const restricoes = item.restricoes?.trim();
    const campos = [
        ["Peso", item.peso != null ? `${Number(item.peso).toLocaleString("pt-BR")} kg` : ""],
        ["Andares", item.andar],
        ["Massa", item.tipoMassa],
        ["Recheio", item.tipoRecheio],
        ["Cobertura", item.cobertura],
        ["Tema", item.tema],
        ["Decoração", item.decoracao]
    ].filter(([, valor]) => valor?.trim());

    return (
        <>
            {restricoes ? (
                <div className="item-restricoes">
                    <strong>Restrições alimentares</strong>
                    <span>{restricoes}</span>
                </div>
            ) : (
                <div className="item-sem-informacao">
                    Restrições alimentares não informadas
                </div>
            )}

            {campos.length > 0 && (
                <dl className="item-personalizacao">
                    {campos.map(([rotulo, valor]) => (
                        <div key={rotulo}>
                            <dt>{rotulo}</dt>
                            <dd>{valor}</dd>
                        </div>
                    ))}
                </dl>
            )}
        </>
    );
}

export default function ItensPedido({ itens, produtos, observacoes, renderAcoes }) {
    return (
        <section className="itens-pedido" aria-label="Itens do pedido">
            {itens?.map((item, indice) => {
                const nome = item.nome || produtos?.[item.idProduto]?.nome || `Produto ${item.idProduto}`;
                return (
                    <article className="item-pedido" key={`${item.idProduto}-${indice}`}>
                        <div className="item-pedido-topo">
                            <strong>{item.quantidade ?? 1}× {nome}</strong>
                            {renderAcoes?.(item, indice)}
                        </div>
                        <Personalizacao item={item} />
                    </article>
                );
            })}
            {!itens?.length && <div>Nenhum item informado.</div>}
            {observacoes?.trim() && (
                <div className="item-pedido-observacoes">
                    <strong>Observações gerais</strong>
                    <div>{observacoes}</div>
                </div>
            )}
        </section>
    );
}
