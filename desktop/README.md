# Alumni Office for Windows

The same Alumni Office app for a Windows PC, built with Compose for Desktop (Kotlin).
It has every feature of the phone app (alumni database, endowment dashboard, birthday wishes,
events and flyers, jobs, news, mentors) and uses the **same Google Drive backup**, so the PC and
the office phones work on one shared database.

## Install

Download `AlumniOffice-Windows-Setup.exe` (or the `.msi`) from the repository's Releases page and
run it. Windows SmartScreen may say the publisher is unknown, because the installer isn't
code-signed: choose **More info › Run anyway**. The app appears in the Start menu as *Alumni Office*.

Data is stored per Windows user in `%APPDATA%\AlumniOffice` (`data.json`, `settings.properties`, `flyers\`).

## How the PC version differs from the phone

| Phone | PC |
|---|---|
| Share sheet for flyers | **Post flyer** copies the image to the clipboard: paste it (Ctrl+V) into WhatsApp Desktop/Web, LinkedIn or Facebook, then click **Copy caption** |
| WhatsApp button | Opens WhatsApp Desktop if installed, otherwise WhatsApp Web, with the message typed in |
| E-mail draft | Opens the default mail app (Outlook, Thunderbird or the Mail app) |
| Background birthday job | Runs while the app is open **or minimised to the system tray**. Turn on *Start with Windows* in Settings so it runs every day |
| Google sign-in | Opens the browser once; needs a *Desktop app* OAuth client (below) |

Only **one** device (the PC *or* one phone) should have *Send e-mail wishes automatically* turned on,
otherwise alumni may get two e-mails. Each device records what it sent and sync shares that record,
but two devices running at the same minute before a sync could both send.

## Google Drive on the PC (one-time)

In the same Google Cloud project as the phone app:

1. *Google Auth Platform › Clients › Create client*, application type **Desktop app**, name `Alumni Office Windows`.
2. Copy the **Client ID** and **Client secret** into the app: *Settings › Google Drive backup & sync*.
3. Click **Connect & sync**. The browser opens; sign in with the office Google account and allow access.

## Build from source

Requires JDK 17+. In this folder: `gradlew.bat run` to start it, `gradlew.bat packageMsi packageExe`
to build installers (on Windows). GitHub builds them automatically: see `.github/workflows/build-windows.yml`.
