# السياسة الأمنية · Security Policy

## الإصدارات المدعومة

يُدعم **آخر إصدار فقط**، ويصل التحديث إلى المستخدمين عبر التحديث الذاتي داخل التطبيق.

## الإبلاغ عن ثغرة

**لا تفتح Issue عاماً لثغرة أمنية.** استخدم الإبلاغ الخاص من GitHub:

👉 **[Report a vulnerability](https://github.com/TweaksDev22/APKOrbit/security/advisories/new)**

اذكر في البلاغ:
- وصف الثغرة وأثرها، مثل: تسريب رموز الحساب، أو تثبيت ملف غير موقّع، أو تجاوز فحص التوقيع، أو تنفيذ كود.
- خطوات إعادة إنتاجها، والإصدار، والجهاز ونسخة Android.
- إثبات المفهوم إن وجد.

نرد خلال **7 أيام**، ونعطيك تقييماً أولياً خلال 14 يوماً، ونصدر الإصلاح في أقرب إصدار. ونذكر اسمك في ملاحظات الإصدار إن رغبت.

## نطاق الأمان

- **مهم:** رموز الجلسة المحفوظة على الجهاز، والتحقق من الملفات (SHA-256 والتوقيع)، وتطبيق الرقع، ومزوّدات المحتوى (`ApkShareProvider` و`FileProvider`)، والروابط العميقة (`market://` و`apkorbit://`)، والتحديث الذاتي.
- **خارج النطاق:** ثغرات microG أو Google Play نفسهما (أبلغ أصحابهما)، والأجهزة التي حصل فيها المهاجم على صلاحيات root.

---

**English:** Only the latest release is supported. Please **do not open public issues for vulnerabilities**. Report them privately via [GitHub Security Advisories](https://github.com/TweaksDev22/APKOrbit/security/advisories/new). We reply within 7 days.
