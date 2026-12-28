---
title: Privacy Policy — Flowers
lang: en
permalink: /privacy/en/
---

# PRIVACY POLICY — FLOWERS
**App:** Flowers (Android, `com.savoj.flowers`) — houseplant care.

**Last updated:** December 26, 2026 (clarified which data is sent to Google and what a report contains; named the list of declined Lia suggestions; the backup password is optional; device transfer also carries Lia's notes and recovery plans)

**Contact for privacy questions and deletion requests:** appvsdeveloper@gmail.com

**Age limit:** the app is intended for users aged **18 and over**.

---

## 1. In short
- Your plants, care journal and reminders are stored **on your phone**; when you use AI features, the part of this data needed for the answer is sent to Google (section 3). We have no accounts and do not collect your name, e-mail, phone number or location.
- The app uses the internet for **two main user-initiated flows**: (a) when you run AI features — generating a care card by plant name, identifying a species from a photo, running leaf photo-diagnosis, or sending a message to Lia in chat (your prompt, data from your records, and any photo you choose to attach are sent to Google); (b) when you tap the report button (the report is stored in our database). Firebase also performs technical app-integrity checks (section 3).
- There are no ads, analytics or tracking.

## 2. What is stored on your device
Plants, watering dates and events, notes, settings, saved care cards (including AI-created ones), chats with Lia (per-plant and general), Lia's notes about your plants, moments you saved, the list of Lia's suggestions you declined, recovery plans, and locally optimized copies of plant/chat photos (`plants/`, `chat_photos/`). We do not keep copies of this data on our servers; what is sent to Google for an AI answer is described in section 3, and what goes into a report in section 4. In the app you can delete a plant (together with its journal, chat and Lia's notes), individual moments, Lia's notes, and chats. A plant's recovery plans are deleted with it; in earlier versions of the app they could remain on the phone after the plant was deleted. All data on the phone is removed when you clear the app's data in Android settings or uninstall the app (copies in your backup archives and Android backups are separate).
**Android backup and local archives.**
- *Android Cloud Backup (`cloud-backup` / Android 11 and below):* backs up only the local Room database and preferences file (without photos) if Android Auto Backup is enabled on your device.
- *Direct device-to-device transfer (`device-transfer`, Android 12+):* per `data_extraction_rules.xml`, the system may transfer the database, preferences, local photo directories (`plants/` and `chat_photos/`), Lia's notes about plants and recovery plans when migrating to a new device; we have no access to these copies.
- *Local backup (`.flwbak`):* you can manually export and restore a local archive (database, preferences, photos, Lia's notes about plants, and recovery plans) via Android's Storage Access Framework (SAF). The password is optional: with a password the archive is encrypted, **without one it is not**, and anyone with access to the file can read it. Neither the password nor the archive is sent to our servers.

**Photos, camera and gallery.** The app uses Android's system Photo Picker / gallery and system camera (`FileProvider`) only when you choose to add a plant photo, a diagnosis photo, or a chat photo. No `CAMERA` manifest permission is requested, and gallery originals are left untouched. Before saving locally or sending to AI, the app downscales the copy and **strips all EXIF/GPS metadata**.

**Notifications.** The app can show local reminders (`POST_NOTIFICATIONS` permission, plus `RECEIVE_BOOT_COMPLETED` to reschedule reminders after device reboot); they are created on the device, without a server.

## 3. AI features (Google Gemini)
When you voluntarily trigger an AI feature, the app sends data to Google services (Firebase AI Logic / Gemini Developer API):
- **Care card by name:** the name you typed.
- **Species identification from a photo:** the chosen photo.
- **Leaf photo-diagnosis:** the photo, plant name, species and botanical name, room, light, watering advice and the number of days since the last watering.
- **Chat about a plant:** your message and photo (if attached); the plant's card (name, species, room, light, check interval, watering date, soil, watering advice, pet and child safety information); care events with notes; earlier messages of that chat (old photos are not sent again); Lia's notes about the plant; moments you saved; recovery plans; the names, species and rooms of your other plants.
- **General chat with Lia:** your message and photo (if attached; the photo is not kept in this chat) and earlier messages of that conversation; for your plants, the name, species, room, Lia's notes, saved moments and your messages from each plant's chat; if you picked another chat, or asked Lia to recall it by its title, the messages from that chat.

Requests also carry the language and, in chats, the current date and your reply style settings ("shorter", "no jokes"). Every photo is stripped of EXIF/GPS before it is sent. The amount of text sent is limited; local file paths are removed from chat requests.
- **Do not enter personal data** in text fields and do not photograph unrelated objects or people.
- AI features run on the **paid tier** (`Paid Services` / Gemini API Paid Tier 1 on Firebase Blaze). Under Google's `Gemini API Additional Terms of Service` and `Cloud Data Processing Addendum`, **Google processes submitted prompts, EXIF/GPS-stripped images, and responses solely as a service provider on our instructions and does NOT use them to improve its products or train models** (nor are they reviewed by human annotators for product improvement). See the Gemini API terms and Google's privacy policy.
- To prevent abuse, Firebase App Check (Play Integrity) sends Google an **app/device integrity attestation token**; Firebase SDKs also create technical installation identifiers (Firebase installation ID) and send technical app and device details (user agent). We do not link them to you.
- Google keeps prompts, the data added to them and responses for **55 days** to detect violations of its use policy (and where disclosure is required by law); content flagged by safety systems may be reviewed by authorised Google employees.
- AI output is **advice, not a guarantee** and may be inaccurate. Please verify it, especially for pet and child safety. For AI-created cards the app does not state whether a plant is safe or toxic.
- The created card is stored only locally on your phone.
- Without internet, generation is unavailable; everything else works offline.

## 4. Reporting an AI answer
The report button ("Поскаржитися на відповідь ШІ") sends to our **Cloud Firestore (Google, region eur3 — Europe)** database:
- the text of the AI answer you report (a care card, the probable cause and first steps from a photo-diagnosis, or Lia's message; up to 4000 characters), its type and the plant name ("Lia" for the general chat). The answer may repeat data from your records;
- the reason you chose and your **optional comment** (do not put personal data in it);
- the app version, time of the report and a technical end-of-retention date.
There are no accounts, and your device or account identifiers are **not attached** to the report. Before sending (for example without internet) a report is temporarily kept on your phone in the Firestore queue and sent later; the recorded report time may be the delivery time. Only the developer can see reports, in the Firebase console. Purpose: fixing mistakes and improving the safety of answers. **Retention: up to 12 months.** On the Firebase Blaze plan, automatic deletion via the `expireAt` field (Firestore TTL) is supported alongside periodic developer checks. TTL deletion is not instant and typically happens within a day after the period ends.
Because a report is not linked to you, we can find and delete a specific one only if you give its exact text and approximate time.

## 5. What we do not do
We do not show ads, use analytics or Crashlytics, sell data or share it with third parties other than Google as the provider of the services above. General crash and performance data is collected by Google Play itself (Android vitals) under Google's own rules.

**Update check.** When you open the app, it asks Google Play whether a newer version exists. For this, the Google Play library sends Google technical device information, the app version and the list of installed modules. We do not receive this data.

## 6. Your rights and requests
Contact **appvsdeveloper@gmail.com** to request access to, correction or deletion of data (including reports under section 4) or with questions about this policy. We will reply within a reasonable time (target: within 30 days). If you are in the EU/EEA you may also contact your data protection authority.

## 7. Security
Data sent to Google travels over HTTPS. Access to the reports database is limited to the developer; the database rules let the app only create reports in a strictly defined format, but not read, change or delete them.

## 8. Changes
An updated policy will be published at the same link with a new date. Significant changes (for example new kinds of data) will also be shown in the app.
