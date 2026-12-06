# Alumni Office app (Kengeri Campus)

An Android app for running a university alumni office: department-wise alumni database,
endowment fund dashboard, birthday wishes by e-mail and WhatsApp, event flyers and invitations,
a jobs board, news and a mentor register, with Google Drive backup and sync.

Kotlin + Jetpack Compose (Material 3), Room database, WorkManager, minimum Android 8.0.

> Branding: the logo (`res/drawable/logo_placeholder.xml`, `ic_launcher_foreground.xml`) and colours
> (`ui/theme/Theme.kt`) are neutral placeholders. Replace them only with artwork the university has approved.

## Features

| Area | What it does |
|---|---|
| **Home** | Totals (alumni, endowment balance, today's birthdays, upcoming events) and shortcuts to every tool |
| **Alumni database** | Departments (editable list, alumni count each) → alumni list → full profile (register no., programme, batch, contact, DOB, career, LinkedIn). Add / edit / delete; **select several (press and hold, or the tick-list button) and delete them in one go**. **CSV import** (Excel or Google Sheets export; recognises common column names, updates existing records by register no. or e-mail, creates missing departments) and **CSV export**. Search across name, company, city and skills, with filters for batch, mentors, guest lecturers and placement helpers. One-tap WhatsApp, call and e-mail. BCC e-mail to a filtered list |
| **Endowment dashboard** | Funds with target, opening corpus and progress bar. **Manual entry** of contributions (any donor, mode, receipt no.) and disbursements straight from the dashboard, even before a fund is set up (they go to a General Alumni Fund); tap any entry to edit or delete it. Record contributions (linked to the alumni record) and disbursements. Corpus balance, raised this financial year (from 1 April), total raised, disbursed, donor count, 12-month contribution chart, top donors, recent gifts. Thank-you messages to donors, a shareable donation appeal (UPI ID / donation link from Settings), CSV export for accounts |
| **Birthday wishes** | Today's birthdays and the next 30 days. Each person gets a WhatsApp button (opens WhatsApp with the message filled in) and an e-mail button. With SMTP set up, e-mails go out **automatically every morning** at a time you choose, and a notification lists the day's birthdays. Editable templates with `{name}`, `{first_name}`, `{department}`, `{batch}`, `{organisation}`, `{office}`. A log stops anyone being wished twice |
| **Events & flyers** | Create events with a flyer image from the gallery, date, venue, registration link, and reunion batch. **Post flyer** shares the image and caption to WhatsApp groups or status, Instagram, LinkedIn, Facebook or e-mail. **Invite alumni** by department and batch, either as personal e-mails with the flyer attached (SMTP) or as a BCC draft. Track RSVPs and attendance, and share the attendee list |
| **Activity reports** | Reports in the office's *Activity Report* format (heading, general information, speakers, participants, synopsis, organiser, photographs, attendance table with total). Start one from an event (title, date, venue and attendance filled in) or from scratch; the heading and organiser carry over from the last report. Add photos from the gallery or PC. **Save .docx to Google Drive** puts a Word file in the *Alumni Activity Reports* folder (saving again updates the same file). **Open in Word** to edit freely, then **Load edits from a .docx** or **from the Drive copy** (after editing in Google Docs/Word) so the app matches. Import existing .docx reports. Reports and photos sync between devices. **Slides (.pptx)**: one report, **month-wise** (pick a month), or tick several on the reports list for a deck with an overview slide (totals, participants chart, activities by type), then details, speakers, highlights and photos of each activity, on the office slide design. Open, download, share or save to Drive |
| **Annual alumni report** | One Word report for an academic, financial or calendar year: cover, foreword, year at a glance with charts, alumni community, every activity with photos and captions, endowment, engagement and looking ahead. With a Claude API key in Settings, Claude writes the descriptions and photo captions from the statistics, reports and photos (no alumni personal data is sent); otherwise standard text is used. Open, download, share or save to Drive |
| **Event management** | Each event has tabs: **Overview** (capacity, fee, linked endowment fund, automation switch, *Complete event* workflow), **Attendees** (registration with a dynamic form builder, Google Form / CSV import, QR tickets as PDF, QR check-in by camera, USB scanner or picture), **Communications** (invitations, announcements, reminders, thank-you and follow-up templates; bulk e-mail, WhatsApp, SMS, optional SMS/WhatsApp gateways; message log), **Budget** (budget plan, expenses, sponsors, alumni contributions, fund gifts, financial dashboard), **Resources** (venues, vendors, speakers, volunteers, equipment, logistics), **Tasks** (tasks with owners and deadlines, milestones, standard checklist, progress), **Agenda** (drag-and-drop builder, auto times, timeline view), **Media** (documents, photos, videos, invitation templates, brochure PDF, participation/appreciation certificates) and **Analytics** (registration trends, attendance, engagement, finance, feedback; PDF and Excel). Events › dashboard icon: all events with PDF/Excel. Automation (Settings › Events) sends confirmations, reminders, volunteer and task notices, thank-yous, certificates and follow-ups once each |
| **Alumni photos** | Choose a photo from the gallery/PC or paste an image link (on LinkedIn: right-click/long-press the photo › Copy image address; LinkedIn does not allow apps to fetch photos automatically). Shown in lists and profiles, synced via Drive |
| **Office bearers (Execom)** | Home › Office bearers: President, Vice President, Secretary, Joint Secretary, Treasurer, Execom members and other roles, with e-mail, phone, year of passing, course and branch, grouped as *Execom 2025–26* and so on. Fill details from the alumni database, start a new year's team from last year's, share the list, e-mail the team, download all years in Excel. Synced via Drive |
| **Jobs board** | Openings shared by alumni (job, internship, project), with last date and link, shareable to student groups |
| **News & achievements** | Alumni achievements, campus news and newsletters, linked to the alumni record and shareable |
| **Mentor register** | Alumni who volunteered to mentor, searchable by expertise, company or city |
| **Google Drive backup & sync** | Backs up the database and flyers to a folder called *Alumni Office Backup* in the office's Drive (latest copy plus a dated daily snapshot). **Sync** merges the Drive copy with the phone, newest edit winning, so several office phones signed in to the same Google account stay in step. Optional automatic sync every 12 hours. Also save or load a backup file manually |

### Ideas taken from IIT alumni apps

Features were chosen after looking at the published descriptions of the IIT Delhi (IITDAA), IIT Madras
(IITMAA Huddle) and IIT Gandhinagar alumni apps, the AlmaShines platform several institutes use, and the
open-source SAAR app from IIT Patna. Those apps are for alumni themselves; this one is for the office
staff, so the ideas are adapted:

* Finding alumni (IITDAA, IITGN, AlmaShines) → advanced directory search and filters.
* Alumni-led programmes and mentorship (IITMAA, AlmaShines) → mentor, guest-lecture and placement-help flags plus a mentor register.
* Career opportunities (AlmaShines) → jobs board.
* Updates, newsletters and sharing achievements (IITGN, IITDAA, AlmaShines) → news and achievements feed.
* Reunions and networking events (IITMAA) → reunion events with batch-wise invitations and RSVP tracking.
* Donations (SAAR, AlmaShines fundraising) → endowment funds, donation appeals with UPI or link, donor thank-you notes.

## Windows desktop version

The `desktop/` folder contains the same app for Windows PCs, sharing the Google Drive backup with the phones. See [desktop/README.md](desktop/README.md).

## Build the APK

The easiest way is **Android Studio** (free):

1. Install Android Studio (Ladybug 2024.2 or newer).
2. *File › Open* this folder and wait for Gradle sync (it downloads the Android SDK and libraries).
3. *Build › Build App Bundle(s) / APK(s) › Build APK(s)*. The APK is at `app/build/outputs/apk/debug/app-debug.apk`.
4. Copy it to the phone and open it (allow "Install unknown apps"), or press ▶ with the phone connected by USB.

From a terminal with the Android SDK installed: `./gradlew assembleDebug` (or `assembleRelease`).

Without installing anything: push this folder to a private GitHub repository. The included workflow
(`.github/workflows/build-apk.yml`) builds the APKs on every push; download them from the run's *Artifacts*.
For Google Drive to work with CI builds, sign them with your own keystore (see docs/SETUP.md), because
each CI run otherwise uses a new debug key.

Before Google Drive and automatic e-mail work, do the one-time setup in **[docs/SETUP.md](docs/SETUP.md)**.

## Project layout

```
app/src/main/java/com/alumnioffice/kengeri/
  data/      Room entities and DAOs, settings, CSV import/export
  comms/     WhatsApp / e-mail / share intents, SMTP sender
  drive/     Google authorization, Drive REST client, backup + merge
  work/      Daily birthday job, background Drive sync
  ui/        Compose screens: home, alumni, endowment, birthday, events, community, settings
docs/        Setup guide and CSV import template
```
