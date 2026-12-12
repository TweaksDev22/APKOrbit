## APKOrbit 0.21.3

- 🛠️ **إصلاح تعليق التثبيت عند تحديث عدة تطبيقات:** عند تحديث أكثر من تطبيق دفعة واحدة، كان الأول يثبّت ثم يتوقّف الباقي عند التثبيت. صار التثبيت يتم واحداً تلو الآخر (حوار تأكيد واحد في كل لحظة)، مع بقاء التنزيل متوازياً، فتُثبَّت كل التطبيقات بالتتابع دون توقّف.
  *Fix install stall on batch updates: when updating several apps at once, the first installed and the rest stalled. Installs are now serialised one at a time (a single system confirmation at a time) while downloads still overlap, so every app installs in turn.*

**SHA-256:** `ce3c8ed3d20c4bdafb551928c7227a988906aa1a9e5991026d1e14d5b7ca9e27`
