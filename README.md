# NUMERIC ART

An Android app for turning a selected photo into a cinematic portrait made from numbers.

## Current milestone: M1 UI foundation

- Kotlin + Jetpack Compose
- Photo selection through Android's system photo picker
- Numeric portrait preview placeholder
- Animation speed and number density controls
- Particle and cinematic zoom toggles
- GitHub Actions debug APK build workflow

## Build

The GitHub Actions workflow builds the debug APK with Gradle 8.9 and JDK 17. The artifact is named `numeric-art-debug-apk`.

For a local build with Gradle 8.9 installed:

```bash
gradle assembleDebug
```

## App details

- Application ID: `com.numericart.app`
- Minimum Android: API 24
- Target SDK: 35

## Planned milestones

1. UI foundation
2. Numeric image processing engine
3. Particle reveal and cinematic animation
4. MP4 rendering and export
5. Device testing and performance tuning
