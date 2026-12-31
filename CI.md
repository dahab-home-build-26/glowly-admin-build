# بناء APK على GitHub Actions (بدون جهاز منار)

الخطوات (مرة واحدة، ~١٠ دقايق إعداد):

1. حساب GitHub — أي إيميل، مش إيميل منار. (مجاني)
2. ريبو جديد **خاص** (private) — عشان الكود مش مفتوح للعامة.
3. ارفع الكود:
   `git remote add origin git@github.com:<user>/glowly-admin.git`
   `git push -u origin base-2.5.10`
4. في الريبو: Settings → Secrets and variables → Actions، ضيف ٤ أسرار:
   - `KEYSTORE_B64` = ناتج `base64 -w0 glowly-release.jks`
   - `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD` = نفس اللي في keystore.properties
   (الملفات نفسها مش مرفوعة، و.gitignore بيمنعها.)
5. Actions → build-admin-apk → Run workflow. البيلد بياخد ٤–٨ دقايق على رَنَّر بنواتين.
6. نزّل الـAPK من Artifacts، أو اعمله Release عشان يبقى لينك مباشر لموبايلها.

الـworkflow نفسه: `.github/workflows/android.yml` — بيطبع versionCode/versionName من داخل الـAPK قبل ما يرفعه.
