# Glowly admin app — state at pause (30 Dec 2026)

## Shipped / handed to main
- 2.5.40 (vc58) md5 5fda037817ff66e4cc77d733356fc074 — profit realized-first, dead «قريبًا» controls removed, photo wired, bidi number fix.
- 2.5.41 (vc59) md5 d6998022bafcd586f3802a6e2a3ae0c8 — new customer (glowly_customers), product duplicate + hide-with-confirmation, product types editor (materials).

## In source, NOT in any APK
- Profit screen restructured to the three signed numbers Manar asked for (مكسب المنتج / مكسب أو خسارة الشحن / المكسب النهائي), plus «الفلوس» block (اتقبض، لسه عند الاستلام، محقق، متوقع).
- profitOf() realized rule now counts orders where the courier was paid even if the customer has not paid (this is what makes the nine real orders total −145).
- build.gradle.kts is at versionCode 61 / 2.5.43, not yet packaged.
- Screenshot of the nine real orders: /downloads/41-profit-real.png (ShotTest.profitRealNine).

## Open / paused
- Deposit rule change: reverted on main's instruction; draft patch at /downloads/deposit-rule-draft-2.5.42.patch.
- WorkManager polling (15 min) + local notification with profit — agreed plan, not started.
- FCM would need a Firebase project on Manar's Google account (her decision).

## Build wall (the real blocker)
Single command window ~118s. A cold compileReleaseKotlin is ~100-110s, so packageRelease rarely fits; the process is killed between commands so Kotlin incremental state is lost and each attempt restarts. nohup/setsid background builds are terminated by the runtime. Workable path: a build window of 4-5 minutes, or a machine that does not kill the build. Never ship an APK without aapt2 badging showing the new versionCode.

## Never ship
/downloads/glowly-admin-STALE-stamped-2.5.41-vc59-do-not-ship.apk (filename says 2.5.43, inside is 2.5.41/vc59).

## Verification checklist for every APK (permanent)
1. `unzip -v <apk> | grep resources.arsc` → must be **Stored**, never Defl. A deflated arsc installs nowhere: Android shows «حدثت مشكلة أثناء تحميل الحزمة» while aapt2/apksigner still pass. This was the 2.5.43 break.
2. `aapt2 dump badging` → versionCode/versionName as intended.
3. `apksigner verify --min-sdk-version 24 --max-sdk-version 34 --print-certs` → correct signer.
4. `zipalign -c 4` → exit 0.
5. `aapt2 dump xmltree --file AndroidManifest.xml` → reads clean, versionCode is an int.
6. Grep the dex for a string that only exists in the new code.

## Manual packaging recipe that works on this box (1 vCPU, ~118 s per command)
1. `gradle --offline --configuration-cache --max-workers=1 compileReleaseKotlin` (may need several attempts; a successful run leaves classes in `app/build/tmp/kotlin-classes/release`).
2. d8 in batches of 200 class files, positional args (NOT --file-list): `d8 --min-api 26 --lib $ANDROID_HOME/platforms/android-34/android.jar --output out $(cat batch.txt)` → rename each output to classesN.dex. 8 batches ≈ 45 s.
3. Reuse `app/build/intermediates/external_libs_dex/release/mergeExtDexRelease/classes*.dex` for the libraries.
4. Base = the last good APK unpacked (resources + assets + manifest); replace classes*.dex, drop META-INF signatures.
5. Patch the binary manifest's versionCode int and versionName string (same-length swap) — verified safe; the break was the arsc, not the manifest.
6. Zip with `resources.arsc` STORED, everything else deflated; then `zipalign -f -p 4`, then `apksigner sign`.

## 2026-12-31 — سبب «التطبيق غير مثبت» (مهم)
كل نسخ الـAPK اليدوية كانت بتسمّي ملفات الدكس classes1.dex وclasses2.dex… من غير classes.dex.
أندرويد بيرفض الحزمة لو مفيش classes.dex (الملف الأساسي) — الرسالة على الموبايل بتبقى «التطبيق غير مثبت»،
بينما aapt2/apksigner/zipalign كلهم بيعدّوا. القاعدة: أول ملف = classes.dex، وبعدين classes2.dex، classes3.dex…

النسخ المصلّحة:
- /downloads/glowly-admin-dexonly41-fixed.apk  vc59/2.5.41  md5 b0e76bdbd288885b9ccc046dc04ec232
- /downloads/glowly-admin-2.5.44-fixed.apk     vc62/2.5.44  md5 6a7c23cbc592caa554d1326b8f76cf19

كذلك: keystore هو /workspace/glowly-app/glowly-release.jks (مش keystore.jks)، والباسوردات في keystore.properties،
وبنية build-tools في /workspace/android/sdk/build-tools/34.0.0.

## 2026-12-31 (later) — R$ classes fix + Gradle status
سبب الكراش: كلاسات R$ مكانتش في الـdex (الكود بيوصلها بـsget من R$font وغيره → NoClassDefFound في ThemeKt.<clinit>).
الحل اللي اشتغل: d8 على الـR.jar اللي Gradle ولّده:
  /workspace/glowly-app/app/build/intermediates/compile_and_runtime_not_namespaced_r_class_jar/release/processReleaseResources/R.jar
  → /tmp/rdex/classes.dex (206 كلاس) → classes12.dex جوه حزمة 2.5.44 المصلّحة.
النتيجة: /downloads/glowly-admin-2.5.44-r12.apk md5 44a26d7919fec50972132e4b9a981f94.
فحص المراجع: 1405 مرجع، صفر ناقص؛ 206/206 كلاس R؛ صفر تكرار؛ arsc Stored؛ v2+v3.

حالة Gradle على البيئة: بيشتغل بعد ضبط JAVA_HOME=/workspace/android/jdk-17.0.21.1+2
وgradle من /workspace/gradle-8.7/bin/gradle (مفيش gradlew في المستودع).
الtasks بتخلص لحد dexBuilderRelease اللي محتاج أكتر من 110 ثانية (حد الأمر 120)، وبعد أي قتل
الـdaemon بيمسك قفل فالأمر اللي بعده يضيع مستني. CI جاهز في .github/workflows/android.yml بس
محتاج remote + توكن GitHub.
