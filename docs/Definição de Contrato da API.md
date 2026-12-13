# **CONTRATO DA API** 

**Projeto Integrador II — Equipe 4-Gabi Cake**

O documento define as 16 rotas HTTP da API do sistema Gabi Cake, derivadas diretamente dos Requisitos Funcionais (RF 001 a RF012).

## **Requisitos Funcionais Mapeados**

* **RF001** — Cadastro de clientes  
* **RF002** — Busca de clientes  
* **RF003** — Registro e consulta de pedidos  
* **RF004** — Alteração e atualização de pedidos  
* **RF005** — Forma de entrega ou retirada  
* **RF006** — Organização da agenda  
* **RF007** — Acompanhamento de pedidos pendentes  
* **RF008** — Lembrete de pedidos próximos do prazo  
* **RF009** — Cancelamento de pedidos  
* **RF010** — Controle financeiro
* **RF011** — Verificação do raio de entrega
* **RF012** _ Autenticação e controle de sessão 

## **Convenções Gerais**

* Formato de entrada e saída: application/json  
* Datas: YYYY-MM-DD  
* Data e hora: YYYY-MM-DDTHH:mm:ss  
* Valores monetários: Número decimal positivo, em reais.  
* Nomenclatura: camelCase nos campos JSON.( as colunas do banco estão em snake_case)
* Identificadores: Números inteiros (Long / Integer).  
* Status de pedido permitidos: PENDENTE, CONFIRMADO, EM_PRODUCAO, PRONTO, ENTREGUE, ATENDIDO, CANCELADO  
* Formas de atendimento permitidas: ENTREGA, RETIRADA  

## **Códigos de Resposta HTTP**

* 200 OK: Sucesso em requisições GET e PATCH que retornam dados.
* 201 Created: Sucesso na criação de um novo recurso (ex.: cadastro de clientes ou registro de pedidos).
* 400 Bad Request: Erro de validação de dados, campos obrigatórios ausentes ou parâmetros incorretos.
* 404 Not Found: Recurso solicitado não encontrado na base de dados (ex.: ID de pedido ou de cliente inexistente).
* 409 Conflict: Violação de regra de negócio ou integridade (ex.: cancelar pedido que não está pendente, cadastrar cliente repetido ou excluir cliente com pedidos vinculados).
* 500 Internal Server Error: Erro inesperado no servidor ao processar a requisição.
* Formato das respostas de erro: {"error": "CODIGO", "message": "texto explicativo"}
* Códigos do campo error: VALIDATION_ERROR, NOT_FOUND, BUSINESS_RULE_VIOLATION, DUPLICATE_CLIENT, INTERNAL_SERVER_ERROR
* 204 No Content: Sucesso em requisições sem corpo de resposta (ex.: exclusão de cliente ou logout)


**ROTAS :**

### **1\. Cadastrar Cliente**

* **Requisito:** RF001  
* **Caminho:** /clientes/cadastro  
* **Método:** POST  
* **Status HTTP de Sucesso:** 201 Created

**Body de Entrada:**

{  
  "nome": "Maria da Silva",  
   "telefones": ["(85) 99999-1111", "(85) 98888-2222"],
   "bairro": "Centro",
   "rua": "Rua das Flores",
   "numCasa": "120",
  "cep": "60000-000"
}

**Resposta:**

{  
  "id": 1,  
  "nome": "Maria da Silva",  
  "telefones": ["(85) 99999-1111", "(85) 98888-2222"],
  "bairro": "Centro",
  "rua": "Rua das Flores",
  "numCasa": "120",
  "cep": "60000-000"
}

**Nota: Todos os campos (nome, telefones, bairro, rua, numCasa e cep) são obrigatórios. O primeiro telefone é o principal. A API preserva a ordem dos demais e rejeita repetições. Cada telefone deve seguir o formato `(XX) XXXX-XXXX` ou `(XX) XXXXX-XXXX` e o CEP o formato `XXXXX-XXX`; caso contrário, a API retornará status 400 Bad Request (ou 409 Conflict caso já exista cliente cadastrado com o mesmo nome e telefone).**

### **2\. Buscar Clientes**

* **Requisito:** RF002  
* **Caminho:** /clientes/busca  
* **Método:** GET  
* **Parâmetros de Query:** busca (opcional \- busca por nome ou qualquer telefone com ou sem máscara)  
* **Status HTTP de Sucesso:** 200 OK

