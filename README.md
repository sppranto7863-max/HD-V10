# HD Trading Pro Bot V10
সব পরিবর্তন: `V10_CHANGES_BN.md` দেখুন। ৩ জায়গার (V8.1 + AC Trader + ML) যেকোনো ২টা মিললে সিদ্ধান্ত।

<div align="center">
<img width="1200" height="475" alt="GHBanner" src="https://ai.google.dev/static/site-assets/images/share-ais-513315318.png" />
</div>

# Run and deploy your AI Studio app

This contains everything you need to run your app locally.

View your app in AI Studio: https://ai.studio/apps/7773373f-7aa9-4e0b-a691-0e39ad9c8371

## Run Locally

**Prerequisites:**  [Android Studio](https://developer.android.com/studio)


1. Open Android Studio
2. Select **Open** and choose the directory containing this project
3. Allow Android Studio to fix any incompatibilities as it imports the project.
4. Create a file named `.env` in the project directory and set `GEMINI_API_KEY` in that file to your Gemini API key (see `.env.example` for an example)
5. Remove this line from the app's `build.gradle.kts` file: `signingConfig = signingConfigs.getByName("debugConfig")`
6. Run the app on an emulator or physical device
7. If you have already published your app in AI Studio, please [request upload key reset](https://support.google.com/googleplay/android-developer/answer/9842756#zippy=%2Crequest-an-upload-key-reset) in Google Play Console.

---
## v5.1 changes (signal quality)
- `MarketFilters.kt` (new): chop/ranging (efficiency ratio), over-extended move, wick-noise, spike/dead-volatility,
  bigger-picture drift, and forex session/time filter. Used by both engines; only removes bad signals.
- Screen mode (Quotex real market): needs 30 candles (was 14) and NEVER falls back to Binance/BTC data
  when reading an external screen. Too few candles = clear WAIT ("zoom out").
- Binance feed now loads 400 candles (was 120, but the gate needs 150, so it never fired early on).
- `tools/backtest.py`: 70/30 out-of-sample test, `--csv` for FOREX data, `--by-hour`, `--no-filters` A/B.
Run the backtest on the SAME pair you trade before risking money. A signal is never a guaranteed win.
