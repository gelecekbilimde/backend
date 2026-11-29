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

rm -f private_key

echo 'deployment is done'
