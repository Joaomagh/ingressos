#!/usr/bin/env bash
# Prepara um Ubuntu novo (Oracle Always Free ARM ou qualquer VPS) para os projetos.
# Pode rodar de novo sem estragar nada.
#   curl -fsSL https://raw.githubusercontent.com/Joaomagh/ingressos/main/deploy/preparar-servidor.sh -o preparar.sh
#   less preparar.sh   # leia antes de rodar
#   sudo bash preparar.sh
set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
  echo "Rode com sudo: sudo bash preparar.sh" >&2
  exit 1
fi
USUARIO="${SUDO_USER:-ubuntu}"
export DEBIAN_FRONTEND=noninteractive

passo() { printf '\n==> %s\n' "$*"; }

passo "Atualizando o sistema"
apt-get update -q
apt-get upgrade -yq
apt-get install -yq ca-certificates curl git unattended-upgrades fail2ban

passo "Atualizações de segurança automáticas (reinicia às 4h se precisar)"
cat > /etc/apt/apt.conf.d/20auto-upgrades <<'CONF'
APT::Periodic::Update-Package-Lists "1";
APT::Periodic::Unattended-Upgrade "1";
CONF
cat > /etc/apt/apt.conf.d/52portfolio <<'CONF'
Unattended-Upgrade::Automatic-Reboot "true";
Unattended-Upgrade::Automatic-Reboot-Time "04:00";
CONF
systemctl enable --now unattended-upgrades fail2ban

passo "Firewall: SSH, 80 e 443"
if [ -f /etc/iptables/rules.v4 ]; then
  # Imagens da Oracle: iptables com um REJECT no fim da INPUT. As regras entram antes dele.
  # Feito antes de instalar o Docker, para o "save" não gravar as regras dele.
  liberar() {
    iptables -C INPUT "$@" -j ACCEPT 2>/dev/null && return 0
    local linha
    linha=$(iptables -L INPUT --line-numbers | awk '/REJECT/ {print $1; exit}')
    iptables -I INPUT "${linha:-1}" "$@" -j ACCEPT
  }
  liberar -p tcp -m multiport --dports 80,443
  liberar -p udp --dport 443
  if command -v docker >/dev/null; then
    echo "Docker já instalado: regras aplicadas, mas não gravadas (para não gravar as do Docker)."
    echo "Elas valem até reiniciar; grave à mão com: sudo netfilter-persistent save"
  else
    netfilter-persistent save
  fi
elif command -v ufw >/dev/null; then
  ufw allow OpenSSH
  ufw allow 80,443/tcp
  ufw allow 443/udp
  ufw --force enable
fi

passo "Memória de reserva (swap de 2 GB)"
if ! swapon --show | grep -q .; then
  fallocate -l 2G /swapfile
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
  echo 'vm.swappiness=10' > /etc/sysctl.d/90-swap.conf
  sysctl -q -p /etc/sysctl.d/90-swap.conf
fi

passo "Docker"
mkdir -p /etc/docker
# driver "local" comprime e gira os logs sozinho: o disco não enche com log
[ -f /etc/docker/daemon.json ] || echo '{ "log-driver": "local" }' > /etc/docker/daemon.json
if ! command -v docker >/dev/null; then
  curl -fsSL https://get.docker.com | sh
fi
usermod -aG docker "$USUARIO"
docker network inspect borda >/dev/null 2>&1 || docker network create borda

passo "SSH só com chave"
if [ -s "/home/$USUARIO/.ssh/authorized_keys" ]; then
  printf 'PasswordAuthentication no\nPermitRootLogin no\n' > /etc/ssh/sshd_config.d/10-portfolio.conf
  systemctl reload ssh 2>/dev/null || systemctl reload sshd
else
  echo "Sem chave em /home/$USUARIO/.ssh/authorized_keys: senha continua liberada."
fi

passo "Pastas dos projetos"
mkdir -p /opt/borda /opt/ingressos /opt/backups
chown "$USUARIO:$USUARIO" /opt/borda /opt/ingressos
chmod 700 /opt/backups

passo "Backup diário dos bancos (3h30, guarda 7 dias)"
cat > /usr/local/bin/backup-bancos <<'SCRIPT'
#!/usr/bin/env bash
# Faz o dump de todo Postgres com a etiqueta backup.postgres=true.
set -euo pipefail
destino=/opt/backups
for c in $(docker ps --filter label=backup.postgres=true --format '{{.Names}}'); do
  arquivo="$destino/$c-$(date +%F).sql.gz"
  docker exec "$c" sh -c 'pg_dump -U "$POSTGRES_USER" "$POSTGRES_DB"' | gzip > "$arquivo.tmp"
  mv "$arquivo.tmp" "$arquivo"
done
find "$destino" -name '*.sql.gz' -mtime +7 -delete
SCRIPT
chmod 755 /usr/local/bin/backup-bancos
echo '30 3 * * * root /usr/local/bin/backup-bancos >> /var/log/backup-bancos.log 2>&1' > /etc/cron.d/backup-bancos

passo "Pronto"
echo "Saia e entre de novo no SSH para o usuário $USUARIO usar o docker sem sudo."
echo "Próximo passo: docs/DEPLOY.md, seção 'Subir os projetos'."
