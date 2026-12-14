import { useState } from "react";
import "../styles/DadosCliente.css";
import { agoraNaLoja, calcularValores, moeda } from "../utils/Pedidos";
import { ApiError, buscarClientes, cadastrarCliente, verificarEntrega } from "../services/api";

function DadosCliente({ itens, voltarCarrinho, confirmarContato }) {
    const [data, setData] = useState("");
    const [hora, setHora] = useState("");
    const [desconto, setDesconto] = useState("");
    const valores = calcularValores(itens, desconto);
    const hoje = agoraNaLoja().slice(0, 10);
    const [nome, setNome] = useState("");
    const [telefone, setTelefone] = useState("");
    const [rua, setRua] = useState("");
    const [numCasa, setNumCasa] = useState("");
    const [bairro, setBairro] = useState("");
    const [cep, setCep] = useState("");
    const [erro, setErro] = useState("");
    const [clienteExistente, setClienteExistente] = useState(null);
    const [carregando, setCarregando] = useState(false);
    const [formaEntrega, setFormaEntrega] = useState("RETIRADA");
    const [foraDoRaio, setForaDoRaio] = useState("");

    function formatarTelefone(valor) {
        const numeros = valor.replace(/\D/g, "").slice(0, 11);

        if (numeros.length <= 2) {
            return numeros.length ? `(${numeros}` : "";
        }

        if (numeros.length <= 6) {
            return `(${numeros.slice(0, 2)}) ${numeros.slice(2)}`;
        }

        if (numeros.length <= 10) {
            return `(${numeros.slice(0, 2)}) ${numeros.slice(2, 6)}-${numeros.slice(6)}`;
        }

        return `(${numeros.slice(0, 2)}) ${numeros.slice(2, 7)}-${numeros.slice(7)}`;
    }

    function formatarCep(valor) {
        const numeros = valor.replace(/\D/g, "").slice(0, 8);

        if (numeros.length > 5) {
            return `${numeros.slice(0, 5)}-${numeros.slice(5)}`;
        }

        return numeros;
    }

    // RF005: dados de atendimento enviados junto com o cliente
    function montarEntrega() {
        return {
            formaEntrega,
            dataPrevista: `${data}T${hora}:00`,
            desconto: valores.desconto / 100,
            rua: rua.trim(),
            numCasa: numCasa.trim(),
            bairro: bairro.trim(),
            cep: formatarCep(cep)
        };
    }

    // RF011: retorna true se o pedido pode seguir
    async function entregaPermitida() {
        if (formaEntrega !== "ENTREGA") return true;

        let verificacao;

        try {
            verificacao = await verificarEntrega({
                cep: formatarCep(cep),
                bairro: bairro.trim(),
                rua: rua.trim(),
                numCasa: numCasa.trim()
            });
        } catch {
            setErro(
                "Não foi possível verificar a disponibilidade da entrega. " +
                "Confira o endereço ou escolha retirada."
            );
            return false;
        }

        if (!verificacao?.disponivel) {
            setForaDoRaio(
                verificacao?.mensagem ||
                "Entrega indisponível para este endereço. Recomenda-se a retirada."
            );
            return false;
        }

        return true;
    }

    async function handleConfirmar(event) {
        event.preventDefault();

        if (carregando) return;

        setErro("");
        setForaDoRaio("");

        if (!data || !hora || `${data}T${hora}` <= agoraNaLoja()) {
            setErro("Escolha uma data e um horário futuros no horário da loja.");
            return;
        }
        if (valores.erro) return;

        const telefoneNumeros = telefone.replace(/\D/g, "");
        const cepFormatado = formatarCep(cep);

        if (!nome.trim()) {
            setErro("Informe seu nome completo.");
            return;
        }

        if (telefoneNumeros.length < 10 || telefoneNumeros.length > 11) {
            setErro("Informe um telefone com DDD válido.");
            return;
        }

        if (!rua.trim()) {
            setErro("Informe o nome da rua.");
            return;
        }

        if (!numCasa.trim()) {
            setErro("Informe o número da casa.");
            return;
        }

        if (!bairro.trim()) {
            setErro("Informe seu bairro.");
            return;
        }

        if (!/^\d{5}-\d{3}$/.test(cepFormatado)) {
            setErro("Informe um CEP válido no formato 00000-000.");
            return;
        }

        if (typeof confirmarContato !== "function") {
            setErro("A função de confirmação não foi configurada.");
            return;
        }

        const dadosCliente = {
            nome: nome.trim(),
            telefones: [formatarTelefone(telefone)],
            rua: rua.trim(),
            numCasa: numCasa.trim(),
            bairro: bairro.trim(),
            cep: cepFormatado,
        };

        try {
            setCarregando(true);

            if (!(await entregaPermitida())) return;

            const resultado = clienteExistente ?? await cadastrarCliente(dadosCliente);

            if (!resultado?.id) {
                throw new Error(
                    "A API não retornou o ID do cliente cadastrado."
                );
            }

            // Se a loja recusar o prazo, permita corrigir sem repetir o cadastro.
            setClienteExistente(resultado);
            await confirmarContato(resultado, montarEntrega());
        } catch (error) {
            console.error("Erro ao confirmar contato:", error);

            setErro(
                error.message ||
                "Não foi possível concluir a operação. Tente novamente."
            );

            if (error instanceof ApiError && error.codigo === "DUPLICATE_CLIENT") {
                try {
                    const [telefoneCadastrado] = dadosCliente.telefones;
                    const resultados = await buscarClientes(telefoneCadastrado);
                    const correspondencias = resultados.filter((cliente) =>
                        cliente.telefones.includes(telefoneCadastrado) &&
                        cliente.nome.trim().toLowerCase() === dadosCliente.nome.toLowerCase()
                    );
                    if (correspondencias.length === 1) {
                        setClienteExistente(correspondencias[0]);
                    }
                } catch (erroBusca) {
                    setErro(`${error.message} ${erroBusca.message}`);
                }
            }
        } finally {
            setCarregando(false);
        }
    }

    return (
        <div className="dados-cliente">
            <header className="dados-cliente-header">
                <button
                    type="button"
                    className="dados-cliente-fechar"
                    onClick={voltarCarrinho}
                    aria-label="Fechar"
                    disabled={carregando}
                >
                    ×
                </button>
            </header>

            <div className="dados-cliente-progresso">
                Quase lá...
            </div>

            <main className="dados-cliente-conteudo">
                <div className="dados-cliente-titulo">
                    <div className="dados-cliente-icone">
                        <span className="dados-cliente-cabeca" />
                        <span className="dados-cliente-corpo" />
                    </div>

                    <h1>Dados pra contato</h1>
                </div>

                <form
                    className="dados-cliente-formulario"
                    onSubmit={handleConfirmar}
                >
                    <div className="dados-cliente-campo">
                        <label htmlFor="nome">Nome</label>
                        <input
                            id="nome"
                            type="text"
                            value={nome}
                            onChange={(e) => {
                                setNome(e.target.value);
                                setClienteExistente(null);
                            }}
                            required
                            disabled={carregando}
                        />
                    </div>

                    <div className="dados-cliente-campo">
                        <label htmlFor="telefone">Telefone</label>
                        <input
                            id="telefone"
                            type="tel"
                            value={telefone}
                            onChange={(e) => {
                                setTelefone(formatarTelefone(e.target.value));
                                setClienteExistente(null);
                            }}
                            maxLength={16}
                            required
                            disabled={carregando}
                        />
                    </div>

                    <div className="dados-cliente-campo">
                        <label htmlFor="rua">Endereço</label>
                        <input
                            id="rua"
                            type="text"
                            value={rua}
                            onChange={(e) => setRua(e.target.value)}
                            required
                            disabled={carregando}
                        />
                    </div>

                    <div className="dados-cliente-campo dados-cliente-campo-extra">
                        <label htmlFor="numCasa">Número</label>
                        <input
                            id="numCasa"
                            type="text"
                            value={numCasa}
                            onChange={(e) => setNumCasa(e.target.value)}
                            required
                            disabled={carregando}
                        />
                    </div>

                    <div className="dados-cliente-campo dados-cliente-campo-extra">
                        <label htmlFor="bairro">Bairro</label>
                        <input
                            id="bairro"
                            type="text"
                            value={bairro}
                            onChange={(e) => setBairro(e.target.value)}
                            required
                            disabled={carregando}
                        />
                    </div>

                    <div className="dados-cliente-campo dados-cliente-campo-extra">
                        <label htmlFor="cep">CEP</label>
                        <input
                            id="cep"
                            type="text"
                            value={cep}
                            onChange={(e) => setCep(formatarCep(e.target.value))}
                            maxLength={9}
                            required
                            disabled={carregando}
                        />
                    </div>
                    
                    <fieldset className="dados-cliente-forma">
                        <legend>Como você quer receber?</legend>

                        <label>
                            <input
                                type="radio"
                                name="formaEntrega"
                                checked={formaEntrega === "RETIRADA"}
                                onChange={() => {
                                    setFormaEntrega("RETIRADA");
                                    setForaDoRaio("");
                                }}
                                disabled={carregando}
                            />
                            Retirada na loja
                        </label>

                        <label>
                            <input
                                type="radio"
                                name="formaEntrega"
                                checked={formaEntrega === "ENTREGA"}
                                onChange={() => setFormaEntrega("ENTREGA")}
                                disabled={carregando}
                            />
                            Entrega no endereço acima
                        </label>
                    </fieldset>

                    <fieldset className="dados-cliente-data" disabled={carregando}>
                        <legend>
                            {formaEntrega === "ENTREGA" ? "Entrega" : "Retirada"} · horário da loja
                        </legend>
                        <label>
                            Data
                            <input
                                id="data-prevista"
                                type="date"
                                min={hoje}
                                max="9999-12-31"
                                value={data}
                                onChange={(e) => {
                                    setData(e.target.value);
                                    setErro("");
                                }}
                                required
                            />
                        </label>
                        <label>
                            Horário
                            <input
                                id="hora-prevista"
                                type="time"
                                value={hora}
                                onChange={(e) => {
                                    setHora(e.target.value);
                                    setErro("");
                                }}
                                required
                            />
                        </label>
                    </fieldset>

                    <section className="dados-cliente-valores" aria-label="Valores do pedido">
                        {valores.subtotal != null && (
                            <div>Subtotal <span>{moeda(valores.subtotal)}</span></div>
                        )}
                        <div>
                            <label htmlFor="desconto">Desconto em R$ (opcional)</label>
                            <input
                                id="desconto"
                                type="text"
                                inputMode="decimal"
                                placeholder="0,00"
                                value={desconto}
                                onChange={(e) => setDesconto(e.target.value)}
                                disabled={carregando}
                                aria-invalid={Boolean(valores.erro)}
                            />
                        </div>
                        {valores.erro ? (
                            <p className="dados-cliente-erro" role="alert">{valores.erro}</p>
                        ) : (
                            <div aria-live="polite">
                                <strong>Total a pagar</strong>
                                <strong>{moeda(valores.total)}</strong>
                            </div>
                        )}
                    </section>

                    {foraDoRaio && (
                        <div className="dados-cliente-aviso" role="alert">
                            <p>{foraDoRaio}</p>
                            <button
                                type="button"
                                onClick={() => {
                                    setFormaEntrega("RETIRADA");
                                    setForaDoRaio("");
                                }}
                            >
                                Trocar para retirada
                            </button>
                        </div>
                    )}

                    {erro && (
                        <p className="dados-cliente-erro" role="alert">
                            {erro}
                        </p>
                    )}

                    <button
                        type="submit"
                        className="dados-cliente-confirmar"
                        disabled={carregando || Boolean(valores.erro)}
                    >
                        {carregando ? "Processando..." : clienteExistente
                            ? "Usar cadastro existente"
                            : "Confirmar Contato"}
                    </button>
                </form>
            </main>
        </div>
    );
}

export default DadosCliente;