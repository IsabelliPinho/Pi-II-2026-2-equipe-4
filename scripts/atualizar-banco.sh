#!/bin/sh
# Executado pelo serviço atualizar-banco do Compose. Requer o esquema 07 ou posterior.
set -eu
umask 077
falhar() { printf 'ERRO | %s\n' "$1" >&2; exit 1; }
modo=${1:---verificar}
case "$modo" in
    --verificar|--aplicar) ;;
    *) falhar "Use --verificar ou --aplicar." ;;
esac
[ "$#" -le 1 ] || falhar "Informe apenas um modo."
[ -n "${PGUSER:-}" ] && [ -n "${PGPASSWORD:-}" ] || falhar "Confira POSTGRES_USER e POSTGRES_PASSWORD no .env."
# Aceitar nomes simples, inclusive com maiúsculas. Impedir uma URI no lugar do nome.
case "${PGDATABASE:-}" in
    ''|postgres|template0|template1|*[!a-zA-Z0-9_.-]*) falhar "Confira POSTGRES_DB no .env. Use o nome exato do banco do projeto." ;;
esac
export PGHOST=db PGPORT=5432 PGCONNECT_TIMEOUT=6 PGAPPNAME=gabicake-migracao
export PGOPTIONS='-c lock_timeout=10s -c search_path=public'

sql() { psql -X -w -qAt -v ON_ERROR_STOP=1 "$@"; }
printf 'Destino local | db:5432 / %s | usuário %s\n' "$PGDATABASE" "$PGUSER"
if ! sql -c 'SELECT 1' >/dev/null; then
    echo 'Confira a senha e o nome em POSTGRES_DB, inclusive as maiúsculas.' >&2
    echo 'Bancos disponíveis se o acesso administrativo estiver autorizado' >&2
    sql -d postgres -c "SELECT datname FROM pg_database WHERE NOT datistemplate ORDER BY 1" >&2 || :
    falhar "Conexão recusada. Nenhuma migração executada."
fi

# O projeto não possui tabela de versões. Conferir o que os scripts anteriores criam.
base=$(sql <<'SQL'
SELECT count(*) = 10
   AND EXISTS (SELECT FROM pg_extension WHERE extname = 'pg_trgm')
   AND (SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public'
        AND (table_name, column_name) IN (
            ('pedido','desconto'), ('pedido','nome_gerente'), ('pedido','atualizado_em'),
            ('pedido','data_pedido'), ('usuario','tentativas_falhas'), ('usuario','bloqueado_ate'),
            ('configuracao_loja','url_planilha_financeira'), ('sessao','token_hash')
        )) = 8
FROM pg_tables WHERE schemaname = 'public' AND tablename IN
  ('cliente','gerente','produto','pedido','item_pedido','perfil','usuario',
   'usuario_perfil','configuracao_loja','sessao');
SQL
)
[ "$base" = t ] || falhar "Estrutura anterior à 07 ou incompleta. Confira o destino e docs/kt/migracoes.md."

verificar_08() {
    sql <<'SQL'
SELECT count(*) = 3 FROM pg_index
WHERE indisunique AND indisvalid AND indexrelid IN (
    to_regclass('public.uq_cliente_nome_normalizado_telefone'),
    to_regclass('public.uq_gerente_nome_normalizado'),
    to_regclass('public.uq_produto_nome_normalizado'));
SQL
}

verificar_09() {
    sql <<'SQL'
SELECT (SELECT count(*) FROM information_schema.columns WHERE table_schema = 'public'
         AND ((table_name = 'cliente_telefone' AND column_name IN ('cliente_id','ordem','telefone'))
           OR (table_name = 'item_pedido' AND column_name IN ('andar','cobertura','decoracao','restricoes')))) = 7
   AND EXISTS (SELECT FROM pg_class WHERE oid = to_regclass('public.cliente_telefone') AND relrowsecurity)
   AND to_regclass('public.idx_cliente_fone_digitos') IS NOT NULL
   AND to_regclass('public.idx_adicional_fone_digitos') IS NOT NULL
   AND to_regprocedure('public.vincular_gerente(integer)') IS NOT NULL
   AND EXISTS (SELECT FROM pg_constraint WHERE conrelid = 'public.configuracao_loja'::regclass
               AND conname = 'ck_loja_planilha' AND convalidated)
   AND (SELECT count(*) FROM pg_trigger WHERE tgenabled IN ('O','A') AND (tgrelid,tgname) IN (
        (to_regclass('public.cliente_telefone'),'conferir_adicional'),
        ('public.cliente'::regclass,'conferir_principal'),
        ('public.usuario_perfil'::regclass,'completar_gerente'))) = 3;
SQL
}

