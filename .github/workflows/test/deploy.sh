#!/bin/bash

echo 'deployment is starting...'

echo 'connecting to server'

echo "${TEST_ENVIRONMENT_PRIVATE_KEY}" > private_key && chmod 600 private_key

ssh -o StrictHostKeyChecking=no -i private_key "${TEST_ENVIRONMENT_USERNAME}"@"${TEST_ENVIRONMENT_IP}" || exit

echo 'pulling latest changes from github'

ssh -o StrictHostKeyChecking=no -i private_key "${TEST_ENVIRONMENT_USERNAME}"@"${TEST_ENVIRONMENT_IP}" "
  cd ${TEST_ENVIRONMENT_BE_APP_PATH};
  sudo git switch ${TEST_ENVIRONMENT_DEPLOYMENT_BRANCH};
  sudo git fetch --all;
  sudo git pull;
" || exit

echo 'writing secrets.properties from GitHub secrets'

# Yalnızca tanımlı secret'lar yazılır; değerler komut satırında görünmesin diye stdin ile gönderilir.
# Dosya git'e girmez (.gitignore) ve imaj derlenirken jar'a dahil edilir (serviceAccountKey.json gibi).
{
  [ -n "${KICK_CLIENT_ID}" ] && printf 'KICK_CLIENT_ID=%s\n' "${KICK_CLIENT_ID}"
  [ -n "${KICK_CLIENT_SECRET}" ] && printf 'KICK_CLIENT_SECRET=%s\n' "${KICK_CLIENT_SECRET}"
  [ -n "${YOUTUBE_DATA_API_KEY}" ] && printf 'YOUTUBE_DATA_API_KEY=%s\n' "${YOUTUBE_DATA_API_KEY}"
  true
} | ssh -o StrictHostKeyChecking=no -i private_key "${TEST_ENVIRONMENT_USERNAME}"@"${TEST_ENVIRONMENT_IP}" "
  sudo tee ${TEST_ENVIRONMENT_BE_APP_PATH}/src/main/resources/secrets.properties > /dev/null &&
  sudo chmod 600 ${TEST_ENVIRONMENT_BE_APP_PATH}/src/main/resources/secrets.properties
" || exit

echo 'rebuilding docker image'

ssh -o StrictHostKeyChecking=no -i private_key "${TEST_ENVIRONMENT_USERNAME}"@"${TEST_ENVIRONMENT_IP}" "
  cd ${TEST_ENVIRONMENT_BE_APP_PATH};
  sudo docker compose -f docker-compose-test.yml up -d --build
" || exit

# Herkese açık HTTPS adresi (ör. api.gelecekbilimde.net): Caddy, Let's Encrypt sertifikasını kendisi alır
# ve 443'ten gelen istekleri backend'e (9090) iletir. Alan adının A kaydı bu sunucuyu göstermeli ve
# sunucuda 80/443 portları açık olmalı. Başarısız olursa deploy durmaz, uyarı verir.
if [ -n "${API_DOMAIN}" ]; then
  echo "configuring HTTPS reverse proxy for ${API_DOMAIN}"
  ssh -o StrictHostKeyChecking=no -i private_key "${TEST_ENVIRONMENT_USERNAME}"@"${TEST_ENVIRONMENT_IP}" "
    sudo docker rm -f gb-caddy >/dev/null 2>&1 || true;
    sudo docker run -d --name gb-caddy --restart unless-stopped --network host \
      -v gb-caddy-data:/data -v gb-caddy-config:/config \
      caddy:2 caddy reverse-proxy --from ${API_DOMAIN} --to localhost:9090
  " || echo "::warning::HTTPS reverse proxy could not be started (ports 80/443 in use or blocked?)"
fi

rm -f private_key

echo 'deployment is done'
