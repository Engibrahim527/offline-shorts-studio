package com.offlineshorts.studio.ui

import com.offlineshorts.studio.engine.VideoKind

/** All screen text in Arabic and English. The app switches language (and RTL) live from Settings. */
class Strings(val lang: String) {
    private val ar = lang == "ar"
    private fun t(a: String, e: String) = if (ar) a else e

    val appName = t("استوديو الشورتس", "Shorts Studio")
    val tagline = t("فيديوهات قصيرة جاهزة... بدون إنترنت", "Ready-made shorts... fully offline")
    val tabCreate = t("إنشاء", "Create")
    val tabLibrary = t("مكتبتي", "Library")
    val tabSettings = t("الإعدادات", "Settings")

    fun kindName(k: VideoKind) = when (k) {
        VideoKind.COMEDY -> t("سكتش كوميدي", "Comedy skit")
        VideoKind.MONEY -> t("عقلية المال", "Money mindset")
        VideoKind.PARKING -> t("دروس الركن", "Parking tutorial")
    }
    fun kindDesc(k: VideoKind) = when (k) {
        VideoKind.COMEDY -> t("شخصيات ستيك مان، حوار بأصوات كرتونية ونكتة في النهاية", "Stickman characters, cartoon voices and a punchline")
        VideoKind.MONEY -> t("قصة نفس الراتب وعادتين مختلفتين عبر السنين", "Same pay, two habits, years later")
        VideoKind.PARKING -> t("رسوم علوية لسيارة تركن خطوة بخطوة مع الخطأ الشائع", "Top-down car, step by step, with the common mistake")
    }

    val recent = t("آخر المشاريع", "Recent projects")
    val noProjects = t("لا توجد مشاريع بعد. اختر نوعًا وابدأ!", "No projects yet. Pick a type and start!")
    val topic = t("الموضوع", "Topic")
    val topicHint = t("اكتب أي موضوع... مثلًا: القهوة، الامتحانات، الراتب", "Any topic... e.g. coffee, exams, payday")
    val suggestions = t("مواضيع جاهزة", "Built-in topics")
    val surprise = t("فاجئني", "Surprise me")
    val generate = t("ولّد السكربت", "Generate script")
    val importJson = t("استيراد ملف JSON", "Import JSON file")
    val importBad = t("الملف غير صالح لأي من الأنواع الثلاثة", "This file isn't a valid script for any of the 3 types")
    val contentLang = t("لغة الفيديو", "Video language")
    val arabic = "العربية"
    val english = "English"
    val voice = t("تعليق صوتي", "Voice-over")
    val style = t("القالب", "Template")
    val auto = t("تلقائي", "Auto")

    fun optionName(k: VideoKind, o: String) = if (k == VideoKind.MONEY && o == "plain") t("درس لشخص واحد", "One-person lesson") else when (o) {
        "auto" -> auto
        "jail" -> t("سجن", "Jail"); "office" -> t("مكتب", "Office"); "home" -> t("بيت", "Home")
        "park" -> t("حديقة", "Park"); "plain" -> t("بسيط", "Plain")
        "street" -> t("الشارع (شجرة)", "Street (tree)"); "houses" -> t("بيتان (ترقيات)", "Two houses (upgrades)")
        "reverse_bay" -> t("بالرجوع داخل موقف", "Reverse into a bay"); "forward_bay" -> t("للأمام داخل موقف", "Forward into a bay")
        "parallel" -> t("موازي", "Parallel")
        else -> o
    }

    val editor = t("المحرر", "Editor")
    val preview = t("معاينة (بدون صوت)", "Preview (no sound)")
    val title = t("العنوان", "Title")
    val regenerate = t("نسخة أخرى", "Another version")
    val advanced = t("متقدم: JSON", "Advanced: JSON")
    val applyJson = t("تطبيق", "Apply")
    val badJson = t("JSON غير صالح", "Invalid JSON")
    val render = t("صناعة الفيديو", "Make the video")
    val rerender = t("إعادة الصناعة", "Render again")
    val lines = t("الحوار", "Lines")
    val addLine = t("إضافة سطر", "Add line")
    val character = t("الشخصية", "Character")
    val face = t("التعبير", "Face")
    val pose = t("الحركة", "Pose")
    val shot = t("اللقطة", "Shot")
    val scene = t("المكان", "Scene")
    val beats = t("المشاهد", "Beats")
    val label = t("العنوان الصغير", "Label")
    val quote = t("النص الظاهر", "On-screen text")
    val say = t("التعليق الصوتي", "Narration")
    val method = t("طريقة الركن", "Method")
    val mistake = t("الخطأ المعروض", "Mistake shown")
    val mistakeEarly = t("مبكر", "Early"); val mistakeLate = t("متأخر", "Late"); val mistakeNone = t("بدون", "None")
    val carColor = t("لون السيارة", "Car colour")
    val bay = t("رقم الموقف", "Bay")
    val delete = t("حذف", "Delete")
    val deleteAsk = t("حذف هذا المشروع والفيديو؟", "Delete this project and its video?")
    val cancel = t("إلغاء", "Cancel")
    val ok = t("موافق", "OK")
    val tokensHelp = t("ضع *كلمة* بين نجمتين لتظهر ملوّنة", "Wrap a *word* in stars to highlight it")

