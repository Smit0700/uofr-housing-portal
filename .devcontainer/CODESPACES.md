# Running in GitHub Codespaces

The site starts by itself (MySQL + app + web server). The first start takes 2–4 minutes.

1. Open the **PORTS** tab at the bottom and click the globe icon next to port **80** ("Housing portal").
2. Log in at `/login` with the username and password in [`login.txt`](login.txt).
   It's a random password made for this Codespace only.
3. Demo events and visitors are already loaded.

## Good to know
- The site address is **private** (only you, signed in to GitHub, can open it).
  To show someone else, right-click port 80 in the PORTS tab → **Port Visibility → Public**.
- A Codespace stops after about 30 minutes without use. Open it again from
  GitHub → **Code → Codespaces**; your data is kept. Delete the Codespace when you're done.
- This is for testing and demos only. Don't store real visitor information here.
- After changing code: run `docker compose up -d --build` in the terminal.
