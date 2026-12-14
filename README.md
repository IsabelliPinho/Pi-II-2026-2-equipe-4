# Gabi Cake

Sistema de gestão de pedidos da loja de bolos Gabi Cake, desenvolvido pela Equipe 4 na disciplina de Projeto Integrador (UFC Crateús, 2026.2).

A gerente e a funcionária da loja cadastram clientes, registram e acompanham pedidos, consultam a agenda de encomendas e recebem lembretes de prazos. A gerente também acessa o controle financeiro e é a única que pode cancelar pedidos.

Versão: v1.0 (entrega da Sprint 6).

Sistema publicado para o cliente: https://gabicake-mu.vercel.app (detalhes em [docs/deploy.md](docs/deploy.md)).

## Como abrir o sistema na sua máquina

Use o Docker Desktop aberto e execute os comandos na pasta do `docker-compose.yml`. Se já tem o projeto, preserve o `.env` e siga [Banco existente](#banco-existente). Para baixar uma cópia nova, use Git ou extraia o ZIP.

```bash
git clone https://github.com/IsabelliPinho/Pi-II-2026-2-equipe-4.git
cd Pi-II-2026-2-equipe-4
```

### Primeiro uso

Crie o arquivo local apenas se faltar. No PowerShell, use

```powershell
if (!(Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

No Bash, use `test -f .env || cp .env.example .env` e abra o arquivo no editor. Defina `POSTGRES_PASSWORD` com uma senha própria antes da primeira inicialização. Se a porta 5432 estiver ocupada no computador, use `DB_HOST_PORT=5433`. Mantenha o `.env` privado.

```sh
docker compose config --quiet
docker compose up -d --build
```

Aguarde o [estado da API pelo frontend](http://localhost:3000/api/actuator/health) indicar `UP` e abra **http://localhost:3000**.

### Banco existente

Use o nome exato da base que contém seus dados, inclusive maiúsculas, e a senha que o PostgreSQL aceita. Atualizar o código mantém o volume e pode deixar migrações pendentes.

```sh
docker compose up -d --wait db
docker compose run --rm atualizar-banco --verificar
```

Se a rotina indicar pendências, confira o destino, feche os clientes SQL e execute um comando por vez. Interrompa a sequência em caso de erro.

```sh
docker compose stop backend
docker compose run --rm atualizar-banco --aplicar
docker compose up -d --build
```

A rotina verifica as migrações 08 e 09 em bases locais com a versão 07 ou posterior. Antes de alterar o banco, salva uma cópia em `backups/migracoes/` por padrão. Se o projeto estiver no OneDrive, configure uma pasta privada fora da sincronização. Se já estiver atualizado, basta `docker compose up -d --build` para subir a aplicação. [Backup, limites e recuperação](docs/kt/migracoes.md)

### Acesso local

| Conta de demonstração | Perfil | Login | Senha |
|---|---|---|---|
| Gerente | GERENTE | `gabriela.almeida` | `Senha@123` |
| Funcionária | FUNCIONARIO | `marina.costa` | `Senha@123` |

Essas contas e a senha existem só no ambiente local (dados sintéticos do seed). No ambiente do cliente as senhas são outras.

Para resolver falhas de conexão, login ou porta ocupada, consulte [Instalação e diagnóstico](docs/kt/subir-do-zero.md).

## Tecnologias e versões

| Camada | Tecnologia | Versão |
|---|---|---|
| Backend | Java, Spring Boot, Hibernate (JPA) | Java 25, Spring Boot 4.1.1 |
| Banco de dados | PostgreSQL (imagem `postgres:16-alpine`) | 16 |
| Frontend | React com Vite, servido por nginx | Node 22 no build, `nginx:alpine` |
| Autenticação | Token de sessão opaco; senhas com BCrypt (`spring-security-crypto`) | |
| Documentação da API | springdoc (Swagger) | `/swagger-ui/index.html` |
| Testes do backend | JUnit 5 e H2 em memória | |
| Infraestrutura | Docker e Docker Compose v2 | |
| Ambiente do cliente | Vercel (front), Render (back-end), Supabase (banco) | planos gratuitos |

## Estrutura do repositório

```
.
├── backend/                      # API Spring Boot
│   ├── src/main/java/com/gabicake/api/
│   │   ├── ApiApplication.java   # classe principal
│   │   ├── config/               # CORS, autenticação, OpenAPI, hash de senha
│   │   ├── controller/           # rotas HTTP
│   │   ├── dto/                  # objetos de entrada e saída
│   │   ├── entity/               # entidades JPA (tabelas do banco)
│   │   ├── exception/            # erros e tratamento global
│   │   ├── model/                # modelos dos contratos JSON
│   │   ├── repository/           # acesso ao banco (Spring Data)
│   │   ├── security/             # interceptor de autorização, perfis e matriz de acesso
│   │   └── service/              # regras de negócio
│   ├── src/main/resources/application.properties
│   ├── src/test/                 # testes automatizados
│   ├── Dockerfile
│   └── pom.xml
├── frontend/                     # aplicação web (React + Vite)
│   ├── src/                      # pages, components, services (API), utils, styles
│   ├── Dockerfile
│   └── nginx.conf                # serve o front e encaminha /api para o backend
├── db/
│   ├── init/                     # scripts 01 a 09, executados em ordem na 1ª criação do banco
│   ├── seed/                     # seed de demonstração final (09)
│   ├── rollback/                 # desfazem as migrações
│   ├── perf/                     # material de desempenho e índices
│   ├── testes/                   # baterias de teste do banco
│   └── verificar.sql             # consultas de conferência
├── docs/                         # requisitos, contrato da API, deploy, evidências e o KT
│   └── kt/                       # documentos de transferência de conhecimento
├── scripts/                      # atualizar-banco.sh, backup.sh, restore.sh e testes
├── .github/workflows/            # CI (testes e subida do zero)
├── docker-compose.yml            # sobe banco, backend e frontend
├── .env.example                  # modelo das variáveis de ambiente
└── README.md
```

## Perfis de acesso

| Perfil | O que pode |
|---|---|
| Sem login | Apenas a tela de login |
| FUNCIONARIO | Clientes, produtos, pedidos (criar e alterar), agenda e lembretes. Não acessa o financeiro e não cancela pedidos |
| GERENTE | Tudo do funcionário, mais o controle financeiro e o cancelamento de pedidos |

Rotas protegidas retornam 401 sem token e 403 quando o perfil não tem permissão. Detalhes em [docs/autorizacao.md](docs/autorizacao.md) e no [Documento de RNs e Perfis de Acesso](docs/Documento%20de%20RNs%20e%20Perfis%20de%20Acesso%20%28KT%29.pdf).

## Escopo entregue

Dos 12 requisitos funcionais, 8 estão implementados, 3 parcialmente (RF003, RF005 e RF010) e 1 não foi implementado (RF011, raio de entrega). O motivo de cada um está na [Situação Final dos RFs](docs/Situa%C3%A7%C3%A3o%20Final%20dos%20RFs.md), e o que ficou de fora está no [Backlog de Continuidade](docs/Backlog%20de%20Continuidade.pdf).

## Rotas da API

| Área | Rotas |
|---|---|
| Autenticação | `POST /auth/login`, `POST /auth/logout` |
| Clientes | `GET /clientes/busca`, `GET /clientes/{id}`, `POST /clientes/cadastro`, `DELETE /clientes/{id}` |
| Produtos | `GET /listar/produtos` |
| Pedidos | `GET /pedidos/consulta`, `GET /pedidos/{id}`, `POST /pedidos/cadastro`, `PATCH /pedidos/{id}` |
| Agenda e lembretes | `GET /agenda`, `GET /lembretes/pedidos-proximos` |
| Entrega | `POST /verificar/entrega` |
| Financeiro | `GET /financeiro/acesso` |
| Usuários | `POST /usuarios/cadastro` |

O contrato completo (entradas, saídas e erros) está em [Definição de Contrato da API](docs/Defini%C3%A7%C3%A3o%20de%20Contrato%20da%20API.md). Com o sistema no ar, a documentação interativa fica em http://localhost:8080/swagger-ui/index.html.

## Documentação e KT

O KT (transferência de conhecimento) fica em [docs/kt/](docs/kt/), um arquivo por assunto.

| Para quê | Documento |
|---|---|
| Subir o sistema do zero | [subir-do-zero.md](docs/kt/subir-do-zero.md) |
| O que faz cada variável de ambiente | [variaveis-de-ambiente.md](docs/kt/variaveis-de-ambiente.md) |
| Integração contínua (CI) | [ci.md](docs/kt/ci.md) |
| Logs | [logs.md](docs/kt/logs.md) |
| Criar usuário e perfil | [usuarios-e-perfis.md](docs/kt/usuarios-e-perfis.md) |
| Trocar senhas e chaves | [senhas-e-chaves.md](docs/kt/senhas-e-chaves.md) |
| Arquitetura, regras de negócio, testes e novas rotas | [backend.md](docs/kt/backend.md) |
| Telas, rotas que consomem e perfis | [mapeamento-telas.md](docs/kt/mapeamento-telas.md) |
| Padrões visuais e protótipo | [interface.md](docs/kt/interface.md) |
| Banco: MER, dicionário, migrações, seed e backup | [mer-final.md](docs/kt/mer-final.md), [dicionario-de-dados.md](docs/kt/dicionario-de-dados.md), [migracoes.md](docs/kt/migracoes.md), [seed.md](docs/kt/seed.md), [backup-restauracao.md](docs/kt/backup-restauracao.md) |

Outros documentos: [Deploy no ambiente do cliente](docs/deploy.md), [Documento de Requisitos](docs/Documento%20de%20Requisitos.pdf), [Matriz de Rastreabilidade](docs/Matriz%20de%20Rastreabilidade.md), [GUIA-QA](docs/GUIA-QA.md) e as evidências em [docs/evidencias/](docs/evidencias/).

## Como contribuir

1. Atualize a `main`: `git checkout main && git pull origin main`
2. Crie uma branch a partir dela: `git checkout -b feature/nome-da-tarefa`
3. Faça commits pequenos, no padrão `tipo(escopo): descrição` (`feat`, `fix`, `docs`, `chore`, `refactor`, `test`)
4. Envie a branch: `git push -u origin feature/nome-da-tarefa`
5. Abra um Pull Request para a `main` e peça revisão de alguém da equipe. O CI roda sozinho no PR

Não faça push direto na `main` e nunca commite o `.env`.

## Equipe

Equipe 4, Projeto Integrador II, UFC Crateús.

| Papel | Integrante |
|---|---|
| Backend 1 (banco de dados) | Warley Alves |
| Backend 2 (rotas e Swagger) | Sanara Carvalho |
| Backend 3 (infraestrutura, autorização e deploy) | Kauê Alves de Souza |

<!-- Completar com os demais integrantes (Requisitos, Design, Frontend 1, 2 e 3, QA). -->