**Exemplo de Chamada:** /clientes/busca?busca=maria

**Resposta:**

\[  
  {  
    "id": 1,  
    "nome": "Maria da Silva",  
    "telefones": ["(85) 99999-1111"] 
  }  
\]

### **3\. Registrar Pedido**

* **Requisito:** RF003, RF005  
* **Caminho:** /pedidos/cadastro  
* **Método:** POST  
* **Status HTTP de Sucesso:** 201 Created

Cada item também pode receber `andar` (40 caracteres), `cobertura` (100), `decoracao` (1000) e `restricoes` (1000). Os quatro campos são textos opcionais. A resposta do cadastro e o detalhe do pedido incluem esses campos. Valores acima do limite geram HTTP 400.

**Nota: Se formaEntrega for "RETIRADA", os campos entregaBairro,entregaRua e entregaNumCasa não são obrigatórios.**

**Nota: dataPrevista não pode ser anterior a data atual .**

**Nota: em cada item, quantidade deve ser maior que 0 ( assumindo 1 se não for informado ) ; peso, quando informado , deve ser maior que zero**

**Body de Entrada:**

{  
  "idCliente": 1,  
  "nomeGerente":"Gabriela",
  "dataPrevista":"2026-09-25T15:00:00",
  "formaEntrega":"ENTREGA",
  "entregaBairro":"Centro",
  "entregaRua":"Rua das Flores",
  "entregaNumCasa":"120",
  "entregaCep":"60000-000",
  "itens": [
    {
     "idProduto": 10,
    "quantidade": 1,
    "tipoMassa": "Chocolate",
    "tema": "Aniversário",
    "peso": 2.5,
    "tipoRecheio": "Brigadeiro"
    }
  ]
}

**Resposta:**

{
  "id": 100,
  "idCliente": 1,
  "nomeGerente": "Gabriela",
  "dataPedido": "2026-09-20",
  "dataPrevista": "2026-09-25T15:00:00",
  "statusPedido": "PENDENTE",
  "formaEntrega": "ENTREGA",
  "entregaBairro": "Centro",
  "entregaRua": "Rua das Flores",
  "entregaNumCasa": "120",
  "entregaCep": "60000-000",
  "itens": [
    {
      "idProduto": 10,
      "quantidade": 1,
      "tipoMassa": "Chocolate",
      "tema": "Aniversário",
      "peso": 2.5,
      "tipoRecheio": "Brigadeiro"
    }
  ]
}

### **4\. Consultar Pedidos**

* **Requisito:** RF003, RF007  
* **Caminho:** /pedidos/consulta  
* **Método:** GET  
* **Parâmetros de Query:** status (opcional)  
* **Status HTTP de Sucesso:** 200 OK

**Exemplo de Chamada:** /pedidos/consulta?status=PENDENTE

**Resposta:**

\[  
  {  
    "id": 100,  
    "nomeCliente": "Maria da Silva",  
    "dataPrevista": "2026-09-25T15:00:00",  
    "formaEntrega": "ENTREGA",  
    "statusPedido": "PENDENTE"  
  }  
\]

### **5\. Atualizar Pedido**

* **Requisito:** RF004, RF005, RF007, RF009  
* **Caminho:** /pedidos/{id}  
* **Método:** PATCH  
* **Parâmetro de Rota:** id 
* **Status HTTP de Sucesso:** 200 OK

**Valores possíveis para statusPedido: PENDENTE, CONFIRMADO, EM_PRODUCAO, PRONTO, ENTREGUE, ATENDIDO, CANCELADO**
O pedido pode avançar de `PENDENTE` para `CONFIRMADO`, `EM_PRODUCAO`, `PRONTO` e `ENTREGUE`. Etapas intermediárias podem ser puladas. O estado `ATENDIDO` também encerra um pedido em aberto. A API recusa retrocessos e mudanças de estado após `ATENDIDO`, `ENTREGUE` ou `CANCELADO` com HTTP 409. Somente a gerente pode cancelar e apenas a partir de `PENDENTE`.

Se o pedido ainda estiver sem responsável, a API usa o vínculo da gerente autenticada. Para `ATENDIDO`, o nome do responsável já preenchido também é suficiente. Um status desconhecido gera 400 na atualização e no filtro da consulta.