verificar_10() {
    sql <<'SQL'
SELECT EXISTS (SELECT FROM information_schema.columns WHERE table_schema='public'
               AND table_name='produto' AND column_name='unidade' AND is_nullable='NO'
               AND column_default LIKE '''UN''%')
   AND EXISTS (SELECT FROM pg_constraint WHERE conrelid='public.produto'::regclass
               AND conname='ck_produto_unidade' AND convalidated)
   AND EXISTS (SELECT FROM information_schema.columns WHERE table_schema='public'
               AND table_name='item_pedido' AND column_name='valor_item'
               AND numeric_precision=23 AND numeric_scale=2);
SQL
}

ok10=$(verificar_10)
ok08=$(verificar_08)
ok09=$(verificar_09)
if [ "$ok08" = t ] && [ "$ok09" = t ] && [ "$ok10" = t ]; then
    echo "Banco atualizado até a migração 10. Nenhuma alteração necessária."
    exit 0
fi
set --
if [ "$ok08" != t ]; then set -- "$@" 08-unicidade-cadastros.sql; fi
if [ "$ok09" != t ]; then set -- "$@" 09-backend1.sql; fi
if [ "$ok10" != t ]; then set -- "$@" 10-unidades.sql; fi
for arquivo do
    [ -s "/migracoes/$arquivo" ] || falhar "Arquivo ausente em db/init/$arquivo."
    echo "Pendente | $arquivo"
done
if [ "$modo" = --verificar ]; then
    echo "Sem alterações. Pare o backend e execute docker compose run --rm atualizar-banco --aplicar"
    exit 0
fi

# Uma execução por diretório de backup. Não abrir a base para alterações com a API ativa.
trava=/copias/.atualizacao-em-curso
mkdir "$trava" || falhar "Confira as permissões da pasta de cópias e se outra atualização está em curso."
trap 'rmdir "$trava"' EXIT
trap 'exit 1' HUP INT TERM
conferir_conexoes() {
    outras=$(sql -c "SELECT count(*) FROM pg_stat_activity WHERE datname = current_database()
                    AND backend_type = 'client backend' AND pid <> pg_backend_pid()")
    [ "$outras" = 0 ] || falhar "Há outras conexões. Rode docker compose stop backend e feche os clientes SQL."
}
conferir_conexoes

# O arquivo só recebe a extensão .dump depois da leitura completa do conteúdo.
destino="gabicake-${PGDATABASE}-$(date -u +%Y%m%dT%H%M%SZ)"
cd /copias
[ ! -e "$destino.dump" ] && [ ! -e "$destino.parcial" ] || falhar "Já existe uma cópia com este nome."
pg_dump -w -Fc -f "$destino.parcial" || falhar "Falha no backup. Nenhuma migração executada."
pg_restore -f /dev/null "$destino.parcial" || falhar "Não foi possível ler o backup."
mv "$destino.parcial" "$destino.dump"
sha256sum "$destino.dump" > "$destino.dump.sha256"
sha256sum -c "$destino.dump.sha256"
echo "Backup verificado | $destino.dump"

conferir_conexoes
for arquivo do
    echo "Aplicando | $arquivo"
    # Cada arquivo já possui BEGIN e COMMIT. ON_ERROR_STOP interrompe o lote na primeira falha.
    sql -f "/migracoes/$arquivo" || falhar "Falha em $arquivo. Confira a mensagem acima e preserve o backup."
done
[ "$(verificar_08)" = t ] && [ "$(verificar_09)" = t ] && [ "$(verificar_10)" = t ] || falhar "Validação final incompleta. Confira o esquema."
echo "Banco atualizado até a migração 10. Suba a aplicação com docker compose up -d --build."
