## APKOrbit 0.21.5

- 🛠️ **إصلاح تعليق تأكيد التثبيت في التحديث الدفعي:** عند تحديث عدة تطبيقات، كان الأول يثبّت والبقية تعلّق حتى تُغلق التطبيق. السبب أن الخدمة الأمامية للتنزيل كانت ترفع «أهمية العملية» دائماً، فيظن التطبيق أنه بالمقدمة ويحاول فتح حوار النظام بلا إشعار — وعلى بعض الحاويات لا يطفو الحوار الثاني فوق الواجهة. الآن يُعتمد على ظهور نافذة حقيقي، ويُرسَل إشعار تأكيد قابل للنقر دائماً، فتكمل كل التحديثات بالتتابع دون الحاجة لإغلاق التطبيق.
  *Fix install-confirmation stall on batch updates: the first app installed and the rest hung until the app was closed. The download's foreground service kept process importance high, so the app always thought it was foreground and tried to pop the system dialog with no notification — and some containers won't surface a second dialog over our window. It now relies on real window visibility and always posts a tappable confirmation notification, so every update finishes in turn without closing the app.*

**SHA-256:** `8e413db2626b4714ad8d521cae06931f048835d1a62aafce13511dc218f48ad6`
