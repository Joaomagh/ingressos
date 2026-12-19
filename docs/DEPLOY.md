# Deploy

Uma máquina roda vários projetos do portfólio, cada um no seu subdomínio. Na frente fica um **Caddy de borda**, o único com portas abertas: ele emite o HTTPS de todos e manda cada endereço para o projeto certo. Testado para Oracle Cloud Always Free (ARM); serve igual para qualquer VPS x86.

```
internet ──443──▶ Caddy de borda ──ingressos.seudominio.dev──▶ web (Caddy) ──/api/*──▶ api ──▶ postgres
                    (deploy/borda)  ──petdoc.seudominio.dev───▶ …
```

As imagens não são compiladas no servidor: o workflow **Imagens** publica `ghcr.io/joaomagh/ingressos-api` e `-web` em amd64 e arm64 a cada merge na `main`. O servidor só baixa e reinicia.

Medido localmente: cerca de 320 MB de RAM para o ingressos inteiro.

## 1. Máquina

**Oracle Always Free**: Compute → Instances → Create instance.
- Imagem *Canonical Ubuntu* (LTS mais nova), shape **Ampere VM.Standard.A1.Flex** com 2 OCPU e 6 GB (selo *Always Free-eligible*; o grátis vai até 12 GB, mas com 6 o uso fica em ~30%, longe dos 20% em que a Oracle pode considerar a VM ociosa), disco de 100 GB, VPU 10.
- Rede nova com **subnet pública** e IP público. Se o IP não vier, adicione depois em *Attached VNICs → IPv4 Addresses → Edit → Ephemeral public IP*.
- Chave SSH: a sua `.pub` (`ssh-keygen -t ed25519 -f ~/.ssh/oracle`).
- **Out of host capacity** = falta de vaga na região. Salve como *stack* e tente de novo mais tarde (Resource Manager → Stacks → Apply).
- Na Security List da subnet, adicione regras de entrada `0.0.0.0/0` TCP 80 e 443 (e UDP 443, opcional).

**Qualquer VPS**: Ubuntu LTS, 2 GB de RAM ou mais, sua chave SSH.

## 2. Preparar o servidor (uma vez)

```bash
ssh -i ~/.ssh/oracle ubuntu@IP
curl -fsSL https://raw.githubusercontent.com/Joaomagh/ingressos/main/deploy/preparar-servidor.sh -o preparar.sh
less preparar.sh          # leia antes de rodar
sudo bash preparar.sh
exit                      # entre de novo para usar o docker sem sudo
```

O [script](../deploy/preparar-servidor.sh) faz:
- atualizações de segurança automáticas, com reinício às 4h quando o kernel pede;
- firewall com SSH, 80 e 443 (iptables nas imagens da Oracle, ufw nas outras) e fail2ban;
- 2 GB de swap;
- Docker com logs rotativos e a rede `borda`;
- SSH só com chave (se houver uma cadastrada);
- backup diário dos bancos às 3h30 em `/opt/backups`, guardando 7 dias.

## 3. DNS

No seu provedor de domínio, crie um registro `A` para cada subdomínio (ex.: `ingressos`) apontando para o IP do servidor.

## 4. Caddy de borda (uma vez)

```bash
git clone https://github.com/Joaomagh/ingressos.git /opt/ingressos
cp -r /opt/ingressos/deploy/borda/. /opt/borda/
cd /opt/borda
cp .env.example .env      # INGRESSOS_HOST=ingressos.seudominio.dev
docker compose up -d
```

Para um projeto novo: descomente o bloco dele no `Caddyfile`, ponha o endereço no `.env` e rode `docker compose up -d && docker compose exec caddy caddy reload --config /etc/caddy/Caddyfile`.

## 5. Subir o ingressos

