# VaaniSetu — Command Contract

> यह file command contract का **एकमात्र source** है।
> इसमें बदलाव सिर्फ़ **आक़िब के मंज़ूर करने पर** होगा।
> Code और इस file में फ़र्क़ हो तो यह file सही है, code ग़लत है — code ठीक होगा।

आख़िरी मंज़ूरी: 2026-12-17 (आक़िब के निर्देश)

---

## 1. काम का तरीका (Workflow)

- `main` पर कोई सीधा commit/push नहीं।
- हर बदलाव अलग feature branch में, PR (Pull Request) के साथ।
- CI/test pass होने के बाद ही `main` में merge होगा।
- हर PR में: बदली files की list + top-5 "यह कैसे fail हो सकता है" checklist।
- **Rule R8 — पहले failing test:** नया व्यवहार बनाने से पहले test लिखो और दिखाओ कि वह अभी के `main` पर fail होता है। फिर fix, फिर वही test green।
- कोई नई dependency नहीं। बाहर का code copy नहीं (license/सुरक्षा) — सिर्फ़ विचार/pattern, वह भी जाँचकर।

## 2. Command frame

हर command एक साफ़ frame है:

```
(वैकल्पिक भराव शब्द) + क्रिया-पर्याय + लक्ष्य
```

- दोनों क्रम मान्य हैं: "इंस्टाग्राम खोलो" और "खोलो इंस्टाग्राम" / "ओपन इंस्टाग्राम"।
- बिना "करो" वाले छोटे रूप भी मान्य हैं: "फोन लॉक", "लॉक फोन", "फोन पे बंद"।
- Dictation (लिखने वाला text) इस frame से बाहर है — वह payload है, command नहीं।
- Test-corpus इसी frame-तालिका से बनेगा, अलग से नहीं।

## 3. Fail-closed (अंधे fallback बंद)

शक हो तो **कुछ मत दबाओ**। ग़लत action से "समझ नहीं आया" बेहतर है।

- `ClickByText` सिर्फ़ तब चले जब "क्लिक/दबाओ/टैप" कहा हो, या लक्ष्य screen के button से पक्का मिलता हो।
- `ClickNumber` सिर्फ़ तब चले जब number-overlay चालू हो। बंद हो तो साफ़ संदेश: "स्क्रीन पर नंबर नहीं दिख रहे — पहले 'नंबर दिखाओ' बोलें"।
- "ओपन करो" पर app न मिले तो "यह ऐप नहीं मिला" दिखाओ/बोलो — कुछ और मत दबाओ।
- Contact fallback भी इसी नियम से बँधा है: पक्का match न हो तो call/message नहीं।
- लिखने की जगह (input field) न हो तो बोला हुआ text कहीं type नहीं होगा।

## 4. App-नाम का सेतु

- बोला हुआ नाम और installed app का नाम — दोनों को एक ही ध्वनि-रूप (phonetic form) में बदलकर मिलाओ।
- मिलान सिर्फ़ **installed apps की list** में होगा, बाहर के नामों से नहीं।
- जो नाम न मिले, उसके लिए एक बार पूछकर निजी उपनाम (alias) save करने की सुविधा हो — अगली बार वही नाम चले।
- n-best के दूसरे विकल्प भी मिलान में आज़माए जाएँ (जैसे "प्लेट" के साथ "प्लेआईटी")।

## 5. Partial और duplicate

- `onPartialResults` पर कभी click/action नहीं चलेगा — सिर्फ़ तैयारी (app उम्मीदवार, screen tree cache)।
- Segmented/Pipe mode में `onSegmentResults` और `onResults` से आने वाले duplicate result filter होंगे — एक बोला command, एक ही action।

## 6. Chatter-रोक

- लंबा वाक्य जिसमें कोई पहचानी क्रिया ही न हो — चुपचाप अनदेखा। न action, न बार-बार "समझ नहीं आया" की pill।
- बातचीत के शब्द (जैसे "दूसरा", "यह टाइम ले रहा है") command नहीं बनेंगे।

## 7. Timing log

Debug Log की हर command entry में हर चरण का समय:

```
timing=eos>final=420ms final>parse=3ms parse>action=5ms action=120ms action>screen=300ms total=848ms
```

- `eos>final` — बोलना खत्म → final नतीजा (recognizer की देरी)
- `final>parse` — parse का समय
- `parse>action` — action शुरू होने तक
- `action` — action पूरा होने तक
- `action>screen` — screen बदलने तक (न बदले तो `-`, झूठा number कभी नहीं)

देरी का फ़ैसला अंदाज़े से नहीं, इन्हीं आँकड़ों से होगा।

## 8. Offline-first

- Core offline है: on-device recognizer, rule-based parser, कोई LLM/cloud ज़रूरी नहीं।
- Online Voice optional है, default **OFF**। Net न हो तो अपने आप offline पर वापस।
- कोई permission बिना वजह नहीं बढ़ेगी; merged manifest हर build में जाँचा जाएगा।

## 9. हालत (Status)

| नियम | हालत |
|---|---|
| Branch + PR + CI workflow | चालू (2026-12-17 से) |
| Timing log | PR-1 |
| Failing tests (9 Dec log) | सबूत तैयार, fix अगले PR में |
| Fail-closed | अगला PR |
| Command frame-तालिका | अगला PR |
| App-नाम सेतु + उपनाम | अगला PR |
| Partial/duplicate रोक | अगला PR |
| Chatter-रोक | अगला PR |
