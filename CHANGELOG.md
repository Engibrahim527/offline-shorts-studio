# سجل التحديثات · Changelog

## 1.4.1
- إصلاح: الكتابة والخطوط كانت تظهر مقصوصة أفقيًا في أنماط السبّورة والورق والرصاص والدفتر.
- Fix: text and lines looked sliced horizontally in the whiteboard, chalkboard, pencil and notebook styles.

## 1.4.0
- إشعار «تحديث جديد متاح» في الشاشة الرئيسية مع زر تحميل مباشر.
- "Update available" card on the home screen with a direct download.
- مفتاح توقيع ثابت: كل إصدار جديد يُثبَّت فوق القديم بدون حذف التطبيق.
- Fixed signing key: each new build installs over the previous one.

## 1.3.1
- اختيار النمط البصري صار في شاشة «فيديو جديد» مباشرة، وأُعيدت تسمية «النمط» القديم إلى «القالب» لتجنّب الخلط.
- The visual style picker is now on the "New video" screen too; the old "Style" option is renamed "Template".

## 1.3.0
- 11 نمطًا بصريًا جديدًا تعمل مع الأنواع الثلاثة: سبّورة بيضاء، سبّورة طباشير، رسم بالرصاص، دفتر مدرسي، قصص مصورة، نيون ليلي، تلفاز قديم، بكسل أركيد، أبيض وأسود سينمائي، عنبري دافئ، مخطط هندسي.
- 11 new visual styles for all three video types: whiteboard, chalkboard, pencil sketch, notebook, pop comic, neon night, retro TV, pixel arcade, film noir, amber glow, blueprint.
- كل نمط يتكيّف تلقائيًا مع المشاهد الفاتحة والداكنة، مع حركة خطوط «مرسومة باليد» في أنماط الورق والسبّورة.
- Styles adapt to light or dark scenes automatically; paper and board styles add a hand-drawn line boil.
- اختر النمط من محرر الفيديو (مع معاينة فورية)، أو اجعله افتراضيًا من الإعدادات.
- Pick the style in the editor (live preview) or set a default in Settings.

## 1.2.0
- زر «استيراد ملف صوت» في محرر كل فيديو: ضع تعليقًا جاهزًا (MP3/M4A/WAV من أي موقع مثل NaturalReaders) بدل الصوت المولَّد؛ الموسيقى تنخفض تحته تلقائيًا، والحركة تُبطَّأ لتناسب صوتًا أطول.
- "Import audio file" in the editor: use a ready voice-over (MP3/M4A/WAV from any website) instead of the generated voice; music ducks under it and the animation slows to fit a longer voice.
- صوت احترافي أونلاين: ElevenLabs أو Google Cloud (أصوات Chirp3-HD) أو Microsoft Azure، بصوت مختلف لكل شخصية في الكوميديا.
- Studio voices online: ElevenLabs, Google Cloud (Chirp3-HD) or Microsoft Azure, with a different voice per comedy character.
- مفتاح API يُحفظ مشفّرًا بمفتاح Android Keystore ولا يدخل النسخ الاحتياطي.
- API keys are encrypted with an Android Keystore key and excluded from backups.
- إن انقطع الإنترنت أو فشلت الخدمة يُستخدم صوت الهاتف تلقائيًا مع تنبيه.
- If the service fails or there's no internet, the phone voice is used automatically, with a notice.

## 1.1.0
- تحسين كبير لجودة التعليق الصوتي: اختيار أفضل صوت مثبّت تلقائيًا، وتحويل صوتي عالي الدقة بدل الطريقة البسيطة التي كانت تسبب خشونة.
- Much clearer voice-over: best installed voice picked automatically, high-quality resampling instead of linear.
- أصوات طبيعية افتراضيًا (بدون تغيير الطبقة المبالغ فيه)، مع خيار لتفعيل الأصوات الكرتونية.
- Natural voices by default; cartoon pitch is now an option.
- اختيار الصوت لكل لغة من الإعدادات مع زر تجربة.
- Choose the voice per language in Settings, with a test button.

## 1.0.0
- الإصدار الأول: ثلاثة أنواع فيديو (سكتش كوميدي، عقلية المال، دروس الركن) تعمل بدون إنترنت.
- First release: three offline video types (comedy skit, money mindset, parking tutorial).
- مولد سكربت لأي موضوع بالعربي أو الإنجليزي + مواضيع جاهزة.
- Script writer for any Arabic/English topic + built-in topic banks.
- محرر بمعاينة حيّة، صناعة في الخلفية، مشاركة وحفظ في المعرض.
- Editor with live preview, background rendering, share and save to gallery.
