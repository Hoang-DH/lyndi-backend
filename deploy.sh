#!/usr/bin/env bash
# ─────────────────────────────────────────────────────────────
# deploy.sh — One-command deploy to EC2
# ─────────────────────────────────────────────────────────────
# Usage:
#   ./deploy.sh <ec2-ip> <path-to-pem-key>
#
# Example:
#   ./deploy.sh 13.213.45.67 ~/.ssh/my-key.pem
#
# Prerequisites (local machine):
#   - Docker Desktop running
#   - Logged in to Docker Hub: docker login
#   - Java 21 installed (for local Gradle build validation)
# ─────────────────────────────────────────────────────────────

set -euo pipefail

DOCKERHUB_USERNAME="hoangdhdev"
IMAGE_NAME="${DOCKERHUB_USERNAME}/lyndiai"
TAG="latest"
FULL_IMAGE="${IMAGE_NAME}:${TAG}"

EC2_IP="${1:?Usage: ./deploy.sh <ec2-ip> <path-to-pem-key>}"
PEM_KEY="${2:?Usage: ./deploy.sh <ec2-ip> <path-to-pem-key>}"
EC2_USER="ec2-user"
REMOTE_DIR="/home/ec2-user/lyndiai"

echo ""
echo "╔══════════════════════════════════════════╗"
echo "║         lyndiai Deploy Script            ║"
echo "╚══════════════════════════════════════════╝"
echo "  Image  : ${FULL_IMAGE}"
echo "  EC2     : ${EC2_USER}@${EC2_IP}"
echo ""

# ─── Step 1: Build Docker image ───────────────────────────────
echo "▶ [1/4] Building Docker image..."
docker build --platform linux/amd64 -t "${FULL_IMAGE}" .
echo "  ✓ Image built"

# ─── Step 2: Push to Docker Hub ───────────────────────────────
echo "▶ [2/4] Pushing to Docker Hub..."
docker push "${FULL_IMAGE}"
echo "  ✓ Image pushed: ${FULL_IMAGE}"

# ─── Step 3: Copy docker-compose.yaml to EC2 ──────────────────
echo "▶ [3/4] Syncing docker-compose.yaml to EC2..."
ssh -i "${PEM_KEY}" -o StrictHostKeyChecking=no "${EC2_USER}@${EC2_IP}" \
  "mkdir -p ${REMOTE_DIR}"
scp -i "${PEM_KEY}" -o StrictHostKeyChecking=no \
  docker-compose.yaml "${EC2_USER}@${EC2_IP}:${REMOTE_DIR}/docker-compose.yaml"
echo "  ✓ Files synced"

# ─── Step 4: Pull latest image and restart on EC2 ─────────────
echo "▶ [4/4] Restarting services on EC2..."
ssh -i "${PEM_KEY}" -o StrictHostKeyChecking=no "${EC2_USER}@${EC2_IP}" << EOF
  cd ${REMOTE_DIR}
  docker pull ${FULL_IMAGE}
  docker compose up -d --force-recreate app
  echo "  Waiting for app to be healthy..."
  sleep 10
  docker compose ps
EOF

echo ""
echo "✅ Deploy complete!"
echo "   API:          http://${EC2_IP}:8080"
echo "   MinIO API:    http://${EC2_IP}:9009"
echo "   MinIO Console: http://${EC2_IP}:9010"
echo ""
