# プロジェクト固有の作業ルール

## Minecraft アップデート時のアイコン更新

- Minecraft のバージョンアップでタイトル画面のパノラマ背景が変わっていた場合、3 モジュール（`liquidglass` / `liquidglass_ui` / `liquidglass_test`）の Mod アイコン（`icon.png`）も新しい背景に合わせて撮り直す。
- 必要に応じて `src/verify/java/dev/liquidglass/IconCaptureScreen.java` のパノラマ角度（`spin`）を新しい背景が映える向きに調整し、次を実行して `icon.png` を再生成する。

```powershell
[Console]::InputEncoding = [Console]::OutputEncoding = $OutputEncoding = [System.Text.UTF8Encoding]::new()
.\gradlew.bat runClient -PverifyGlass -PcaptureIcons -PwithoutUi
```

- 再撮影後、生成された 3 枚の `icon.png` を目視確認してから `.\gradlew.bat build` で各 JAR へ反映する。
