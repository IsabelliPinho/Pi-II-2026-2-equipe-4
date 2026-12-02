
import { useEffect, useState } from "react";
import { obterAcessoFinanceiro } from "../services/api";

import "../styles/ControleFinanceiro.css";

function ControleFinanceiro() {
    const [urlPlanilha, setUrlPlanilha] = useState("");
    const [erroApi, setErroApi] = useState("");
    const [carregandoApi, setCarregandoApi] = useState(true);
    const [tentativa, setTentativa] = useState(0);

    // RF010: consulta o acesso à planilha financeira no backend.
    useEffect(() => {
        let ativo = true;

        async function carregarFinanceiro() {
            setCarregandoApi(true);
            setErroApi("");
            setUrlPlanilha("");

            try {
                const resposta = await obterAcessoFinanceiro();
                const url = resposta?.url;

                if (!url || typeof url !== "string") {
                    throw new Error(
                        "O backend não retornou o endereço da planilha financeira."
                    );
                }

                // Valida o endereço retornado pelo backend.
                let endereco;

                try {
                    endereco = new URL(url);
                } catch {
                    throw new Error(
                        "O endereço da planilha retornado pelo backend é inválido."
                    );
                }

                // Aceita somente endereços HTTP ou HTTPS.
                if (
                    endereco.protocol !== "https:" &&
                    endereco.protocol !== "http:"
                ) {
                    throw new Error(
                        "O endereço da planilha não utiliza um protocolo válido."
                    );
                }

                if (ativo) {
                    setUrlPlanilha(endereco.href);
                }

            } catch (erro) {
                if (ativo) {
                    setErroApi(
                        erro.message ||
                        "Não foi possível acessar o controle financeiro."
                    );
                }

            } finally {
                if (ativo) {
                    setCarregandoApi(false);
                }
            }
        }

        carregarFinanceiro();

        return () => {
            ativo = false;
        };
    }, [tentativa]);

    // Tenta consultar novamente o acesso financeiro.
    function tentarNovamente() {
        setTentativa((atual) => atual + 1);
    }

    return (
        <main className="controle-financeiro">

            <section className="painel-financeiro painel-nova-categoria">

                <h1>Controle Financeiro</h1>

                <p>
                    Acesse a planilha financeira da loja para registrar
                    e consultar receitas, despesas, preços de ingredientes
                    e demais movimentações financeiras.
                </p>

                {/* CARREGAMENTO */}
                {carregandoApi && (
                    <p
                        className="mensagem-financeiro"
                        role="status"
                    >
                        Consultando acesso à planilha financeira...
                    </p>
                )}

                {/* ERRO */}
                {!carregandoApi && erroApi && (
                    <div
                        className="erro-financeiro"
                        role="alert"
                    >
                        <p>{erroApi}</p>

                        <button
                            type="button"
                            onClick={tentarNovamente}
                        >
                            Tentar novamente
                        </button>
                    </div>
                )}

                {/* ACESSO À PLANILHA */}
                {!carregandoApi && !erroApi && urlPlanilha && (
                    <div className="acesso-planilha">

                        <p>
                            A planilha financeira está disponível.
                        </p>

                        <a
                            className="link-planilha"
                            href={urlPlanilha}
                            target="_blank"
                            rel="noopener noreferrer"
                        >
                            Abrir planilha financeira
                        </a>

                        <p className="mensagem-financeiro">
                            Os registros e as alterações financeiras
                            são realizados diretamente na planilha externa.
                        </p>

                    </div>
                )}

            </section>

        </main>
    );
}

export default ControleFinanceiro;
