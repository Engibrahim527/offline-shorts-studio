<div dir="rtl">

# 🎬 استوديو الشورتس — Offline Shorts Studio

![لقطات من الفيديوهات](docs/preview.png)

تطبيق أندرويد (Kotlin + Jetpack Compose) يصنع فيديوهات شورتس عمودية **جاهزة للنشر وبدون إنترنت إطلاقًا**، من ثلاثة أنواع مبنية على ثلاث مهارات (Skills):

| النوع | ماذا يصنع |
|---|---|
| 😂 **سكتش كوميدي** | شخصيات ستيك مان في سجن/مكتب/بيت/حديقة، حوار بأصوات كرتونية مختلفة، لقطات قريبة، مؤثرات صوتية ونكتة في النهاية |
| 💰 **عقلية المال** | قصة «نفس الراتب وعادتان مختلفتان» عبر السنين (الشارع/بيتان/درس لشخص واحد)، عملات متحركة، شجرة تكبر، عاصفة وديون، موسيقى هادئة |
| 🚗 **دروس الركن** | رسم علوي لسيارة تركن بالرجوع/للأمام/موازي، الخطأ الشائع ثم الإرجاع ثم الطريقة الصحيحة خطوة بخطوة مع المقود وناقل الحركة |

## ✨ المزايا
- **يُصنع على الهاتف**: السكربت والرسم والموسيقى والترميز كلها على الهاتف بدون إنترنت.
- **11 نمطًا بصريًا**: سبّورة بيضاء، طباشير، رصاص، دفتر، قصص مصورة، نيون، تلفاز قديم، بكسل، نوار، عنبري، مخطط هندسي.

  ![الأنماط](docs/styles-comedy.png)
- **صوت احترافي (أونلاين)**: ElevenLabs أو Google Cloud أو Azure بمفتاحك الخاص (يُحفظ مشفّرًا على الجهاز)، وصوت الهاتف احتياطي تلقائي.
- **أي موضوع تكتبه** (عربي أو إنجليزي): مولّد سكربت محلي يختار القالب والمكان والشخصيات والمؤثرات حسب كلمات الموضوع، و«نسخة أخرى» تعطيك سكربتًا مختلفًا لنفس الموضوع.
- **مواضيع جاهزة**: 16 فكرة كوميدية، 24 فكرة مالية من بنك الأفكار، 8 دروس ركن، بالإضافة إلى الأمثلة الأصلية للمهارات.
- **عربي كامل**: واجهة عربية RTL، نصوص الفيديو بخط Cairo مع اتجاه صحيح، وتعليق صوتي عربي من محرك الهاتف (TTS) بدون إنترنت.
- **محرر**: معاينة حيّة بالتشغيل والسحب، تعديل الحوار والتعابير والحركات واللقطات، المشاهد المالية، طريقة الركن والخطأ ولون السيارة، ومحرر JSON متقدم.
- **استيراد ملفات JSON** بنفس صيغة المهارات (skit / story / lesson).
- **صناعة في الخلفية**: خدمة أمامية مع إشعار تقدم، H.264 + AAC بجودة 1080p أو 720p أو مسودة سريعة.
- **مكتبة**: تشغيل، مشاركة، حفظ في المعرض (Movies/ShortsStudio)، نسخ وصف منشور جاهز مع الهاشتاغات وسطر الأمان/عدم تقديم نصيحة مالية.
- **علامة مائية** باسم حسابك وبطاقة نهاية «تابعني للجزء الثاني».

## 📲 التثبيت
1. حمّل ملف APK من صفحة **Releases** أو من **Actions → آخر بناء → apks**.
2. للصوت الاحترافي: الإعدادات → «الصوت الاحترافي» → اختر الخدمة والصق مفتاح API ثم «تجربة». للتعليق الصوتي بدون إنترنت: من الإعدادات → «تثبيت بيانات الصوت» ثبّت صوت العربية/الإنجليزية مرة واحدة (Google Speech Services). بدون صوت مثبت يُصنع الفيديو بالموسيقى والمؤثرات والنصوص فقط.