**Body de Entrada:**

{  
  "statusPedido": "ATENDIDO"  
}

**Resposta:**

{  
  "id": 100,  
  "statusPedido": "ATENDIDO",  
  "atualizadoEm": "2026-09-20T15:10:00"  
}

### **6\. Consultar Agenda**

* **Requisito:** RF006  
* **Caminho:** /agenda  
* **Método:** GET  
* **Parâmetro de Query:** data (obrigatório)  
* **Status HTTP de Sucesso:** 200 OK

**Exemplo de Chamada:** /agenda?data=2026-09-25

**Resposta:**

{  
  "data": "2026-09-25",  
  "pedidos": [  
    {  
      "id": 100,  
      "nomeCliente": "Maria da Silva",  
      "formaEntrega": "ENTREGA",  
      "statusPedido": "PENDENTE"  
    }  
  ]  
}

### **7\. Pedidos Próximos do Prazo**

* **Requisito:** RF008  
* **Caminho:** /lembretes/pedidos-proximos  
* **Método:** GET  
* **Parâmetro de Query:** dias (obrigatório)  
* **Status HTTP de Sucesso:** 200 OK

**Exemplo de Chamada:** /lembretes/pedidos-proximos?dias=2

**Resposta:**

[  
  {  
    "id": 100,  
    "nomeCliente": "Maria da Silva",  
    "dataPrevista": "2026-09-25T15:00:00",  
    "diasRestantes": 1  
  }  
]

### **8\. Acesso á planilha financeira**

* **Requisito:** RF010  
* **Caminho:** /financeiro/acesso 
* **Método:** GET    
* **Status HTTP de Sucesso:** 200 OK
  
**Nota: os dados financeiros ficam numa planilha externa (Google Sheets), não
no banco — por isso esta rota só devolve o link de acesso, sem gerenciar
lançamentos.**

**Resposta:**
{"url":"https://docs.google.com/spreadsheets/d/ID_DA_PLANILHA/edit"}

A URL acima é ilustrativa. A rota lê o campo `url_planilha_financeira` da configuração 1. A ausência da configuração ou do link produz o erro abaixo.
Status HTTP: 404   Not Found
{
"error":"PLANILHA_INDISPONIVEL",
"message":"Não foi possível acessar a planilha financeira."
}


### **9\. Listar Produtos**

* **Requisito:** RF003
* **Caminho:** /listar/produtos  
* **Método:** GET 
* **Status HTTP de Sucesso:** 200 ok
  
**Resposta:**
[
{  
  "id": 10,  
  "nome": "Bolo de Chocolate",
  "preco": 80.00
}
,
{
 "id":11,
 "nome": "Bolo de Baunilha",
 "preco":70.00
}
]
### **10\.Consultar Pedido por ID**

* **Requisito:** RF003,RF007  
* **Caminho:** /pedidos/{id}  
* **Método:** Get  
* **Parâmetro de Rota:** id 
* **Status HTTP de Sucesso:** 200 OK e 404 se o pedido não existir
  
**Nota: diferente da rota 4 ( que lista vários pedidos resumidos ) , esta retorna um único pedido com todos os detalhes, incluindo os itens .**
  
  **Resposta:**

  {
  "id": 100,
  "idCliente": 1,
  "nomeGerente": "Gabriela",
  "dataPedido": "2026-09-20",
  "dataPrevista": "2026-09-25T15:00:00",
  "statusPedido": "PENDENTE",
  "formaEntrega": "ENTREGA",
  "entregaBairro": "Centro",
  "entregaRua": "Rua das Flores",
  "entregaNumCasa": "120",
  "entregaCep": "60000-000",
  "itens": [
    {
      "idProduto": 10,
      "quantidade": 1,
      "tipoMassa": "Chocolate",
      "tema": "Aniversário",
      "peso": 2.5,
      "tipoRecheio": "Brigadeiro"
    }
  ]
}

### **11\.Verificar entrega**

* **Requisito:** RF005 
* **Caminho:**/verificar/entrega 
* **Método:**POST
* **Status HTTP de Sucesso:** 200 ok 

**Body de Entrada:**

{  
  "cep": "60000-000",
  "bairro": "Centro",
  "rua": "Rua das Flores",
  "numCasa": "120"
}

  **Resposta:**

