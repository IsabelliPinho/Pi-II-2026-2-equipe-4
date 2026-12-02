# Documentação de Interface e Design System — Gabi Cake

## 1. Visão Geral e Referências
Este documento apresenta os padrões visuais, a biblioteca de componentes, a organização do protótipo no Figma e as diretrizes de manutenção da interface do sistema da **Gabi Cake**, projetado para a operação administrativa da **Gerente (Gabriela)**.

* **Repositório / Caminho:** `Pi-II-2026-2-equipe-4/docs/kt/interface.md`
* **Protótipo no Figma:** `https://www.figma.com/design/iORYQGu0hxchBwuklJR4Ui/Sistema_Confeitaria?node-id=0-1&t=3KpbUxfLNUABWsKA-1`
---

## 2. Padrões Visuais

### 2.1 Paleta de Cores

| Papel / Categoria | Referência Visual | Código Hex | Uso Principal |
| :--- | :--- | :--- | :--- |
| **Primária** | Marrom escuro / institucional | `#5C2E2E` | Barra de navegação superior, identidade principal e ações primárias |
| **Secundária** | Rosa pastel / suave | `#F4B8C4` | Destaques, superfícies de apoio e elementos decorativos suaves |
| **Fundo Base** | Off-white / creme claro | `#FAF7F5`  | Fundo geral das telas e áreas de conteúdo |
| **Texto Principal** | Marrom profundo / grafite escuro | `#2D1B1B`  | Títulos, rótulos, textos de tabela e conteúdos principais |
| **Confirmação / Sucesso** | Verde suave | `#4ADE80` | Feedback de ações concluídas e estados positivos |
| **Alerta / Prazo (48h)** | Amarelo / âmbar | `#FACC15`  | Lembretes de prazo próximo (janela de 48h) e avisos de atenção |
| **Erro / Bloqueio / Cancelamento** | Vermelho | `#DC2626`  | Mensagens de erro, bloqueio temporário de acesso e ações destrutivas |

### 2.2 Tipografia e Hierarquia
* **Família Tipográfica Principal:** `Poppins`
* **Hierarquia Recomendada:**
  * **Título de Tela / Destaque:** `24px` — `Bold` / `SemiBold`
  * **Título de Seção / Card:** `18px` — `SemiBold`
  * **Corpo / Inputs / Tabelas:** `14px` — `Regular` / `Medium`
  * **Rótulos / Badges / Legendas:** `12px` — `Medium`

### 2.3 Espaçamento, Grid e Bordas
* **Resolução / Grid:** foco em layout desktop com margens consistentes, respiro entre blocos e espaçamento modular (múltiplos de `8px`).
* **Cantos Arredondados:** `8px` para inputs e botões; `12px` a `16px` para cards, tabelas e modais.

## 3. Biblioteca de Componentes

Os componentes reutilizáveis devem ser mantidos como componentes no Figma para garantir consistência entre todas as telas da `v1.0`:

* **Barra de Navegação Superior (`Navbar`):** barra marrom superior com identidade/logo da loja, navegação para as áreas administrativas (*Dashboard*, *Novo Pedido*, *Consultar Pedido*, *Pendentes*, *Controle Financeiro*, *Clientes*) e ícone de sino para alertas de prazo.
* **Botões (`Button`):** variantes para ação principal, ação secundária, ação destrutiva/cancelamento e estados visuais (*Default*, *Hover*, *Disabled* / edição).
* **Campos de Formulário (`Input`, `Select`, `Textarea`, `DatePicker`):** campos com rótulo claro, máscara/orientação quando aplicável e estado de validação/erro com mensagem objetiva.
* **Seletores (`Radio` vs. `Checkbox`):**
  * **Radio / opção exclusiva:** usar quando apenas uma opção pode ser selecionada (ex.: *Entrega* ou *Retirada*).
  * **Checkbox:** usar apenas quando múltiplas seleções ou marcações independentes fizerem sentido.
* **Cards e Resumos (`Card`):** agrupamentos de métricas, dados cadastrais e detalhes de pedidos, sempre com exemplos realistas e consistentes (sem valores contraditórios ou campos em branco sem explicação).
* **Tabelas e Listagens (`Table`):** exibição de pedidos e clientes com colunas alinhadas, indicadores de status (*Pendente*, *Atendido*, *Cancelado* etc.) e ações diretas de consulta, edição ou cancelamento.
* **Modais e Notificações (`Modal / Alert`):** janelas ou avisos de feedback para confirmação de ações, lembretes de prazo de 48h, erros de validação/conexão, bloqueio temporário de login e expiração de sessão.

## 4. Telas e Fluxos Cobertos na `v1.0`
* **Acesso e Segurança:** login, feedback de credenciais inválidas, bloqueio temporário após tentativas consecutivas e sessão expirada.
* **Dashboard e Alertas:** visão geral operacional e central de avisos/lembretes de prazo (48h).
* **Pedidos:** cadastro de pedido (com regras de prazo, desconto, seleção exclusiva entre *Entrega* e *Retirada*, endereço condicional e limite/raio de entrega), consulta por período, visualização/edição de detalhes e cancelamento.
* **Agenda e Pendentes:** organização por data e fila de pedidos pendentes priorizada por prazo.
* **Clientes:** cadastro com validação de duplicidade, busca por nome/telefone e consulta de histórico.
* **Controle Financeiro:** acesso à planilha financeira externa e tratamento de indisponibilidade.

---

## 5. Guia de Edição para Futuros Mantenedores

1. **Edite sempre pelo Componente Mestre:** para alterar cores, ícones, barra superior, botões ou campos em várias telas, modifique o componente principal na seção/página de Design System em vez de sobrescrever manualmente cada frame.
2. **Preserve `Auto Layout` e `Constraints`:** ao adicionar novos itens, linhas ou campos, mantenha o `Auto Layout` ativo para evitar quebras de espaçamento ou sobreposições.
3. **Mantenha a consistência da `v1.0`:** ao criar ou atualizar telas, garanta que os rótulos de botões, mensagens de erro/sucesso e regras visíveis reflitam exatamente a versão entregue (`v1.0`), movendo telas obsoletas ou rascunhos para uma área/página separada de arquivo.
4. **Atualize o fluxo de prototipagem e este documento:** sempre que um fluxo, componente ou token visual for alterado após a `v1.0`, revise as conexões na aba **Prototype** do Figma e registre a mudança neste arquivo (`docs/kt/interface.md`).
5. **Use apenas dados fictícios/sintéticos:** em capturas de tela, exemplos ou demonstrações, utilize sempre dados fictícios e coerentes entre si (nunca dados reais de clientes ou informações contraditórias).
