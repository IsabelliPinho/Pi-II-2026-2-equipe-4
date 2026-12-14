# Gabi Cake · Contrato da API 0.2.0

Projeto Integrador II · Equipe 4

A API usa JSON e nomes de campos em camelCase. Consulte os modelos em `/swagger-ui/index.html` ou baixe a especificação em `/v3/api-docs`. No Swagger, faça login e informe apenas o valor de `token` no botão **Authorize**. Nas demais ferramentas, envie o cabeçalho `Authorization: Bearer <token>`.

Datas usam `AAAA-MM-DD`. Horários usam a hora local da loja, como `2027-08-14T15:30:00`. Mantenha a JVM e o banco no mesmo fuso. O Docker Compose usa `America/Fortaleza` por padrão. Identificadores, quantidades e horas de antecedência são inteiros. Valores monetários estão em reais.

## Operações e acesso

“Equipe” inclui os perfis GERENTE e FUNCIONARIO. O acesso da gerência à planilha depende também das permissões no serviço que a hospeda.

| Método e rota | Acesso | Sucesso | Resultado |
|---|---|---|---|
| POST `/auth/login` | Público | 200 | Identificação, perfis e token |
| POST `/auth/logout` | Equipe | 204 | Revoga o token, sem corpo |
| POST `/usuarios/cadastro` | Gerente | 201 | Usuário com perfis e indicador ativo |
| POST `/clientes/cadastro` | Equipe | 201 | Cliente cadastrado com ID |
| GET `/clientes/busca?busca=texto` | Equipe | 200 | Lista com id, nome e telefones |
| GET `/clientes/{id}` | Equipe | 200 | Cliente completo |
| DELETE `/clientes/{id}` | Gerente | 204 | Exclui cliente sem pedidos vinculados |
| GET `/listar/produtos` | Equipe | 200 | Lista com id, nome e preco |
| POST `/pedidos/cadastro` | Equipe | 201 | Pedido pendente com itens |
| GET `/pedidos/consulta` | Equipe | 200 | Lista resumida com filtros opcionais |
| GET `/pedidos/{id}` | Equipe | 200 | Pedido completo com itens |
| PATCH `/pedidos/{id}` | Equipe | 200 | id, statusPedido e atualizadoEm. Só gerente cancela |
| GET `/agenda?data=2027-08-14` | Equipe | 200 | Pedidos ativos no dia e seus horários |
| GET `/lembretes/pedidos-proximos?dias=2` | Equipe | 200 | Pedidos ativos no intervalo |
| POST `/verificar/entrega` | Equipe | 200 | disponivel e mensagem |
| GET `/configuracao/loja` | Gerente | 200 | Configuração atual da loja |
| PUT `/configuracao/loja` | Gerente | 200 | Cria ou substitui a configuração completa |
| GET `/financeiro/acesso` | Gerente | 200 | Objeto com o campo url |

## Sessão e usuários · RF012

O login recebe `login` e `senha` e devolve `id`, `nome`, `login`, `perfis`, `perfil` e `token`. A sessão dura até oito horas e expira após 30 minutos de inatividade. Três tentativas consecutivas inválidas geram bloqueio de dois minutos.

O cadastro recebe `nome` de até 120 caracteres, `login` de 3 a 60 caracteres (letras de a a z, números, ponto, hífen ou sublinhado), `senha` com pelo menos 8 caracteres e até 72 bytes UTF-8, e `perfil` GERENTE ou FUNCIONARIO. O login é armazenado em minúsculas.

## Clientes · RF001 e RF002

Todos os campos deste exemplo são obrigatórios no cadastro.

```json
{
  "nome": "Cliente de teste",
  "telefones": ["(88) 98888-0001", "(88) 3222-1234"],
  "rua": "Rua A",
  "numCasa": "12",
  "bairro": "Centro",
  "cep": "63700-615"
}
```

Nome e rua aceitam até 120 caracteres, número até 10 e bairro até 80. Use CEP no formato `00000-000`. O primeiro telefone é o principal. Os demais preservam a ordem, sem repetição. Informe DDD e oito ou nove dígitos com a máscara do exemplo.

