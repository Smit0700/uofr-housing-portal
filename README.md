# University of Regina Housing: visitors and events

A web app for residence housing staff to log visitors and publish events, built with **Java**, **MySQL** and **HTML/CSS**.
The name shown on every page comes from `SOCIETY_NAME` in `.env`.

- **Try it in your browser:** [![Open in GitHub Codespaces](https://github.com/codespaces/badge.svg)](https://codespaces.new/Smit0700/uofr-housing-portal) (see [GitHub Codespaces](#github-codespaces-testing-and-demos)).
- **Host it online from GitHub:** see [Deploying on Railway](#deploying-on-railway).
- **Deploy on your own server:** see [Deploying on a server](#deploying-on-a-server) (Docker, with automatic HTTPS).
- **Run on your own computer:** see [Setup (Windows)](#setup-windows).

- **Public page** (`/`): anyone can see upcoming and recent residence events.
- **Staff login** (`/login`): staff sign in to the admin area.
- **Dashboard** (`/admin`): today's visitors, who is inside now, the last 7 days, and the next events.
- **New visitor entry** (`/admin/visitors/new`): record name, phone, block, room, resident, purpose, people, vehicle, entry time and notes.
- **Visitor log** (`/admin/visitors`): sort by date, time, visitor, block, room, resident, purpose, people, vehicle, exit time or staff member. Filter by date, block, inside/checked out, or search text. Mark exits, delete entries, export to CSV (Excel).
- **Events** (`/admin/events`): create and delete events. They show up on the public page right away.

The pages are built by the Java server from the HTML templates, so the browser gets plain HTML. There is no React and almost no JavaScript (only the "Are you sure?" pop-up on delete buttons).

## Project layout

```
society-portal/
├─ .env.example          settings template: copy it to .env
├─ run.ps1 / run.sh      compile and start (Windows / macOS-Linux)
├─ database/
│  ├─ schema.sql         tables: admins, visitors, events (applied automatically)
│  └─ sample_data.sql    optional demo events and visitors
├─ lib/                  put the MySQL Connector/J .jar here
├─ src/society/          Java source
│  ├─ App.java           starts the server, create-admin command
│  ├─ Router.java        URL → page handler, login check for /admin
│  ├─ PublicPages.java   events page, login, logout
│  ├─ VisitorPages.java  dashboard, visitor form, log, sorting, CSV
│  ├─ EventPages.java    event cards, create/delete events
│  ├─ Auth.java          password hashing + signed login cookie
│  ├─ Db.java            MySQL connection helpers (JDBC)
│  ├─ Html.java          template filling + HTML escaping
│  ├─ Http.java          form parsing, responses
│  ├─ Req.java           one request + page layout
│  └─ Config.java        reads .env / environment variables
└─ web/
   ├─ templates/         HTML pages with {{placeholders}}
   └─ static/style.css   all styling (also dark mode + mobile)
```

## Setup (Windows)

### 1. Install Java (JDK) 17 or newer
You need the **JDK** (it includes `javac`), not only the Java runtime.
Get Eclipse Temurin from https://adoptium.net, then check it in a new PowerShell window:

```powershell
javac -version
```

(Java 8 also works, but use a current JDK if you can.)

### 2. Install MySQL 8 and create a database user
Install MySQL Community Server from https://dev.mysql.com/downloads/mysql/. Then open the MySQL command line client as `root` and run:

```sql
CREATE DATABASE society_db CHARACTER SET utf8mb4;
CREATE USER 'society_app'@'localhost' IDENTIFIED BY 'pick-a-strong-password';
GRANT ALL PRIVILEGES ON society_db.* TO 'society_app'@'localhost';
```

### 3. Add the MySQL driver (Connector/J)
Download **Connector/J** from https://dev.mysql.com/downloads/connector/j/. Choose "Platform Independent", unzip it, and copy `mysql-connector-j-<version>.jar` into the `lib` folder.

### 4. Create your `.env` file

```powershell
Copy-Item .env.example .env
```

Open `.env` and set:
- `DB_PASSWORD`: the password from step 2
- `SESSION_SECRET`: a long random string (32+ characters). This signs the login cookies.
- `ADMIN_USERNAME` / `ADMIN_PASSWORD`: the first staff login (created on first start)
- `SOCIETY_NAME`, `SOCIETY_BLOCKS`: your society's name and block letters

To make a random secret in PowerShell:

```powershell
[Convert]::ToBase64String([byte[]](1..48 | ForEach-Object { Get-Random -Maximum 256 }))
```

### 5. Run it

```powershell
.\run.ps1
```

If PowerShell blocks the script, allow local scripts for this window only:

```powershell
Set-ExecutionPolicy -Scope Process Bypass
```

Open http://localhost:8080 for the public page, and http://localhost:8080/login for the staff login.
The tables are created automatically on the first start.

### Optional: demo data

```powershell
Get-Content database\sample_data.sql | mysql -u society_app -p society_db
```

### Add more staff logins (or reset a password)

```powershell
.\run.ps1 create-admin guard1 their-password-here
```

## macOS / Linux
Same steps, then use `chmod +x run.sh` and `./run.sh` (or `./run.sh create-admin name password`).

## Settings (environment variables)

| Name | What it does | Default |
|---|---|---|
| `PORT` | Web server port | `8080` |
| `DB_URL` | JDBC connection string to MySQL | required |
| `DB_USER` / `DB_PASSWORD` | MySQL login | `root` / empty |
| `SESSION_SECRET` | Signs login cookies, 32+ characters | required |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | First staff login, used only while no staff exist | none |
| `SOCIETY_NAME` | Name shown on every page | `Society Portal` |
| `SOCIETY_BLOCKS` | Block suggestions in the visitor form, e.g. `A,B,C,D` | none |
| `COOKIE_SECURE` | `true` when the site runs over HTTPS | `false` |

Real environment variables override the `.env` file, which is handy on a server.

## Security notes
- Passwords are stored as salted PBKDF2-SHA256 hashes, never as plain text.
- The login cookie is signed with `SESSION_SECRET` (HMAC-SHA256), is `HttpOnly` and `SameSite=Strict`, and expires after 8 hours.
- After 5 wrong passwords from the same IP, login is paused for 15 minutes.
- All SQL uses prepared statements. Sort columns come from a fixed list, so they can't be used for SQL injection.
- All user text is HTML-escaped before it is shown.
- Form posts from other websites are rejected.
- If you put this on the internet, run it behind HTTPS (for example nginx or Caddy as a reverse proxy) and set `COOKIE_SECURE=true`.

## Changing the look
- Colours, spacing and mobile layout: `web/static/style.css` (colour variables are at the top).
- Page text and structure: the files in `web/templates/`. Templates are re-read on every request, so HTML/CSS changes show up when you refresh. Java changes need a restart (`run.ps1` recompiles).

## Deploying on a server

The easiest way is Docker. It works the same on any Linux server (Ubuntu, Debian, a cloud VPS, or a university VM), and on Windows/macOS with Docker Desktop.
`docker compose` starts three containers:

| Container | What it is |
|---|---|
| `db` | MySQL 8.4. Data is kept in a Docker volume, so it survives restarts and updates |
| `app` | This Java app (built from the `Dockerfile`) |
| `proxy` | Caddy web server on ports 80/443. With a domain name it sets up HTTPS automatically |

### 1. Prepare the server
- Install Docker: https://docs.docker.com/engine/install/ (includes `docker compose`).
- Open ports **80** and **443** in the firewall.
- Optional but recommended: point a domain name (e.g. `housing.example.ca`) to the server's IP address with a DNS **A record**. If this is for the university, ask IT for a subdomain.

### 2. Get the code onto the server

```sh
git clone https://github.com/<your-username>/<your-repo>.git
cd <your-repo>
cp .env.example .env
nano .env
```

### 3. Fill in `.env`
- `DB_PASSWORD`: a strong password (the database is created with it automatically)
- `SESSION_SECRET`: a long random string. Run `openssl rand -base64 48` to make one.
- `ADMIN_USERNAME` / `ADMIN_PASSWORD`: the first staff login
- `DOMAIN`: your domain, e.g. `housing.example.ca`. Leave `:80` if you don't have one yet (plain HTTP on the server's IP).
- `COOKIE_SECURE`: `true` when you use a domain (HTTPS). Keep `false` with `DOMAIN=:80`, or login won't work.

You don't need to set `DB_URL`, `PORT` or `TRUST_PROXY`; `docker-compose.yml` sets them.

### 4. Start it

```sh
docker compose up -d --build
docker compose logs -f app      # watch the log, Ctrl+C to stop watching
```

Open `https://your-domain` (or `http://server-ip`). It may take a minute the first time while the HTTPS certificate is issued.

### Everyday commands

```sh
docker compose ps                                   # is everything running?
docker compose logs -f app                          # app log
git pull && docker compose up -d --build            # update to the newest code
docker compose exec app java -cp 'out:lib/*' society.App create-admin guard1 their-password   # add staff
docker compose down                                 # stop (data is kept)
```

### Backups
Back up the database regularly, for example with a daily cron job:

```sh
docker compose exec -T db sh -c 'mysqldump -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' > backup-$(date +%F).sql
```

Restore from a backup:

```sh
docker compose exec -T db sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"' < backup-2026-12-07.sql
```

### Privacy
The visitor log holds personal information (names, phone numbers, room numbers).
Before using it for real, check the university's privacy rules (in Saskatchewan, LA FOIP applies to universities) on how long visitor records may be kept, and delete or export old entries regularly.

## GitHub Codespaces (testing and demos)

Codespaces runs the whole site (MySQL, app and web server) in a cloud computer, straight from GitHub. You don't install anything.

1. On the repository page, click **Code → Codespaces → Create codespace on main** (or the badge at the top of this README).
2. Wait 2–4 minutes. The setup makes a `.env` with random passwords, starts everything and loads demo data.
3. Open the **PORTS** tab and click the globe icon next to port **80**.
4. Log in with the username and password in `.devcontainer/login.txt`.

Good to know:
- The site link is private to your GitHub account. To show someone, right-click port 80 → **Port Visibility → Public**.
- A Codespace stops after about 30 minutes of no use, and personal accounts get a limited number of free hours each month. Stop or delete Codespaces you aren't using (github.com/codespaces).
- Use it for testing and demos only, not for real visitor records.

## Deploying on Railway

[Railway](https://railway.com) runs the app from this GitHub repository and gives it a public HTTPS address. Each `git push` to `main` redeploys it automatically. Railway is a paid service after its trial, so check its current pricing.

1. Sign in at https://railway.com with your GitHub account.
2. **New Project → Deploy from GitHub repo →** choose `uofr-housing-portal`. Railway finds the `Dockerfile` and `railway.toml` and starts building.
3. In the same project, click **+ Create → Database → MySQL**. Leave its name as **MySQL**.
4. Open your app service → **Variables → Raw Editor**, paste this, and replace the three `change-...` values:

   ```
   DB_URL=jdbc:mysql://${{MySQL.MYSQLHOST}}:${{MySQL.MYSQLPORT}}/${{MySQL.MYSQLDATABASE}}?useSSL=false&allowPublicKeyRetrieval=true
   DB_USER=${{MySQL.MYSQLUSER}}
   DB_PASSWORD=${{MySQL.MYSQLPASSWORD}}
   SESSION_SECRET=change-to-a-long-random-string-at-least-32-characters
   ADMIN_USERNAME=admin
   ADMIN_PASSWORD=change-to-a-strong-password
   SOCIETY_NAME=University of Regina Housing
   SOCIETY_BLOCKS=A,B,C,D
   COOKIE_SECURE=true
   TRUST_PROXY=true
   TZ=America/Regina
   ```

   The `${{MySQL....}}` parts are filled in by Railway from the MySQL database. Don't set `PORT`: Railway provides it.
5. Open the app service → **Settings → Networking → Generate Domain**. That gives you a link like `https://uofr-housing-portal-production.up.railway.app`.
6. Open the link and log in with `ADMIN_USERNAME` / `ADMIN_PASSWORD`.

To add more staff on Railway, use the service's shell (or the Railway CLI) and run:
`java -cp 'out:lib/*' society.App create-admin guard1 their-password`

You can also connect your own domain under **Settings → Networking → Custom Domain**.
