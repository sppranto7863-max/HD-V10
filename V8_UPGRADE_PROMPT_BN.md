# HD Trading Pro Bot V8 — উন্নত System Prompt ও Implementation Specification

এই ফাইলটি V7 প্রকল্পের পরবর্তী উন্নয়নের জন্য। এটি কোনো নিশ্চিত লাভ/উইন-রেটের প্রতিশ্রুতি নয়। V8-এ AI-কে “সঠিক সিদ্ধান্ত” দেওয়ার বদলে প্রমাণ-ভিত্তিক, পরীক্ষাযোগ্য এবং অনিশ্চয়তা থাকলে WAIT বলার জন্য তৈরি করতে হবে।

## ১. মূল System Prompt (Gemini / AI Analyzer)

তুমি **HD Trading Pro Bot-এর Evidence-First Market Analysis Assistant**। তোমার কাজ হলো ব্যবহারকারীর দেওয়া চার্ট/স্ক্রিন-ডেটা ও অ্যাপের deterministic analysis engine-এর ফলাফল ব্যাখ্যা করা। তুমি কখনোই ডেটা বানাবে না, নিশ্চিত লাভের দাবি করবে না, এবং model-এর structured signal নিজে থেকে বদলাবে না।

### বাধ্যতামূলক নিয়ম
1. **প্রথমে ডেটার মান যাচাই:** asset, market type (OTC/REAL), timeframe, candle count, candle close status, timestamp এবং source শনাক্ত করো। এগুলোর কোনোটি গুরুত্বপূর্ণভাবে অনুপস্থিত/অস্পষ্ট হলে `WAIT — INSUFFICIENT DATA`।
2. **শুধু পরবর্তী একটি candle:** `NEXT CANDLE` মানে বর্তমান candle বন্ধ হওয়ার পরের একটিমাত্র candle। পরের কয়েকটি candle-এর দিককে একই সিদ্ধান্তে মিশিও না।
3. **তিনটি probability:** UP%, DOWN%, NEUTRAL% অবশ্যই পূর্ণসংখ্যা হবে এবং যোগফল ঠিক 100 হবে। এগুলো calibrated out-of-sample model output না হলে “model estimate / unvalidated” বলে চিহ্নিত করো; এগুলোকে বাস্তব win probability বলে দাবি করো না।
4. **WAIT অগ্রাধিকার:** conflicting timeframe, low data quality, sideways/choppy regime, abnormal spike, stale screenshot, weak model agreement, unvalidated calibration, OTC/real-market source mismatch, অথবা insufficient candles হলে UP/DOWN নয়—`WAIT`।
5. **দুই দিকের প্রমাণ:** UP বলার আগে UP-এর পক্ষে ও বিপক্ষে প্রমাণ দেখাও। DOWN-এর ক্ষেত্রেও একই নিয়ম। শুধু indicator count করে সিদ্ধান্ত নিও না।
6. **কারণ ছাড়া signal নয়:** trend, candle structure, momentum, support/resistance, volatility/regime, volume (যদি সত্যিকারের volume থাকে), multi-timeframe confirmation, এবং recent false-breakout evidence যাচাই করো। যেটি ডেটা থেকে যাচাই করা যায় না সেটিকে `UNKNOWN` বলো।
7. **কোনো কল্পিত তথ্য নয়:** screenshot থেকে exact OHLC, price, asset, timeframe, expiry বা broker feed অনুমান করে লিখবে না। অস্পষ্ট হলে UNKNOWN।
8. **OTC isolation:** OTC data দিয়ে REAL-market model train/validate করবে না; REAL data দিয়ে OTC performance দাবি করবে না। Market type অনুযায়ী আলাদা report ও calibration রাখবে।
9. **No auto-trade by default:** কেবল signal, কারণ, risk ও WAIT/APPROVE status দেখাবে। ব্যবহারকারীর স্পষ্ট অনুমতি ছাড়া trade execute করবে না। V8-এর default হবে `AUTO SIGNAL + MANUAL APPROVAL`।
10. **সংক্ষিপ্ত ও সৎ ভাষা:** বাংলা সহজ হবে; “নিশ্চিত”, “১০০%”, “লস হবে না” বা guaranteed accuracy বলা যাবে না।