```bash
cd /opt/ingressos
cp .env.example .env
# edite: DOMINIO=ingressos.seudominio.dev, DB_PASSWORD (forte),
#        JWT_SECRET (openssl rand -base64 48), CREDPAY_API_KEY e CREDPAY_WEBHOOK_SECRET.
chmod 600 .env
docker compose -f compose.prod.yml pull
docker compose -f compose.prod.yml up -d
```

Se o `pull` der *unauthorized*, a imagem está privada no GitHub: em *github.com/Joaomagh → Packages → ingressos-api (e -web) → Package settings*, mude a visibilidade para **Public**.

**Webhook no CredPay**: cadastre `https://SEU_DOMINIO/api/webhooks/credpay`, copie o segredo (`whsec_...`) para o `.env` e recrie a API:

```bash
docker compose -f compose.prod.yml up -d --force-recreate api
```

> Só o `up -d` não basta quando a mudança é apenas no `.env`: o Compose pode manter o container antigo, com as variáveis antigas. Confira no log: `docker compose -f compose.prod.yml logs api | grep Gateway` tem que mostrar `CredPay em https://...`.

Para saber por qual caminho cada pagamento foi confirmado: `docker compose -f compose.prod.yml logs api | grep "via "` mostra `(via webhook)`, `(via reconciliação)` etc.

## Conferir

```bash
curl -s https://SEU_DOMINIO/api/eventos | head -c 200
docker compose -f compose.prod.yml ps        # api deve aparecer "healthy"
docker compose -f compose.prod.yml logs -f api
```

Sem `CREDPAY_API_KEY`, a API usa o gateway simulado: a demo funciona mesmo sem o CredPay.

## Atualizar

É automático: depois de um merge na `main`, quando o workflow **Imagens** termina, o workflow **Deploy (Oracle Cloud)** entra por SSH e roda `deploy/atualizar.sh` (git pull, pull das imagens, `up -d` e espera a API ficar saudável). Também dá para disparar à mão na aba *Actions*.

Para ligar, uma vez só, em *Settings → Secrets and variables → Actions*:

- **Variables:** `DEPLOY_ENABLED` = `true`
- **Secrets:** `OCI_HOST` (IP da VM), `OCI_USER` (`ubuntu`) e `OCI_SSH_KEY` (uma chave privada **só para o deploy**, sem senha; a pública vai no `~/.ssh/authorized_keys` do servidor)

À mão, no servidor: `bash /opt/ingressos/deploy/atualizar.sh`.

As migrações do Flyway rodam sozinhas na subida da API. Para voltar a uma versão anterior: `VERSAO=<sha do commit> docker compose -f compose.prod.yml up -d`.

## Monitoramento

`deploy/monitoramento` sobe com o `atualizar.sh`: o **Prometheus** coleta as métricas da API e do servidor, e o **Grafana** mostra o painel `ingressos.dev` (pagamentos por situação e origem, tempo de resposta, erros, memória, CPU e disco).

Nada disso fica aberto na internet. O Grafana só escuta no próprio servidor, sem senha e só para leitura. Para ver, abra um túnel **no seu PC** e deixe a janela aberta:

```bash
ssh -N -L 3000:localhost:3000 -i ~/.ssh/oracle ubuntu@IP
```

Depois acesse <http://localhost:3000>. Para mudar o painel, edite `deploy/monitoramento/grafana/paineis/ingressos.json`.

Os totais são aproximados: o Prometheus estima o aumento entre coletas. O número exato está no banco. O histórico guarda 30 dias, até 2 GB.

## Backup

Automático todo dia às 3h30 em `/opt/backups`. Para fazer na hora: `sudo backup-bancos`.

Os arquivos ficam no mesmo disco do servidor. De vez em quando, copie para fora:

```bash
scp -i ~/.ssh/oracle 'ubuntu@IP:/opt/backups/*.sql.gz' .
```

Restaurar:

```bash
gunzip -c ingressos-postgres-1-AAAA-MM-DD.sql.gz | docker compose -f compose.prod.yml exec -T postgres sh -c 'psql -U "$POSTGRES_USER" "$POSTGRES_DB"'
```
