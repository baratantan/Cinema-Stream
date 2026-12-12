# Cinema Stream

تطبيق أندرويد حديث لعرض وبث الأفلام والمسلسلات والأنمي مبني باستخدام **Kotlin** و **Jetpack Compose** و **Material Design 3** مع قاعدة بيانات محلية **Room**.

## المزايا الرئيسية
- **الرئيسية والاستكشاف:** عروض مميزة، قائمة الأكثر مشاهدة (Top 10)، البحث الفوري، الفلترة حسب التصنيف والسنة والنوع وأدنى تقييم، وزر اقتراح عمل عشوائي.
- **استكمل المشاهدة والمكتبة:** حفظ محلي عبر Room مع إمكانية حذف أي عمل منفرد من "استكمل المشاهدة" أو مسح القائمة بالكامل دون المساس بالمفضلة.
- **صفحة التفاصيل:** طاقم التمثيل، الإعلان التشويقي الرسمي (Trailer)، المواسم والحلقات، والأعمال المشابهة.
- **مشغل الفيديو المتقدم:** دعم صورة داخل صورة (PiP)، قفل اللمس، التحكم بالسطوع والصوت وكتم الصوت، مؤقت النوم التلقائي، فلتر راحة العين الليلي، تدوير الشاشة، تبديل السيرفرات، ومؤشر التقدم مع إعادة المحاولة عند تعذر التحميل.

## إعداد المشروع والرفع على GitHub

### 1. المفاتيح والبيئة (`.env`)
- انسخ ملف `.env.example` إلى `.env` وأضف مفتاح `TMDB_API_KEY` الخاص بك (أو اضبطه من وضع المطور داخل صفحة الإعدادات).
- ملف `.env` مُضاف في `.gitignore` ولن يُرفع إلى GitHub.

### 2. Google Services (`google-services.json`)
- المشروع مضبوط بـ `MissingGoogleServicesStrategy.WARN` و `googleServices.missing.passthrough=true` ليبني بسلاسة حتى بدون `google-services.json` عند الاعتماد على التخزين المحلي.
- عند الحاجة لتفعيل خدمات Google/Firebase: انسخ `app/google-services.json.example` إلى `app/google-services.json` وضع بيانات مشروعك (أو أضف محتواه في سر `GOOGLE_SERVICES_JSON` على GitHub Actions).
- ملف `app/google-services.json` مُضاف في `.gitignore` لحماية مفاتيحك.

### 3. البناء عبر Gradle أو GitHub Actions
```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```
تم تضمين ملف `.github/workflows/build.yml` لبناء ملف `APK` وتشغيل الاختبارات تلقائياً عند كل رفع على GitHub، ويمكنك تحميل ملف الـ APK الناتج من تبويب **Actions** ثم **Artifacts**.