## 🛠️ البناء من المصدر
```bash
# يحتاج JDK 17 و Android SDK (platform 35)
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease        # موقّع بمفتاح debug إن لم تضبط متغيرات التوقيع
./gradlew testDebugUnitTest -DstillsDir=/tmp/stills   # يرسم لقطات لكل الأنواع على JVM
```
توقيع الإصدار يُقرأ من متغيرات البيئة فقط (لا أسرار داخل المستودع):
`SIGNING_KEYSTORE`، `SIGNING_STORE_PASSWORD`، `SIGNING_KEY_ALIAS`، `SIGNING_KEY_PASSWORD`.
وفي GitHub Actions أضف السر `SIGNING_KEYSTORE_BASE64` مع البقية.

## 🧩 التطوير والإضافة
- **مولد جديد/قالب جديد**: `gen/` — كل مولد يُخرج JSON بصيغة المهارة؛ أضف قوالب (premises) في `ComedyGenerator` أو عادات في `MoneyGenerator`.
- **نوع فيديو رابع**: نفّذ `VideoEngine` (المدة، `draw(canvas, t)`، `audio()`) وأضفه إلى `VideoKind` و`Engines.prepare` و`Catalog`.
- **صوت آخر**: نفّذ `VoiceProvider` (مثلًا نموذج TTS محلي) بدل `AndroidSpeech`.
- الرسم بوحدات مسرح 1080×1920 ثم يُحجّم لأي دقة.

</div>

---

# Offline Shorts Studio (English)

A native Android app (Kotlin, Jetpack Compose) that makes ready-to-post vertical shorts **fully offline**, in three formats ported from three video skills: **stickman comedy skits**, **money-mindset stickman stories**, and **top-down parking tutorials**.

- Script, drawing, music/SFX (synthesized from math) and H.264/AAC encoding (MediaCodec + MediaMuxer) all run on the phone.
- **11 visual styles** on top of every video type (whiteboard, chalkboard, pencil, notebook, comic, neon, retro TV, pixel, noir, amber, blueprint), inspired by Stickman Studio and Stickman Video Director (MIT).
- **Studio voices (online, optional):** ElevenLabs, Google Cloud TTS or Azure Speech with your own API key (encrypted with Android Keystore); the phone's offline TTS is the automatic fallback. Only the voice-over text is sent to the chosen service.
- **Any topic** in Arabic or English → an offline rule-based script writer picks premise, scene, cast, props, shots and SFX; "Another version" re-rolls it. Plus built-in topic banks and the original skill examples.
- **Editor** with a live silent preview (play + scrub), structured editing per type, raw JSON, and import of skill-format JSON files.
- **Background rendering** in a foreground service with progress notification; 1080p / 720p / fast draft.
- **Library**: play, share, save to gallery, copy a ready post caption (with the skills' safety / "not financial advice" lines).

## Architecture
```
app/src/main/java/com/offlineshorts/studio/
  core/    Gfx (stage, colours, fonts incl. Arabic Cairo, text with stroke, Pillow-like shapes), Blur
  audio/   Sfx (synthesized sound effects + music + mixer), Speech (offline TTS → PCM, cache), Cloud (ElevenLabs / Google / Azure clients + fallback)
  engine/  comedy/ (SkitDraw, SkitEngine), money/ (MoneyDraw, MoneyEngine), parking/ (Park, ParkingEngine)
  video/   Mp4Encoder (VideoEngine interface, FrameRenderer, H.264 + AAC muxing)
  gen/     Topic helpers, Comedy/Money/Parking generators, Catalog (built-in ideas, post captions)
  data/    Project + ProjectStore (JSON files), SettingsStore
  render/  RenderQueue (StateFlow) + RenderService (foreground)
  ui/      Compose screens (Home, New, Editor + Preview, Video, Library, Settings), AR/EN strings, theme
```

## Build
`./gradlew assembleDebug` (JDK 17, Android SDK 35). Unit tests render real frames of every video type on the JVM through Paparazzi/layoutlib: `./gradlew testDebugUnitTest -DstillsDir=/tmp/stills`.

## Content rules kept from the skills
No real people, brands or copyrighted characters/music; money videos are habits, not financial advice, with no promised returns; parking captions carry "Always follow your local road rules and check mirrors."

## License
MIT (see `LICENSE`). Bundled fonts keep their own licenses (`licenses/`).
