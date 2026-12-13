## APKOrbit 0.21.4

تحسينات تقنية لسرعة التحميل وثباته:

- ⚡ **فكّ اختناق الشبكة:** رفع حد الاتصالات المتزامنة لكل مضيف (من 5 إلى 16) وضبط تجمّع الاتصالات، فتشتغل كل أجزاء التحميل المتوازي فعلاً أثناء التحديث الدفعي بدل انتظار بعضها في صف.
  *Lift the network bottleneck: raise OkHttp's per-host connection cap (5 → 16) and tune the connection pool, so all parallel download segments actually run during a batch update instead of queueing.*
- 🧩 **أجزاء تحميل متكيّفة مع الحجم:** 4 أجزاء للملفات المتوسطة، 6 للملفات أكبر من 80م.ب، 8 لما فوق 200م.ب — تحميل أسرع للتطبيقات الكبيرة.
  *Segment count scales with file size (4 / 6 / 8), so large apps download faster.*
- 🔐 **حساب الـhash أثناء التحميل:** يُحسب تدريجياً مع وصول البايتات (وبالترتيب لكل جزء) بدل مسح كامل للملف بعد التحميل، فيختفي التوقّف الملحوظ قبل التثبيت للتطبيقات الكبيرة. التحقق الأمني كما هو.
  *Hash computed as bytes arrive (in order per segment) instead of a full re-read afterwards, removing the noticeable pause before installing large apps. Integrity check unchanged.*
- 🔁 **إعادة محاولة ذكية للمقاطع الفاشلة:** عند تقطّع الشبكة يُعاد الجزء المتعثّر وحده من حيث وقف (حتى 4 مرات مع backoff) بدل فشل التحميل كاملاً.
  *Smart per-segment retry: a dropped segment is retried on its own from where it stopped (up to 4 times with backoff) instead of failing the whole download.*

**SHA-256:** `474dd96306d6a5c74f9b51fef333ab6ba95fbc5b603c0a4f337ff3294d1e37fa`
