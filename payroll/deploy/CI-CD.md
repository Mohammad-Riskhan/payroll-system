# CI/CD pipeline

`.github/workflows/ci-cd.yml` runs on GitHub Actions:

| When | What |
| --- | --- |
| Push or pull request to `development` or `main` | Backend tests with MySQL, frontend lint and build |
| Push to `main`, after the tests passed | Deploys the backend and the frontend, once switched on below |

Deploying the backend saves the database to `/var/backups/payroll`, replaces the JAR, restarts the service and waits until it answers. If it does not, the previous JAR returns. The database is **not** returned automatically. Payroll is unavailable for about a minute during the restart.

The pipeline's key can only run the script `payroll-deploy`. It gives no shell on the server.

## Switching deployment on

First install the backend by hand with [README.md](README.md). The database must be on the same server.

### 1. Create a key

On your computer (Git Bash). Never commit these files:

```
ssh-keygen -t ed25519 -N '' -C payroll-pipeline -f ~/payroll_deploy_key
scp payroll/deploy/payroll-deploy ~/payroll_deploy_key.pub ubuntu@SERVER:/tmp/
```

### 2. Prepare the server

```
sudo install -m 755 -o root -g root /tmp/payroll-deploy /usr/local/sbin/payroll-deploy

sudo useradd --create-home --shell /bin/bash deploy
sudo install -d -m 700 -o deploy -g deploy /home/deploy/.ssh
echo "restrict,command=\"sudo /usr/local/sbin/payroll-deploy \$SSH_ORIGINAL_COMMAND\" $(cat /tmp/payroll_deploy_key.pub)" | sudo tee /home/deploy/.ssh/authorized_keys
sudo chown deploy:deploy /home/deploy/.ssh/authorized_keys
sudo chmod 600 /home/deploy/.ssh/authorized_keys

echo 'deploy ALL=(root) NOPASSWD: /usr/local/sbin/payroll-deploy' | sudo tee /etc/sudoers.d/payroll-deploy
sudo chmod 440 /etc/sudoers.d/payroll-deploy
sudo visudo -c

# Folder of the frontend: the "root" of payroll.riskhan.me in Nginx
sudo nginx -T 2>/dev/null | grep -nE 'server_name|root '
echo 'WEB_ROOT=/var/www/FOLDER' | sudo tee /etc/payroll-deploy.conf
```

### 3. Add the secrets on GitHub

Repository > Settings > Environments > New environment `production`. Under *Deployment branches*, allow only `main`. Add the environment secrets:

| Secret | Value |
| --- | --- |
| `SSH_HOST` | Public IP address of the server. Not the domain: Cloudflare does not pass SSH on. |
| `SSH_PRIVATE_KEY` | Contents of `~/payroll_deploy_key` |
| `SSH_KNOWN_HOSTS` | Output of `ssh-keyscan -t ed25519 IP-ADDRESS` |

Compare the key from `ssh-keyscan` with `cat /etc/ssh/ssh_host_ed25519_key.pub` on the server.

GitHub's computers have changing addresses, so the security group must allow port 22 from anywhere. Check that password login is off: `sudo sshd -T | grep passwordauthentication` must say `no`.

### 4. Switch it on

Repository > Settings > Secrets and variables > Actions > Variables:

- `DEPLOY_BACKEND` = `true`
- `DEPLOY_FRONTEND` = `true`, if the frontend is on the same server

The next push to `main` deploys. To deploy without a change, open the last run of `main` under *Actions* and choose *Re-run all jobs*. To stop deploying, delete the variables.

## Returning to an older version

Revert the change on `main`; the pipeline then deploys the result. Restore a database backup only if a migration damaged data, because it discards everything entered since:

```
sudo systemctl stop payroll
sudo sh -c 'zcat /var/backups/payroll/FILE.sql.gz | mysql payroll'
sudo systemctl start payroll
```
