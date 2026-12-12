<div align="center">

# 🌐 Domain Checker

**High-fidelity domain resolution for uBO filter lists, hostnames & cosmetic/network rules**

By **BlazeFTL**

![DNS](https://img.shields.io/badge/DNS-Google%20DoH-4285F4?logo=googlechrome&logoColor=white)
![Format](https://img.shields.io/badge/format-uBO%20Filter%20Syntax-EF476F)
![License](https://img.shields.io/badge/license-MIT-blue)

</div>

---

## 🧰 Features

| | Feature |
|---|---|
| 🧹 | Cleans & optimizes raw domain lists or full uBO cosmetic/network filter lists |
| 🔐 | Resolves DNS via Google DoH (DNS-over-HTTPS), bypassing carrier/ISP DNS hijacking |
| ⚡ | Parallel HTTPS/HTTP race with retries; parking pages, suspended/deleted sites, NXDOMAIN and sinkholes are dead; odd answers are uncertain, other-domain redirects are moved |
| 🛡️ | Keeps at least one backup server alive when an entire filter group goes dead |
| 📤 | Outputs comma-separated, pipe-separated, and processed uBO filter syntax |
| 🔍 | Fullscreen view + one-click copy for large outputs |
| 🎨 | Personalization: accent palettes, gradients, font style (monospace/sans/serif) |

<br>

## 📸 Screenshots

<div align="center">
<table>
<tr>
<td><img width="220" alt="Screenshot_20260618-112205" src="https://github.com/user-attachments/assets/0917c393-a4ce-402c-8e70-fa7fc02d16ac" /></td>
<td><img width="220" alt="Screenshot_20260618-112208" src="https://github.com/user-attachments/assets/de0991f5-e06a-4408-b3eb-55f385b6eade" /></td>
</tr>
<tr>
<td><img width="220" alt="Screenshot_20260618-105617" src="https://github.com/user-attachments/assets/1804c2ca-4e29-4da8-89ac-d121655826ec" /></td>
<td><img width="220" alt="Screenshot_20260618-112324" src="https://github.com/user-attachments/assets/7aa252d3-587b-4d54-b969-b7894e9479e4" /></td>
</tr>
</table>
</div>

<br>

## 🚀 Usage

1. Paste domains or uBO filter rules into the input box, or upload a `.txt` file
2. Click **RUN ANALYSIS**
3. Watch live verification progress in the queue log
4. Browse results:
   - **Dead Domains**
   - **Uncertain** and **Moved** domains (kept by default, toggle with the Keep chips)
   - **Working (comma)**
   - **Working (pipe)**
   - **Processed uBlockOrigin Filters**
5. Copy or download any output block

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

## 🧪 Demo

| Input & Analysis | Results |
|---|---|
| Paste/upload filter rules, run live DoH checks | Dead/live domain breakdown + processed filter output |

<br>

## 📄 License

MIT
