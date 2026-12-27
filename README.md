<div align="center">

<img src="https://raw.githubusercontent.com/me-radio/ME-Radio/main/readme/icon.png" alt="ME Radio" width="120">

# ME Radio

**راديو إنترنت مجاني لمحطات الإذاعة المصرية على Android**

استمع إلى مجموعة من محطات الراديو المصرية من تطبيق واحد، واحفظ محطاتك المفضلة، وتابع الأخبار والنشرات الصوتية.

[تحميل التطبيق](https://me-radio.github.io/ME-Radio/) · [أحدث إصدار APK](https://github.com/me-radio/ME-Radio/releases/latest) · [كل الإصدارات](https://github.com/me-radio/ME-Radio/releases)

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84)
![License](https://img.shields.io/badge/License-GPL--3.0-blue)
![Latest Release](https://img.shields.io/github/v/release/me-radio/ME-Radio?logo=github)

</div>

## ME Radio – Egyptian Radio App for Android

ME Radio is a free Android internet radio app for listening to Egyptian radio stations in one place. It includes station favorites, background playback, notification controls, Arabic news, and optional Arabic text-to-speech support.

**Search topics:** ME Radio Egypt, Egyptian radio stations, Egyptian FM radio online, Arabic radio player, Egypt radio app, Android internet radio.

## المميزات

- **محطات مصرية:** الاستماع إلى مجموعة من محطات الإذاعة المصرية عبر الإنترنت.
- **المفضلة:** حفظ المحطات التي تفضلها والرجوع إليها بسهولة.
- **تشغيل في الخلفية:** مواصلة الاستماع أثناء استخدام تطبيقات أخرى.
- **التحكم من الإشعارات:** إظهار عناصر التحكم في تشغيل الراديو، مع تحديث اسم المحطة وترددها.
- **الأخبار والنشرات الصوتية:** متابعة المحتوى الإخباري والاستماع إلى النشرات من داخل التطبيق.
- **النطق العربي الاختياري:** حزمة مستقلة قابلة للتنزيل لتحسين نطق الأخبار باللغة العربية.

> **الاتصال بالإنترنت:** بث محطات الراديو والمحتوى الإخباري يحتاج إلى اتصال بالإنترنت. حزمة محرك النطق العربي اختيارية، ويمكن استخدامها محليًا بعد تنزيلها وتثبيتها.

## التحميل والتثبيت

1. افتح [صفحة ME Radio](https://me-radio.github.io/ME-Radio/).
2. اضغط على **تحميل التطبيق** لتنزيل أحدث ملف APK.
3. افتح الملف بعد اكتمال التنزيل، واسمح بالتثبيت من هذا المصدر إذا طلب Android ذلك.
4. افتح التطبيق وابدأ الاستماع.

يمكنك أيضًا تنزيل أحدث إصدار مباشرة من [GitHub Releases](https://github.com/me-radio/ME-Radio/releases/latest).

## محرك النطق العربي الاختياري

يوفر المشروع حزمة مستقلة لمحرك النطق العربي. هذه الحزمة ليست مطلوبة لتشغيل الراديو، ويمكن تنزيلها من [إصدارات محرك النطق](https://github.com/me-radio/ME-Radio/releases?q=speech-engine).

## للمطورين

المشروع مبني باستخدام Kotlin وCompose Multiplatform، مع تنفيذ Android الحالي. يتم تشغيل اختبارات سلامة بيانات المحطات تلقائيًا، ثم بناء ملف APK ونشره عند تحديث الفرع الرئيسي `main`.

- ملف بناء ونشر Android: [android-build.yml](.github/workflows/android-build.yml)
- ملف اختبارات بيانات المحطات: [test_station_catalog.py](scripts/test_station_catalog.py)
- حزمة محرك النطق: [package-speech-engine.yml](.github/workflows/package-speech-engine.yml)

## الترخيص ونسب العمل

هذا المشروع مبني على مشروع **RadioWave** مفتوح المصدر من [OneDroid](https://github.com/OneDroid/RadioWave)، وتم تطويره وتخصيصه ليصبح ME Radio. يحتفظ المشروع بترخيص GNU GPL v3؛ راجع ملف [LICENSE](LICENSE) للتفاصيل.

نحتفظ بالإشارة إلى المشروع الأصلي ومساهميه احترامًا للترخيص والعمل المفتوح المصدر.

---

© ME Radio
