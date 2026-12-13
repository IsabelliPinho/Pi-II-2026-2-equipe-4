# Criar e aplicar migrações

O projeto versiona o esquema em arquivos SQL numerados em `db/init/`. O Docker Compose monta essa pasta no diretório de inicialização do PostgreSQL, que executa os arquivos em ordem de nome ao preparar um volume vazio. Para um volume existente, aplique os scripts pendentes com `psql`. No Compose, o Hibernate valida o esquema quando o backend inicia. [Docker Compose](../../docker-compose.yml) · [Reconstrução verificada](../evidencias/evidencia-ciclo-banco.txt)

## Ordem atual

| Arquivo | Efeito |
|---|---|
| [01-schema.sql](../../db/init/01-schema.sql) | Cria cliente, gerente, produto, pedido e item de pedido. |
| [02-seed.sql](../../db/init/02-seed.sql) | Carrega a massa inicial local. |
| [03-indices.sql](../../db/init/03-indices.sql) | Instala `pg_trgm` e cria os índices de busca de clientes. |
| [04-usuarios-perfis.sql](../../db/init/04-usuarios-perfis.sql) | Cria usuários, perfis e seus vínculos. Migra os gerentes cadastrados. |
| [05-senha-hash-gerente.sql](../../db/init/05-senha-hash-gerente.sql) | Exige formato BCrypt na coluna legada de senha do gerente. |
| [06-seed-usuarios.sql](../../db/init/06-seed-usuarios.sql) | Acrescenta funcionários de teste e verifica a presença de usuário ativo por perfil. |
| [07-requisitos-essenciais.sql](../../db/init/07-requisitos-essenciais.sql) | Ajusta pedidos e autenticação. Cria a configuração de loja e as sessões. |
| [08-unicidade-cadastros.sql](../../db/init/08-unicidade-cadastros.sql) | Define a unicidade normalizada para clientes, gerentes e produtos. |
| [09-backend1.sql](../../db/init/09-backend1.sql) | Adiciona telefones e personalizações, completa vínculos de gerentes e valida os status e o link financeiro. |

## Instalar a migração 09

Em um volume vazio, o Compose executa os scripts de `db/init/` em ordem. Em um banco já inicializado até a versão 08, aplique apenas o novo arquivo antes de iniciar o backend atualizado. O arquivo `db/seed/09-demonstracao-final.sql` é uma carga opcional de demonstração, independente da migração.

### Base local existente

Execute na raiz do projeto em Bash. Confira o destino e mantenha uma cópia de segurança. Programe a atualização sem cadastros simultâneos.

```bash
docker compose up -d --wait db
docker compose exec -T db sh -c 'psql -X -U "$POSTGRES_USER" -d "$POSTGRES_DB" -c "SELECT current_database(), version()"'
bash scripts/backup.sh
docker compose exec -T db sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < db/init/09-backend1.sql
```

Após o `COMMIT`, reconstrua os serviços.

```bash
docker compose up -d --build backend frontend
```

O script roda em uma transação e pode ser reaplicado. Se houver erro, a transação inteira é revertida. Mantenha a aplicação anterior até resolver a causa. Para voltar ao esquema anterior depois do commit, restaure a cópia em uma base separada e confira os dados antes de trocar de versão. [Backup e restauração](backup-restauracao.md)

### Conferir dados antigos

* Os contatos principais ficam em `cliente.telefone`. Só números adicionais são gravados em `cliente_telefone`.
* A migração preserva os sete estados dos pedidos e deixa as personalizações antigas vazias.
* Se houver conflito de nome, confira a conta indicada no erro. Só associe um registro preexistente depois de comprovar a identidade e a disponibilidade do vínculo. A migração não associa homônimos automaticamente.
* Confira se `url_planilha_financeira` contém um link HTTPS válido ou `NULL`. A migração recusa links incompatíveis sem apagar o valor atual.
* A tabela adicional usa segurança por linha. Se a aplicação usar uma conta sem privilégios de proprietário, revise as permissões e as políticas dessa conta antes do deploy. Mantenha o acesso anônimo desabilitado.

```sql
-- A primeira consulta deve retornar uma tabela. A segunda deve retornar zero linhas.
SELECT to_regclass('public.cliente_telefone');
SELECT u.id FROM usuario u
JOIN usuario_perfil up ON up.usuario_id = u.id
JOIN perfil p ON p.id = up.perfil_id
WHERE p.nome = 'GERENTE' AND u.gerente_id IS NULL;
```

## Testar em uma base isolada

Execute os testes em uma base de teste com as migrações 01 a 09 e os dados de demonstração. A suíte SQL encerra as alterações de teste com `ROLLBACK`. Sequências de identidade podem avançar.

```bash
docker compose exec -T db sh -c 'psql -X -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d "$POSTGRES_DB"' < db/testes/testes-backend1.sql
cd backend
mvn test
```

Para repetir os testes de persistência com PostgreSQL, defina `SPRING_DATASOURCE_USERNAME` e `SPRING_DATASOURCE_PASSWORD` no ambiente de teste e ajuste o endereço do banco local. A classe usa `validate` para o banco externo. Apenas o H2 em memória usa `create-drop`.

```bash
PG_TEST_URL=jdbc:postgresql://localhost:5432/gabicake_teste \
PG_TEST_DRIVER=org.postgresql.Driver \
PG_TEST_DIALECT=org.hibernate.dialect.PostgreSQLDialect \
mvn test
```

## Próximas migrações

Reserve o próximo número em `db/init/`. Preserve os scripts já publicados. Valide os dados existentes, documente a recuperação e atualize o mapeamento JPA, o [MER](mer-final.md), o [dicionário](dicionario-de-dados.md) e os testes. Verifique a aplicação em banco novo, a atualização de um banco preenchido e a reaplicação.