    val rendering = t("جاري صناعة الفيديو...", "Making the video...")
    val renderChannel = t("صناعة الفيديو", "Video rendering")
    val videoReady = t("الفيديو جاهز ✓", "Video ready ✓")
    val phaseQueued = t("في الانتظار", "Queued")
    val phaseVoice = t("تجهيز الأصوات", "Preparing voices")
    val phaseEncoding = t("ترميز الفيديو", "Encoding video")
    val failed = t("فشلت الصناعة", "Render failed")
    val cancelled = t("أُلغيت", "Cancelled")
    val stop = t("إيقاف", "Stop")
    val share = t("مشاركة", "Share")
    val saveGallery = t("حفظ في المعرض", "Save to gallery")
    val saved = t("تم الحفظ في المعرض (Movies/ShortsStudio)", "Saved to gallery (Movies/ShortsStudio)")
    val copyCaption = t("نسخ وصف المنشور", "Copy post caption")
    val copied = t("تم النسخ", "Copied")
    val edit = t("تعديل", "Edit")
    val notRendered = t("لم يُصنع الفيديو بعد", "Not rendered yet")
    val seconds = t("ث", "s")

    val settings = tabSettings
    val uiLanguage = t("لغة التطبيق", "App language")
    val defaultContentLang = t("لغة الفيديو الافتراضية", "Default video language")
    val handle = t("اسم الحساب (يظهر كعلامة مائية)", "Your handle (watermark)")
    val quality = t("الجودة", "Quality")
    val qHigh = t("عالية 1080p", "High 1080p"); val qMedium = t("متوسطة 720p", "Medium 720p"); val qDraft = t("مسودة سريعة 540p", "Fast draft 540p")
    val voiceDefault = t("التعليق الصوتي افتراضيًا", "Voice-over by default")
    val ttsTitle = t("صوت الهاتف (احتياطي بدون إنترنت)", "Phone voice (offline fallback)")
    val cloudTitle = t("الصوت الاحترافي (أونلاين)", "Studio voice (online)")
    val cloudTip = t(
        "أصوات بشرية بجودة استوديو. أنشئ مفتاح API من موقع الخدمة والصقه هنا؛ يُحفظ مشفّرًا على جهازك فقط. إذا انقطع الإنترنت يُستخدم صوت الهاتف تلقائيًا.",
        "Human-like studio voices. Create an API key on the service's website and paste it here; it's stored encrypted on this phone only. Without internet the phone voice is used automatically.",
    )
    fun updateTitle(v: String) = t("⬆️ تحديث جديد متاح: $v", "⬆️ Update available: $v")
    val updateText = t("اضغط لتحميل الإصدار الجديد ثم افتح الملف لتثبيته فوق الحالي.", "Tap to download the new version, then open the file to install it over this one.")
    val lookTitle = t("🎨 النمط البصري (اسحب ← لرؤية 12 نمطًا)", "🎨 Visual style (swipe to see all 12)")
    val lookDefault = t("النمط البصري للفيديوهات الجديدة", "Visual style for new videos")
    val voiceoverTitle = t("تعليق صوتي جاهز (استيراد ملف)", "Ready voice-over (import a file)")
    val voiceoverTip = t(
        "ولّد الصوت من أي موقع (مثل NaturalReaders) وحمّله MP3، ثم استورده هنا ليوضع على الفيديو بدل الصوت المولَّد. تأكد أن خطتك في الموقع تسمح بالنشر.",
        "Make the voice on any website (e.g. NaturalReaders), download it as MP3 and import it here to use instead of the generated voice. Make sure your plan allows publishing.",
    )
    fun voiceoverOn(sec: Double) = t(
        "✓ ملف صوتي مستورد (${"%.1f".format(sec)} ث) سيُستخدم بدل الصوت المولَّد، والموسيقى تنخفض تحته تلقائيًا. إن كان أطول من الفيديو تُبطَّأ الحركة لتناسبه.",
        "✓ Imported audio (${"%.1f".format(sec)} s) replaces the generated voice; music ducks under it. If it's longer than the video, the animation slows to fit.",
    )
    val voiceoverImport = t("استيراد ملف صوت", "Import audio file")
    val voiceoverReplace = t("تغيير الملف", "Replace file")
    val voiceoverRemove = t("إزالة", "Remove")
    val voiceoverBad = t("تعذّرت قراءة الملف. جرّب MP3 أو M4A أو WAV.", "Couldn't read that file. Try MP3, M4A or WAV.")
    val cloudService = t("الخدمة", "Service")
    val cloudDevice = t("صوت الهاتف فقط", "Phone voice only")
    val apiKey = t("مفتاح API", "API key")
    val saveKey = t("حفظ المفتاح", "Save key")
    val keySaved = t("المفتاح محفوظ ✓", "Key saved ✓")
    val keyMissing = t("لم يُحفظ مفتاح بعد", "No key saved yet")
    val azureRegion = t("المنطقة (مثل westeurope أو uaenorth)", "Region (e.g. westeurope, eastus)")
    val elevenModel = t("نموذج ElevenLabs", "ElevenLabs model")
    val loadVoices = t("تحميل الأصوات", "Load voices")
    val loading = t("جارٍ التحميل…", "Loading…")
    fun voicesLoaded(n: Int) = t("$n صوت متاح", "$n voices available")
    fun cloudError(e: String?) = t("تعذّر الاتصال: ${e ?: "خطأ غير معروف"}", "Couldn't connect: ${e ?: "unknown error"}")
    fun cloudFellBack(e: String) = t("تعذّر الصوت الأونلاين ($e) فاستُخدم صوت الهاتف لبعض الجمل.", "Online voice failed ($e); the phone voice was used for some lines.")
    fun cloudHelp(id: String) = when (id) {
        "elevenlabs" -> t("elevenlabs.io ← Profile ← API Keys. يعمل مع العربية والإنجليزية بنفس الصوت.", "elevenlabs.io → Profile → API Keys. Every voice speaks Arabic and English.")
        "google" -> t("console.cloud.google.com ← فعّل Text-to-Speech API ← Credentials ← API key. اختر صوت Chirp3-HD لأفضل جودة.", "console.cloud.google.com → enable Text-to-Speech API → Credentials → API key. Chirp3-HD voices sound best.")
        "azure" -> t("portal.azure.com ← أنشئ مورد Speech ← Keys and Endpoint: انسخ Key 1 والمنطقة (Location).", "portal.azure.com → create a Speech resource → Keys and Endpoint: copy Key 1 and the Location/region.")
        else -> ""
    }
    val ttsCheck = t("فحص الأصوات", "Check voices")
    fun ttsCount(lang: String, n: Int) = t("${if (lang == "ar") "العربية" else "الإنجليزية"}: $n صوت", "${if (lang == "ar") "Arabic" else "English"}: $n voice(s)")
    val ttsNone = t("لا يوجد صوت بدون إنترنت لهذه اللغة. ثبّت بيانات الصوت من إعدادات تحويل النص إلى كلام (مرة واحدة)، أو اصنع الفيديو بدون تعليق.", "No offline voice for this language. Install voice data once in text-to-speech settings, or render without voice-over.")
    val ttsInstall = t("تثبيت بيانات الصوت", "Install voice data")
    val ttsSettings = t("إعدادات تحويل النص إلى كلام", "Text-to-speech settings")
    val voiceFor = t("صوت", "Voice")
    val bestVoice = t("الأفضل تلقائيًا", "Best automatically")
    val test = t("تجربة", "Test")
    val sampleAr = "مرحبًا! هذا صوت التعليق في فيديوهاتك."
    val sampleEn = "Hi! This is the voice of your videos."
    val cartoonVoices = t("أصوات كرتونية مبالغ فيها في الكوميديا (أقل وضوحًا)", "Exaggerated cartoon voices in comedy (less clear)")
    val voiceTip = t("اختر صوتًا بجودة «عالية جدًا» إن وُجد. يمكنك تثبيت أصوات أفضل من «تثبيت بيانات الصوت» (Google ← اللغة العربية ← تنزيل).", "Pick a \"very high\" quality voice if you have one. Install better voices from \"Install voice data\".")
    fun quality(q: Int) = when {
        q >= 500 -> t("جودة عالية جدًا", "very high")
        q >= 400 -> t("جودة عالية", "high")
        q >= 300 -> t("جودة عادية", "normal")
        else -> t("جودة منخفضة", "low")
    }
    val clearVoiceCache = t("مسح ذاكرة الأصوات", "Clear voice cache")
    val licenses = t("التراخيص", "Licenses")
    val about = t("حول التطبيق", "About")
    val aboutText = t(
        "كل شيء يُصنع على جهازك: السكربت والرسوم والموسيقى والترميز. الإنترنت يُستخدم فقط للصوت الاحترافي إن فعّلته، ويُرسل نص التعليق فقط إلى الخدمة التي تختارها.\nمحتوى المال عادات وليس نصيحة مالية. دروس الركن للتوعية: التزم دائمًا بقوانين المرور المحلية.",
        "Everything is made on your phone: script, drawings, music and encoding. Internet is used only for the studio voice if you turn it on, and only the voice-over text is sent to the service you pick.\nMoney videos are habits, not financial advice. Parking lessons are for awareness: always follow your local road rules.",
    )
    val version = t("الإصدار", "Version")

    companion object {
        private val AR = Strings("ar")
        private val EN = Strings("en")
        fun of(lang: String) = if (lang == "ar") AR else EN
    }
}
