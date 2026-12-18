# Deploying to AWS (single EC2 instance, Docker Compose)

One small EC2 box running `docker-compose.prod.yml`: Postgres, Redis, the app, and Caddy
as a reverse proxy that gets you free, auto-renewing HTTPS from Let's Encrypt — which
Meta's webhook requires (a bare IP or self-signed cert will not work).

You run every command below yourself, in your own terminal, with your own AWS
credentials — nothing here runs from this session.

## 0. Before you start

- An AWS account with a way to pay (EC2 + a tiny bit of EBS storage, roughly a few
  dollars/month for a `t3.small` — this is pilot scale, not production load)
- A domain name, with access to add a DNS record for it
- An SSH key pair for EC2 (create one in the AWS Console: EC2 → Key Pairs → Create, or
  `aws ec2 create-key-pair` if you have the CLI set up)

## 1. Launch the EC2 instance

Console → EC2 → Launch Instance, region **ap-south-1 (Mumbai)**:

- AMI: **Ubuntu Server 24.04 LTS**
- Instance type: **t3.small** (2 GiB RAM — comfortable headroom for Postgres + Redis +
  the JVM at pilot scale; `t3.micro` will swap under load)
- Key pair: the one from step 0
- Network settings → create a security group allowing:
  - SSH (22) from **your IP only** — not `0.0.0.0/0`
  - HTTP (80) from anywhere (needed for Let's Encrypt's renewal challenge)
  - HTTPS (443) from anywhere
- Storage: 20 GiB gp3 is plenty to start

Launch it, then **allocate an Elastic IP** (EC2 → Elastic IPs → Allocate, then Associate
with this instance) — without this, the public IP changes every time the instance
restarts, which breaks your DNS record and Caddy's certificate.

## 2. Point your domain at it

Add an **A record** at your domain registrar/DNS provider:

```
queueflow.yourdomain.com  →  <the Elastic IP>
```

Wait for it to propagate (`dig queueflow.yourdomain.com` should show the IP) before
continuing — Caddy's certificate request will fail if DNS isn't resolving yet.

## 3. SSH in and install Docker

```bash
ssh -i /path/to/your-key.pem ubuntu@<elastic-ip>

sudo apt-get update
sudo apt-get install -y docker.io docker-compose-v2 git
sudo usermod -aG docker $USER
# log out and back in for the group change to take effect
exit
ssh -i /path/to/your-key.pem ubuntu@<elastic-ip>
docker --version && docker compose version
```

## 4. Get the code onto the box

```bash
git clone <your-repo-url> queueflow
cd queueflow
```

(If this hasn't been pushed anywhere yet: `git remote add origin <url> && git push -u origin main` from your own machine first.)

## 5. Create the production secrets file

```bash
cat > .env.prod <<'EOF'
POSTGRES_SUPERUSER_PASSWORD=<generate a long random password>
APP_DB_PASSWORD=<generate a different long random password>
DOMAIN=queueflow.yourdomain.com
WHATSAPP_VERIFY_TOKEN=<pick any string yourself - used only for Meta's webhook handshake>
WHATSAPP_ACCESS_TOKEN=<from Meta - see "Meta credentials" below>
WHATSAPP_PHONE_NUMBER_ID=<from Meta>
WHATSAPP_APP_SECRET=<from Meta>
JWT_SECRET=<generate a long random string>
PLATFORM_ADMIN_SECRET=<generate a long random string - this guards tenant onboarding>
EOF
chmod 600 .env.prod
```

Generate random values with `openssl rand -base64 32` — run it separately for each one
that says "generate." **Never commit this file** (`.env*` is already in `.gitignore`).

## 6. Start it

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
docker compose -f docker-compose.prod.yml --env-file .env.prod logs -f app
# wait for "Started QueueflowApplication", then Ctrl+C out of the log tail
```

Check it's actually reachable and Caddy got a certificate:

```bash
curl https://queueflow.yourdomain.com/actuator/health
```

If that hangs or errors, check Caddy's logs specifically — almost always a DNS or
security-group issue at this stage:

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod logs caddy
```

## 7. Point Meta's webhook at it

In Meta's developer portal, WhatsApp → Configuration → Webhook:

- Callback URL: `https://queueflow.yourdomain.com/webhook/whatsapp`
- Verify token: whatever you put in `WHATSAPP_VERIFY_TOKEN` above

Meta will immediately call the URL to verify it; `WhatsAppWebhookController.verify` handles
that handshake. Then subscribe to the `messages` field.

## 8. Onboard your first real clinic

Same `POST /api/platform/tenants` call from the README, just against the real domain
instead of `localhost`:

```bash
curl -X POST https://queueflow.yourdomain.com/api/platform/tenants \
  -H "X-Platform-Admin-Secret: <your PLATFORM_ADMIN_SECRET>" \
  -H "Content-Type: application/json" \
  -d '{ ... }'
```

## Updating the app later

```bash
cd queueflow
git pull
docker compose -f docker-compose.prod.yml --env-file .env.prod up -d --build
```

Postgres data persists in the `queueflow-pg-data` Docker volume across this — it's not
rebuilt, only the app image is.

## Backups

Nothing here backs up Postgres automatically. At minimum, before this holds real patient
data, add a daily cron job on the EC2 box:

```bash
docker compose -f docker-compose.prod.yml --env-file .env.prod exec -T postgres \
  pg_dump -U postgres queueflow | gzip > backup-$(date +%F).sql.gz
```

...and copy those off the box (e.g. to S3) rather than leaving them next to the data
they're backing up. Not wired up here — this is a one-box pilot deployment, not a
production-grade backup strategy.
