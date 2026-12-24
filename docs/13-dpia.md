# 13. Data protection impact assessment

| Field | Value |
| --- | --- |
| Document | Sign Setu data protection impact assessment |
| Scope | The Android app (both flavors), the optional department gateway (`gateway/`) and the reviewer portal (`portal/`) |
| Controller | The police department that deploys the app **[confirm]** |
| Audience | Department legal officer and Data Protection Officer; not legal advice |
| Document owner | Yash Awasthi, Sign Setu maintainer (this document and section 7) |
| Review date | 2027-05-26, and again at any release that adds or removes a stored field or a permission |
| Data inventory | Section 7 against the app's stores; permission rows checked from the manifests by tools/security/check_permissions.py |

## 1. Processing described

### 1.1 Purpose

The app helps an officer communicate with a person who is Deaf, hard of hearing, mute, a child or otherwise unable to use speech. It shows questions as pictures, captions, speech and signs, and it records the person's answers. The app does not identify anyone, and it does not replace an interpreter, a special educator or a statutory recording (section 3).

### 1.2 Data subjects and categories

| Category | Examples | Held in | Retention |
| --- | --- | --- | --- |
| Answers | Taps, drawings, typed text, confirmed signs, lesson answers (name, address, school), and the officer's name for a saved session | Encrypted session database | 24 h idle by default, a set period of 4 to 72 h, or until the officer deletes it when the department chooses |
| Landmarks | Hand and pose points of signed answers, and cues read from the face (brows, mouth, head turn); for a station's sign reader, also the face points it asks for (32 of 478 for the current model format); never the whole face mesh | In memory while read, face points included, on the phone and the station; the points of each signed answer in the encrypted session database, sealed with its row; in a conversation sent to the station's inbox | Deleted with the session; on the station, as the department keeps case files |
| Camera frames | The live picture while the stage camera shows, tracked for the overlay and gesture proposals | Memory only, one reused buffer | Not stored |
| Speech | The person's own voice, recorded only after consent is logged, from the officer's tap until the person stops speaking or the officer taps again (60 seconds at most); never the officer's | Encrypted session database (16 kHz WAV), sealed in the hash chain; the export carries it inside the PDF; the station brain holds it in memory while it is transcribed, live and once more whole | As answers: deleted with the session. The brain stores nothing |
| Skeleton drawing | Each sign of every signed answer as a strip of stick figures with its word, always | Encrypted session database | As answers |
| Officer settings | Language, interpreter contact, the officer's service number, security switches, retention period, station link switches | DataStore | Until the officer changes or blanks a value, or the app's storage is cleared |
| Station pairing | The brain's ticket or address, token and certificate pin; the phone's iroh key | Keystore-wrapped files in the app's no-backup folder | Until the officer forgets the station computer; the phone's iroh key stays until the app is reinstalled |
| Station inbox | A whole conversation, only when the officer sends it | The station computer, in the folder the department sets (Sign Setu in Documents by default) | As the department keeps case files |
| Export files | A finished session's PDF while the share sheet hands it over | The app cache, `cacheDir/exports` | Any file older than 15 minutes, and any part file, is deleted at the next export; all of them at every unlock and on Clear all data, and the OS may clear the cache sooner. The copy the officer saves to the phone waits in Documents/SignSetu and is kept as the department keeps case files |
| Device enrolment | Device token (hashed on the gateway), audit rows without subject data | Gateway database | Until revoked **[confirm]** |
| Sign contributions | Debug builds only (Record signs): a volunteer signer's landmarks for prompted words and sentences, the gloss and their corrections, under a random local signer id; never video or audio. Kept on the phone, and sent to the gateway (`POST /v1/contrib`) only while the signer's opt-in stands. Release builds have no entry point | Phone files; gateway disk as JSON lines | Until the signer deletes them (`DELETE /v1/contrib/{signer}`) **[confirm]** |

Children, victims of sexual offences and persons with disabilities are expected data subjects. Landmarks and camera frames are biometric in nature. Camera frames are never stored; the landmarks of signed answers are stored as described above and never used for identification.

### 1.3 Data flow

Camera, then MediaPipe landmark models on the phone, then the on-device sign reader, then a row holding the app's reading; the person's own answer row only when the officer asks them to choose from pictures. Nothing in this chain leaves the phone. The optional paths are:

