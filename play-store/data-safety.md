# Data safety फॉर्म के जवाब (मसौदा)

ऐप खुद कोई डेटा नहीं भेजता। Google की ML Kit लाइब्रेरी तकनीकी जानकारी भेजती है, इसलिए "No data collected" चुनना गलत होगा। ये जवाब ऐप के कोड और [Google के ML Kit पेज](https://developers.google.com/ml-kit/android-data-disclosure) पर आधारित हैं। फॉर्म की अंतिम ज़िम्मेदारी डेवलपर की है, इसलिए भेजने से पहले पढ़ लें।

| सवाल | जवाब |
|---|---|
| Does your app collect or share any of the required user data types? | Yes |
| Is all of the user data collected by your app encrypted in transit? | Yes |
| Account creation | My app does not allow users to create an account |

## चुनने वाले data types

| Data type | Collected | Shared | Required or optional | Purpose |
|---|---|---|---|---|
| App info and performance: Diagnostics | Yes | No | Required | Analytics |
| App activity: App interactions | Yes | No | Required | Analytics |
| Device or other IDs | Yes | No | Required | Analytics |

"Processed ephemerally" पूछे, तो No चुनें।

## जो नहीं चुनना है

- **Photos:** फोटो फोन पर ही प्रोसेस होती है, कहीं भेजी नहीं जाती।
- **Screen capture:** स्टेटस बार की तस्वीर सिर्फ़ मेमोरी में रहती है।
- **Location, Contacts, Personal info, Financial info:** ऐप इन्हें नहीं छूता।
