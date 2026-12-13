#!/usr/bin/env bash
# Medição dos RNFs automatizáveis do Gabi Cake (RNF001 e RNF003).
# Uso:  bash scripts/medir-rnf.sh [URL_DA_API]
#   Local:      bash scripts/medir-rnf.sh http://localhost:8080
#   Hospedado:  bash scripts/medir-rnf.sh https://gabicake-api.onrender.com
# Hospedado: LOGIN=usuario SENHA=senha bash scripts/medir-rnf.sh URL
# Variáveis opcionais: LOGIN, SENHA, N (requisições por rota, padrão 40),
#   URL_BUSCA, URL_PEDIDOS, URL_AGENDA (caminhos com query string).
set -u

API="${1:-http://localhost:8080}"
LOGIN="${LOGIN:-gabriela.almeida}"
SENHA="${SENHA:-Senha@123}"
N="${N:-40}"
URL_BUSCA="${URL_BUSCA:-/clientes/busca?busca=mar}"
URL_PEDIDOS="${URL_PEDIDOS:-/pedidos/consulta}"
HOJE=$(date +%Y-%m-%d)
URL_AGENDA="${URL_AGENDA:-/agenda?data=$HOJE}"
URL_LEMBRETES="${URL_LEMBRETES:-/lembretes/pedidos-proximos?dias=2}"
URL_PRODUTOS="/listar/produtos"

echo "=== Medição de RNF — $(date '+%d/%m/%Y %H:%M') — API: $API ==="

# Aquecimento: a instância gratuita do Render pode estar dormindo (~1 min)
echo "Aquecendo a API..."
curl -s -o /dev/null --max-time 120 "$API/actuator/health"

RESP=$(curl -s -X POST "$API/auth/login" -H "Content-Type: application/json" \
  -d "{\"login\":\"$LOGIN\",\"senha\":\"$SENHA\"}")
if ! echo "$RESP" | grep -q '"token":"'; then
  echo "Falha no login: $(echo "$RESP" | sed -E 's/[A-Za-z0-9_.-]{30,}/***/g')"
  echo "Confira LOGIN e SENHA (no ambiente hospedado a senha NÃO é a do seed)."
  exit 1
fi
TOKEN=$(echo "$RESP" | sed -E 's/.*"token":"([^"]*)".*/\1/')
echo "Login ok (token não é exibido)."

echo
echo "--- RNF001: Desempenho (meta: 95% das operações em até 3 s) ---"
medir() {
  local nome="$1" caminho="$2" ok=0 rapidas=0 tempos=()
  for _ in $(seq 1 "$N"); do
    saida=$(curl -s -o /dev/null -w "%{http_code} %{time_total}" \
      -H "Authorization: Bearer $TOKEN" "$API$caminho")
    cod=${saida% *}; t=${saida#* }
    if [ "$cod" = "200" ]; then
      ok=$((ok+1)); tempos+=("$t")
      awk -v t="$t" 'BEGIN{exit !(t<=3.0)}' && rapidas=$((rapidas+1))
    fi
  done
  if [ "$ok" -eq 0 ]; then
    echo "$nome: nenhuma resposta 200 (confira o caminho: $caminho)"; return
  fi
  p95=$(printf '%s\n' "${tempos[@]}" | sort -n | awk -v n="$ok" 'NR==int((n*0.95)+0.999){print; exit}')
  pct=$(awk -v r="$rapidas" -v n="$N" 'BEGIN{printf "%.1f", r*100/n}')
  echo "$nome: $ok/$N respostas 200 | até 3 s: $rapidas ($pct%) | p95: ${p95}s"
  TOTAL_N=$((TOTAL_N+N)); TOTAL_R=$((TOTAL_R+rapidas))
}
TOTAL_N=0; TOTAL_R=0
medir "Buscar cliente   " "$URL_BUSCA"
medir "Consultar pedidos" "$URL_PEDIDOS"
medir "Acessar agenda   " "$URL_AGENDA"
medir "Listar produtos  " "$URL_PRODUTOS"
medir "Lembretes        " "$URL_LEMBRETES"
if [ "$TOTAL_N" -gt 0 ]; then
  awk -v r="$TOTAL_R" -v n="$TOTAL_N" 'BEGIN{p=r*100/n; printf "GERAL: %d/%d em até 3 s (%.1f%%) -> %s\n", r, n, p, (p>=95?"ATENDIDO":"NAO ATENDIDO")}'
fi

echo
echo "--- RNF003: Segurança (meta: sem token, nenhuma rota restrita responde dados) ---"
falhas=0
checar() {
  local metodo="$1" caminho="$2"
  cod=$(curl -s -o /dev/null -w "%{http_code}" -X "$metodo" "$API$caminho" \
        -H "Content-Type: application/json" -d '{}')
  if [ "$cod" = "401" ]; then r="OK (401)"; else r="FALHA ($cod)"; falhas=$((falhas+1)); fi
  printf '%-7s %-34s sem token -> %s\n' "$metodo" "$caminho" "$r"
}
checar GET  "/clientes/busca?busca=mar"
checar GET  "/clientes/1"
checar POST "/clientes/cadastro"
checar GET  "/listar/produtos"
checar GET  "/pedidos/consulta"
checar GET  "/pedidos/1"
checar POST "/pedidos/cadastro"
checar GET  "/agenda?data=$HOJE"
checar GET  "/lembretes/pedidos-proximos?dias=2"
checar POST "/verificar/entrega"
checar GET  "/financeiro/acesso"
checar POST "/usuarios/cadastro"
echo "Rotas restritas verificadas: 12 | falhas: $falhas -> $([ "$falhas" -eq 0 ] && echo ATENDIDO || echo NAO ATENDIDO)"

echo
echo "--- RNF003: perfil FUNCIONARIO não acessa dados financeiros (403) ---"
echo "(use scripts/testar-autorizacao.sh para a matriz completa por perfil)"