- The second screen over bonded Bluetooth. It is encrypted (P-256 ECDH, AES-GCM) and carries no landmarks.
- The online assistant through the department gateway, or a custom API endpoint the officer sets up instead. It carries masked text only, and session text only after the officer allows it for the session.
- Speech of the officer's typed text through the gateway (`/v1/speak`), under the same switch and session permission: up to 500 characters of the officer's own words, unmasked, go through the gateway to the speech provider (Cartesia) and come back as audio. Nothing the person said or signed is sent.
- Speech to text, translation and sign order through the station's own brain (`brain/`), a station computer the officer pairs with by address, token and certificate pin on the station network, or by its iroh ticket and token from any network. Over iroh the audio is end-to-end encrypted to the brain's key; when no direct path exists it passes through the department's own relay ([16](16-relay.md)) as ciphertext, and the relay sees only the two addresses, the brain's public key, timing and sizes. No third party's relay or lookup service is used: the brain uses only its configured relay (with none, a direct path only), and the phone uses the relay named in the ticket and none for an n0 relay. The phone's iroh identity is a key made once per install and kept encrypted under a Keystore key; a relay access list, if the department sets one up, can name its endpoint id. Audio is sent only while a voice sheet button is held, over TLS to that one certificate, from private addresses only; the brain keeps no audio or text and logs no requests. What the person said is logged as the app's reading, never as their answer.
- The PDF export, on an officer's action only.

## 2. Lawful basis

| Processing | Basis | Notes |
| --- | --- | --- |
| Core session | DPDP Act 2023 s.7 (legitimate uses: State functions, compliance with law) and the s.17(1)(c) exemption for the prevention, detection, investigation or prosecution of offences | s.17(1)(c) does not lift s.8(1) and s.8(5). Accuracy and reasonable security safeguards still bind the controller. Consent is not the basis, so the app does not ask the subject to "consent" to the interview **[confirm]** |
| Children in the core session | As above | s.9 (verifiable parental consent) falls under Chapter II, which s.17(1)(c) exempts for investigation. JJ Act s.74 and POCSO ss.24, 26 still apply |
| Sign contributions | Consent under s.6 | Not an investigation purpose, so the exemption does not apply. A consent card states what leaves the phone; withdrawing stops the queue at once. A child's contribution needs verifiable parental consent under s.9 and the 2025 Rules. Debug builds only; off by default |
| Clip upload | None | No video is recorded or sent; a session's landmarks go only to the department's own station, when the officer sends the conversation there or the station reads a sign ([18](18-station.md)) |

## 3. Statutory recording and interpretation

The app is an aid to communication. It is not the record the law requires in these cases:

| Provision | Requirement | Consequence for the app |
| --- | --- | --- |
| BNSS s.173(1), provisos (formerly CrPC s.154(1)) | Information about certain offences from a woman with a temporary or permanent mental or physical disability is recorded at a place of her choice, with an interpreter or special educator, and the recording is videographed | The app stores no video, so it cannot be that recording. The officer arranges the interpreter and the videography |
| BNSS s.183 (formerly CrPC s.164(5A)) | A statement before a magistrate by a person with a disability is recorded with an interpreter or special educator and videographed | As above. The report export says it is not a statement |
| BSA 2023 s.63 | An electronic record offered in evidence needs a certificate | The export carries a SHA-256 hash chain over the session timeline, a PDF digest and a draft s.63 certificate (`EvidenceIntegrity.kt`), which the department completes and signs **[confirm with the department]** |
| RPwD Act 2016 s.12 | Access to justice for persons with disabilities, in accessible formats | This is the purpose the app serves. It supports, and does not replace, the interpreter the Act's scheme expects |
| Constitution Art. 20(3) | No compelled self-incrimination | Rights notices are shown as statements. A Yes is never offered under a right |

## 4. Risks

Likelihood (L) and severity (S) are each rated 1 (low) to 3 (high), before and after controls.

