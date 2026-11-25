# Nearbest (نيربست)

منصة تقييم ومقارنة العلامات التجارية والمحلات القريبة بناءً على تقييمات مشترين حقيقيين موثّقة.

## البنية المعمارية للمشروع (Architecture)

تم تقسيم الكود بشكل منظم يسهل عليك تطويره وصيانته بنفسك أو مع أي مطور لاحقاً:

- **`app/src/main/java/com/example/config/NearbestConfig.kt`**
  ملف إعدادات واحد يحتوي على: اسم الموقع، معادلة بايزي (`DEFAULT_BAYESIAN_M`, `DEFAULT_BAYESIAN_C`)، مستويات البحث الجغرافي حسب الدولة (`EG`, `US`, `DEFAULT`)، الفئات الافتراضية، وجدول تسعير القوة الشرائية (PPP) وأحجام الأعمال.
- **`app/src/main/assets/translations/*.json`**
  23 ملف ترجمة منفصل (`ar.json`, `en.json`, `fr.json`, `fr-CA.json`, `es.json`, `de.json`, `it.json`, `pt.json`, `pt-BR.json`, `zh.json`, `ja.json`, `ko.json`, `ru.json`, `hi.json`, `tr.json`, `id.json`, `nl.json`, `pl.json`, `fa.json`, `ur.json`, `bn.json`, `vi.json`, `th.json`) مع دعم كامل للـ RTL في العربية والفارسية والأردية. يمكنك تعديل أي نص أو إضافة لغة جديدة في `languages.json` دون لمس كود Kotlin.
- **`app/src/main/java/com/example/data/`**
  - `model/NearbestModels.kt`: نماذج البيانات وحساب متوسط بايزي وتنقية المدخلات.
  - `repository/NearbestRepository.kt`: طبقة Firestore بالمعاملات الذرية (إثبات الفاتورة لمرة واحدة، منع تعديل المالك للتقييمات، البلاغات، الاشتراكات، وإعدادات الإدارة).
  - `location/LocationService.kt`: تحديد الموقع عبر GPS عند الطلب فقط + التحويل لعنوان عبر OpenStreetMap Nominatim + قوائم اختيار يدوية عند الرفض.
  - `payment/PaymentGateway.kt`: واجهة دفع قابلة للاستبدال (`MerchantOfRecord` و `Paymob` لمصر: فودافون كاش وفوري) مع فحص تطابق دولة الفوترة ورقم الهاتف.
  - `ai/NearbestAiRepository.kt`: مساعد Nearbest الذكي عبر Firebase AI Logic (`gemini-3.8-flash`) مع المحادثة الصوتية.
- **`firestore.rules` & `firebase-blueprint.json` & `firestore.test.js`**
  قواعد أمان Zero-Trust تمنع تزوير الفواتير أو حذف المالك للتقييمات أو تسريب بيانات المستخدمين الخاصة، مع اختبارات آلية على المحاكي المحلي.

## كيفية إضافة ميزة جديدة

1. أضف الحقول في `NearbestModels.kt` وحدّث `firebase-blueprint.json` و`firestore.rules`.
2. أضف اختبارات القواعد في `firestore.test.js` وشغّل:
   `FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js`
3. أضف دوال الـ Repository و`NearbestViewModel.kt` ثم شاشة Compose جديدة في `ui/screens/`.

## ما يجب ضبطه للإطلاق الإنتاجي

1. **قاعدة البيانات والمصادقة**: مربوطة بمشروع Firebase (`google-services.json` و`firebase_applet_config.xml`). فعّل أي مزوّد تسجيل دخول إضافي (مثل الهاتف/البريد) من Firebase Console إذا رغبت.
2. **بوابات الدفع**: اربط مفاتيح API الخاصة بمزود Merchant of Record (مثل Paddle/LemonSqueezy) وPaymob (لفودافون كاش وفوري في مصر) عبر خادم خلفي آمن (Cloud Functions / Webhook) لتأكيد المدفوعات الفعلية.
3. **النطاق وHTTPS**: عند نشر نسخة الويب المرافقة أو Cloud Functions، تأكد من تفعيل HTTPS لأن المتصفحات تحجب Geolocation API على HTTP.
4. **إصدار الإنتاج (App Check)**: أضف `recaptcha_site_key` من Google Cloud reCAPTCHA Enterprise في `strings.xml` عند البناء بوضع Release.
5. **النسخ الاحتياطي والهجرات**: فعّل Google Cloud Firestore Scheduled Backups من Firebase Console لحماية البيانات تلقائياً عند التحديثات.
