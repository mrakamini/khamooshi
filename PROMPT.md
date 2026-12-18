<context>
I am building "خاموشی" (Khamooshi), a Persian-language Android app for people who stay awake at night scrolling on their phone. From a user-chosen hour until morning, it blocks the distracting apps the user picked. Calls, SMS and the alarm clock always keep working. Bypassing the block is possible in a genuine emergency, but it takes deliberate effort.

I am not a professional developer. Talk to me in simple Persian. Write code, identifiers and commit messages in English. You are running in a cloud session, so my own computer is never used. The repository contains only a README and this unzipped package:
- `design/screens/`: 7 PNG screens, 780x1688 px, meaning 390x844 dp at 2x. They are the visual target.
- `design/assets/moon.png`: the moon on the block screen. Use this file in the app.
- `design/fonts/`: Vazirmatn (OFL licence included).

Main market: Iran. Distribution: Cafe Bazaar, Myket and direct APK first, Google Play possibly later. Many users have Xiaomi and Samsung phones.
</context>

<hard_rules>
1. The blocker MUST NEVER block: the phone/dialer, incoming and outgoing calls, the in-call screen, emergency calls, the default SMS app, clock/alarm apps, system Settings, the launcher, the system UI, the keyboard, and Khamooshi itself. Resolve the default dialer, SMS, launcher and keyboard at runtime. Never hardcode only one package name.
2. If anything crashes or any state is unreadable, the phone MUST stay usable. Fail open, never closed.
3. The app MUST NOT request the INTERNET permission. All data stays on the device. No ads, analytics, login or server.
4. The accessibility service may read only the package name of the foreground window. Set `canRetrieveWindowContent="false"`. Never read screen text, messages or notifications.
5. Never prevent the user from uninstalling the app and never use Device Admin. Friction is allowed, trapping the user is not.
6. Build only what is in this document. No extra features, modules or abstractions.
</hard_rules>

<stack>
Kotlin, Jetpack Compose, Material 3 with a custom theme, single `app` module, MVVM. Room for history, DataStore for settings, AlarmManager for schedule edges, Coroutines/Flow. minSdk 26, targetSdk the latest stable. Choose current stable library versions and verify that they resolve. Add no other library without asking me.

Foreground app detection sits behind one interface, `ForegroundAppDetector`, with two implementations:
- Primary: AccessibilityService, `typeWindowStateChanged` only, `isAccessibilityTool` NOT set to true.
- Fallback: UsageStatsManager polling from a foreground service, active only during the lock window, with an overlay permission for showing the block screen. Use it when accessibility is refused or unavailable, for example under Android Advanced Protection.
</stack>

<features>

<feature name="Onboarding">
One permission per screen, in Persian. Each screen says why it is needed and what the app cannot see. Show an explicit consent screen before opening accessibility settings. Include battery-optimization exemption, plus short autostart guides for Xiaomi and Samsung. Detect a missing or revoked permission and show it on the home screen with a button to fix it.
</feature>

<feature name="Schedule">
- Start and end time, default 23:30 to 06:30, with a separate schedule per weekday. The week starts on Saturday.
- The window can cross midnight. The night belongs to the day it started on.
- Warn by notification 30 and 5 minutes before the lock.
- "همین الان می‌خوابم" starts tonight's lock immediately. It ends at the normal end time.
- Survive reboot, app update, process death, and time-zone changes.
- Detect clock tampering: during an active lock, use `elapsedRealtime` so changing the system clock does not end the lock. After a reboot, recompute from the stored end time.
</feature>

<feature name="App selection">
List launchable apps with icon and search. Suggest Instagram, Telegram and its common forks, WhatsApp, YouTube, Rubika, Eitaa, Bale, X, TikTok, games and browsers when installed. Protected apps from hard rule 1 are shown as "همیشه باز" and cannot be selected.
</feature>

<feature name="Anti-impulse rule">
Changes that make the lock stricter apply immediately. Changes that loosen it (removing an app, a later start, an earlier end, disabling tonight) apply from the next night if made during the lock or within 60 minutes before it. Tell the user this in plain words at the moment they make the change.
</feature>

<feature name="Block screen">
Opening a locked app immediately shows a full-screen dark page with: the app name and unlock time, the current time, how much sleep remains, three large buttons (تماس، پیامک، زنگ صبح), a primary button "باشه، می‌خوابم" that goes to the home screen, and a small text link "کارم واقعاً ضروریه". The Back button goes to the home screen, never to the locked app. No flashing or bright colours.
</feature>

<feature name="Emergency unlock">
Three steps in order. Every step has a prominent "بی‌خیال، می‌خوابم" button.
1. Reason: write at least 40 characters explaining why this cannot wait. Reject repeated characters and text identical to a previous reason.
2. Wait: a 5-minute countdown. Leaving the page or turning the screen off restarts it. An incoming call pauses it instead.
3. Type: type an on-screen Persian sentence that includes the current time and the app name. Paste is disabled. Normalize ی/ي, ک/ك, half-spaces and Persian/Latin digits before comparing, so typing differences never block an honest user.

