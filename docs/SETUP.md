# One-time setup

Three things need accounts that only you can set up. The app works without them (database,
dashboard, WhatsApp wishes, flyer sharing), but Drive backup and automatic e-mail need them.

## 1. Google Drive backup (Google Cloud OAuth client)

The app asks only for the `drive.file` permission: it can see the files it creates (its backup
folder), not the rest of the Drive. No API key or secret is stored in the app.

1. Go to <https://console.cloud.google.com/>, signed in as the office Google account, and create a
   project (for example "Alumni Office App").
2. *APIs & Services › Library* → enable **Google Drive API**.
3. *APIs & Services › OAuth consent screen* (called *Google Auth Platform* in newer consoles):
   * User type **External** (or **Internal** if the office uses Google Workspace and only staff will use it).
   * App name, support e-mail, developer e-mail.
   * Scopes: add `.../auth/drive.file`.
   * While the app is in *Testing*, add every staff Google account that will use it under **Test users**.
     (`drive.file` is a non-sensitive scope, so you can also press *Publish app* without Google's verification review.)
4. Find the **SHA-1** of the key that signs your APK:
   * Android Studio debug builds: run
     `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android -keypass android`
     (Windows: `%USERPROFILE%\.android\debug.keystore`). Or in Android Studio's Gradle panel run *app › Tasks › android › signingReport*.
   * Your own keystore (recommended, and required for GitHub builds):
     `keytool -genkeypair -v -keystore office.jks -alias office -keyalg RSA -keysize 2048 -validity 10000`
     then `keytool -list -v -keystore office.jks -alias office`. Put this next to the project as
     `keystore.properties`:
     ```
     storeFile=office.jks
     storePassword=…
     keyAlias=office
     keyPassword=…
     ```
     Keep `office.jks` and its passwords safe and out of Git (they're in `.gitignore`). Losing it means
     registering a new SHA-1 and reinstalling the app.
   * GitHub builds: add two repository secrets (*Settings › Secrets and variables › Actions › New
     repository secret*): `SIGNING_KEYSTORE_BASE64` (the keystore file as base64, e.g. `base64 -w0 office.jks`)
     and `SIGNING_KEYSTORE_PASSWORD`. The workflow then signs every APK with that key (alias `office`,
     key password = store password).
5. *APIs & Services › Credentials › Create credentials › OAuth client ID* → type **Android**:
   * Package name: `com.alumnioffice.kengeri` (or whatever you set as `applicationId`).
   * SHA-1: from step 4. Add one Android client per signing key you use.
6. In the app: *Settings & backup › Connect & sync*, choose the office Google account and allow access.

Every phone that signs in with the same Google account and syncs shares one database. Sync merges by
record, so two people can work on different phones; when the same record is edited on both, the later
edit wins.

## 2. Automatic e-mail (SMTP)

Used for automatic birthday e-mails and personal event invitations with the flyer attached.
Without it, the e-mail buttons open the phone's mail app with the message ready instead.

With Gmail or Google Workspace:

1. Turn on **2-Step Verification** for the sending account.
2. Create an **App password**: Google Account › Security › 2-Step Verification › App passwords
   (or <https://myaccount.google.com/apppasswords>). Copy the 16-character password.
3. In the app: *Settings › E-mail sending*: host `smtp.gmail.com`, port `587`, the full e-mail
   address, and the app password. Press *Send test e-mail to myself*.
4. Turn on *Send e-mail wishes automatically* and pick the daily time.

Notes:
* Gmail allows about 500 messages a day from a personal account and 2,000 from Workspace; plenty for
  birthdays, but large invitation batches may need to be split.
* If the university's IT team doesn't allow app passwords, ask them for SMTP relay details for a
  shared mailbox such as alumni-office@…, or use any provider that offers SMTP (Zoho, Outlook/Microsoft 365
  with SMTP AUTH enabled: `smtp.office365.com`, port 587).
* The password is stored on the phone in Android's encrypted preferences and never leaves the device
  except to log in to the SMTP server.

## 3. WhatsApp

The app uses WhatsApp's official **click-to-chat** link (`wa.me`): tapping the WhatsApp button opens
the chat with the wish already typed, and staff press Send. Flyers go through the share sheet to any
chat, group, broadcast list or status. This needs no account or API key and works with WhatsApp and
WhatsApp Business.

Fully automatic WhatsApp messages (no tap) are only possible through Meta's **WhatsApp Business
Platform (Cloud API)**: a Meta Business account, a dedicated phone number, a pre-approved message
template, and per-conversation charges. Sending those from a phone app would also expose the API
token, so it should run on a small server. That isn't included; if you want it later, the app's data
(names, numbers, birthdays) is ready for it.

Phone numbers: 10-digit Indian mobiles get +91 added automatically. Store other countries' numbers with
the country code.

## 4. Importing existing alumni

Export your spreadsheet as CSV (Excel: *Save As › CSV UTF-8*; Google Sheets: *File › Download › CSV*)
using the columns in `alumni_import_template.csv` (in the app: *Alumni › ⋮ › Share CSV template*).
Column names are matched loosely (for example "Mobile", "Company", "Year of passing", "Date of birth"
all work). Dates may be `yyyy-mm-dd`, `dd-mm-yyyy`, `dd/mm/yyyy` or `14 Jul 1998`. Then *Alumni › ⋮ ›
Import CSV*. Re-importing updates people already present (matched by register number or e-mail).

## 5. Activity reports (.docx)

*Home › Activity reports* (PC: the **Reports** tab), or *Events › an event › Create activity report*.
Fill the form, add photos, then **Save .docx to Google Drive**. The file goes to the
*Alumni Activity Reports* folder of the Google account chosen in Settings, using the layout of the
office's Activity Report template (the header image of that template is kept).

To edit the document itself: **Open in Word** (phone: Word, Google Docs or WPS; PC: Word), or open the
Drive file in Google Docs. Then bring the changes back with **Load edits from a .docx** (pick the saved
file) or **Load edits from Drive copy**. The form, photos and attendance are read back from the file.
Existing reports in the same format can be added with the import button on the reports list.

To change the template, replace `app/src/main/assets/report_template.docx` and
`desktop/src/main/resources/report_template.docx` (placeholders such as `{{TITLE}}` mark the fields).

### Slides (.pptx)

In a report, **Slides (.pptx)** makes a deck for that activity. On the reports list, the slideshow
button lets you tick several activities and **Make slides** for all of them, starting with an overview
of totals. The calendar button makes **month-wise slides**: pick a month and get a deck of that
month's activities (the month is read from each report's Date/s, or its event's date). The design comes from `slides_template.pptx` (in `app/src/main/assets/` and
`desktop/src/main/resources/`), made from the office's presentation template with
`.github/scripts/make_slides_template.py`, which removes the sample slides and keeps the masters.

### Annual Alumni Report

Home › **Annual alumni report** (or the report button on the reports list). Choose an academic year
(June–May), financial year (April–March) or calendar year, then **Make annual report**. The Word file,
on the office report template, has a cover, foreword, "the year at a glance" (totals and charts by month
and type), the alumni community (department table, batch chart, volunteers), every activity report of the
year with its photos and captions, endowment and giving (fund-wise table), staying connected (birthday
greetings, jobs, news) and looking ahead. Open it in Word to edit, download, share or save it to Drive.

**Claude writes the descriptions** when a Claude API key is set in Settings › *Claude (AI writing)*.
Create the key at <https://console.anthropic.com> › API keys; usage is billed to that Anthropic account.
Claude receives the totals, the activity-report text and the activity photos (so captions match the
pictures), and never alumni names, phone numbers, e-mails or donor names. Without a key, or if the call
fails, the report uses standard text built from the figures.

### Events: registrations, QR check-in and automation

- **Google Forms**: make the registration form, paste its link in the event (Attendees › Google Form). Link the form to a sheet, then in the sheet use File › Share › Publish to web › CSV and paste that link as "Responses sheet". New responses become registrations with ticket codes (daily, or Import now). Columns are matched by name: name, e-mail, phone, batch, department; other questions are kept as answers.
- **QR check-in**: on the phone, Attendees › Scan ticket with camera. On Windows, a USB QR scanner types into the code box; or read the QR from a picture.
- **Automation** (Settings › Events) uses the SMTP e-mail settings. It runs each morning and from Overview › Run automation now. Each person gets each message once.
- **SMS / WhatsApp gateways** (optional): paste the provider's HTTP API link with `{phone}` and `{message}`. Without one, the phone's SMS app and WhatsApp chats are used.
- **Certificates**: set the institution name, signatory and designation in Settings › Events.

## Sync troubleshooting (phone ↔ PC)

After **Sync now**, the app shows what it found, for example
"Found 1 backup copy on Drive, last saved by Windows PC (OFFICE-PC)". If a device only ever sees its own
copy, the two devices aren't seeing each other's files. Check:

1. **Same Google account.** Every phone and the PC must sign in with the same office Google account.
2. **Same Google Cloud project.** The Android client and the Desktop app client must be created in the
   *same* project. The app uses the `drive.file` permission, which only lets an app see files that app
   created, and Google treats clients in different projects as different apps.
3. **Sync order.** Sync on the device that has the data first, then sync on the other device.
4. In Testing mode, Google sign-ins expire after 7 days; if sync stops working after a week, press
   *Connect & sync* again (or publish the app on the consent screen).
