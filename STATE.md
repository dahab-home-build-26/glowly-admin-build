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
