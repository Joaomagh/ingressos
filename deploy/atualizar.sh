#!/usr/bin/env bash
# Atualiza o ingressos no servidor: código (compose/configs), imagens e containers.
# Roda à mão ou pelo workflow "Deploy (Oracle Cloud)" depois que as imagens saem.
set -euo pipefail

cd "${PASTA:-/opt/ingressos}"
git pull -q --ff-only
docker compose -f compose.prod.yml pull -q
docker compose -f compose.prod.yml up -d --remove-orphans

# espera a API ficar saudável (o healthcheck do compose usa o actuator)
for _ in $(seq 1 30); do
  if [ "$(docker inspect -f '{{.State.Health.Status}}' "$(docker compose -f compose.prod.yml ps -q api)")" = healthy ]; then
    echo "API saudável"
    # Monitoramento é extra: se falhar, avisa, mas não derruba o deploy do site.
    # O restart faz o Prometheus reler a configuração. Um HUP logo depois do up o derrubava,
    # porque chegava antes de ele estar pronto para receber sinais.
    if docker compose -f deploy/monitoramento/compose.yml up -d --remove-orphans \
      && docker compose -f deploy/monitoramento/compose.yml restart prometheus; then
      echo "Monitoramento no ar"
    else
      echo "Aviso: o monitoramento não subiu" >&2
    fi
    docker image prune -f >/dev/null
    exit 0
  fi
  sleep 10
done
echo "API não ficou saudável a tempo" >&2
docker compose -f compose.prod.yml logs --tail 50 api >&2
exit 1
