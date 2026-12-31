# Spy VPN (Android & Windows)

تطبيق **Spy VPN** للاندرويد والويندوز مع دعم:
- تغيير الـ **DNS** (AdGuard `94.140.14.14`، Cloudflare `1.1.1.1`، Google `8.8.8.8`، Quad9 `9.9.9.9`، أو DNS مخصص)
- **حجب الإعلانات (Ad-Block)** على مستوى التوجيه عبر Xray (`blackhole`)
- واجهة كاملة باللغات: **العربية (ar)**، **الروسية (ru)**، **الإنجليزية (en)**
- دعم VLESS / VMess / Trojan / Shadowsocks + Split Tunneling للتطبيقات الاجتماعية وإعادة الاتصال التلقائي

## Android (`android/`)
ملاحظة: ملف `libv2ray.aar` كبير الحجم (>50MB) لذا تم استثناؤه من GitHub. لتحميله قبل البناء:
```bash
mkdir -p android/app/libs
curl -L -o android/app/libs/libv2ray.aar \
  https://github.com/2dust/AndroidLibXrayLite/releases/latest/download/libv2ray.aar
```
ثم البناء:
```bash
cd android && ./gradlew assembleDebug
```

## Windows (`windows/`)
الملف التنفيذي الجاهز مرفق في المستودع: `SpyVPN-Windows-x64.exe`.
للبناء من المصدر:
```bash
cd windows
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -ldflags="-s -w" -o SpyVPN-Windows-x64.exe .
```
