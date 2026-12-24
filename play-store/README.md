# Play Store में Battery Peek डालना

## 1. साइन की हुई फ़ाइल बनाएँ

प्रोजेक्ट फ़ोल्डर में चलाएँ:

```powershell
.\release.bat
```

- **पहली बार** नाम, शहर, राज्य, देश और पासवर्ड पूछेगा, फिर `battery-peek.jks` और `keystore.properties` बनाएगा।
- अपनी `.jks` पहले से है, तो उसे प्रोजेक्ट फ़ोल्डर में रख दें। तब सिर्फ़ alias और पासवर्ड पूछेगा।
- **उसके बाद** कुछ नहीं पूछेगा। अपलोड वाली फ़ाइल `play-store/upload/` में मिलेगी।
- हर नए अपलोड से पहले `app/build.gradle.kts` में `versionCode` बढ़ाएँ (1, फिर 2, फिर 3)।
- `.jks` और `keystore.properties` की कॉपी कंप्यूटर के बाहर भी सुरक्षित रखें। इन्हें किसी को न भेजें।

## 2. Play Console में क्या कहाँ जाएगा

| Play Console में | इस फ़ोल्डर से |
|---|---|
| App name | `listing/title.txt` |
| Short description | `listing/short-description.txt` |
| Full description | `listing/full-description.txt` |
| App icon | `images/icon-512.png` |
| Feature graphic | `images/feature-graphic-1024x500.png` |
| Phone screenshots | `images/phone-1.png` से `phone-4.png` |
| Privacy policy | `privacy-policy.html` को किसी वेब पेज पर डालकर उसका लिंक |
| Data safety | `data-safety.md` |
| Foreground service permissions | `foreground-service.md` |

Category: Personalization

## 3. पब्लिश से पहले

- [ ] `privacy-policy.html` में `[DEVELOPER_NAME]` और `[SUPPORT_EMAIL]` भरें
- [ ] असली फोन पर फोटो से कैरेक्टर बनाना और Auto adjust चलाकर देखें
- [ ] Foreground service के वीडियो रिकॉर्ड करें
- [ ] Target audience में 13 साल और उससे ऊपर चुनें (प्राइवेसी पॉलिसी में यही लिखा है)
- [ ] Content rating का फॉर्म भरें
- [ ] पर्सनल अकाउंट 13 नवंबर 2023 के बाद का हो, तो 12 टेस्टर के साथ लगातार 14 दिन का closed test
