<div align="center">

<img src="docs/images/icons.png" width="420" alt="APKOrbit icons">

# APKOrbit

**متجر تطبيقات Android متصل بـ microG، بتصميم زجاجي**
*A glassy Android app store powered by microG*

[![Release](https://img.shields.io/github/v/release/TweaksDev22/APKOrbit?label=%D8%A2%D8%AE%D8%B1%20%D8%A5%D8%B5%D8%AF%D8%A7%D8%B1)](https://github.com/TweaksDev22/APKOrbit/releases/latest)
[![Build](https://github.com/TweaksDev22/APKOrbit/actions/workflows/build.yml/badge.svg)](https://github.com/TweaksDev22/APKOrbit/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)

**تطوير [TweaksDev22](https://github.com/TweaksDev22)** · © 2026 TweaksDev22

[⬇️ تنزيل آخر إصدار](https://github.com/TweaksDev22/APKOrbit/releases/latest) ·
[🐞 الإبلاغ عن مشكلة](https://github.com/TweaksDev22/APKOrbit/issues/new/choose) ·
[🔒 الإبلاغ عن ثغرة أمنية](https://github.com/TweaksDev22/APKOrbit/security/advisories/new)

</div>

---

## نظرة عامة

APKOrbit متجر تطبيقات مستقل يعرض تطبيقات Google Play ويثبّتها ويحدّثها، ويعمل مع **microG** بدلاً من خدمات Google الأصلية. صُمّم أولاً لبيئة **卓易通 (EasyAbroad)**، ويعمل على أي جهاز Android 8.0 أو أحدث مثبّت عليه microG.

| تسجيل الدخول | الإعدادات | شريط التنزيل | الويدجت |
|---|---|---|---|
| <img src="docs/images/sign-in.png" width="200"> | <img src="docs/images/settings.png" width="200"> | <img src="docs/images/progress.png" width="200"> | <img src="docs/images/widget.png" width="200"> |

## الميزات

### الحساب والدفع
- **تسجيل دخول عن طريق microG فقط:** تختار حساب Google الموجود في microG. يطلب APKOrbit رمز الدخول نيابة عن متجر Play بالطريقة الرسمية في microG (`overridePackage` / `overrideCertificate`)، ويوافق المستخدم مرة واحدة. لا توجد كلمة مرور داخل APKOrbit.
- **تعدد الحسابات:** إضافة وتبديل وخروج.
- **الدفع داخل التطبيقات:** التطبيقات المثبّتة تُسجَّل باسم متجر Play كمثبّت لها عندما يسمح النظام، فتمر مشترياتها عبر microG Companion بصفحة الدفع الرسمية من Google.
- **التطبيقات المدفوعة:** تُشترى من صفحة Google Play بنفس الحساب، ثم تُثبَّت وتُحدَّث من APKOrbit.

### الاكتشاف
- الصفحة الرئيسية، والرائج، والأفضل مجاناً، والأفضل مدفوعاً، والأعلى ربحاً، والفئات.
- **مقترحات لك:** "لأنك ثبّت ...".
- بحث مع اقتراحات وبحث صوتي.
- صفحة التطبيق: الفيديو التعريفي داخل الصفحة، ولقطات الشاشة بملء الشاشة مع التكبير والسحب، وتوزيع التقييمات والمراجعات وكتابتها، وأمان البيانات، والأذونات، والتطبيقات المشابهة، وصفحة المطوّر، والنسخ التجريبية (Beta).
- قائمة الأمنيات مع تنبيه عند انخفاض السعر، ومجموعات خاصة تُشارك برابط `apkorbit://`.

### التثبيت والتحديث
- **قائمة انتظار:** تنزيلان في وقت واحد، مع إيقاف مؤقت واستكمال وترتيب الأولوية.
- **تنزيل على 4 أجزاء** للملفات الكبيرة، مع حفظ تقدّم كل جزء.
- **التحديث الجزئي (Delta):** يطبّق رقع `ENDSLEY/BSDIFF43` على النسخة المثبّتة، ثم يتحقق بـ SHA-256 من النتيجة.
- **فحوص أمان قبل كل تحديث:** مطابقة التوقيع، وطلب موافقة إذا أضاف التحديث أذونات حساسة جديدة.
- **الرجوع للنسخة السابقة**، وتجاهل التحديثات، و"الأصغر أولاً".
- **التحديث التلقائي في الخلفية** (مع خيار الواي فاي فقط) عبر خدمة أمامية وإشعار واحد.
- نسخ احتياطي ومشاركة APK/APKS، والتثبيت من ملف، وسجل التنزيلات، والإزالة.

### المظهر والتجربة
- تصميم زجاجي، و**6 سمات** (مداري، داكن، شفق، محيط، غروب، نهاري)، وأيقونة تتلوّن مع السمة.
- **5 لغات:** العربية، English، Français، Türkçe، Español.
- إشعارات بلون السمة، وويدجت، واختصارات للأيقونة، واهتزاز خفيف ونغمة عند الانتهاء، وحجم الخط والعرض المضغوط.
- **تحديث ذاتي:** يفحص APKOrbit إصدارات هذا المستودع ويحدّث نفسه.

## التثبيت

1. ثبّت **microG** (GmsCore، وCompanion للدفع داخل التطبيقات).
2. نزّل آخر `APKOrbit-x.y.z.apk` من [الإصدارات](https://github.com/TweaksDev22/APKOrbit/releases/latest) وثبّته.
3. سجّل الدخول بحساب Google من microG، ووافق على نافذة microG.
4. (اختياري) من الإعدادات: فعّل "العمل في الخلفية بدون قيود"، وفي إعدادات microG ← Play Store services فعّل *Handle billing requests*.

## البناء من الكود

```bash
./gradlew testDebugUnitTest    # الاختبارات (Robolectric)
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

المتطلبات: JDK 21، وAndroid SDK 36، وAGP 9.3، وKotlin 2.3، وJetpack Compose.

> **الإصدارات:** المطوّر يبني APK موقّعاً ويضعه في `dist/` مع ملاحظاته، ثم يدفع وسم `vX.Y.Z`، فينشر سير العمل `release.yml` الإصدار تلقائياً، ويصل إشعار التحديث لكل المستخدمين.
>
> **التوقيع:** نسخ Release تُوقَّع بمفتاح المطوّر (`signing/apkorbit.keystore`)، وهو **غير موجود في المستودع**. بدونه تُوقَّع بمفتاح التصحيح، ولا تُثبَّت فوق النسخ الرسمية.

## البنية

```
app/src/main/kotlin/com/apkorbit/store/
├── microg/        تسجيل الدخول ورموز Play عبر microG
├── data/play/     الوصول إلى Google Play (gplayapi 4): البحث، التفاصيل، التسليم، المراجعات...
├── data/local/    التحديثات المتجاهلة، السجل، المجموعات
├── install/       قائمة الانتظار، التنزيل المجزّأ، الرقع، PackageInstaller، الرجوع، الخدمة الأمامية
├── notify/        الإشعارات والفحص الدوري (WorkManager)
├── system/        النسخ الاحتياطي، تحديث APKOrbit الذاتي، الشبكة، الاهتزاز والصوت، الأيقونة
├── widget/        ويدجت التحديثات
└── ui/            Compose: السمات، الشاشات، المكوّنات
```

## الإبلاغ عن المشاكل

- **الأخطاء والاقتراحات:** من [Issues](https://github.com/TweaksDev22/APKOrbit/issues/new/choose)، أو من داخل التطبيق: الإعدادات ← عن APKOrbit ← الإبلاغ عن مشكلة (تُملأ معلومات الجهاز تلقائياً).
- **الثغرات الأمنية:** لا تفتح Issue عاماً. راجع [SECURITY.md](SECURITY.md).

## الترخيص والشكر

مرخّص بموجب **GNU GPL v3.0**، راجع [LICENSE](LICENSE). يستخدم مكتبة [gplayapi](https://gitlab.com/AuroraOSS/gplayapi) من Aurora OSS (GPL-3.0)، ويعمل مع [microG](https://microg.org).

APKOrbit غير تابع لشركة Google ولا معتمد منها. Google Play علامة تجارية لشركة Google LLC. استخدام واجهات Play من خارج تطبيقها الرسمي قد يخالف شروط خدمة Google، فاستخدمه على مسؤوليتك.

---

<details>
<summary><b>English</b></summary>

**APKOrbit** is an independent Android store for Google Play apps that works with **microG** instead of Google Play Services. It was built first for **EasyAbroad (卓易通)**, and runs on any Android 8.0+ device with microG.

**Highlights:** microG-only sign-in (one-time approval, no password in the app); in-app purchases through microG Companion; charts, categories, recommendations, reviews, Data safety, betas, wishlist with price alerts and shareable collections; a download queue with pause and resume, parallel segmented downloads, delta updates (`ENDSLEY/BSDIFF43`), signature and new-permission checks, rollback and ignored updates; background auto-updates with a single themed notification; a glass UI with 6 themes and a theme-matched launcher icon; 5 languages; widget and shortcuts; self-update from this repository's releases.

**Install:** install microG (GmsCore and Companion), get the latest APK from [Releases](https://github.com/TweaksDev22/APKOrbit/releases/latest), then sign in with your microG Google account.

**Build:** `./gradlew assembleRelease` (JDK 21, Android SDK 36). Official builds are signed with the developer's key, which is not in the repository.

**Report:** bugs and ideas go to [Issues](https://github.com/TweaksDev22/APKOrbit/issues/new/choose); vulnerabilities go through [SECURITY.md](SECURITY.md).

**License:** GPL-3.0. Uses Aurora OSS's gplayapi. Not affiliated with Google.

</details>
