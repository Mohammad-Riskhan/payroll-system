# Running the backend on Ubuntu

Installs the backend as the systemd service `payroll` on port 8081, behind Nginx at `payrollbk.riskhan.me`. It uses its own user, files, database and Nginx site, so other applications on the server are not affected.

## 1. Check the server

```
java -version          # 17
free -h                # the service may use up to 750 MB
sudo ss -ltnp          # nothing may be listening on 8081 yet
```

If memory is short, add swap or lower `-Xmx384m` in `payroll.service` first. A full server can stop the other applications too.

## 2. Build and upload

On the development computer:

```
cd payroll
./mvnw clean package
scp target/payroll-0.0.1-SNAPSHOT.jar deploy/payroll.service deploy/payroll.env.example ubuntu@SERVER:/tmp/
```

## 3. Install the files

On the server, as for all steps from here:

```
id payroll || sudo useradd --system --no-create-home --shell /usr/sbin/nologin payroll
sudo install -d -m 755 -o root -g root /opt/payroll
sudo install -m 644 -o root -g root /tmp/payroll-0.0.1-SNAPSHOT.jar /opt/payroll/
sudo install -m 644 -o root -g root /tmp/payroll.service /etc/systemd/system/payroll.service
```

## 4. Create /etc/payroll.env

```
sudo test -e /etc/payroll.env || sudo install -m 600 -o root -g root /tmp/payroll.env.example /etc/payroll.env

# Fill in the secrets without showing them. A value that is already set is kept.
sudo perl -i -pe 's/^JWT_SECRET=$/"JWT_SECRET=" . `openssl rand -hex 32 | tr -d "\\n"`/e' /etc/payroll.env
sudo perl -i -pe 's/^DB_PASSWORD=$/"DB_PASSWORD=Db_" . `openssl rand -hex 24 | tr -d "\\n"`/e' /etc/payroll.env

# Enter ADMIN_INITIAL_PASSWORD
sudo nano /etc/payroll.env
sudo stat -c '%a %U:%G' /etc/payroll.env      # 600 root:root
```

`CORS_ALLOWED_ORIGINS` is the address of the frontend, `https://payroll.riskhan.me`, without a slash at the end. If it is wrong, browsers cannot log in.

Keep `JWT_SECRET` the same from then on. Changing it logs every user out.

## 5. Create the database

Skip this if the database is not on this server or its user already exists; put the existing `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` in `/etc/payroll.env` instead.

```
sudo bash <<'EOF'
password=$(sed -n 's/^DB_PASSWORD=//p' /etc/payroll.env)
mysql <<SQL      # if root has a password: mysql -u root -p <<SQL
CREATE DATABASE IF NOT EXISTS payroll;
CREATE USER IF NOT EXISTS 'payroll'@'localhost' IDENTIFIED BY '$password';
GRANT ALL PRIVILEGES ON payroll.* TO 'payroll'@'localhost';
SQL
EOF
```

## 6. Start

```
sudo systemd-analyze verify /etc/systemd/system/payroll.service
sudo systemctl daemon-reload
sudo systemctl enable --now payroll
```

## 7. Verify

```
systemctl status payroll --no-pager
systemctl is-enabled payroll

# Shows only the length of the secret (64)
sudo cat /proc/$(systemctl show -p MainPID --value payroll)/environ | tr '\0' '\n' | awk -F= '$1=="JWT_SECRET"{print "JWT_SECRET set, length " length($2)}'

sudo ss -ltnp | grep 8081
sudo journalctl -u payroll -b --no-pager | grep -E 'Started PayrollApplication|APPLICATION FAILED|ERROR|is not set'

# 401 with JSON: the application answers and asks for a login
curl -i http://127.0.0.1:8081/api/v1/auth/me
```

The log should contain `Started PayrollApplication` and none of the others. The start can take a minute. After a failure read `sudo journalctl -u payroll -n 80 --no-pager`. systemd gives up after five failed starts; once fixed, run `sudo systemctl reset-failed payroll && sudo systemctl restart payroll`.

## 8. Disable the demo accounts

The first start creates accounts with a publicly known password. Do this **before** opening the site to the internet:

```
sudo mysql payroll -e "UPDATE users SET is_active = 0 WHERE username IN ('hrmanager','payrollofficer','accountant','deptmanager','employee'); SELECT username, is_active FROM users;"
```

The public demo login uses `admin` with a password of its own, which gives every visitor full access. Use it only while there is no real data. `superadmin` stays private.

`admin` and `superadmin` get the password from `ADMIN_INITIAL_PASSWORD`. Check that the log has no line `still uses the demo password`.

## 9. Nginx

If a site for `payrollbk.riskhan.me` exists, only make sure it passes to port 8081. Otherwise create `/etc/nginx/sites-available/payroll`:

```
server {
    listen 80;
    server_name payrollbk.riskhan.me;

    location / {
        proxy_pass http://127.0.0.1:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
    }
}
```

```
sudo ln -s /etc/nginx/sites-available/payroll /etc/nginx/sites-enabled/payroll
sudo nginx -t && sudo systemctl reload nginx
sudo certbot --nginx -d payrollbk.riskhan.me
curl -i https://payrollbk.riskhan.me/api/v1/auth/me      # 401 with JSON
```

Port 8081 does not need to be open in the AWS security group.

## 10. Frontend

On the development computer:

```
cd pay-roll-system-f
npm ci
npm run build
```

The build calls `https://payrollbk.riskhan.me/api/v1` (set in `.env.production`). Upload the contents of `dist/` to the web folder of `payroll.riskhan.me`, then check that the backend accepts it:

```
curl -s -o /dev/null -w '%{http_code}\n' -X OPTIONS https://payrollbk.riskhan.me/api/v1/auth/login -H 'Origin: https://payroll.riskhan.me' -H 'Access-Control-Request-Method: POST'      # 200
```

## Updating

[CI-CD.md](CI-CD.md) describes automatic updates. By hand: back up the database, upload the new JAR, repeat its `install` line from step 3 and run `sudo systemctl restart payroll`.