| Risk | LxS before | Controls | LxS after |
| --- | --- | --- | --- |
| A lost, stolen or seized phone exposes session records | 3x3 | SQLCipher with a Keystore-wrapped key usable only while the phone is unlocked; FLAG_SECURE in the final release build; no backup. Sessions are purged after 24 hours by default (checked at every unlock, and the whole store is destroyed by a background job once even the newest session is past the period); keeping them until deleted is a choice that leaves more on a lost phone. A session's name is free text, stored in the encrypted row, shown on the start screen to whoever holds the unlocked phone, and deleted with the session; officers are told to use a case number. Rooted phones keep no history | 2x3 |
| A wrong machine reading is recorded as the person's answer | 3x3 | Readings are logged as the app's or the officer's, never as the person's answer, and are printed in their own section. The officer can ask the person to choose from pictures; only that pick is Confirmed. "Sign slower" asks again when a reading is unsure | 1x3 |
| A person's voice is recorded without informed consent, or kept too long | 2x3 | Recording is blocked until the officer logs that the person (a guardian for a child) agreed, once per session; only while the button is held, never in the background, never the officer's voice. Kept in the encrypted database under the session's retention and deleted with it; exported only inside the PDF. The brain receives it only for its text, holds it in memory for that call and writes nothing **[confirm consent wording and retention with the department's legal officer]** | 1x3 |
| A recording is taken as the statutory recording of a statement | 2x3 | Notices in the app and on every exported page: not the statutory recording; the app's text of the speech is marked as its reading | 1x2 |
| Speech or text sent to a cloud service is retained or reused | 2x3 | No voice to any cloud service. Masked text only, through the department gateway, which stores none, or a custom endpoint an officer sets up, whose retention the department must check before allowing it. Masking is pattern based, not anonymisation: it replaces the names and details the subject gave, emails, links, PAN-style ids and runs of six or more digits, and lets through any name, place or description it was not told about, so an officer's own typed words can still identify someone. Off unless the officer turns it on and the device is enrolled. The AI counsellor sends the masked session text each turn, under the same controls | 1x2 |
| Camera pictures or landmarks leave the phone | 2x3 | Camera pictures have no path off the phone. Landmarks, with the few face points its sign reader asks for, go only to the paired station, over iroh end-to-end encrypted to its key, while the officer has the station link on; never over the Bluetooth link. Only a volunteer's Record signs landmarks in a debug build can be sent, with opt-in. The INTERNET permission is used only by the online assistant client and that opt-in queue | 1x3 |
| A child is identified through the record or export | 2x3 | No photo or face is stored. A name is stored only as the person's own written answer to a name question or in the officer's name for a saved session, encrypted and deleted with the session. Export only on an officer's action, as a sealed PDF with no password: whoever the officer shares it with can read it (JJ s.74, POCSO ss.24, 26) | 1x3 |
| A tampered model or content file changes what the person is shown | 2x3 | SHA-256 manifest checked before every load. APK signing. An imported assistant model is accepted only with a known hash | 1x3 |
| The app is treated as the statutory recording or as the interpreter | 2x3 | Notices in the session and on every exported page (section 3); officer training **[confirm]** | 1x2 |
| The second screen is spoofed or overheard | 2x2 | Bonded devices only. Six-digit comparison code, ECDH and AES-GCM. The stage device never opens the database | 1x2 |
| A contribution reveals who the signer is | 1x3 | Landmarks only, a random signer id, no names; opt-in per signer; the gateway checks the schema and a 2 MB size limit; the signer can delete everything by id | 1x2 |
| Reader accuracy is lower for some signers (regional variants, children, left-handed signers) | 3x2 | Readings kept apart from answers, picture choices when the subject is asked, and fingerspelling; evaluation on unseen signers in `tools/ml/EVAL.md` | 2x2 |
| Biometric points are held in memory for the length of a session | 2x2 | Memory only; cleared on lock and session end; face points only for grammar cues and reading signs, never for identity, and never stored on the phone or the station | 1x2 |
| A relay or a network observer learns who talks to the station | 2x2 | Traffic is end-to-end encrypted to the brain's key; the relay is the department's own and sees addresses, the brain's public key, timing and sizes, not content; no third-party relay is contacted; the brain's pairing token gates every request, with per-phone rate limits | 1x2 |
| Gateway compromise exposes device tokens and audit rows | 2x2 | Tokens stored only as hashes and revocable; no subject data on the gateway; OIDC realm roles for admin and reviewer routes; request logs hold the route pattern, never a raw path or signer id; replies are not cached | 1x2 |
| The AI counsellor asks a leading question, or misses distress | 2x3 | Non-leading prompt; each line shown 2 s on the officer's phone before it goes, with Send now, Another line and Take over; risk or Stop hands back; only for victims and witnesses; every line marked in the record | 1x3 |

## 5. Data principal rights

Under s.17(1)(c), the core session is exempt from Chapter III. For the consent-based optional flows, a request to correct or erase data is answered by the department through the gateway admin **[confirm process]**. Records on the phone are erased by the retention period, by deleting the session, or by "Clear all data".

## 6. Breach handling

A breach of the gateway or a lost device with records still in retention is notified to the Data Protection Board and to affected persons as the 2025 Rules require. CERT-In is notified within six hours under the CERT-In Directions of 28 April 2022.

## 7. Change log