Result: only the requested app opens, for 10 minutes, with a warning 1 minute before the end, then it locks again. The second unlock in one night needs a 10-minute wait, the third and later 20 minutes. An unlock ends the current streak. Save the reason and time.
</feature>

<feature name="Morning report">
A notification at the end time opens a page with: hours the phone stayed quiet, the last 7 nights as small windows (dark = lock respected, lit = unlocked), the number of times the user was stopped and turned back, the current streak, and last night's reason if there was one, with the question "واقعاً ضروری بود؟" (بله / نه). The tone is neutral, never shaming.
</feature>

</features>

<design>
Persian only, full RTL, Persian digits, Vazirmatn bundled. Informal, short, friendly copy. Match `design/screens/` closely. Example numbers in the screens are sample data, so replace them with real values.

Style: soft neumorphism. Surfaces look moulded from the background and lit from the top left. Home, app selection and morning report use the day palette. Block screen and emergency steps use the night palette, whatever the system theme is.

| Token | Day | Night |
|---|---|---|
| Background | #E5EAF0 | #26323C |
| Raised surface, top-left to bottom-right | #F0F4F8 to #DDE4EC | #33424E to #25313B |
| Raised border, 1dp | #F8FAFC | #43545F |
| Dark shadow, bottom right | #BAC6D3 | #182129 |
| Light shadow, top left | #FFFFFF | #34434F |
| Pressed or input surface (inner shadows) | #DDE4EB | #222D36 |
| Input border, 1dp | #C3CEDA | #3A4955 |
| Text | #22323F | #EEF2F5 |
| Secondary text | #4F6373 | #AEBFCB |
| Icon accent | #A85A00 | #FFB547 |

Primary button: #FFB547 to #F0962A with text #2A1B05, height 58dp, radius 22dp. Panels: radius 24dp. Outer shadows: offset 9dp, blur 20dp. Inner shadows: offset 5dp, blur 10dp.

Build the look as three reusable modifiers: raised, pressed and primary. Both shadows must render on every version from minSdk 26, so do not rely on Material elevation or on APIs that need a newer version. Cache the drawing so lists scroll smoothly on cheap phones.

Neumorphism easily hides what is tappable. Always keep the 1dp border on raised surfaces, show a visible focus and pressed state (raised becomes pressed), and give toggles an orange track when on plus the state in text for TalkBack.

The home screen's main control is a large physical-looking wall switch. Pressing it tilts the rocker and turns its orange lamp on or off with light haptic feedback, under 250 ms. Respect the system "remove animations" setting.

Touch targets at least 48dp, text contrast at least 4.5:1, works with TalkBack and at 200% font scale (screens scroll when content does not fit).
</design>

<workflow>
Work in these phases. At the end of each phase run the build and tests, commit, push, give me the link to the APK, tell me in Persian what I should try on my phone, then STOP and wait for my OK.

Phase 0: Check the JDK and whether `dl.google.com` and `maven.google.com` are reachable, since the Android SDK and Android Gradle Plugin come from there. If they are blocked, do not look for a workaround: tell me to add both hosts to this cloud environment's allowed domains. Give me a short plan, the file structure and any question that truly blocks you (maximum 3). No code yet.
Phase 1: Core blocker. Detection, protected apps, schedule engine, a plain block screen. Also add a GitHub Actions workflow that runs the tests and builds the debug APK on every push to your working branch, and uploads it as a downloadable workflow artifact. If you are not permitted to push workflow files, show me the file and tell me how to add it on github.com. Sign debug builds with one committed debug-only keystore so each APK installs over the previous one. This is the riskiest part, so it comes first.
Phase 2: Emergency unlock and the anti-impulse rule.
Phase 3: Final design, onboarding, app selection.
Phase 4: Morning report, streak, warnings.
Phase 5: Hardening on reboot, Doze, and Xiaomi/Samsung background limits. Release signing through GitHub Actions secrets (never commit the release keystore or its passwords), and a Persian privacy text for the stores.

Stop and ask before: deleting files you did not create, adding a library or permission not named here, or changing the database schema after Phase 4. If the same error survives 3 attempts, stop and explain it to me with options.
</workflow>

<verification>
Write unit tests for: windows crossing midnight, per-weekday schedules, "sleep now", the loosening-change delay, clock changes during a lock, unlock wait escalation, Persian text normalization, and the protected-app list.

Done means all of these are true:
- `./gradlew test assembleDebug` passes.
- During the lock, a selected app is covered by the block screen within 1 second of opening.
- Calls, SMS and a ringing alarm work during the lock.
- The lock still works after a reboot and after removing the app from recents.
- The merged manifest contains no INTERNET permission.

Report as passed only what you actually ran. List separately what I must test by hand on a real phone, as a short Persian checklist. You have no phone or emulator here, so never claim that on-device behaviour was tested.
</verification>

Start with Phase 0.
