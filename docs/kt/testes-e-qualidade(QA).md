# KT de Testes e Qualidade (QA)

Este documento reúne as instruções necessárias para preparar o ambiente de testes, executar a suíte automatizada com Selenium e conduzir a regressão manual do sistema **Gabi Cake** (`v1.0`) sem depender da equipe original.

---

## 1. Estrutura de Testes no Repositório

Os testes do projeto são divididos em duas camadas distintas para manter o isolamento entre banco de dados e interface web:

* `tests_e2e/`: Suíte de testes automatizados End-to-End (E2E) escrita em **Python** com **Selenium** e **Pytest**, responsável por validar os fluxos de interface no navegador (`CT-001` a `CT-014`).
  * `tests_e2e/conftest.py`: Configuração da fixture do navegador (`webdriver.Chrome()`) que inicializa e encerra o Google Chrome automaticamente a cada caso de teste.
  * `tests_e2e/test_sistema.py`: Implementação automatizada de todos os casos de teste das suítes `ST-01`, `ST-02` e `ST-03`.
  * `tests_e2e/requirements.txt`: Lista de dependências Python necessárias para executar a automação.
* `db/tests/`: Testes automatizados internos da camada de banco de dados (migrações e integridade referencial).
* `docs/testes/`: Documentação da especificação de casos de teste e evidências de execução (utilizando exclusivamente dados sintéticos).

---

## 2. Pré-requisitos para Execução

Antes de executar os testes automatizados, certifique-se de que:

1. **O sistema está em execução:** O banco de dados (com as migrações aplicadas e o seed sintético carregado), o backend e o frontend devem estar rodando localmente (conforme descrito no guia [Subir do Zero](./subir-do-zero.md)).
2. **Google Chrome instalado:** O navegador Google Chrome deve estar instalado na máquina (o Selenium 4 gerencia automaticamente o `chromedriver` compatível).
3. **Python 3.10+ instalado:** Disponível no terminal (`python --version`).

---

## 3. Configuração do Ambiente de Testes

A partir da raiz do repositório (`Pi-II-2026-2-equipe-4`), crie e ative um ambiente virtual isolado para instalar as bibliotecas de teste sem interferir no restante do sistema:

### No Windows (PowerShell)
```powershell
python -m venv .venv_qa
.\.venv_qa\Scripts\Activate.ps1
pip install -r tests_e2e/requirements.txt
```

### No Linux / macOS (Bash)
```bash
python3 -m venv .venv_qa
source .venv_qa/bin/activate
pip install -r tests_e2e/requirements.txt
```

> **Nota:** Antes de rodar a suíte, verifique no topo do arquivo `tests_e2e/test_sistema.py` se a constante `BASE_URL` corresponde à porta local em que o frontend está servindo a aplicação (ex: `http://localhost:3000` ou `http://localhost:5173`) e se as credenciais sintéticas (`USUARIO_GERENTE` e `SENHA_GERENTE`) coincidem com o seed atual.

---

## 4. Executando os Testes Automatizados (Selenium)

Com o ambiente virtual `.venv_qa` ativado e o sistema no ar, execute o comando abaixo na raiz do projeto para rodar toda a suíte E2E:

```bash
pytest tests_e2e -v
```

### Como interpretar a saída
* O Google Chrome abrirá automaticamente em janela maximizada, executará as ações de cada caso de teste (`CT-001` a `CT-014`) e será fechado ao término de cada função.
* No terminal, cada caso bem-sucedido será exibido com o status `PASSED` em verde.
* Caso algum teste falhe (`FAILED`), o Pytest exibirá a linha exata da asserção que divergiu e o motivo da falha.

### Executar um caso de teste específico
Para rodar apenas um caso isolado durante a depuração, utilize a flag `-k` seguida do identificador do teste:

```bash
pytest tests_e2e -v -k "ct001"
```

---

## 5. Executando os Testes Manuais (Regressão)

Para realizar a verificação manual de regressão ou validar novas funcionalidades:

1. **Massa de Dados Sintética:** Utilize exclusivamente os usuários e registros fictícios carregados pelo seed do Marco Final (documentados no KT de Banco de Dados — *Carregar o seed*). Nunca utilize dados pessoais reais.
2. **Roteiro de Casos de Teste:** Siga os passos e resultados esperados descritos nas especificações de teste (`CT-001` a `CT-014`), organizados nas três suítes principais:
   * **ST-01 (Autenticação e Controle de Clientes):** Login, mensagens genéricas de erro, bloqueio por tentativas consecutivas, cadastro sem duplicidade e busca de clientes.
   * **ST-02 (Montagem, Carrinho e Aprovação de Pedidos):** Personalização de bolos, validação de carrinho vazio, consultas por data/período e leitura de alertas de vencimento.
   * **ST-03 (Validação de Regras de Negócio):** Cancelamento de pedidos pendentes, validação de campos obrigatórios de contato, acesso à planilha financeira externa e regras de entrega/retirada.
3. **Registro de Defeitos e Evidências:** Qualquer divergência entre o resultado obtido e o resultado esperado reprova o caso de teste e deve gerar uma *Issue* no repositório com o print da tela (contendo apenas dados sintéticos) salvo no padrão `CT-XXX-En`.