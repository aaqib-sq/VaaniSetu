# VaaniSetu — STATUS

Updated: 2026-12-20. Maintained by Zeeni after every PR. Read this and
CONTRACT.md first; do not ask Aaqib to repeat what is written here.

## Current state

- Main: `2a2482f8` (PR-18 merged). 143 tests, CI green.
- Phone: Galaxy F54 5G, Android 17 / One UI 9.0. PR-7 build installed;
  PR-8 not yet installed.
- Workflow: branch + PR only, merge after CI green. Zeeni writes code.
  Claude reviews/advises only (read-only). Aaqib tests on phone and
  gives the verdict. CONTRACT.md changes only with Aaqib's approval.

## Merged work (PR-1 to PR-18)

1. Timing log + CONTRACT.md (device-proven: recognizer is not the delay;
   biggest delay is Smart Wait ~4.7–5s when a button is not found).
2. Fail-closed parser (no silent wrong actions).
3. Command frame table (open/close/lock/long-press frames, recents,
   close-all, trailing-back).
4. App-name phonetic bridge + "याद रखो <naam>" alias learning.
5. Double-back as a real command, 150ms apart.
6. Duplicate guard (1200ms) + partial-results app-cache warm-up.
7. Chatter-stop (long sentence, no verb → silently ignored).
8. Error 10 (ERROR_TOO_MANY_REQUESTS) throttle cooldown 30/60/120s.
9. STATUS.md added (this file).
10. Claude audit fix 1: sensitive-screen lock on whole chain and
    every step; Submit/Proceed/Confirm/Send blocked on financial.
11. Audit fix 2: strict app-name matching — no package substring,
    ties never guess, short-skeleton prefix closed.
12. Audit fix 3: no guessing text box (2+ boxes = null), hint never
    becomes real text in edit.
13. Audit fix 4: refresh+verify node before number/confirm click;
    scroll hides numbers; badges 35 = parser limit.
14. Audit fix 5: chain lock (one chain at a time, one queued),
    chatter checked before n-best fallback, wider n-best unsafe
    list, percent frame needs verb or short form.
15. STATUS.md updated through PR-14.
16. Device-log bug 1: bare command/screen words (बंद/क्लोज/स्टोरी/
    रील/कॉल लगाओ) never open wrong app; matcher prefix one-letter
    gap only; bare alias रेल removed.
17. Bug 2: chatter hides pill + 6s partial-pill suppression; Pipe
    downgrade only if pipe never worked.
18. Bug 3: bluetooth/wifi/data guard (Unknown), सभी क्लोज करो,
    मिनीमाइज = Home, back-repeat package check exempt.

## Open issues

- **Error 10 (UNKNOWN cause):** appeared 2026-12-18 after Aaqib
  debloated ~150 apps with Canta. Speech recognizer is present
  (com.google.android.tts, on_device). Prime suspect:
  `com.google.android.as` (Android System Intelligence) was removed.
  Test pending: restore only that package, retest old build.
  PR-8 cooldown is a guard, not a root-cause cure.
- **Device verdict pending:** PR-18 build (includes PR-2..17),
  9 Dec sentences retest + Claude audit phone tests (10 items) +
  18-20 Dec bug retest (बंद/क्लोज/स्टोरी/रील, pill loop, bluetooth). Claude audit verdict was
  "ठीक करो"; all 5 findings fixed in PR-10..14, phone proof pending.
  6 lower-severity audit points still open (debug-log privacy,
  Pipe downgrade, CONTRACT §9 stale, receiver exported ≤12,
  percent first-number, short TV-trigger sentences).
- **Smart Wait delay:** button-not-found waits ~4.7–5s. No fix
  authorized yet.
- **Hybrid dictation idea:** discussion only, not an order. Commands
  stay offline; Hindi+English dictation via light online STT with
  Aaqib's own free-tier key, separate optional module, default off.
  Prototype first (Groq vs Gemini vs offline) — go-ahead pending.
- **CONTRACT.md status table** is stale; update needs Aaqib's approval.

## Settled decisions (do not re-ask)

- Offline-first, rule-based, no LLM in the app. Online voice default OFF.
- No INTERNET permission in manifest.
- Swipe/scroll direction on hold for Aaqib's feel-test.
- Stable signing; every build update-installs over the previous.
