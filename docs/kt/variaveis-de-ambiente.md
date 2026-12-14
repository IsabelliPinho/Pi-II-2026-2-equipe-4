# Variáveis de ambiente

O Gabi Cake é configurado por variáveis de ambiente, em três níveis: as do arquivo `.env` (uso local), as que o `docker-compose.yml` repassa ao backend e as do ambiente hospedado (Render e Vercel). Nunca coloque senhas ou chaves reais no repositório: o `.env` está no `.gitignore`, e só o `.env.example` (com valores de exemplo) é versionado.

## 1. Variáveis do `.env` (uso local)

Na raiz do projeto, preserve o `.env` local. No PowerShell, `if (!(Test-Path .env)) { Copy-Item .env.example .env }` cria o arquivo apenas quando necessário. No Bash, use `test -f .env || cp .env.example .env`.

| Variável | Valor inicial | Como decidir |
|---|---|---|
| `APP_TZ` | `America/Fortaleza` | Mantenha o fuso da loja. |
| `POSTGRES_DB` | `gabicake` | Em volume existente use o nome exato. Por exemplo, `gabicakeDB` e `gabicake` são bancos diferentes. |
| `POSTGRES_USER` | `gabicake` | Informe o usuário do PostgreSQL que administra as tabelas. |
| `POSTGRES_PASSWORD` | Obrigatória | Substitua o exemplo antes de iniciar. Em volume existente use a senha já gravada. |
| `DB_HOST_PORT` | `5432` | Se estiver ocupada ou reservada no Windows, tente `5433`. A conexão entre serviços continua em `db:5432`. |
| `BACKEND_PORT` | `8080` | Mantenha 8080 porque o nginx usa `backend:8080`. |
| `FRONTEND_PORT` | `3000` | Se mudar a porta, ajuste os endereços usados no navegador. |
| `GABICAKE_BACKUP_DIR` | `./backups/migracoes` | Opcional. Pasta privada dos arquivos `.dump` da rotina. Prefira um caminho absoluto fora de pastas sincronizadas e da árvore Git. |

O Compose lê o ambiente do terminal com precedência sobre o arquivo. Em caso de dúvida, abra outro terminal e use `docker compose config --quiet`. Esse comando valida o arquivo sem imprimir os segredos. A verificação de conexão é feita por `docker compose run --rm atualizar-banco --verificar`.

O PostgreSQL cria usuário, senha e banco ao inicializar um volume vazio. Alterar o `.env` em um volume antigo muda a configuração das conexões, mas mantém as contas e os bancos gravados. Consulte [diagnóstico](subir-do-zero.md) e [troca de senha](senhas-e-chaves.md#senha-do-banco-local).

## 2. Variáveis que o `docker-compose.yml` repassa ao backend

Já vêm configuradas e normalmente não precisam de ajuste.

| Variável | O que faz | Valor |
|---|---|---|
| `TZ` | Fuso do container | `APP_TZ` do `.env` |
| `SERVER_PORT` | Porta em que a API escuta | `BACKEND_PORT` do `.env` (padrão 8080) |
| `SPRING_DATASOURCE_URL` | Endereço do banco | `jdbc:postgresql://db:5432/<POSTGRES_DB>` |
| `SPRING_DATASOURCE_USERNAME` | Usuário do banco | `POSTGRES_USER` do `.env` |
| `SPRING_DATASOURCE_PASSWORD` | Senha do banco | `POSTGRES_PASSWORD` do `.env` |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | O Hibernate só confere se as entidades batem com o banco (`validate`) e nunca altera tabelas | `validate` |
| `APP_CORS_ORIGINS` | Origens que podem chamar a API pelo navegador, separadas por vírgula | `*` (qualquer origem) se não for definida |

O banco só muda por script SQL (veja [migracoes.md](migracoes.md)). Uma entidade com coluna ou tipo diferente do banco impede o backend de iniciar, porque o modo é `validate`.

## 3. Variáveis opcionais do backend

Não estão no `.env.example`. Para usar uma delas localmente, acrescente a linha na seção `environment` do serviço `backend` no `docker-compose.yml`.

| Variável | O que faz | Observação |
|---|---|---|
| `APP_AUTH_ENABLED` | Liga ou desliga a autorização por token e perfil | O padrão é `true` (ligada). Só desligue para depuração local e **nunca** em ambiente hospedado |
| `BCRYPT_STRENGTH` | Custo do hash BCrypt das senhas | O padrão é `10`, o mesmo usado nos hashes do seed. Valores maiores deixam o login mais lento. Hashes antigos são atualizados no próximo login |
| `SPRING_JPA_SHOW_SQL` | Mostra no log cada comando SQL | Útil para depurar, mas deixa o log ruidoso. O padrão local é `false` (definido em `backend/src/main/resources/application.properties`); no ambiente hospedado ele é `false` |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | Máximo de conexões do backend com o banco | Usado no ambiente hospedado (`5`) para respeitar o limite do plano gratuito |
| `JAVA_TOOL_OPTIONS` | Opções da JVM, como limite de memória | Usado no ambiente hospedado (`-Xmx320m -XX:+UseSerialGC`) |

## 4. Ambiente hospedado

A operação completa está em [../deploy.md](../deploy.md). Os valores sensíveis ficam só no painel de cada serviço, nunca no repositório.

**Render (backend)**

| Variável | Finalidade |
|---|---|
| `SPRING_DATASOURCE_URL` | Endereço JDBC do banco no Supabase (Session pooler, com `sslmode=require`) |
| `SPRING_DATASOURCE_USERNAME` | Usuário do pooler (`postgres.<id-do-projeto>`) |
| `SPRING_DATASOURCE_PASSWORD` | Senha do banco no Supabase (segredo) |
| `SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE` | `5` |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | `none` |
| `SPRING_JPA_SHOW_SQL` | `false` |
| `SERVER_PORT` e `PORT` | `8080` |
| `JAVA_TOOL_OPTIONS` | `-Xmx320m -XX:+UseSerialGC` |
| `APP_CORS_ORIGINS` | Endereço do front (`https://gabicake-mu.vercel.app`) |

Quando a origem do front mudar, atualize `APP_CORS_ORIGINS`: sem isso, o navegador bloqueia as chamadas à API (erro de CORS).

**Vercel (front)**

| Variável | Finalidade |
|---|---|
| `VITE_API_URL` | Endereço da API (`https://gabicake-api.onrender.com`, sem barra no final) |

O front usa `VITE_API_URL` quando ela existe e, caso contrário, usa `/api` (que o nginx encaminha ao backend, como no uso local). A variável é lida **na hora do build**: depois de mudá-la, é preciso publicar o front de novo.

## 5. Regras gerais

- Segredos (senhas, tokens e chaves) ficam em variáveis de ambiente do serviço, nunca em arquivos versionados.
- Não commite o `.env`. Antes de commitar, `git status` não deve listá-lo.
- Para trocar senhas e chaves, siga [senhas-e-chaves.md](senhas-e-chaves.md).