A consulta sem termo ou com termo em branco lista os clientes. Para filtrar, envie ao menos três caracteres. A pesquisa considera o nome e os telefones principal e adicionais, inclusive trechos com pelo menos três dígitos. Aceita números com ou sem máscara e DDI brasileiro. Codifique o sinal de mais como `%2B` na URL. Por exemplo, `/clientes/busca?busca=%2B558832221234`.

## Pedidos · RF003 a RF005, RF007 e RF009

### Cadastro

Use IDs existentes e uma data futura. A API define `id`, `dataPedido`, `atualizadoEm` e o status inicial PENDENTE.

```json
{
  "idCliente": 1,
  "nomeGerente": "Responsável de teste",
  "dataPrevista": "2027-08-14T15:30:00",
  "formaEntrega": "ENTREGA",
  "entregaRua": "Rua A",
  "entregaNumCasa": "12",
  "entregaBairro": "Centro",
  "entregaCep": "63700-615",
  "desconto": 5.50,
  "itens": [
    {"idProduto": 1, "quantidade": 1, "peso": 1.5, "tema": "Flores", "restricoes": "Sem leite"}
  ]
}
```

- Informe `idCliente`, `nomeGerente` de até 120 caracteres, `dataPrevista`, `formaEntrega` e ao menos um item. ENTREGA exige os quatro campos de endereço, com os limites do cadastro de cliente. RETIRADA limpa esses campos.
- O desconto é opcional, começa em zero e aceita até 99999999,99 com até duas casas decimais. Não pode exceder a soma dos itens.
- Cada item exige `idProduto`. A quantidade deve ser positiva e assume 1 se omitida. A unidade do catálogo vem de `GET /listar/produtos`. Em `KG`, informe o peso por item, positivo e menor que 1000 kg, com até três casas decimais. Em `UN` e `CENTO`, omita o peso e informe a quantidade de unidades ou de centos.
- O servidor multiplica preço por quantidade e, para `KG`, também pelo peso. Arredonda cada linha para centavos e grava `valorItem` antes do desconto, ignorando valores enviados pelo navegador. Nos itens sem valor gravado, a aprovação usa o preço atual do catálogo.
- Os limites em caracteres são 60 para `tipoMassa` e `tipoRecheio`, 80 para `tema`, 40 para `andar`, 100 para `cobertura` e 1000 para `decoracao` e `restricoes`.

### Consulta

`GET /pedidos/consulta?inicio=2027-08-01&fim=2027-08-31&status=PENDENTE`

Os filtros são independentes e cumulativos. O período considera `dataPrevista` e inclui os dois dias inteiros. Apenas `inicio` ou apenas `fim` também são aceitos. Data inválida, início posterior ao fim ou status desconhecido geram 400. A lista vem ordenada por horário previsto e ID. Sem resultados, retorna `[]`.

Cada resumo contém `id`, `idCliente`, `nomeCliente`, `nomeGerente`, `dataPedido`, `dataPrevista`, `statusPedido` e `formaEntrega`. Consulte o ID para obter os itens, o desconto e o endereço.

### Edição e cancelamento

Envie apenas os campos a alterar. Campos omitidos ou nulos preservam o valor existente. O corpo deve conter ao menos um campo editável. Além dos campos do cadastro, o PATCH aceita `statusPedido`. Para mudar para retirada basta enviar `{"formaEntrega":"RETIRADA"}`. Para trocar os itens, envie a lista completa. Uma lista vazia ou com itens inválidos cancela toda a alteração. O mesmo vale para cliente ou produto inexistente.

A sequência de produção é PENDENTE, CONFIRMADO, EM_PRODUCAO e PRONTO. O pedido não pode voltar a uma etapa anterior. ENTREGUE, ATENDIDO e CANCELADO tornam o pedido somente leitura. Qualquer edição desses pedidos retorna 409. Somente gerente pode cancelar um pedido PENDENTE com `{"statusPedido":"CANCELADO"}`. A confirmação vincula o gerente autenticado quando falta um responsável. Para ATENDIDO, o nome do responsável preenchido também é suficiente.

## Agenda e lembretes · RF006 e RF008

A agenda exige `data` e exclui pedidos encerrados. Retorna os pedidos em ordem de horário.

