# EC2 Setup Guide — lyndiai Deployment

One-time setup steps for your Amazon Linux 2023 EC2 instance.

---

## 1. Configure EC2 Security Group (AWS Console)

Go to **EC2 → Security Groups → Your instance's SG → Edit inbound rules**.

Add the following rules:

| Port | Protocol | Source | Purpose |
|------|----------|--------|---------|
| 22 | TCP | **My IP** | SSH access |
| 8080 | TCP | 0.0.0.0/0 | Spring Boot API (public) |
| 9009 | TCP | 0.0.0.0/0 | MinIO API (public, mobile app access) |
| 9010 | TCP | **My IP** | MinIO Console (admin only) |
| 5432 | TCP | **My IP** | PostgreSQL (DB GUI like DBeaver) |

> ⚠️ For ports 22, 9010, and 5432 — always choose **"My IP"**, not `0.0.0.0/0`.

---

## 2. SSH Into Your EC2 Instance

```bash
ssh -i ~/.ssh/your-key.pem ec2-user@<EC2-PUBLIC-IP>
```

---

## 3. Install Docker on Amazon Linux 2023

```bash
# Update packages
sudo dnf update -y

# Install Docker
sudo dnf install -y docker

# Start and enable Docker service
sudo systemctl start docker
sudo systemctl enable docker

# Add ec2-user to docker group (no sudo needed for docker commands)
sudo usermod -aG docker ec2-user

# IMPORTANT: Log out and back in for group change to take effect
exit
```

SSH back in, then verify:
```bash
docker --version
# Docker version 25.x.x, build ...
```

---

## 4. Install Docker Compose Plugin

```bash
# Docker Compose v2 plugin (included in recent Docker versions on AL2023)
sudo dnf install -y docker-compose-plugin

# Verify
docker compose version
# Docker Compose version v2.x.x
```

---

## 5. Create Project Directory & .env File

```bash
mkdir -p ~/lyndiai
cd ~/lyndiai
```

Create the `.env` file (this stays on EC2 only — never commit to git):

```bash
cat > .env << 'EOF'
# PostgreSQL
POSTGRES_USER=postgres
POSTGRES_PASSWORD=YourStrongPasswordHere
POSTGRES_DB=lyndiai

# Spring Boot DataSource
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/lyndiai
SPRING_DATASOURCE_USERNAME=postgres
SPRING_DATASOURCE_PASSWORD=YourStrongPasswordHere

# MinIO — replace <EC2-PUBLIC-IP> with your actual public IP
MINIO_ROOT_USER=minioadmin
MINIO_ROOT_PASSWORD=YourStrongMinIOPasswordHere
MINIO_ENDPOINT=http://<EC2-PUBLIC-IP>:9009
MINIO_ACCESS_KEY=minioadmin
MINIO_SECRET_KEY=YourStrongMinIOPasswordHere
MINIO_BUCKET_NAME=lyndiai

# AI Service (external)
AI_SERVICE_BASE_URL=https://test-video.hungnx.workers.dev
AI_SERVICE_AUTH_KEY=YourAIAuthKeyHere
AI_SERVICE_TIMEOUT_MS=50000
EOF
```

> 📝 Edit with `nano .env` to fill in real values.

---

## 6. Copy docker-compose.yaml to EC2

From your **local machine**:

```bash
scp -i ~/.ssh/your-key.pem \
  /path/to/lyndiai/docker-compose.yaml \
  ec2-user@<EC2-PUBLIC-IP>:~/lyndiai/docker-compose.yaml
```

---

## 7. First-Time Start

On EC2:

```bash
cd ~/lyndiai

# Pull all images
docker compose pull

# Start all services in background
docker compose up -d

# Watch logs
docker compose logs -f
```

Check everything is running:

```bash
docker compose ps
```

Expected output:
```
NAME                STATUS          PORTS
lyndiai-postgres    Up (healthy)    0.0.0.0:5432->5432/tcp
lyndiai-minio       Up (healthy)    0.0.0.0:9009->9000/tcp, ...
lyndiai-app         Up              0.0.0.0:8080->8080/tcp
```

---

## 8. Verify the Deployment

```bash
# Check API health (from EC2 or your local machine)
curl http://<EC2-PUBLIC-IP>:8080/actuator/health

# Expected: {"status":"UP"}
```

Open in browser:
- **API**: `http://<EC2-PUBLIC-IP>:8080`
- **MinIO Console**: `http://<EC2-PUBLIC-IP>:9010` (login with your MinIO credentials)

---

## 9. Create MinIO Bucket (First Time Only)

Log into MinIO console at `http://<EC2-PUBLIC-IP>:9010`, then:
1. Click **Buckets → Create Bucket**
2. Name it `lyndiai`
3. Set access policy to **Public** (so the mobile app can read uploaded images)

Or via CLI on EC2:
```bash
# Install MinIO client
docker exec lyndiai-minio mc alias set local http://localhost:9000 minioadmin YourStrongMinIOPasswordHere
docker exec lyndiai-minio mc mb local/lyndiai
docker exec lyndiai-minio mc anonymous set public local/lyndiai
```

---

## 10. Connect DBeaver/TablePlus to PostgreSQL

Use these settings:
- **Host**: `<EC2-PUBLIC-IP>`
- **Port**: `5432`
- **Database**: `lyndiai`
- **Username**: `postgres`
- **Password**: *(your POSTGRES_PASSWORD from .env)*

---

## 11. Future Deployments (from local machine)

After making code changes, just run:

```bash
chmod +x deploy.sh
./deploy.sh <EC2-PUBLIC-IP> ~/.ssh/your-key.pem
```

This will build → push to Docker Hub → pull on EC2 → restart only the app (DB data is preserved).

---

## Troubleshooting

### App fails to start
```bash
docker compose logs app --tail=100
```

### Out of memory on t2.micro
```bash
# Check memory usage
free -h
docker stats --no-stream
```

### Restart a single service
```bash
docker compose restart app
```

### Reset everything (⚠️ deletes all data)
```bash
docker compose down -v
docker compose up -d
```
