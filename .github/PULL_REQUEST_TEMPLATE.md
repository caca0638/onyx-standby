## Summary

Describe what this pull request changes and why.

## Target Module

- [ ] `:app` (Onyx StandBy — Android 8.0–17)
- [ ] `:classic` (Onyx StandBy Classic — Android 4.4–7.1)
- [ ] Docs / CI / Community files only

## Checklist

- [ ] `./gradlew :app:testDebugUnitTest :classic:testDebugUnitTest --console=plain` passes
- [ ] `./gradlew :classic:lintVitalRelease --console=plain` passes (if `:classic` changed)
- [ ] Release APK builds cleanly with R8 (`assembleRelease`) and stays within size budget (`< 2.0 MB` `:app`, `< 1.0 MB` `:classic`)
- [ ] Zero continuous idle animations (`rememberInfiniteTransition` / idle `invalidate()` loops) introduced
- [ ] Multi-language strings (`EN · TR · ES`) updated if UI text changed
- [ ] Existing comments/docstrings unrelated to this change preserved
