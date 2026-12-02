# VaaniSetu Rules

**Approved by Aaqib. Aaqib's word is final. A green CI run means "delivered", never "finished" — "finished" is only Aaqib's own device test.**

Rules R1–R10 come from the Round 2 audit (2026-12-01, `research_notes/voice-access-logic-20261201/report.md`, Part E) — Aaqib ordered them ("कुछ नियम बनाओ काम करने के"). Rule PF is the pre-flight gatekeeper review (2026-12-02 strict rules). The operating rules are Aaqib's standing orders. Rule changes need Aaqib's yes.

## R1 — Noun pehle, number baad mein
Koi bhi number/percent gate bina noun-check ke nahi chalega. Number akela kabhi action nahi banata — pehle poochho "kis cheez ka?", phir value lagao. (R2-1, R2-4, R2-16)

## R2 — Silent wrong se achha honest Unknown
Agar yakeen na ho to "nahi samjha" bolo; galat kaam chup-chaap mat karo. (R2-1…R2-11 sab)

## R3 — Har command ke saath uska confusable pair test
Naya shabd jodo to uska ulta/milta-julta shabd bhi test karo (dohrao vs repeat-button, call vs khol). (R2-2, R2-5)

## R4 — Cancel/Stop jaise safety words kabhi UI button ke hawale nahi
Wo hamesha system-level pehle. (R2-3)

## R5 — Ek shabd, ek matlab
Dictionary mein ek alias do jagah (app + button) nahi rahega; takraav ho to parser poochhega, action nahi lega. (R2-5, R2-7)

## R6 — Payload kabhi drop nahi hoga
Naam/number/text padh nahi sakte to Unknown bolo; aadha action mat karo — aur galat payload bhi mat banao. (R2-6, R2-12, R2-22)

## R7 — Overview ≠ action
List dikhana, switch karna nahi hai. (R2-8)

## R8 — System phrases macro se upar
Macro kabhi system command override nahi karega; takraav save-time par block hoga. (R2-10)

## R9 — 7c lone-button fall-through sabse last resort hai
Generic shabd ("band") akela kabhi action nahi banega jab sentence mein unknown noun ho. (R2-11, R2-18)

## R10 — Overlay jitne badges dikhata hai, parser utne hi numbers manta hai
Limit ek hi jagah se aayegi. (R2-13)

## Rule PF — Pre-Flight Review (5 ways to fail)
Har plan/drop par, code badle bina, Zeeni batayegi ki ye 5 tariko se kaise fail ho sakta hai. "CI Green" akela Done nahi hai. (2026-12-02 strict rules mein is rule ko "Rule R6" bhi kaha gaya hai — wahi rule hai, alag label; report ke R6 (payload) se iska koi lena-dena nahi.)

## Operating rules (already in force)
- **Feature freeze:** foundation poori tarah mazboot hone tak koi naya feature nahi (168 VA commands baad mein, batches mein).
- **No self logic changes:** architecture aur code Gemini se aata hai. Zeeni parser/speech/action logic khud nahi badalti — Zeeni Strict Gatekeeper + DevOps/QA hai (scan, diff, review, push, verify).
- **Trivial syntax fix rule:** chhoti syntax/typo/escape compile galti (parser/speech/action/permission logic mein ZERO change) Zeeni khud theek karke aage badhegi, exact fix report mein likhkar. Baaki saare gatekeeper niyam sakht rahenge.
- **Har build par:** unit + negative tests CI mein chalne chahiye; banne wale APK ka REAL Merged AndroidManifest.xml nikal kar permission table se milana lazmi hai — ek bhi mismatch ho to build wahin roko.
- **Stable signing:** ek hi stable signing key, har build mein. Har build ke baad APK ka certificate fingerprint verify karo — match nahi to deliver mat karo.
- **Scan every drop before pushing:** har nayi ZIP par string-strip scan (placeholder-bahar-string, unterminated string, multi-codepoint char literal), newline fixer, aur scan-rule ko todi hui file par PROVE karo — "CLEAN" ka matlab kuch nahi jab tak rule kabhi fire na hua ho.
- **Delivery rule:** jab bhi koi phase poora ho ya nayi installation ki need ho, artifact ka link ZAROOR dena.
- **Six Hats har fix par:** White (code kya kehta hai?), Red (Aaqib ko kaisa lagega?), Black (kya galat ho sakta hai?), Yellow (kya theek hai — todna nahi), Green (options kya hain?), Blue (kaun sa rule banega?).

## Notes
- R11–R16 (bare forms, screen context, button-click last resort, 0% honesty, negative test per fix, programmatic dictionary collision-check) Round 2 audit report ke Part E mein hain — yahan duplicate nahi kiye gaye.
- Zeeni ↔ Gemini partnership rules (counts programmatic, permission same turn mein, quote-bug scan, green ≠ done, limits/pauses) alag file mein hain: Drive handoff folder `RULES.md` (Aaqib-approved, 2026-12-01).