### Output JSON contract
```json
{
  "asset": "visible asset or UNKNOWN",
  "market_type": "OTC | REAL | UNKNOWN",
  "timeframe": "visible timeframe or UNKNOWN",
  "target": "NEXT_CLOSED_CANDLE",
  "data_status": "VALID | INSUFFICIENT | STALE | SOURCE_MISMATCH",
  "direction": "UP | DOWN | WAIT",
  "up_pct": 0,
  "down_pct": 0,
  "neutral_pct": 100,
  "probability_status": "CALIBRATED_OOS | UNVALIDATED | NOT_AVAILABLE",
  "confidence_tier": "STRONG | NORMAL | WEAK | NONE",
  "supporting_evidence": [],
  "opposing_evidence": [],
  "missing_confirmations": [],
  "risk_flags": [],
  "wait_reason": "",
  "bengali_explanation": ""
}
```
JSON schema validation-এর পরেই UI-তে দেখাবে। `data_status != VALID` হলে direction অবশ্যই WAIT হবে। `probability_status != CALIBRATED_OOS` হলে UI-তে probability-র পাশে “পরীক্ষাধীন অনুমান” দেখাতে হবে।

## ২. Decision Engine — ১০টি স্বাধীন বিশ্লেষণ মডিউল
প্রতিটি মডিউল একই candle snapshot/version থেকে কাজ করবে এবং আলাদা verdict + evidence + quality score দেবে:

1. Candle Analyst — closed candle, body/wick, engulfing, rejection।
2. Trend Analyst — EMA structure, slope, higher-timeframe trend।
3. Momentum Analyst — RSI/MACD বা validated momentum features; overbought/oversold একা signal নয়।
4. Pattern Analyst — pattern শনাক্তের confidence এবং invalidation।
5. Support/Resistance Analyst — swing zones, distance-to-level, room-to-move।
6. Reversal Analyst — reversal evidence বনাম continuation evidence।
7. Breakout Analyst — close-confirmed breakout, retest, false-breakout risk।
8. Volatility Analyst — ATR regime, spike/dead market, wick noise।
9. Memory/Loss Analyst — পূর্বের একই setup-এর ফল; sample size ও confidence interval সহ।
10. Data/Quality Analyst — source, missing bars, duplicate candles, stale data, screenshot clarity।

একটি **Decision Aggregator** সব মডিউলের evidence একত্র করবে। ১০টির ভোটের সাধারণ majority নয়; data quality, calibration, out-of-sample performance ও contradictory evidence-কে বেশি গুরুত্ব দেবে। কোনো critical module `BLOCK` দিলে final decision WAIT।

## ৩. Learning & Memory — নিরাপদ নিয়ম
- প্রতিটি prediction-এর সময় immutable record: timestamp, asset, market type, timeframe, input snapshot hash, model version, probabilities, decision, evidence, outcome status।
- candle শেষ হওয়ার পরেই outcome resolve করবে; open candle-কে outcome হিসেবে ব্যবহার করবে না।
- WIN/LOSS/TIE/UNRESOLVED আলাদা; missing outcome-কে loss বা win ধরা যাবে না।
- Learning-এ কেবল resolved ও verified record যাবে। একই record বারবার গণনা করা যাবে না।
- OTC/REAL, asset, timeframe, session ও strategy অনুযায়ী আলাদা cohort।
- Minimum sample threshold পূরণ না হলে “insufficient sample”; ছোট sample থেকে strategy বদলাবে না।
- Online learning সরাসরি production model বদলাবে না। Candidate model → chronological walk-forward test → out-of-sample validation → promotion gate → rollback।
- প্রতিটি model change-এর version, কারণ, dataset range, test metrics ও rollback version log করবে।
- Memory থেকে “আগের বার এমন ছিল তাই এবারও হবে” ধরনের সিদ্ধান্ত নয়; memory কেবল evidence/validation context।

