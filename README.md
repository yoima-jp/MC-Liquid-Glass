# Liquid Glass for Fabric 26.4

Minecraft Java Edition 26.4、Java 25、Fabric Loader 0.20.1 以上、Fabric API が必要です。検証には Fabric API 0.169.3+26.4 を使用しました。[Liquid Glass UI](https://github.com/bilalgursen/liquid-glass/tree/ce60ac1563d41a28db965233eeb793e6608b7774) を Minecraft のクライアント向けに移植しています。[MIT](LICENSE)

## 導入

旧版の liquid-glass-1.x を外し、Fabric API と、build/libs にある下表の必要な JAR を対象インスタンスの mods に入れます。サーバー側への導入は不要です。

| JAR | 役割 | 必要な Liquid Glass Mod |
| --- | --- | --- |
| liquid-glass-api-2.0.0+26.4.jar | GPU 描画と部品。単独では標準 UI の外観を変えません | なし |
| liquid-glass-ui-2.0.0+26.4.jar | 標準 UI 全体を Liquid Glass 化（ボタン、スライダー、チェックボックス、ON/OFF スイッチ、選択肢の Tabs / Select 自動切替、タブバー、液滴クリア入力欄・検索サジェスト、Menu 風アニメーションと下部タブバー・検索付きレシピブック、ツールチップ、トースト波紋、スクロールバー、選択枠、確認ダイアログ）。Mod Menu 設定画面および定番 Mod 互換（Sodium / Reese's Sodium Options / Iris / YACL / Cloth Config / Mod Menu）を同梱 | API |
| liquid-glass-test-2.0.0+26.4.jar | F8 で 28 例 + iOS タブバーの操作画面を開閉 | API |

通常プレイは API と UI、部品の確認だけなら API と Test を使います。3つを同時に入れることもできます。独自のテクスチャを描く一般的なボタンや HUD は置換対象外です（レシピブックの開閉・フィルターボタンは除く）。クリエイティブインベントリのカテゴリタブと検索欄はバニラのまま残します。

メニューを開いて **F9** を押すと背景の屈折が通常と強で切り替わります。通常は macOS の Clear に合わせた設定です。強では縁からさらに内側まで背景が折り返します。

`liquid-glass-ui` と **Mod Menu** を一緒に導入すると、Mod Menu の設定ボタンから Liquid Glass の設定画面を開けます。設定は「保存」またはリセット確定時に `config/liquid-glass-ui.json` へ保存され、起動時に復元されます。

- **外観**: テーマ（Clear / Light / Dark）、濃さ（Tint）、屈折（Refraction）、影（Shadow）、強い屈折、フォント（標準 / M PLUS 1p / Uniform / Alt、または JSON で任意の `namespace:font` 指定）
- **UI / Mod**: ボタン・操作、レシピブックのスクロール、入力欄・検索、ツールチップ、トースト、Mod 互換の個別 ON/OFF

### レシピブック

カテゴリは左側のタブではなく、パネル下部の `GlassTabBar` で切り替えます。クリック、ドラッグ、左右キーで選択でき、アイコンにカーソルを合わせるとカテゴリ名を表示します。

- 検索はタブバー右側の虫眼鏡ボタン、またはチャットキー（標準は T）で開きます。タブは左の丸いボタンに縮み、入力欄が下部に広がります。検索対象は全カテゴリです。左の丸いボタンか Esc で検索を消去し、元のカテゴリへ戻ります。
- 標準は 4 行 × 5 列（1 ページ 20 個）のページ切り替えです。ページ送りはパネル上部にあります。
- 設定の「レシピブックのスクロール」を ON にすると、全レシピを縦にスクロールする表示になります。レシピはタブバーの背後を通り、下へスクロールするとタブバーが丸く縮みます。上へ戻すか、丸いボタンを押すと広がります。
- 「ボタン・操作」を OFF にすると、標準の左側タブ、上部の検索欄、下部のページ送りに戻ります。

### 確認・警告ダイアログ

ワールドやサーバーの削除、リンクを開く確認、バックアップの確認、実験的機能の警告、マルチプレイの注意、通報の破棄確認などの標準の確認・警告画面は、開いた元の画面を背景に残したモーダルダイアログで表示します（Realms 専用の確認画面は対象外です）。

- 削除や破棄は赤、主な操作は青、キャンセルや詳細はグレーのボタンです。長い本文はダイアログの中でスクロールします。
- Tab / Enter / Esc、ナレーター、ボタンが押せるようになるまでの待ち時間は標準のままです。`ConfirmScreen` などを使うほかの Mod の確認画面にも適用されます。
- 「ボタン・操作」を OFF にすると、標準の全画面表示に戻ります。

定番の 26.4 対応 Mod についても、導入されている場合のみ自動で互換処理が有効になります（未導入でもそのまま動作します）。

- **Sodium / Reese's Sodium Options**: ボタン、サイドバー／タブ、オプション行、検索欄、トグル（緑スイッチ）を Liquid Glass 化
- **Iris**: `GuiUtil` 経由のシェーダー設定ボタンおよびパネルを Liquid Glass 化
- **YACL (YetAnotherConfigLib)**: コントロールボタン矩形および TickBox トグルを Liquid Glass 化
- **Mod Menu / Cloth Config**: バニラウィジェット継承コントロールが自動で Liquid Glass 化されます

F8 と比較用の本家ページは標準で白背景です。F8 画面で F7 を押すとクリア → ライト → ダークの順に切り替わります。テーマはテスト画面だけに適用し、開き直すと全体の既定値に戻ります。F6 で格子、Shift + F6 で文字と斜めの道路がある地図に切り替わります。同じキーをもう一度押すと白に戻ります。標準 UI の背景は従来どおりです。F8 画面は狭いときに余白でスクロールできます。Esc で戻ります。

- Action button は実行中の回転、成功のチェック、待機への復帰を確認できます。Shift を押してクリックすると失敗を再現でき、通常クリックで再試行できます。実行は 900 ミリ秒、成功から復帰までは 1800 ミリ秒です。
- Menu はボタンから下に広がります。外側のクリックや項目選択で閉じます（サブメニュー内の項目では、そのサブメニューだけが閉じます）。左ボタンを押したまま引っ張るとパネル全体が伸びながら追従し、離すと弾んで元に戻ります。本家と同様、キーボードからの開閉（Esc など）は即時です。Dropdown menu と Select はボタンと一覧のつなぎ目が細くなって離れ、閉じるときは展開中の形状を逆再生して再びつながります。Menu・Dropdown menu・Select はマウスで閉じると、元のボタンが 160 ミリ秒だけホバー時と同じように膨らんで戻ります。Popover・Accordion は静かに戻ります。
- Input は空欄でもガラスを表示します。入力すると右端から消去ボタンが分離し、空欄に戻すと合流します。
- Badge は文字がガラスの縁で屈折します。ポインターを重ねると流れが加速し、長押しで明るくなり、ドラッグ中は光がポインターに追従します。
- Tabs と Lens は押したまま左右に動かし、離した位置で切り替えます。選択中の項目ならすぐに、別の項目なら 100 ミリ秒長押しするか 2 GUI 単位以上動かすと、背景と文字を屈折させるレンズが現れます。別の項目を長押しして横に動かさず、枠の外で離すと元の選択に戻ります。
- Tab bar (iOS) は F8 画面の下部（スクロール先）に配置しています。iOS 26 のフローティングカプセル型タブバーを再現しており、ドラッグ・クリック時にフルカラーの光学拡大レンズが滑らかに追従し、バッジ表示、右端の分離アクション（検索）ボタン、最小化／展開、スクロール連動の自動最小化（`MinimizeBehavior.ON_SCROLL_DOWN` / `ON_SCROLL_UP`）に対応します。
- Slide to confirm は押した丸の周囲でレールと塗りが膨らみ、レンズ越しに文字や塗りの境界が屈折します。右端に達すると押したままでも確定します。90% 以上で離すか、半分を越えて右に素早くフリックしても確定します。途中でゆっくり離すと戻ります。キーボードでは Space または Enter を 0.9 秒長押しします。
- Search はその場で入力し、候補を Tab または右キーで補完、上下キーと Enter で選択できます。Esc で入力を消し、もう一度押すと閉じます。
- Cohesion はマウスを乗せると A と B が近づきます。Date reel は列ごとに上下ドラッグまたはホイールで操作します。
- 通知は Toast を押したときだけ右上に表示します。本家の GlassToaster と同じく、48 ミリ秒後に画面が通知の中心に寄り始め、360 ミリ秒かけて引き込まれた後、波紋が 1.1 秒かけて外へ広がります。

## 起動と本家版の比較

- [本家の部品を操作する](comparison/original.html) には、ファイルを Chrome または Edge で開きます。HTML 単体で起動でき、サーバーは不要です。WebGL 2 を有効にしてください。1280×720 の固定配置なので、収まらない場合はブラウザーを縮小してください。
- [比較ビュー](comparison/index.html) で場面を選び「比較」を押して境界スライダーを動かします。左は Minecraft の実機画像、右は本家の部品を使ったページの撮影画像です。「本家版を操作」で操作用のページが開きます。バイオームの Forest、Ocean、Snow の展開と途中での切り替え、ドラッグ、入力・消去、メニューを閉じる動作を含む35場面は、時間スライダーと0.25倍速再生で比較できます。比較ビューは comparison フォルダー内の画像と motion.js を読み込みます。
- 動画のある場面では「再生 ×0.25」か時間スライダーで両方の動きを確認できます。実行から復帰まで 3900 ミリ秒、失敗 2000 ミリ秒、メニューの展開 1100 ミリ秒、閉じる動作 850 ミリ秒、通知 1550 ミリ秒です。撮影時の経過時間を基に表示します。ゲームの描画とブラウザーの撮影間隔が異なるため、同じミリ秒の指定でも表示されるフレームにはずれがあります。
- 開発環境での起動は Java 25 でプロジェクト直下から次を実行し、タイトル画面で F8 を押します。通常の開発起動では互換確認用に **Mod Menu / Sodium / Reese's Sodium Options / Iris / YACL** も自動で読み込まれます（標準 UI 置換を外す場合は `-PwithoutUi`、開発用 Mod 群を外す場合は `-PwithoutDevMods` を末尾に付けます。配布用 JAR には同梱されません）。

```powershell
[Console]::InputEncoding = [Console]::OutputEncoding = $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
.\gradlew.bat runClient
```

本家版は固定したコミットの React 部品と WebGL エンジンを直接バンドルしています。[配置コード](verification/gallery.jsx) で F8 と同じ 4 列 × 7 行に並べ、[CSS](verification/gallery.css) で寸法と白背景上の文字色を調整しています。日時は導入アニメーションを省き、アコーディオンはポップオーバーに収めています。ガラスの色や動きには本家の既定値を使い、Button と Cohesion では Minecraft と同じ tint 0.15 を指定しています。背景は各場面のガラス描画前の画像です。本家のボタンはラベルを GlassSwap で包むため、比較ページでは Swap に文字列を直接渡し、Reveal と Counter は本家のトーストと同様にコンテキスト経由で状態を渡します。日時や動くラベルの撮影時刻は完全には同期しません。

## テーマと描画オプション

API の [GlassStyle](src/main/java/dev/liquidglass/api/GlassStyle.java) は変更不可の設定です。

| プリセット | ボタンとレイヤーの着色 | API の文字 |
| --- | --- | --- |
| `GlassStyle.CLEAR` | 白 15%。ボタン・入力欄・タブ選択は透過し、メニュー・Select・カード等は視認性重視の白フロスト | 通常は白（メニュー・カード上は濃色）。画面が `Glass.LightBackground` なら濃色 |
| `GlassStyle.CLEAR_PANELS` | 白 15%。メニュー・パネル・カードも含め強制透過（`withClearPanels(true)`） | 通常は白。画面が `Glass.LightBackground` なら濃色 |
| `GlassStyle.LIGHT` | 白 60%。本家の明るい配色 | 濃色 |
| `GlassStyle.DARK` | 黒 60%。暗いカードとレール | 白 |

テーマの優先順位は描画ブロック、画面、全体の既定値の順です。背景色は画面側で設定します。

```java
import dev.liquidglass.api.Glass;
import dev.liquidglass.api.GlassStyle;

// クライアント全体の既定値を変更する場合だけ、初期化時に呼ぶ
Glass.setDefaultStyle(GlassStyle.LIGHT);

// 自分の描画範囲だけを変更する例
var style = GlassStyle.DARK.withTint(0.48f).withRefraction(1.2f).withShadow(0.7f);
Glass.withStyle(style, () -> {
    Glass.button(gui, x, y, 100, 20);
    gui.text(font, "設定", x + 8, y + 6, Glass.ink(), false);
});
```

画面全体を変更するには Screen に `Glass.Styled` を実装し、`public GlassStyle glassStyle() { return GlassStyle.DARK; }` のように返します。GlassPopup は親画面の指定を継承します。`Glass.withStyle` は実際に描画する範囲を囲みます。入れ子で使え、例外時にも以前の設定へ戻ります。異なるスタイル同士は融合しません。

- `withClearPanels(boolean)` は `CLEAR` モード時のメニュー・ポップアップ・カード・パネル（`cardGlass`）を透過にするか白フロストで固定するかを制御します（既定 `false`＝白フロスト、`true`＝透過）。開発者側は `Glass.Styled` 実装や `Glass.withStyle(...)` で `GlassStyle.CLEAR` / `GlassStyle.CLEAR_PANELS` / `GlassStyle.LIGHT` / `GlassStyle.DARK` を指定して画面や描画ブロック単位で強制固定できます。
- `withTint` はボタンやレイヤーの着色を 0〜1 で指定します。GPU では 0.01 刻みです。`CLEAR` モードでは入力欄にも、`CLEAR_PANELS`（`withClearPanels(true)`）では透過カード・パネルにも適用されます。`LIGHT` / `DARK` の入力欄や通常の白・暗フロストカード、バッジなどはそれぞれの素材の着色を使います。
- `withRefraction` と `withShadow` は縁の屈折と影の倍率です。0〜3 の範囲で、GPU では 0.1 刻みです。通常は 1、無効は 0 です。
- `Glass.style()` は現在の設定、`Glass.defaultStyle()` は全体の既定値です。全体の変更は他の Mod と標準 UI 置換にも及び、ゲーム終了まで有効です。永続化する場合は呼び出し側の設定から復元してください。
- 自作フォントも同様に適用できます。全体の既定値は `Glass.setDefaultFont(font)`（`null` で標準フォントへ復帰）、画面単位は `Glass.Fonted` 実装（`GlassPopup` へ継承。背景の親画面には漏れません）、描画範囲単位は `Glass.withFont(font, () -> ...)`、ウィジェット単位は各ウィジェットの `setFont(font)` / `withFont(font)` で指定できます。`liquid-glass-ui` 導入時は置換された標準ボタン・スライダー・チェックボックス・入力欄・タブ・選択 UI にも `Glass.font()` が反映されます。リソースパックのフォント定義（`assets/<namespace>/font/<name>.json`）は `Glass.resourceFont(Identifier.fromNamespaceAndPath(ns, name))` で全コンポーネント向けの `Font` に変換できます（未指定および `minecraft:default` のテキストを置換し、他の明示フォント指定は保持します）。`Component` 側の `Style#withFont(...)` も文字分割アニメーションや切り詰めを含め保持されます。

## 他の Mod から使う

GlassActionButton には待機・処理中・成功・失敗の各ラベル、成功後に戻るまでのミリ秒、非同期処理を渡せます。0 を指定すると成功を維持します。従来のコンストラクターは渡したラベルを全状態で使います。明るい背景では画面に Glass.LightBackground を実装すると API の文字を暗くできます。

開発プロジェクトの libs に API の JAR を置き、26.4 用 Loom の build.gradle の dependencies に次を追加します。

```groovy
implementation files('libs/liquid-glass-api-2.0.0+26.4.jar')
```

fabric.mod.json の depends に `"liquidglass": ">=2.0.0"` を追加し、利用者にも API の JAR を配布先で案内してください。UI と Test への依存は不要です。

```java
import dev.liquidglass.api.GlassButton;
import dev.liquidglass.api.GlassTabBar;
import dev.liquidglass.api.RangeSlider;
import java.util.List;
import net.minecraft.network.chat.Component;

// Screen のフィールドと init メソッド
private double volume = 0.5;
private double maxScrollOffset = 200;
private GlassTabBar tabBar;

@Override
protected void init() {
    addRenderableWidget(new GlassButton(20, 20, 120, 20,
        Component.literal("戻る"), this::onClose));
    addRenderableWidget(new RangeSlider(20, 50, 120,
        Component.literal("音量"), volume, v -> volume = v));
    tabBar = addRenderableWidget(GlassTabBar.bottom(width, height, 240, List.of(
        GlassTabBar.Tab.of("⌂", "ホーム"),
        GlassTabBar.Tab.of("★", "探索"),
        GlassTabBar.Tab.of("≡", "一覧").withBadge(3)
    ), 0, index -> {})
        .withMinimizeBehavior(GlassTabBar.MinimizeBehavior.ON_SCROLL_DOWN));
    // 初期オフセットを記録しておくと最初のスクロールから反応します
    tabBar.onScrollOffset(0, maxScrollOffset);
}

// スクロール可能なコンテンツ領域の更新箇所から通知する
private void onContentScroll(double scrollOffset, double maxScrollOffset) {
    if (tabBar != null) tabBar.onScrollOffset(scrollOffset, maxScrollOffset);
}
```

背景だけなら extractRenderState 内で `Glass.layer(gui, x, y, width, height)`（完全なカプセル形状なら `Glass.capsule(gui, x, y, width, height)`）を呼び、その上に文字を描きます。隣と融合する面には `Glass.button` を使います。波紋だけを使う場合は、動かしたい部品を描いた後に `Glass.gather(gui, centerX, centerY, elapsedMillis)` を毎フレーム呼び、波紋に重ねる通知を最後に描きます。経過時間は引き込み開始からのミリ秒、座標は GUI 単位です。[実際の配置例](src/gallery/java/dev/liquidglass/gallery/GalleryScreen.java) と [公開 API](src/main/java/dev/liquidglass/api) も参照してください。

| 機能 | クラス |
| --- | --- |
| ボタン、非同期処理、グループ、タブ、iOS タブバー | GlassButton、GlassActionButton、GlassButtonGroup、GlassTabs、GlassTabBar |
| スライダー、スライド確定、スイッチ、チェック | RangeSlider、SlideToConfirm、GlassToggle の SWITCH と CHECKBOX |
| 入力、日時、数値 | GlassInput、GlassDateReel、GlassCounter |
| 選択、ドロップダウン、メニュー、ポップオーバー、ダイアログ、検索、アコーディオン | GlassPopup.trigger の Kind で指定 |
| アイコン、区切り、破壊的操作、階層メニュー | GlassMenuItem と GlassPopup.menuTrigger / GlassPopup.openMenu |
| カード、バッジ、カルーセル、通知 | GlassCard、GlassBadge、GlassCarousel、GlassToast |
| レイヤー、レンズ、文字の切り替え、展開 | Glass、GlassLens、GlassSwap、GlassReveal |

階層メニューは `GlassPopup.SubmenuStyle.SIDE`（横展開、既定）または `GlassPopup.SubmenuStyle.INLINE`（重ね展開）を `menuTrigger` / `openMenu` に渡して選べます。

`SIDE` のサブメニューは行にカーソルを合わせると開き、クリックすると待たずに開きます。開いたサブメニューへ斜めに移動する間は、途中で別の行に触れても閉じません。閉じるには別の選択可能な行にカーソルを合わせるか、Esc、←、パネル外のクリックを使います。クリックだけで開閉したい場合は `GlassPopup.openMenu(...).withHoverSubmenus(false)` を指定します。`INLINE` はホバーでは開かず、クリックまたはキーボードで開閉します。

サブメニュー内の項目を選ぶと、アクションをすぐに実行し、そのサブメニューだけを閉じて親メニューへ戻ります。最上位の項目を選んだときはメニュー全体が閉じます。`withKeepOpen(true)` の項目はどちらの場合も閉じません。

パネルは見出しや区切り線、余白を含めてどこでも左ボタンでつかんで引っ張れます。押した項目から外れた位置で離すと選択は取り消され、メニューは開いたままです。

## 描画
- [地図での屈折比較](comparison/map-refraction.png) は上から背景、macOS の Clear、Minecraft の通常、強です。背景は検証時の `mapNormal-background.png` を左上 (0, 52) から 800 × 440 px 切り出し、下記の測定アプリに画像パスを渡して表示しました。Minecraft 側はボタンのラベルを除いた画像です。
- [同じ格子での屈折比較](comparison/macos-refraction.png) は上から macOS の Clear、変更前の Minecraft、変更後の Minecraft です。各画像を 2 倍に拡大しています。
- 背景の屈折は macOS 26.7.3 の SwiftUI `glassEffect(.clear, in: Capsule())` で測定した変位を近似します。GUI スケール 2 で高さ 40 px のボタンなら、縁から 0.5 px で約 29.5 px、6.5 px で約 6.6 px 内側の背景を参照します。着色、反射、アニメーションは従来のままです。比較ビューに収録済みの画像と数値は変更前の WebGL 版との比較です。
- [macOS 用の測定画面](verification/GlassProbe.swift) は macOS 26 と Xcode 26 の環境で `swiftc verification/GlassProbe.swift -o /tmp/GlassProbe`、`/tmp/GlassProbe` の順で起動します。左が Clear、右が Regular です。等倍表示で先頭のカプセルが F8 → F6 の Button と同じ格子位置になります。`/tmp/GlassProbe --measure` では列ごとに黒線の高さを変え、各行で黒線の濃さを重みにして元の高さを推定します。
- 標準のボタン背景を使う AbstractButton と、AbstractSliderButton のレールとつまみを置き換えます。左クリックは元のボタン範囲内で離したときに確定し、外で離すとキャンセルします。キーボード操作は従来どおりです。
- ボタンは押した位置から光が広がります。本家のボタンでは押した位置に光が残りますが、MC 版ではドラッグ中のポインターに追従します。短く押した場合も最低 0.2 秒間は光を維持してから減衰します。キーボードでの決定時は中央が光ります。小さいボタンは押した点から、大きいボタンは枠を越えた分だけ引っ張ることができ、文字やアイコンも一緒に動きます。離すと弾みながら戻ります。
- スライダーのラベルはレールの上に移しています。つまみはつかんだ位置を基準に移動し、押すと膨らみ、移動速度に応じて横に伸びます。レールをクリックするとその位置にジャンプします。値の適用は Minecraft が行います。
- ガラスを描く直前に背景を GPU 上でコピーし、縁に映す画像を 2 段階で縮小します。バニラのぼかしの前後で別々の背景を使い、同じ描画範囲の部品は画像を共有します。タブやスライド確定のレンズ、バッジ、ポップアップ、通知の波紋は文字や部品を描いた後の画面を追加で GPU 上にコピーします。本家の波紋は DOM から画像を作り、動きがあれば 120 ミリ秒ごとに更新します。Minecraft は各フレームの描画結果を使うため、波紋の中に残る部品や文字の見え方が異なります。通常の描画中に CPU への画像転送は行いません。
- 初期設定はクリアです。ボタンは clear、白の tint 0.15 で背景を透かし、文字色と影には Minecraft の標準設定を使います。スライダーは light、sm、restFrost 1 で、静止時は白く、操作中は膨らんで透明になります。GUI の 1 単位を CSS の 2 px に対応させています。
- 同じ変換・クリップ・ぼかし区分にある近接面について、CPU から各面につき最大 4 個の隣接形状と光の情報を渡し、GPU で輪郭と反射をつなぎます。融合の登録上限は 1 フレーム 1024 面です。
- Web 版の各部品を Minecraft の入力と描画に合わせています。ポップアップ系は共通の画面で開き、日時は 24 時間制、文字切り替えは一文字ずつ時間差を付け、ぼかしを弱めながら表示します。Web 版固有の DOM、フォーム連携、全プロパティや全アニメーションの互換性はありません。

## ビルドと比較

通常のビルドは Java 25 で `./gradlew build` を実行します。Windows では `.\gradlew.bat build` が使えます。

[比較ビュー](comparison/index.html) をブラウザーで開き、場面を選んで「比較」を押すと、境界を動かして左の Minecraft と右の WebGL を比較できます。「差分 ×5」は RGB の絶対差を 5 倍にした画像です。

撮影には専用の開発インスタンス `run/verify` を使います。検証のたびにこのディレクトリの options.txt を初期化します。通常版の JAR に撮影用コードは含まれません。再撮影には Node.js 24、Chrome、Git も必要です。reference がすでにある場合は clone を省略します。

```powershell
[Console]::InputEncoding = [Console]::OutputEncoding = $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
git clone https://github.com/bilalgursen/liquid-glass.git reference
git -C reference checkout --detach ce60ac1563d41a28db965233eeb793e6608b7774
npm ci --prefix verification
.\gradlew.bat runClient -PverifyGlass
.\gradlew.bat runClient -PverifyGlass -PverifyRecipeBook
node verification/compare.mjs
.\gradlew.bat runClient -PverifyGlass -PverifyGallery -PwithoutUi
node verification/compare.mjs --gallery
node verification/gallery.mjs
.\gradlew.bat clean build
```

`-PverifyRecipeBook` はレシピブック専用の検証です。`run/verify` に使い捨てのワールドを作り、全レシピを解禁して、ページ、スクロール、標準の各表示の操作を確認します。

撮影時は 1280×720、GUI スケール 2、日本語。ゲーム画面を保存した次のフレームで、ガラス以降の文字やアイコンを除外し、描画直前の背景と描画後のガラスを保存します。この同一フレームの背景に、元リポジトリの React 部品を同じ位置とサイズで描画します。ゲーム画面と比較用フレームにはパノラマの移動分の差があります。

元の Tabs はレンズ内でテーマ色の上にラベルを描き、RangeSlider はレールの外側をテーマの単色で埋めます。クリアモードではここにも実際の背景を映します。ライトとダークではテーマの色を使います。比較用の WebGL ではレールを描く直前に同じ背景画像を Canvas に供給しています。「ドラッグ中・元版の単色背景と比較」（stock）ではこの処理を省き、元の描画と比較できます。

テスト画面の検証では UI 置換を外し、タイトルのガラス描画が 0 件であること、28 例へのクリック、値変更、検索、選択、スライド確定を確認します。[融合の計測結果](comparison/fusion-metrics.json) は 2 面の静止時と長押し時を対象にしています。[タブの計測結果](comparison/lens-metrics.json) は選択中の長押し、別のタブの長押し、ドラッグ中の 3 場面です。白い背景との明度差から推定したレンズの左・上・右・下の座標（px）と、本家側のその矩形内での RGB 各チャンネルの絶対差平均（0〜255）を記録します。輪郭の推定は固定の背景と配置向けで、光や文字の違いも数値に影響します。[動画の計測結果](comparison/motion-metrics.json) は本家の各フレームに経過時間が最も近い実機フレームを対応付け、両画像で RGB がすべて 248 以上の白い余白を除き、残った画素の RGB 各チャンネルの絶対差を平均します。meanRGB はフレーム平均、maxTimeOffsetMs は対応付けた時刻の最大差です。文字や背景も含むため、アニメーションの一致率には換算できません。

[計測結果](comparison/metrics.json) は各画素で RGB の絶対差の最大値を取り、部品の元の矩形内で平均、95 パーセンタイル、最大値を計算しています。押されたボタンとスライダー矩形内にあるつまみの外接矩形は別集計します。矩形外の影やホバーで広がった部分は差分画像で確認できます。長押し・引っ張り・復帰時のボタンの中心と高さは Web 版のボタン要素と照合します。つまみの膨らみ・移動中、ボタンの反動、右キーで視野を変更した場面はゲーム側のみの検証です。

発光の比較ではラベルを除き、左右の丸い端を避けたボタン中央の横長の帯（高さの 1/4）で、RGB を 0.2126、0.7152、0.0722 で重み付けした平均値を luma に記録します。onset と fade は両方の描画を 60 Hz で進め、左寄りを押して 100 ミリ秒後と、その時点で離して 250 ミリ秒後を撮影します。長押しと引っ張りは通常の描画で確認します。

GPU での縮小処理と Canvas2D の輪郭処理の違いにより、反射や丸い端に差が残ります。操作中の全フレームの一致を保証するものではありません。
