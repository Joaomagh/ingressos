# Deploy

Tudo roda em **uma máquina** com Docker: Caddy (site + HTTPS automático + proxy da API), a API Spring Boot e o PostgreSQL. Serve igual para Oracle Cloud Always Free ou para uma VPS. Nada dorme: os containers sobem com a máquina (`restart: unless-stopped`).

```
internet ──443──▶ Caddy (web) ──/api/*──▶ api:8080 ──▶ postgres:5432
                     └── arquivos do Angular
```

Medido localmente: cerca de 320 MB de RAM no total, imagens de 359 MB (API) e 92 MB (web).

## Passo a passo

1. **Máquina**: Ubuntu 24.04 com 1 GB de RAM ou mais. Na Oracle, a instância Ampere A1 (ARM) do plano grátis sobra; as imagens usadas existem para ARM.
2. **Portas**: libere 80 e 443 (TCP) e 443 (UDP) no firewall da nuvem e no da máquina.
   Na Oracle, além da *Security List*, o Ubuntu vem com regras no iptables:
   ```bash
   sudo iptables -I INPUT 6 -p tcp -m multiport --dports 80,443 -j ACCEPT
   sudo iptables -I INPUT 6 -p udp --dport 443 -j ACCEPT
   sudo netfilter-persistent save
   ```
3. **Docker**: `curl -fsSL https://get.docker.com | sh` e `sudo usermod -aG docker $USER`.
4. **DNS**: crie um registro `A` do seu domínio apontando para o IP público.
5. **Código e segredos**:
   ```bash
   git clone https://github.com/Joaomagh/ingressos.git && cd ingressos
   cp .env.example .env
   # edite: DOMINIO, DB_PASSWORD (forte), JWT_SECRET (openssl rand -base64 48),
   #        CREDPAY_API_KEY e CREDPAY_WEBHOOK_SECRET
   chmod 600 .env
   ```
6. **Subir**: `docker compose -f compose.prod.yml up -d --build`
7. **Webhook no CredPay**: cadastre `https://SEU_DOMINIO/api/webhooks/credpay` e copie o segredo (`whsec_...`) para o `.env`. Depois `docker compose -f compose.prod.yml up -d` de novo.

## Conferir

```bash
curl -s https://SEU_DOMINIO/api/eventos | head -c 200
docker compose -f compose.prod.yml ps        # api deve aparecer "healthy"
docker compose -f compose.prod.yml logs -f api
```

Sem `CREDPAY_API_KEY`, a API usa o gateway simulado: a demo funciona mesmo sem o CredPay.

## Atualizar

```bash
git pull && docker compose -f compose.prod.yml up -d --build
```

As migrações do Flyway rodam sozinhas na subida da API.

## Backup do banco

```bash
docker compose -f compose.prod.yml exec -T postgres pg_dump -U "$DB_USER" ingressos | gzip > backup-$(date +%F).sql.gz
```