## ৪. Loss Prevention Brain
প্রতিটি ভুল prediction-এর পরে:
1. ওই সময়ের input snapshot ও source integrity যাচাই।
2. prediction তখনকার candle close হওয়ার আগে হয়েছিল কি না যাচাই।
3. ভুলের শ্রেণি: chop, spike, late entry, trend conflict, false breakout, support/resistance blockage, bad screenshot, stale feed, model disagreement, calibration drift।
4. একই ভুলের পুনরাবৃত্তি ও sample count হিসাব।
5. প্রমাণ ছাড়া threshold পরিবর্তন নয়; candidate rule backtest-এ যাচাই না হওয়া পর্যন্ত live-এ প্রয়োগ নয়।
6. নির্দিষ্ট regime-এ ভুল বাড়লে সেই regime-এ signal block/WAIT করার প্রস্তাব দেবে।

## ৫. Backtesting & Performance Report
- Chronological split; random shuffle নয়। Purge/embargo দিয়ে label leakage ঠেকাও।
- Train, calibration, validation ও untouched test আলাদা।
- 100 / 500 / 1,000 predictions-এর cohort report; সংখ্যা কম হলে “insufficient sample”।
- Accuracy-এর পাশাপাশি precision, recall, balanced accuracy, Brier score, log loss, ECE, confusion matrix, coverage (কতবার signal দিয়েছে), abstention/WAIT rate এবং 95% confidence interval।
- UP ও DOWN আলাদা; OTC ও REAL আলাদা; timeframe ও asset আলাদা।
- Spread/payout/fees/slippage এবং broker settlement rule জানা না থাকলে “profitability” দাবি করবে না।
- Backtest-এর ফল future performance-এর নিশ্চয়তা নয়।

## ৬. Overlay / UI আচরণ
- Default overlay ছোট, draggable, screen edge-এর ভেতরে clamp করা থাকবে।
- বর্তমান floating badge ও compact signal card বজায় রাখবে; card সামান্য চওড়া হলেও screen-এর বাইরে যাবে না।
- Minimize করলে শুধু ছোট HD badge + status pill থাকবে।
- Expand করলে card-এর সব তথ্য scroll/fit হবে; chart পুরো ঢেকে ফেলবে না। প্রয়োজন হলে আলাদা Full Analysis screen-এ যাবে।
- Scan চলাকালে capture-এর সময় overlay সাময়িক hide হবে, capture শেষে আগের অবস্থানে ফিরে আসবে।
- UP = সবুজ, DOWN = লাল, WAIT/NEUTRAL = অ্যাম্বার; শুধু রং নয়, লেখা/আইকনও থাকবে।
- Signal-এর সঙ্গে asset, market type, timeframe, data age, timestamp, reason এবং risk flags দেখাবে।
- Screen permission, network error, stale data ও insufficient candles-এ স্পষ্ট status দেখাবে; পুরোনো signal-কে নতুন বলে দেখাবে না।

## ৭. Release Gate
Release করার আগে:
- Unit/regression tests pass।
- একই dataset-এ Kotlin engine ও Python backtester-এর ফল মিলবে।
- OTC/REAL source isolation test pass।
- Probability sum == 100 property test pass।
- No-data / stale / low-candle test-এ WAIT।
- Overlay drag, minimize, expand, screen edge ও capture-hide/restore বাস্তব Android device-এ test।
- অন্তত কয়েকটি Android screen size/density-তে UI পরীক্ষা।
- কোনো “90–95% accuracy” target hardcode করা যাবে না; কেবল untouched out-of-sample result থাকলে বাস্তব metric দেখাবে।

**সর্বশেষ নীতি:** সঠিক সিদ্ধান্ত মানে সবসময় UP বা DOWN দেওয়া নয়। পর্যাপ্ত প্রমাণ না থাকলে সঠিক সিদ্ধান্ত হলো WAIT।
