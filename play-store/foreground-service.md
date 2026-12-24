# Foreground service के जवाब (मसौदा)

Play Console में App content के अंदर Foreground service permissions में दो तरह की service बतानी होंगी। अंग्रेज़ी वाला हिस्सा वहीं पेस्ट करें। हर एक के लिए वीडियो का लिंक चाहिए (जैसे YouTube पर unlisted)।

## Special use

> Battery Peek shows a small animated character around the battery icon, over other apps. The character reacts to the battery level, to the charger and to unlocking, and reminds the user to charge at 15%, 10% and 5%. This is the main feature of the app and the user turns it on with the switch on the home screen. It has to keep running while the user is in other apps, because that is where the character appears. The user can stop it with the same switch or with "Turn off" in the notification. No other foreground service type covers an overlay of this kind.

**वीडियो में दिखाएँ:** ऐप खोलें, स्विच On करें, होम स्क्रीन पर जाएँ, कैरेक्टर को निकलते दिखाएँ, फिर नोटिफिकेशन से Turn off दबाएँ।

## Media projection

> When the user taps "Auto adjust", the app asks for the system screen capture permission and looks at the status bar for a few seconds to find where the battery icon is, so the character appears in the right place. The capture stops as soon as the icon is found or after a short time limit. The image is processed in memory and is never saved or sent.

**वीडियो में दिखाएँ:** बैटरी वाला बटन दबाएँ, Auto adjust दबाएँ, Android की अनुमति दें, और "All set!" संदेश दिखाएँ।
