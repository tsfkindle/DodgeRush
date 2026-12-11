# Dodge Rush: Android game with AdMob ads

Drag your finger to dodge falling blocks. Difficulty rises over time.

## Ads included (Google AdMob)
- **Banner**: always visible at the bottom.
- **Interstitial**: full-screen ad after every 3rd game over.
- **Rewarded**: player chooses to watch an ad to continue once per run (players like this one, and it pays best).

All ad IDs are Google's TEST IDs, so the project runs and shows test ads right away.

## Run it
1. Install Android Studio (free): https://developer.android.com/studio
2. File > Open > select this `DodgeRush` folder. Let Gradle sync.
3. Plug in a phone (USB debugging on) or use an emulator, press Run.

## Start earning
1. Create an AdMob account: https://admob.google.com and add your payment details.
2. In AdMob, add a new Android app, then create 3 ad units: Banner, Interstitial, Rewarded.
3. Replace the test IDs:
   - `app/src/main/res/values/strings.xml` -> `admob_app_id`
   - `app/src/main/java/com/dodgerush/game/AdManager.kt` -> `AdIds` (3 IDs)
4. Change `applicationId` in `app/build.gradle.kts` to your own unique id (e.g. `com.yourname.dodgerush`).
5. Make a privacy policy page (free generators exist). Google Play requires it for apps with ads.
6. Build a signed release bundle: Build > Generate Signed App Bundle (.aab). Keep your keystore file safe.
7. Create a Google Play Console developer account (one-time $25 fee), upload the .aab, fill in the store listing, and in "Data safety" declare that the app uses an advertising ID.
8. If you want users in the EU/UK, add Google's consent form (UMP SDK), which is legally required there.

## Rules that protect your account
- Never click your own live ads and never ask friends to. AdMob bans accounts for this.
- Use test IDs while developing.
- Don't put banners where players mis-tap them.

## Growing downloads
Income depends on players. Make a short gameplay video for TikTok/YouTube Shorts, ask for ratings, and add more levels/skins over time. Early on, earnings are usually small; they grow with daily active players.

## Ideas to extend
- Coins and unlockable skins (rewarded ad = bonus coins)
- Daily reward
- Online leaderboard
