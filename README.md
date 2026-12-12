<div align="center">

# 🌐 Dead Domain Checker

**Find dead domains in uBO filter lists, hostnames & cosmetic/network rules, then clean the list automatically**

By **BlazeFTL**

![DNS](https://img.shields.io/badge/DNS-Google%20%2B%20Cloudflare%20DoH-4285F4?logo=googlechrome&logoColor=white)
![Format](https://img.shields.io/badge/format-uBO%20Filter%20Syntax-EF476F)
![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![License](https://img.shields.io/badge/license-MIT-blue)

[**Download the latest APK**](https://github.com/BlazeFTL/DeadDomainCheck/releases/latest)

</div>

---

## 🧰 Features

| | Feature |
|---|---|
| 🧹 | Cleans raw domain lists and full uBO filter lists: cosmetic (`##`, `#@#`, `#%#`, `#?#`, `#$#`), network (`\|\|domain^`) and `domain=` / `from=` options |
| 🔐 | DNS over HTTPS (Google first, Cloudflare as second opinion). ISP/carrier DNS and private-DNS blockers never see or fake the lookups |
| ⚡ | HTTPS and HTTP are probed in parallel, with timeouts, retries and one-hop redirect following. Up to 16 domains are checked at once |
| 🎯 | Five verdicts: **live**, **moved**, **uncertain**, **dead**, **skipped** (see [How checks work](#-how-checks-work)) |
| 🛡️ | Safe removal: wildcards are never removed, and one backup entry stays when a whole rule goes dead |
| 🔗 | Paste a list link (GitHub, Codeberg, GitLab or any URL) and it is fetched automatically, or upload a `.txt` file |
| 📤 | Outputs: dead, uncertain and moved lists, working domains (comma or pipe separated) and processed filters with syntax highlighting |
| 🔍 | Live verification log, fullscreen viewer with line numbers and wrap toggle, one-tap copy, and download for processed filters |
| 🎨 | Material 3 and classic accents, wallpaper colors, tinted background and font style (monospace, sans, serif) |

<br>

## 📸 Screenshots

<div align="center">
<table>
<tr>
<td align="center"><img width="240" alt="Analysis results" src="screenshots/01-results.png" /><br><sub>Analysis results</sub></td>
<td align="center"><img width="240" alt="Output blocks" src="screenshots/02-outputs.png" /><br><sub>Output blocks</sub></td>
</tr>
<tr>
<td align="center"><img width="240" alt="Processed filters" src="screenshots/03-processed-filters.png" /><br><sub>Processed filters</sub></td>
<td align="center"><img width="240" alt="Appearance" src="screenshots/04-appearance.png" /><br><sub>Appearance</sub></td>
</tr>
</table>
</div>

<br>

## 🚀 Usage

1. Paste domains, uBO filter rules or a list link into the input box, or upload a `.txt` file
2. Tap **Run analysis**
3. Watch live progress and the verification log
4. Pick what to keep with the **Keep** chips: **Uncertain** and **Moved** (both on by default) and **A-Z** sorting. Outputs update instantly
5. Copy or expand any output block. **Processed filters** can also be downloaded:
   - **Dead**, **Uncertain** and **Moved** domains
   - **Skipped wildcards**
   - **Working (comma)**
   - **Working (pipe)**
   - **Processed filters**

<br>

## 🔬 How checks work

Every unique domain goes through the same pipeline:

1. **DNS first.** Google DoH is asked first and Cloudflare is the second opinion. A positive answer from either one wins, so a false NXDOMAIN from one resolver does not kill a live site. The resolvers are reached by fixed IP, and system DNS is only a fallback when both are unreachable.
   - NXDOMAIN, no address record, or a sinkhole answer (`0.0.0.0`, loopback) is dead immediately.
   - If the apex has no address record, `www.` is tried before giving up.
2. **HTTPS and HTTP race.** Both start together. A good HTTPS answer wins at once, a good HTTP answer waits a short grace period for HTTPS. A timeout (6 s) gets one longer retry (10 s).
3. **Response analysis.** Status code, headers, title and page body decide the verdict.
4. **Redirects.** Normal redirects are followed. One tiny meta-refresh or script redirect is followed too. 5xx answers are retried once.

| Verdict | What it means |
|---|---|
| ✅ **Live** | Real content on the same site. Also counted as live: `401` login, `429` rate limit, `204`, bot-protection pages (Cloudflare, DDoS-Guard, Sucuri and similar) and servers that reject the probe with `400`, `405`, `406`, `415`, `421`, `422` or `451` |
| ➡️ **Moved** | The final host belongs to a different registered domain |
| ❓ **Uncertain** | `403`, `404` and other `4xx`, `5xx` (including Cloudflare `52x`), empty pages or shells, soft-404 titles, default server pages, TLS errors, refused connections, or no response while DNS resolves |
| ❌ **Dead** | NXDOMAIN, no address, `SERVFAIL`, sinkhole, parked or for-sale pages, redirects to a parking service, expired or suspended site pages, "site deleted" pages from hosting platforms (GitHub Pages, Heroku, Vercel and similar), `410` gone |
| ⏭️ **Skipped** | Wildcards (`hubdrive.*`) and invalid hostnames. They are listed, never checked and never removed |

Uncertain and moved domains are kept unless you untick them. When every domain of a rule is dead, the first one is kept and the line `! All Dead Kept One Backup` marks it.

<br>

## 🏗️ Build

Run **Actions → Build APK → Run workflow**:

| Option | Effect |
|---|---|
| Make a GitHub release | Tags `vX.Y.Z`, attaches the APK, writes a changelog from commits since the last tag |
| Bump version | `version.txt` goes 1.0.0 → 1.0.9 → 1.1.0 → ... and is committed back |
| Shrink APK | R8, resource shrinking and PNG crunching |

Every build is signed with the committed `debug.keystore`, so all APKs update over each other. The APK is uploaded as a plain `.apk` (not zipped). Pushes to `main` also build.

<br>

## 📄 License

MIT
