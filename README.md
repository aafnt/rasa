# رَسا | Rasa

اپلیکیشن اندرویدی شخصی برای ردیابی عادت‌ها، شاخص‌ها و وقایع روزانه، با الهام از «اثر مرکب» دارن هاردی.
کاملاً آفلاین، بدون حساب کاربری، با رابط فارسی و راست‌به‌چپ.

> اصل مهم: هیچ عادت، شاخص، دسته‌بندی یا علتی به‌صورت پیش‌فرض وجود ندارد؛ همه‌چیز را کاربر می‌سازد.

## قابلیت‌ها

- **دوره‌های پیگیری** (۷/۱۴/۲۱/۳۰/۶۰/۹۰ روزه یا دلخواه)، توقف، پایان، آرشیو، کپی تنظیمات دوره قبل
- **عادت‌های سفارشی**: بله/خیر، مدت‌زمان، تعداد، عدد، متن، مقیاس امتیازی، ثبت چندباره در روز
- **شاخص‌های سفارشی**: عددی، تعداد، مدت، درصد، امتیاز، فهرست، متن، مقدار با واحد
- **جدول هفتگی** (شنبه تا جمعه) با دسته‌بندی رنگی، ثبت سریع با لمس، جمع‌بندی هفتگی
- **دفتر وقایع** با ساعت، احساس، شدت، چند علت دلخواه، ارتباط با عادت/شاخص و برچسب
- **تحلیل و گزارش**: پایبندی، روند، علت‌ها، همبستگی (با هشدار «همبستگی ≠ علیت» و داده کم)، مقایسه دوره‌ها
- **خروجی متنی برای ChatGPT**: گزارش کل دوره، گزارش یک رفتار، چند رفتار؛ پیش‌نمایش، کپی، ذخیره TXT
- **پشتیبان‌گیری** دستی و خودکار (WorkManager)، اختیاری با رمزگذاری AES، اعتبارسنجی و تأیید قبل از بازیابی
- تم روشن/تاریک/سیستم، کاهش انیمیشن، تقویم شمسی

## ساخت پروژه

پیش‌نیاز: JDK 17 و Android SDK (API 35). یا Android Studio نسخه Ladybug به بعد.

```bash
git clone <آدرس-مخزن-شما>
cd rasa
bash scripts/fetch-font.sh      # دانلود فونت Vazirmatn (یک‌بار)
./gradlew testDebugUnitTest     # تست‌ها
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
```

> فونت در مخزن نیست (در `.gitignore`). اگر دانلود نشود، برنامه با فونت سیستم کار می‌کند.

## ساخت APK با GitHub Actions (مرحله‌به‌مرحله)

1. در GitHub یک مخزن خالی بسازید (مثلاً `rasa`).
2. در پوشه پروژه:
   ```bash
   git init && git add . && git commit -m "Initial commit"
   git branch -M main
   git remote add origin https://github.com/<نام-کاربری>/rasa.git
   git push -u origin main
   ```
3. با هر Push به `main` یا Pull Request، workflow به‌طور خودکار اجرا می‌شود. اجرای دستی: تب **Actions** ← **Android Build** ← **Run workflow**.
4. پس از موفقیت، همان اجرا را باز کنید و در بخش **Artifacts** فایل **Rasa-debug** (حاوی `Rasa-debug.apk`) را دانلود کنید.
5. فایل را روی گوشی نصب کنید (نصب از منبع ناشناس باید مجاز باشد).

## نسخه Release امضاشده (در آینده)

کلید امضا **هرگز** وارد مخزن نمی‌شود.

1. یک keystore بسازید: `keytool -genkeypair -v -keystore rasa.jks -alias rasa -keyalg RSA -keysize 2048 -validity 10000`
2. آن را base64 کنید: `base64 -w0 rasa.jks`
3. در GitHub: Settings ← Secrets and variables ← Actions، این Secretها را بسازید:
   `RASA_KEYSTORE_BASE64`، `RASA_KEYSTORE_PASSWORD`، `RASA_KEY_ALIAS`، `RASA_KEY_PASSWORD`
4. Actions ← Android Build ← Run workflow و گزینه **build_release** را روشن کنید. خروجی: Artifact با نام **Rasa-release**.

## ساختار

```
app/src/main/java/com/rasa/app/
  core/{common,database,design}   ابزارها، Room، تم و کامپوننت‌ها
  data/                           Repositoryها، DataStore، پشتیبان‌گیری
  domain/                         مدل‌ها، محاسبه آمار، سازنده گزارش
  feature/{dashboard,tracker,habits,metrics,journal,periods,analytics,report,backup,settings}
  navigation/                     ناوبری
docs/ARCHITECTURE.md  docs/DATABASE.md
```

## حریم خصوصی

همه داده‌ها فقط روی دستگاه می‌مانند. برنامه مجوز اینترنت ندارد. مجوز اعلان فقط برای اطلاع از خطای پشتیبان خودکار است.
گزارش ChatGPT فقط یک متن است که خودتان کپی می‌کنید و خودتان جایی می‌گذارید.

## وضعیت راستی‌آزمایی

کد در محیطی نوشته شد که اینترنت و Android SDK نداشت؛ بنابراین **اولین Build واقعی و اجرای تست‌ها را GitHub Actions انجام می‌دهد**.
اگر در اولین اجرا خطای کامپایل دیدید، متن خطا را برای رفع بفرستید.

## نصب به‌عنوان به‌روزرسانی

- نسخه Debug همیشه با یک کلید ثابت (`app/rasa-debug.keystore`، عمومی و بدون ارزش امنیتی) امضا می‌شود و `versionCode` از شماره اجرای GitHub Actions گرفته می‌شود. پس APK جدید روی نسخه قبلی نصب می‌شود و داده‌ها حفظ می‌ماند.
- فقط **یک بار** باید نسخه‌ای را که با کلید قبلی ساخته شده پاک کنید؛ از Buildهای بعدی به بعد نیازی به حذف نیست.
- نسخه Release با کلید خودتان (Secrets) امضا می‌شود؛ همان کلید را همیشه نگه دارید.