```json
{
  "data": "2027-08-14",
  "pedidos": [
    {"id": 12, "nomeCliente": "Cliente de teste", "dataPrevista": "2027-08-14T15:30:00",
     "formaEntrega": "ENTREGA", "statusPedido": "PENDENTE"}
  ]
}
```

Os lembretes exigem `dias` entre 0 e 365 e consideram o intervalo entre agora e o mesmo horário após a quantidade de dias informada, incluindo o limite. Cada item contém `id`, `nomeCliente`, `dataPrevista` e `diasRestantes` em dias de calendário.

## Configuração, entrega e financeiro · RN003, RN005, RF010 e RF011

A gerência pode usar o Swagger para configurar a loja após aplicar os scripts do Backend 1 até `09-backend1.sql`. Consulte a configuração atual antes de usar PUT. **O PUT substitui a configuração inteira, inclusive os campos opcionais.** O exemplo abaixo usa dados fictícios, deixa a planilha desativada e utiliza a lista de bairros.

```json
{
  "enderecoLoja": "Rua de teste, 100",
  "latitude": null,
  "longitude": null,
  "raioEntregaKm": 5,
  "antecedenciaMinimaHoras": 24,
  "urlPlanilhaFinanceira": null
}
```

- **Prazo.** Informe horas inteiras a partir de zero. Sem configuração, o prazo é zero. O prazo vale para itens com peso ou personalização e para produtos indicados em `APP_PRODUTOS_ANTECEDENCIA` por IDs separados por vírgula. O servidor confere o prazo no cadastro, na confirmação, ao avançar diretamente de pendente para produção ou pronto, ao mudar a previsão e ao substituir itens. O instante exato do limite é aceito.
- **Endereço.** Informe o endereço da loja em até 300 caracteres e um raio de 0,001 a 99999,999 km com até três casas decimais. Sem coordenadas da loja, a regra provisória exige CEP `63700-XXX` e aceita apenas Centro, Planalto, Fátima I e São Vicente, ignorando acentos e caixa. Nesse modo o raio em km não é usado.
- **Distância.** Para habilitar o raio, configure `APP_GEOCODING_KEY` no ambiente do backend com uma chave da Google Geocoding API e reinicie o serviço. Grave latitude e longitude da loja juntas, com até seis casas decimais, nos intervalos de −90 a 90 e −180 a 180. O backend envia rua, número, bairro, CEP e país ao Google. Confirme autorização de uso dos endereços antes de ativar. A distância em linha reta inclui o limite do raio. Se faltar a chave ou o provedor falhar, a API responde 503. Se a localização for ambígua ou imprecisa, responde 422. Não há liberação automática nessas situações.
- **Prévia.** Envie `{"rua":"Rua A","numCasa":"12","bairro":"Centro","cep":"63700-615"}` a `POST /verificar/entrega`. A resposta contém `disponivel` booleano e `mensagem`. Fora da área, a prévia retorna 200 com `false`, e o cadastro ou edição com ENTREGA retorna 409. Ofereça RETIRADA. A verificação ocorre no servidor mesmo se a prévia não for chamada.
- **Financeiro.** Preencha `urlPlanilhaFinanceira` com a URL HTTPS real, de até 2048 caracteres. O GET financeiro devolve `{"url":"…"}` ou 404 com `PLANILHA_INDISPONIVEL` se faltar o link. A API apenas fornece o link. Ela não cria a planilha nem concede acesso ao arquivo.

## Erros

O corpo JSON usa os campos `error` e `message`. Por exemplo, `{"error":"VALIDATION_ERROR","message":"Data inválida. Use o formato AAAA-MM-DD."}`.

| HTTP | Significado |
|---|---|
| 400 | Dados, parâmetros, tipo ou formato inválidos |
| 401 | Credenciais recusadas, sessão ausente, expirada ou revogada |
| 403 | Perfil sem permissão |
| 404 | Registro inexistente ou configuração indisponível |
| 409 | Duplicidade, vínculo ou conflito com uma regra do pedido |
| 422 | Endereço sem localização precisa |
| 503 | Serviço de localização indisponível |
| 500 | Erro interno inesperado |