{
  "disponivel": true,
  "mensagem": "Endereço dentro da área de cobertura para entrega."
}

**Nota: Todos os campos do corpo de entrada (cep, bairro, rua e numCasa) são obrigatórios para que o sistema consiga calcular corretamente a rota e a viabilidade da entrega. Se algum campo obrigatório estiver em branco ou ausente, a API retornará o status 400 Bad Request.**

### **12\.Cadastrar usuário**

- **Requisito:**suporte ao RF012
- **Caminho:**/usuarios/cadastro 
- **Método:**POST
- **Status HTTP de Sucesso:** 201 Created 

**Body de Entrada:**

{  
  "nome": "string",
  "login": "string",
  "senha": "string",
  "perfil": "GERENTE"
}

  **Resposta:**

{
  "id": 1,
  "nome": "string",
  "login": "string",
  "perfis": [
    "GERENTE"
  ],
  "ativo": true
}

**Nota:cadastro de usuário com perfil GERENTE ou FUNCIONARIO,suporte ao RF012. Todos os campos obrigatórios devem ser preenchidos corretamente; caso contrário, a API retornará status 400 Bad Request ou conflito de cadastro.**

---

### **13\.Autenticar usuário (Login)**

- **Requisito:** RF012 e RN006
- **Caminho:**/auth/login 
- **Método:**POST
- **Status HTTP de Sucesso:** 200 OK 

**Body de Entrada:**

{  
  "login": "string",
  "senha": "string"
}

  **Resposta:**

{
  "id": 1,
  "nome": "string",
  "login": "string",
  "perfis": [
    "GERENTE"
  ],
  "perfil": "GERENTE",
  "token": "string"
}

**Nota:Autentica o usuário e retorna os campos id, nome, login, perfis, perfil e token utilizados pelo front-end. Em caso de credenciais incorretas, a API retorna status 401 Unauthorized (via SecurityException no GlobalExceptionHandler); após 3 tentativas consecutivas malsucedidas (RN006), o acesso é bloqueado temporariamente.**

---

### **14\.Encerrar sessão (Logout)**

- **Requisito:** RF012
- **Caminho:**/auth/logout 
- **Método:**POST
- **Status HTTP de Sucesso:** 204 No Content 

**Body de Entrada:**

{}

  **Resposta:**

Sem corpo de resposta (204 No Content).

**Nota: Recebe o cabeçalho Authorization (ex.: Bearer <token>) e revoga a sessão ativa do token informado. Caso a requisição não possua sessão ou token válido, a API retornará status 401 Unauthorized.**

---

### **15\. Consultar Cliente por ID**

- **Requisito:** RF002  
- **Caminho:** /clientes/{id}  
- **Método:** GET  
- **Parâmetro de Rota:** id (obrigatório, inteiro > 0)  
- **Status HTTP de Sucesso:** 200 OK

**Nota: diferente da rota 2 (que lista clientes resumidos sem endereço), esta retorna todos os detalhes de um único cliente cadastrado, incluindo o endereço completo.**

**Resposta:**

{  
  "id": 1,  
  "nome": "Maria da Silva",  
  "telefones": ["(85) 99999-1111"],
  "bairro": "Centro",
  "rua": "Rua das Flores",
  "numCasa": "120",
  "cep": "60000-000"
}

**Possíveis erros:**
- **400 Bad Request:** ID inválido (`<= 0`).
- **404 Not Found:** Cliente não encontrado na base de dados.

---

### **16\. Excluir Cliente**

- **Requisito:** RF001, RF002  
- **Caminho:** /clientes/{id}  
- **Método:** DELETE  
- **Parâmetro de Rota:** id (obrigatório, inteiro > 0)  
- **Status HTTP de Sucesso:** 204 No Content

**Resposta:**

Sem corpo de resposta (204 No Content).

**Nota: realiza a exclusão física do cliente no banco de dados. Caso o cliente já possua pedidos vinculados, a exclusão é bloqueada por integridade referencial e a API retorna status 409 Conflict.**

**Possíveis erros:**
- **400 Bad Request:** ID inválido (`<= 0`).
- **404 Not Found:** Cliente não encontrado na base de dados.
- **409 Conflict:** Não é possível excluir o cliente pois existem pedidos vinculados a ele.