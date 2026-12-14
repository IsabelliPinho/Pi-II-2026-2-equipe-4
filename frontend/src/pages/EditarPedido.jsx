import { useEffect, useState } from "react";
import "../styles/EditarPedido.css";
import { estaPendente } from "../utils/Pedidos";
import {atualizarPedido, buscarPedido } from "../services/api";

function hojeIso() {
    const d = new Date();
    const mes = String(d.getMonth() + 1).padStart(2, "0");
    const dia = String(d.getDate()).padStart(2, "0");
    return `${d.getFullYear()}-${mes}-${dia}`;
}

function formatarCep(valor){
    const numeros = valor.replace(/\D/g, "").slice(0, 8);
    return numeros.length > 5 ? `${numeros.slice(0, 5)}-${numeros.slice(5)}` : numeros;
}

//RF004: altera data, horario, forma de entrega e endereço de um pedido ja registrado
function EditarPedido({idPedido, voltar}){
    const [carregando, setCarregando] = useState(Boolean(idPedido));
    const [encerrado, setEncerrado] = useState(false);
    const [salvando, setSalvando] = useState(false);
    const [erro, setErro] = useState("");
    const [sucesso, setSucesso] = useState("");

    const [dataOriginal, setDataOriginal] = useState("");
    const [data, setData] = useState("");
    const [hora, setHora] = useState("15:00");
    const [forma, setForma] = useState("RETIRADA");
    const [rua, setRua] = useState("");
    const [numCasa, setNumCasa] = useState("");
    const [bairro, setBairro] = useState("");
    const [cep, setCep] = useState("");

 useEffect(() => {
        if (!idPedido) return;

        setCarregando(true);
        buscarPedido(idPedido)
            .then((ped) => {
                setEncerrado(!estaPendente(ped.statusPedido));
                const dia = ped.dataPrevista?.slice(0, 10) ?? "";
                setDataOriginal(dia);
                setData(dia);
                setHora(ped.dataPrevista?.slice(11, 16) || "15:00");
                setForma(ped.formaEntrega ?? "RETIRADA");
                setRua(ped.entregaRua ?? "");
                setNumCasa(ped.entregaNumCasa ?? "");
                setBairro(ped.entregaBairro ?? "");
                setCep(ped.entregaCep ?? "");
            })
            .catch((e) => setErro(e.message))
            .finally(() => setCarregando(false));
    }, [idPedido]);

    async function salvar(evento) {
        evento.preventDefault();
        if (salvando || encerrado) return;

        setErro("");
        setSucesso("");

        if (!data || !hora) {
            setErro("Informe a data e o horário previstos.");
            return;
        }

        // só barra data passada se a gerente realmente mudou a data
        if (data !== dataOriginal && data < hojeIso()) {
            setErro("A data prevista não pode ser anterior a hoje.");
            return;
        }

        const alteracoes = {
            dataPrevista: `${data}T${hora}:00`,
            formaEntrega: forma
        };

        if (forma === "ENTREGA") {
            if (!rua.trim() || !numCasa.trim() || !bairro.trim() || !cep.trim()) {
                setErro("Para entrega, preencha rua, número, bairro e CEP.");
                return;
            }

            if (!/^\d{5}-\d{3}$/.test(cep)) {
                setErro("Informe o CEP no formato 00000-000.");
                return;
            }

            alteracoes.entregaRua = rua.trim();
            alteracoes.entregaNumCasa = numCasa.trim();
            alteracoes.entregaBairro = bairro.trim();
            alteracoes.entregaCep = cep;
        }

        setSalvando(true);

        try {
            await atualizarPedido(idPedido, alteracoes);
            setDataOriginal(data);
            setSucesso("Pedido atualizado com sucesso.");
        } catch (e) {
            // os dados anteriores continuam no banco (RF004, fluxo alternativo)
            setErro(`Não foi possível salvar as alterações: ${e.message}`);
        } finally {
            setSalvando(false);
        }
    }

    return (
        <main className="editar-main">
            <h1 className="editar-titulo">
                Editar Pedido {idPedido ? `#${String(idPedido).padStart(3, "0")}` : ""}
            </h1>

            {!idPedido && (
                <p className="editar-aviso">Nenhum pedido selecionado.</p>
            )}

            {carregando && <p className="editar-aviso">Carregando...</p>}

            {idPedido && !carregando && encerrado && (
                <div className="editar-aviso">
                    <p>Pedido encerrado. Apenas consulta.</p>
                    <button type="button" className="editar-voltar" onClick={voltar}>Voltar</button>
                </div>
            )}

            {idPedido && !carregando && !encerrado && (
                <form className="editar-card" onSubmit={salvar}>
                    <div className="editar-linha">
                        <label className="editar-campo">
                            Data prevista
                            <input
                                type="date"
                                value={data}
                                onChange={(e) => setData(e.target.value)}
                            />
                        </label>

                        <label className="editar-campo">
                            Horário
                            <input
                                type="time"
                                value={hora}
                                onChange={(e) => setHora(e.target.value)}
                            />
                        </label>
                    </div>

                    <fieldset className="editar-campo">
                        <legend>Forma de atendimento</legend>

                        <label className="editar-radio">
                            <input
                                type="radio"
                                name="forma"
                                checked={forma === "RETIRADA"}
                                onChange={() => setForma("RETIRADA")}
                            />
                            Retirada
                        </label>

                        <label className="editar-radio">
                            <input
                                type="radio"
                                name="forma"
                                checked={forma === "ENTREGA"}
                                onChange={() => setForma("ENTREGA")}
                            />
                            Entrega
                        </label>
                    </fieldset>

                    {forma === "ENTREGA" && (
                        <>
                            <label className="editar-campo">
                                Rua
                                <input value={rua} onChange={(e) => setRua(e.target.value)} />
                            </label>

                            <div className="editar-linha">
                                <label className="editar-campo">
                                    Número
                                    <input
                                        value={numCasa}
                                        onChange={(e) => setNumCasa(e.target.value)}
                                    />
                                </label>

                                <label className="editar-campo">
                                    Bairro
                                    <input
                                        value={bairro}
                                        onChange={(e) => setBairro(e.target.value)}
                                    />
                                </label>
                            </div>

                            <label className="editar-campo">
                                CEP
                                <input
                                    value={cep}
                                    placeholder="00000-000"
                                    onChange={(e) => setCep(formatarCep(e.target.value))}
                                />
                            </label>
                        </>
                    )}

                    {erro && <p className="editar-erro" role="alert">{erro}</p>}
                    {sucesso && <p className="editar-sucesso" role="status">{sucesso}</p>}

                    <div className="editar-botoes">
                        <button type="button" className="editar-voltar" onClick={voltar}>
                            Voltar
                        </button>

                        <button type="submit" className="editar-salvar" disabled={salvando}>
                            {salvando ? "Salvando..." : "Salvar"}
                        </button>
                    </div>
                </form>
            )}
        </main>
    );
}

export default EditarPedido;