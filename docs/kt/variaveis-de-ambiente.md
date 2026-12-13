# Variáveis de ambiente

O Gabi Cake é configurado por variáveis de ambiente, em três níveis: as do arquivo `.env` (uso local), as que o `docker-compose.yml` repassa ao backend e as do ambiente hospedado (Render e Vercel). Nunca coloque senhas ou chaves reais no repositório: o `.env` está no `.gitignore`, e só o `.env.example` (com valores de exemplo) é versionado.

## 1. Variáveis do `.env` (uso local)

Criadas com `cp .env.example .env` (PowerShell: `Copy-Item .env.example .env`).

| Variável | O que faz | Valor no `.env.example` | Quando mudar |
|---|---|---|---|
| `APP_TZ` | Fuso horário do banco, do backend e do front. Evita horários deslocados na agenda | `America/Fortaleza` | Só se a loja mudar de fuso |
| `POSTGRES_DB` | Nome do banco de dados | `gabicake` | Normalmente nunca |
| `POSTGRES_USER` | Usuário do banco (o backend usa o mesmo) | `gabicake` | Normalmente nunca |
| `POSTGRES_PASSWORD` | Senha do banco | `troque_esta_senha` | Para uso fora do computador pessoal, troque por uma senha própria |
| `DB_HOST_PORT` | Porta do seu computador para acessar o banco com DBeaver, pgAdmin ou `psql` | `5432` | Se a porta 5432 já estiver ocupada |
| `BACKEND_PORT` | Porta da API no seu computador | `8080` | Veja o aviso abaixo |
| `FRONTEND_PORT` | Porta do front no navegador | `3000` | Se a porta 3000 já estiver ocupada |

Pontos de atenção:

- **`POSTGRES_DB`, `POSTGRES_USER` e `POSTGRES_PASSWORD` só valem na primeira criação do banco**, quando o volume está vazio. Mudar o `.env` depois não altera um banco que já existe: ou você apaga o volume (`docker compose down -v`, o que apaga os dados) ou troca a senha dentro do banco (veja [senhas-e-chaves.md](senhas-e-chaves.md)).
- **Mude `BACKEND_PORT` com cuidado.** O nginx do front encaminha `/api/` para `http://backend:8080/`, com a porta fixa no arquivo `frontend/nginx.conf`. Se você trocar `BACKEND_PORT`, o backend passa a escutar em outra porta e o front deixa de encontrá-lo, a menos que você edite o `nginx.conf` também. Para uso normal, mantenha `8080`.
- `DB_HOST_PORT` só afeta o acesso de fora. Dentro do Docker, o backend acessa o banco por `db:5432`, e essa porta não muda.
- `FRONTEND_PORT` só afeta a porta do seu computador. Dentro do container, o nginx escuta na porta 80.
- Sem o arquivo `.env`, o `docker-compose.yml` usa valores padrão para o banco, mas o backend não recebe a senha. **Sempre crie o `.env`** antes de subir.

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
| `SPRING_JPA_SHOW_SQL` | Mostra no log cada comando SQL | Útil para depurar, mas deixa o log ruidoso. O padrão local é `true` (definido em `backend/src/main/resources/application.properties`); no ambiente hospedado ele é `false` |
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
