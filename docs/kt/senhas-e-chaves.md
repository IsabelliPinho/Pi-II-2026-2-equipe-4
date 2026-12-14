# Senhas e chaves

Quais segredos o sistema tem, onde cada um fica e como trocá-lo. Nenhum valor real aparece nos arquivos do repositório; aqui só estão os **nomes** e os **passos**. Os comandos partem da raiz do repositório.

## Mapa dos segredos

| Segredo | Onde fica | Como trocar |
|---|---|---|
| Senha de um usuário do sistema | Banco, tabela `usuario`, coluna `senha_hash` (hash BCrypt) | [Trocar a senha de um usuário](#trocar-a-senha-de-um-usuário) |
| Senha do banco (local) | Arquivo `.env`, que não vai para o Git | [Senha do banco local](#senha-do-banco-local) |
| Senha do banco (hospedado) | Supabase, e a variável `SPRING_DATASOURCE_PASSWORD` no Render | [Senha do banco hospedado](#senha-do-banco-hospedado) |
| Tokens de sessão | Banco, tabela `sessao` (só o hash) | [Encerrar sessões](#encerrar-sessões) |
| Força do BCrypt | Variável `BCRYPT_STRENGTH` (padrão 10) | [Força do BCrypt](#força-do-bcrypt) |

O sistema **não usa chave de assinatura**: o token de sessão é um valor aleatório que só a API valida, consultando o banco. Por isso não há chave de assinatura para guardar nem trocar. A variável `VITE_API_URL` do frontend é só o endereço da API, não é segredo.

## Regras gerais

- Senha, token e chave **nunca** vão para Git, issue, PR, print nem conversa.
- O arquivo `.env` real não deve ser versionado; só o `.env.example`, com valores de exemplo. Confira:
  ```bash
  git check-ignore .env
  ```
  Se o comando imprimir `.env`, ele está ignorado pelo Git. Se não imprimir nada, **não o commite** e avise o grupo.
- Senha digitada em terminal usa `read -s`, que não mostra o que se digita e não deixa a senha no histórico.
- Se um segredo vazou, **troque-o na hora**, mesmo que o vazamento tenha sido apagado depois. Quem viu uma vez continua com o valor.

## Trocar a senha de um usuário

A API não tem rota para trocar senha, então a troca é feita no banco. A senha nova precisa de pelo menos 8 caracteres. O comando grava o **hash** da senha, nunca a senha pura. Mantenha os `$pw$` em volta da senha, para caracteres especiais não quebrarem o comando.

**Hospedado (Supabase)**, no **SQL Editor**:

```sql
update usuario
set senha_hash = extensions.crypt($pw$SENHA_NOVA$pw$, extensions.gen_salt('bf', 10))
where login = 'nome.sobrenome';
```

**Local (Docker)**: o banco precisa da extensão `pgcrypto` e, no ambiente local, a função fica sem o prefixo `extensions.`:

```bash
docker compose exec -T db sh -c 'psql -U "$POSTGRES_USER" -d "$POSTGRES_DB"' <<'SQL'
create extension if not exists pgcrypto;
update usuario
set senha_hash = crypt($pw$SENHA_NOVA$pw$, gen_salt('bf', 10))
where login = 'nome.sobrenome';
SQL
```

Depois da troca:

1. **Apague a senha do texto** do editor ou do histórico do terminal.
2. Teste o login com a senha nova.
3. Se quiser derrubar as sessões que o usuário já tinha, veja [Encerrar sessões](#encerrar-sessões).

Para conferir que o usuário existe, sem mostrar o hash: `select login, ativo from usuario where login = 'nome.sobrenome';`.

## Senha do banco local

O PostgreSQL define a senha na criação do volume. Em uma cópia nova do repositório, recupere o `.env` local ou informe a senha já usada pelo banco. A senha do PostgreSQL é independente da usada na tela de login.

Para **trocar** a senha, combine uma pausa com a equipe e faça uma [cópia de segurança](backup-restauracao.md). Os exemplos usam o proprietário `gabicake`. Substitua esse nome se `POSTGRES_USER` for diferente.

```sh
docker compose stop backend
docker compose exec db psql -X -U gabicake -d postgres
```

No prompt do `psql`, use `\password` e digite a nova senha duas vezes. Saia com `\q`. Esse comando altera apenas o usuário conectado. Se a conexão administrativa falhar, consulte o responsável pelo banco.

Atualize `POSTGRES_PASSWORD` no `.env` com a mesma senha. Aspas simples no arquivo preservam caracteres como `$`. Verifique se há valores antigos no terminal. Confira a conexão antes de subir a aplicação.

```sh
docker compose up -d --wait db
docker compose run --rm atualizar-banco --verificar
```

Caso apareçam pendências, siga [Migrações](migracoes.md). Se estiver atualizado, use `docker compose up -d`.

## Senha do banco hospedado

O banco hospedado fica no Supabase, e o backend (Render) se conecta com a senha dele. A senha precisa ser igual nos dois lugares, então a troca tem dois passos, nesta ordem:

1. **Supabase:** no projeto, abra **Project Settings → Database** e use **Reset database password**. Guarde a senha nova num lugar seguro, sem expô-la.
2. **Render:** no serviço `gabicake-api`, abra **Environment**, edite `SPRING_DATASOURCE_PASSWORD` com a senha nova e salve. O Render reinicia o serviço sozinho.
3. Confira que a API voltou: `https://gabicake-api.onrender.com/actuator/health` deve mostrar `"status":"UP"`. Se não voltar, abra a aba **Logs** do serviço ([logs.md](logs.md)) e procure o erro de autenticação do banco.

Entre a troca no Supabase e a troca no Render, a API fica sem conseguir se conectar. Faça os dois passos seguidos. O endereço e o usuário da conexão não mudam com a troca da senha. O restante das variáveis do ambiente hospedado está em [../deploy.md](../deploy.md).

## Encerrar sessões

As sessões ficam na tabela `sessao`. Apagar as linhas faz o usuário precisar entrar de novo.

```sql
-- derruba as sessões de um usuário
delete from sessao
where usuario_id = (select id from usuario where login = 'nome.sobrenome');

-- derruba todas as sessões (todo mundo precisa entrar de novo)
delete from sessao;
```

Use isso quando trocar uma senha, desativar um usuário ([usuarios-e-perfis.md](usuarios-e-perfis.md)) ou se um token vazou. Um token que apareceu fora do navegador deve ser tratado como vazado: apague as sessões.

Sem ação nenhuma, a sessão expira sozinha: 8 horas depois de criada, ou 30 minutos sem uso.

## Força do BCrypt

A variável `BCRYPT_STRENGTH` (padrão `10`) define o custo do hash das senhas novas. Aumentar o valor deixa o hash mais difícil de quebrar e o login um pouco mais lento. As senhas já gravadas são **regravadas com o custo novo no próximo login** de cada usuário, sem trabalho manual. Para alterá-la, edite a variável no `.env` (local) ou no Render (hospedado) e reinicie o backend. Os testes de segurança do projeto usam o custo padrão.

## Se um segredo vazou

1. **Senha de usuário:** troque pelo banco e apague as sessões dele.
2. **Senha do banco:** faça a troca nos dois lugares (Supabase e Render).
3. **Token de sessão:** `delete from sessao;`.
4. **Algo foi para o Git:** apagar o arquivo em um commit novo **não** remove o valor do histórico. Considere o segredo comprometido e troque-o, além de avisar o grupo.
5. Registre o ocorrido para o grupo, sem escrever o valor do segredo.
