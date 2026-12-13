# KT do Backend: Arquiterura, regras de negócio e adição de novas rotas.

Referência técnica do backend do Gabi Cake (v1.0) com a arquitetura, localização das regras de negócio, execução de testes e roteiro para adicionar novas rotas, comandos executados a partir da raiz do repositório.

Documentos de apoio: [situação final dos RFs](../Situa%C3%A7%C3%A3o%20Final%20dos%20RFs.md) · [backlog de continuidade](../Backlog%20de%20Continuidade.pdf) · [regras de negócio e perfis de acesso](../Documento%20de%20RNs%20e%20Perfis%20de%20Acesso.pdf)

## Da organização do KT:

Neste guia:
1. [Arquitetura](#1-arquitetura)
2. [Estrutura de pastas](#2-estrutura-de-pastas)
3. [Onde está cada regra de negócio](#3-onde-está-cada-regra-de-negócio)
4. [Como rodar os testes](#4-como-rodar-os-testes)
5. [Como adicionar uma nova rota](#5-como-adicionar-uma-nova-rota)

## 1. Arquitetura:

O backend é uma API REST feita em Java 25 com Spring Boot 4.1.1. Os dados ficam no PostgreSQL 16, acessado por JPA/Hibernate. As senhas usam BCrypt (só o módulo `spring-security-crypto`, sem o Spring Security completo), e a documentação interativa das rotas é gerada pelo springdoc em `/swagger-ui/index.html`. Os testes usam JUnit 5 e H2 em memória.

### O caminho de uma requisição

```text
Requisição HTTP
  → AuthInterceptor   confere o token e o perfil (401 ou 403)
  → Controller        recebe o JSON e escolhe o status HTTP
  → Service           aplica as regras de negócio
  → Repository        lê e grava no PostgreSQL
  → Entity            espelha uma tabela do banco

Qualquer erro no caminho → GlobalExceptionHandler → JSON { error, message }
```
## A arquitetura segue a separação clara de responsabilidades entre camadas:

- **`Controller`:** expõe os endpoints HTTP e delega o processamento ao service, sem regras de negócio.
- **`Service`:** concentra as regras de negócio, validações e lança `ApiException` em caso de falha.
- **`Repository`:** isola o acesso e as consultas ao banco de dados PostgreSQL.
- **`Entity`:** representa as tabelas do banco e não é exposta diretamente nas respostas da API.
- **`Model` e `DTO`:** definem os contratos JSON de entrada e saída das requisições.

### Login e sessão

No login (`POST /auth/login`), o backend confere a senha com BCrypt e cria uma sessão. O token só aparece uma vez, na resposta do login, e o banco guarda apenas o hash dele (tabela `sessao`, [SessaoService](../../backend/src/main/java/com/gabicake/api/service/SessaoService.java)). A sessão dura 8 horas e expira antes se ficar 30 minutos parada. O logout revoga a sessão.

O `AuthInterceptor` roda antes de todo controller. Sem token válido, a resposta é **401**. Com token, mas sem permissão para a rota, é **403**.

Quem pode usar cada rota está em `RegrasDeAcesso` ([código](../../backend/src/main/java/com/gabicake/api/security/RegrasDeAcesso.java) e [explicação](../autorizacao.md)). Ali cada linha liga um método e um caminho a um perfil, e a primeira que casar decide. Rota que não está na lista só o gerente acessa (uma rota nova nasce restrita até entrar na lista), e o caminho é normalizado antes da comparação (`;parametros`, `%XX`, `//` e `/../`). Só são públicas `POST /auth/login`, `/actuator`, `/swagger-ui`, `/v3/api-docs` e `/error`.

Uma permissão fica fora dessa lista: **cancelar pedido** é só do gerente, e a checagem está em `PedidoController.atualizar`.

Existe ainda a variável `APP_AUTH_ENABLED=false`, que desliga a checagem de token. Ela foi criada para a transição do front, e não deve ser usada em produção.

### Como os erros chegam ao cliente:

Toda falha vira um JSON no formato `{"error": "CODIGO", "message": "texto"}`. Os services lançam `ApiException` por métodos prontos, e o `GlobalExceptionHandler` transforma isso em resposta HTTP ([ApiException](../../backend/src/main/java/com/gabicake/api/exception/ApiException.java) · [GlobalExceptionHandler](../../backend/src/main/java/com/gabicake/api/exception/GlobalExceptionHandler.java)).

| Situação | Como acontece | HTTP | Campo `error` |
|---|---|---|---|
| Dado inválido ou ausente | `ApiException.validacao(msg)` | 400 | `VALIDATION_ERROR` |
| Corpo da requisição inválido (`@Valid`) | `MethodArgumentNotValidException` | 400 | `REQUISICAO_INVALIDA` |
| Recurso inexistente | `ApiException.naoEncontrado(msg)` | 404 | `NOT_FOUND` |
| Recurso inexistente (`IllegalArgumentException`) | Tratador do handler | 404 | `NAO_ENCONTRADO` |
| Regra de negócio violada | `ApiException.conflito(msg)` | 409 | `BUSINESS_RULE_VIOLATION` |
| Cliente repetido | `ApiException.duplicado(msg)` | 409 | `DUPLICATE_CLIENT` |
| Sem sessão válida | `AuthInterceptor` | 401 | `UNAUTHORIZED` |
| Credenciais inválidas no login | `SecurityException` | 401 | `NAO_AUTORIZADO` |
| Perfil sem permissão | `AuthInterceptor` e `PedidoController` | 403 | `FORBIDDEN` |

Reparou que `NOT_FOUND` e `NAO_ENCONTRADO` (e também `VALIDATION_ERROR` e `REQUISICAO_INVALIDA`) são quase iguais? Elas vêm de caminhos diferentes do handler. Em código novo, use sempre os métodos de `ApiException`.

### Configuração:

As propriedades ficam em [application.properties](../../backend/src/main/resources/application.properties) e podem ser trocadas por variáveis de ambiente. No Docker Compose elas vêm do arquivo `.env` (modelo em [.env.example](../../.env.example)).

| Variável | Para que serve | Padrão |
|---|---|---|
| `SERVER_PORT` | Porta da API | `8080` |
| `SPRING_DATASOURCE_URL` | Endereço do banco | `jdbc:postgresql://localhost:5432/gabicake` |
| `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` | Acesso ao banco | `gabicake` e `troque_esta_senha` (valor de marcação, defina a senha no `.env`) |
| `BCRYPT_STRENGTH` | Custo do BCrypt | `10` |
| `APP_AUTH_ENABLED` | Liga ou desliga a checagem de token | `true` |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | O que o Hibernate faz com o esquema | `update` no arquivo, `validate` no Compose |

O fuso do backend é `America/Fortaleza`. As tabelas e os dados iniciais vêm dos scripts de `db/init/`, e não do Hibernate veja [Migrações](migracoes.md).

## 2. Estrutura de pastas

```text
backend/
├── Dockerfile                  compila com Maven e roda o jar
├── pom.xml                     dependências e versão do Java
└── src/
    ├── main/
    │   ├── java/com/gabicake/api/
    │   │   ├── ApiApplication.java
    │   │   ├── config/         CORS, Swagger (OpenApiConfig, com o botão Authorize), BCrypt e registro do AuthInterceptor
    │   │   ├── controller/     uma classe por assunto: Auth, Usuario, Cliente, Produto, Pedido, Financeiro
    │   │   ├── service/        regras de negócio, uma classe por assunto
    │   │   ├── repository/     interfaces Spring Data JPA
    │   │   ├── entity/         mapeamento das tabelas
    │   │   ├── model/          JSON de entrada e saída de clientes, pedidos e produtos
    │   │   ├── dto/            JSON específico (login, usuário, consulta de pedidos)
    │   │   ├── exception/      ApiException, ErrorResponse e GlobalExceptionHandler
    │   │   └── security/       AuthInterceptor, RegrasDeAcesso, Perfis e UsuarioAutenticado
    │   └── resources/application.properties
    └── test/java/gabicake/     testes automáticos
```

## Algumas observações sobre essas pastas:

- `entity` é a tabela, e `model` é o JSON. Os services fazem a conversão de um para o outro (por exemplo, `converterParaModelo` em `PedidoService`).
- O que não é Java fica fora do `backend/`: o esquema do banco em `db/init/`, os testes SQL em `db/testes/`, os scripts (testes de autorização, backup e restauração) em `scripts/`, e o contrato, os requisitos e os KTs em `docs/`.

## 3. Onde está cada regra de negócio:

As regras estão no [Documento de RNs e Perfis de Acesso](../Documento%20de%20RNs%20e%20Perfis%20de%20Acesso.pdf) e no [Documento de Requisitos](../Documento%20de%20Requisitos.pdf). Na tabela, citamos classes e métodos em vez de números de linha, porque as linhas mudam toda hora. A coluna **Situação** diz o que realmente está funcionando. Há ainda um [documento de rastreabilidade](../Documento%20de%20Rastreabilidade%20entre%20C%C3%B3digo%20e%20Regras%20de%20Neg%C3%B3cio.md) com trechos de código.

| RN | Regra | Onde está | Situação |
|---|---|---|---|
| RN001 | Descontos ficam registrados no pedido | `PedidoService.registrar` e `atualizar` (`validarDesconto`) | Implementada |
| RN002 | Pedido ligado a um cliente cadastrado | `PedidoService.registrar` | Implementada, só para cliente cadastrado |
| RN003 | Prazo mínimo para pedidos com antecedência | `PedidoService.registrar` | **implementada** |
| RN004 | Cancelado não aparece nos pendentes | `PedidoRepository` e `PedidoService.validarTransicaoDeStatus` | Implementada |
| RN005 | Fora do raio de entrega, o cliente retira | `PedidoService.verificarRaioEntrega` | **implementada** |
| RN006 | 3 tentativas de login e depois bloqueio | `UsuarioService.autenticar` | **Não implementada** |

Os detalhes de cada uma:

- **RN001.** `validarDesconto` aceita valor não negativo, com até 2 casas, e o valor é gravado em `PedidoEntity.desconto`. No banco existe ainda a restrição `ck_pedido_desconto` ([migração 07](../../db/init/07-requisitos-essenciais.sql)).
- **RN002.** `registrar` exige `idCliente`, busca o `ClienteEntity` e responde 404 se ele não existir. No banco, `pedido.cliente_id` é chave estrangeira. A variante do documento em que basta informar o nome ou o telefone, sem cadastro, não é aceita.
- **RN003.** O que existe: `registrar` (e `atualizar`) recusa `dataPrevista` anterior à data atual, e `validarItens` exige quantidade maior que 0 e peso (quando informado) maior que zero (`> 0`). A coluna `configuracao_loja.antecedencia_minima_horas` existe (e está mapeada em `ConfiguracaoLojaEntity`).
 - **RN004.** As queries `buscarAtivosNoPeriodo`, `buscarProximosDoPrazo` e `buscarPendentes` do `PedidoRepository` excluem `CANCELADO`, `ATENDIDO` e `ENTREGUE`, e a agenda e os lembretes usam essas queries. `validarTransicaoDeStatus` só deixa cancelar pedido `PENDENTE` (senão 409), e o `PedidoController.atualizar` limita o cancelamento ao gerente (403). A `buscarPendentes` ainda não tem rota. Os status aceitos no `PATCH /pedidos/{id}` são `PENDENTE`, `CONFIRMADO`, `ATENDIDO` e `CANCELADO`. A tela de aprovação do front usa o `CONFIRMADO`.
- **RN005.** `POST /verificar/entrega` compara o bairro com uma lista fixa de bairros atendidos, sem calcular distância. O `registrar` não chama essa verificação sozinho. As colunas `raio_entrega_km`, `latitude` e `longitude` de `configuracao_loja` existem, mas não são usadas,pois atualmente essa RN005, funciona por meio de bairros fixos já integrados na rota de entrega , de acordo com o que a cliente nos repassou .
--> - **RN006.** O `UsuarioService.autenticar` confere a senha, mas não conta as falhas. As colunas `usuario.tentativas_falhas` e `bloqueado_ate` já existem no banco (migração 07) e na `UsuarioEntity`, e nenhum código as usa.Para implementar: conte a falha em `autenticar`, grave `bloqueado_ate` na 3ª, recuse o login enquanto o bloqueio durar e zere a contagem quando ele terminar ou no login correto. Use `@Transactional(noRollbackFor = SecurityException.class)`, senão o 401 desfaz a contagem.

## Outras regras que vale conhecer:

- Cliente repetido recebe 409 (`DUPLICATE_CLIENT`) em `ClienteService.cadastrar`, e o banco também garante a unicidade ([migração 08](../../db/init/08-unicidade-cadastros.sql)).
- A busca de clientes exige pelo menos 3 caracteres (`ClienteService.buscar`).
- Em pedido com `RETIRADA` o endereço de entrega não é exigido, mas em `ENTREGA` é (`PedidoService.registrar`).
- O `PATCH /pedidos/{id}` altera status, data prevista, forma de entrega, desconto e o endereço de entrega (rua, número, bairro e CEP). Só muda o que vier preenchido no corpo (`PedidoService.atualizar`).
- Os lembretes mostram os pedidos dentro da janela de dias informada (`PedidoService.listarPedidosProximos`).
- Cadastrar usuário é só do gerente (`RegrasDeAcesso`).
- A consulta detalhada de cliente (`GET /clientes/{id}`) exige ID maior que zero, retorna os dados completos incluindo endereço (`ClienteService.buscarPorId`) e responde 404 (`NOT_FOUND`) se inexistente.
- A exclusão de cliente (`DELETE /clientes/{id}`) realiza exclusão física no banco (`ClienteService.deletar`), mas intercepta violação de chave estrangeira (`SQLState 23503`) e devolve 409 (`BUSINESS_RULE_VIOLATION`) caso existam pedidos vinculados.

## 4. Como rodar os testes

### Testes automáticos (JUnit)

Você precisa de JDK 25 e Maven 3.9, ou só do Docker. Não precisa de banco rodando, porque os testes usam H2 em memória.

```bash
cd backend
mvn test
```

Se não tiver Java instalado, rode com a mesma imagem do Dockerfile, a partir da raiz do repositório:

```bash
docker run --rm -v "$PWD/backend":/app -w /app maven:3.9-eclipse-temurin-25 mvn -B test
```

No final deve aparecer `BUILD SUCCESS`, com `Failures: 0, Errors: 0`. Para rodar uma classe só: `mvn test -Dtest=UsuarioServiceTest`.

Hoje existem duas classes de teste:

- [UsuarioServiceTest](../../backend/src/test/java/gabicake/UsuarioServiceTest.java) testa o cadastro e o login de usuário com um repository falso, sem banco. Ele cobre hash BCrypt, senha nunca em texto puro, normalização do login, validações, mensagem única para credenciais inválidas, usuário inativo e atualização do custo do hash.
- [PersistenciaEssencialTest](../../backend/src/test/java/gabicake/PersistenciaEssencialTest.java) testa a persistência: pedido com itens e desconto, agenda e pendentes sem os finalizados e em ordem de horário, configuração única da loja e filtros de sessão. Ele pode rodar contra o PostgreSQL de verdade, trocando as variáveis `PG_TEST_URL`, `PG_TEST_DRIVER`, `PG_TEST_DIALECT` e `PG_TEST_DDL`. Sem elas, usa o H2.

### Testes de autorização

Com o ambiente no ar (`docker compose up --build`), este script faz login como gerente e como funcionário e compara o código HTTP de cada rota com a matriz de permissões. Cada linha sai como `OK` ou `FALHOU`.

```bash
bash scripts/testar-autorizacao.sh
```

Os usuários usados estão em [Usuários de teste](../seed-usuarios-teste.md), e a matriz está explicada em [Autorização](../autorizacao.md).

### Testes do banco

Os testes SQL de integridade, usuários e requisitos ficam em `db/testes/`. O [guia de testes de integridade](../testes-integridade.md) explica como rodar.

### Teste manual

Com o ambiente no ar, dá para testar pelo `curl` ou pelo Swagger. Pelo `curl`, faça primeiro o login, que devolve o token, e depois a chamada com o cabeçalho `Authorization`:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"login":"gabriela.almeida","senha":"Senha@123"}' \
  | sed -n 's/.*"token":"\([^"]*\)".*/\1/p')

curl -s http://localhost:8080/listar/produtos -H "Authorization: Bearer $TOKEN"
```

Pelo Swagger (`http://localhost:8080/swagger-ui/index.html`) também dá para testar as rotas protegidas. Faça login em `POST /auth/login`, copie o `token` da resposta, clique em **Authorize**, cole só o token (sem a palavra `Bearer`) e confirme. Daí em diante todas as rotas enviam o token sozinhas, e o cadeado de cada rota fica fechado. Se as chamadas começarem a dar 401, a sessão expirou: faça login de novo e repita o **Authorize**.

## 5. Como adicionar uma nova rota

Vamos criar, como exemplo, `GET /listar/produtos/{id}`, que devolve um produto pelo id. O caminho é o mesmo de qualquer rota: contrato, banco, service, controller, permissão, Swagger, teste e documentação.

1. **Combine o contrato antes de programar.** Defina o RF atendido, o caminho, o método, os campos e os erros possíveis, e escreva no [contrato da API](../Defini%C3%A7%C3%A3o%20de%20Contrato%20da%20API.md). Assim o front e o QA já sabem o que esperar.

2. **Veja se o banco precisa mudar.** Para ler dados que já existem, nada muda. Se precisar de coluna ou tabela nova, escreva uma migração em `db/init/` e ajuste a `entity` (veja [Migrações](migracoes.md)).

3. **Escreva a consulta no repository, se precisar.** Para buscar por id, o `ProdutoRepository` já herda o `findById` do `JpaRepository`. Para uma consulta própria, acrescente um método com `@Query`.

4. **Coloque a regra no service.** É aqui que ficam a validação e a decisão, e os erros saem como `ApiException`.

   ```java
   // ProdutoService
   public Produto buscarPorId(Long id) {
       ProdutoEntity p = repository.findById(id.intValue())
               .orElseThrow(() -> ApiException.naoEncontrado("Produto não encontrado."));
       return new Produto(p.getId().longValue(), p.getNome(), p.getPreco());
   }
   ```

5. **Exponha no controller.** Ele só liga a rota ao service.

   ```java
   // ProdutoController (já tem @RequestMapping("/listar/produtos"))
   @GetMapping("/{id}")
   public Produto buscarPorId(@PathVariable Long id) {
       return service.buscarPorId(id);
   }
   ```

6. **Defina quem pode usar.** Acrescente uma linha em `RegrasDeAcesso`, antes das regras mais genéricas. Rota fora da lista exige só estar logado, mas a linha deixa a decisão explícita. Rota pública é exceção rara e entra em `rotaPublica`.

   ```java
   new Regra("GET", "/listar/produtos/{id}", TODOS),
   ```

7. **Confira o Swagger.** O springdoc gera a documentação a partir do controller, dos `model` e dos `dto`, então a rota nova aparece sozinha. O código ainda não usa anotações como `@Operation` e `@ApiResponses`, mas elas podem ser acrescentadas para descrever a rota e os códigos de resposta. Rota que devolve `Map` aparece com campos genéricos, então o ideal é devolver um `dto`.

8. **Escreva o teste.** Teste o service sem banco, com um repository falso, como faz o `UsuarioServiceTest`. 

9. **Rode tudo.** Execute `mvn test`, suba o ambiente com `docker compose up --build` e chame a rota com `curl`, com e sem token, para ver o 200, o 404 e o 401. Se a permissão mudou, rode também `scripts/testar-autorizacao.sh`.

10. **Atualize a documentação.** Ajuste o contrato, a tabela de rotas do [README](../../README.md) e a [Matriz de Rastreabilidade](../Matriz%20de%20Rastreabilidade.md). Se a rota aplica uma regra de negócio, acrescente também na seção 3 deste guia.

Antes de abrir o PR, confira:

- [ ] A regra de negócio está no service, e não no controller
- [ ] Os erros saem como `ApiException`, com o código HTTP certo
- [ ] Existe a linha em `RegrasDeAcesso`
- [ ] A rota aparece no Swagger com os campos certos
- [ ] Há teste do caminho feliz e de cada erro
- [ ] O `mvn test` passa
- [ ] Contrato, README e matriz estão atualizados