This table records every data category and every permission the app holds, with what it is for and how long it is kept. A change that adds or removes a field or a permission adds or strikes a row here in the same change. Permission rows are generated and checked from the manifests by `tools/security/check_permissions.py`, data rows by the stores named in section 1.2, so a new field or permission fails the check until it has a row here.

| Kind | Name | Purpose | Retention |
| --- | --- | --- | --- |
| Data | Answers | Taps, drawings, typed text, confirmed signs and lesson answers, with the officer's name for a saved session | Deleted with the session; 24 h idle by default, 4 to 72 h when set, or when the officer deletes it |
| Data | Landmarks | Hand and pose points of signed answers, and cues read from the face; face points go to the station's sign reader for one reading and are not stored; never the whole face mesh | Deleted with the session; on the station, as the department keeps case files |
| Data | Camera frames | The live picture while the stage camera shows, for the overlay and gesture proposals | Not stored; one reused buffer in memory |
| Data | Speech | The person's own voice, recorded only after consent is logged, 60 seconds at most, never the officer's | Deleted with the session; the brain stores nothing |
| Data | Skeleton drawing | Each sign of every signed answer as a strip of stick figures with its word | As answers: deleted with the session |
| Data | Officer settings | Language, interpreter contact, the officer's service number, security switches, retention period and station link switches | Until the officer changes or blanks a value, or the app's storage is cleared |
| Data | Station pairing | The brain's ticket or address, token and certificate pin, and the phone's iroh key | Until the officer forgets the station computer; the phone's iroh key stays until the app is reinstalled |
| Data | Station inbox | A whole conversation, only when the officer sends it | As the department keeps case files |
| Data | Export files | A finished session's PDF while the share sheet hands it over, and the copy the officer saves to the phone beside the conversation zip | Deleted at the next export once 15 minutes old, and all of them at every unlock and on Clear all data; a saved copy stays in Documents/SignSetu as the department keeps case files |
| Data | Device enrolment | Device token, hashed on the gateway, and audit rows without subject data | Until revoked |
| Data | Sign contributions | Debug builds only: a volunteer signer's landmarks, gloss and corrections under a random local signer id, never video or audio | Until the signer deletes them |
| Permission | CAMERA | Signing to the camera, the officer's video call tile, the shape reader and the skeleton | Until the officer revokes it; frames are not stored |
| Permission | VIBRATE | The tap of an answer felt by the officer holding the phone | For the length of the tap |
| Permission | USE_BIOMETRIC | The officer's screen lock before records are opened, left, exported or deleted | Until the officer revokes it; the app stores no biometric data |
| Permission | RECEIVE_BOOT_COMPLETED | Keeps the hourly retention sweep scheduled so a phone nobody opens still forgets | Always granted; holds no data |
| Permission | INTERNET | The department gateway and the station computer, both off by default | Until the officer revokes it |
| Permission | ACCESS_NETWORK_STATE | Whether the network is up before calling the gateway or the station | Read at the time of the call; nothing stored |
| Permission | ACCESS_LOCAL_NETWORK | Android 17 otherwise drops the app's sockets to station-network addresses | Until the officer revokes it |
| Permission | RECORD_AUDIO | Push-to-talk to the station's brain and the person's own recorded answer, always after consent | Only while the button is held; the audio follows the session's retention |
| Permission | BLUETOOTH | Finding an unpaired second screen on Android 11 and older | While the officer looks for a second screen |
| Permission | BLUETOOTH_CONNECT | Talking to the bonded second screen on Android 12 and later | Until the officer revokes it |
| Permission | BLUETOOTH_SCAN | Scanning for an unpaired phone to bond with, never for location | While the officer looks for a second screen |
| Permission | BLUETOOTH_ADMIN | The nearby flavour's scan on Android 11 and older | While the officer looks for a second screen |
| Permission | BLUETOOTH_ADVERTISE | The nearby flavour being found by the other phone | Until the officer revokes it |
| Permission | ACCESS_WIFI_STATE | The nearby flavour's connection to the second screen on Android 12 and older | Read at the time of the connection; nothing stored |
| Permission | CHANGE_WIFI_STATE | The nearby flavour's connection to the second screen on Android 12 and older | Until the officer revokes it |
| Permission | ACCESS_FINE_LOCATION | Required by Nearby Connections on Android 12 and older, never read by the app | Until the officer revokes it; the app stores no location |
| Permission | ACCESS_COARSE_LOCATION | Required by Nearby Connections on Android 12 and older, never read by the app | Until the officer revokes it; the app stores no location |
| Permission | NEARBY_WIFI_DEVICES | The nearby flavour's connection to the second screen on Android 13 and later | Until the officer revokes it |
