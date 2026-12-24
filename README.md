# Liquid Glass for Fabric 26.4

Minecraft Java Edition 26.4、Java 25、Fabric Loader 0.20.1 以上、Fabric API が必要です。検証には Fabric API 0.169.3+26.4 を使用しました。[Liquid Glass UI](https://github.com/bilalgursen/liquid-glass/tree/ce60ac1563d41a28db965233eeb793e6608b7774) を Minecraft のクライアント向けに移植しています。[MIT](LICENSE)

## 導入

Fabric API と、build/libs にある下表の必要な JAR を対象インスタンスの mods に入れます。サーバー側への導入は不要です。

| JAR | 役割 | 必要な Liquid Glass Mod |
| --- | --- | --- |
| liquid-glass-api-1.0.0+26.4.jar | GPU 描画と部品。単独では標準 UI の外観を変えません | なし |
| liquid-glass-ui-1.0.0+26.4.jar | 標準 UI の各部品を Liquid Glass 化（ボタン、スライダー、チェックボックス、ON/OFF スイッチ、選択肢の Tabs / Select 自動切替、タブバー、液滴クリア入力欄・検索サジェスト、Menu 風アニメーションと下部タブバー・検索付きレシピブック、ツールチップ、トースト、スクロールバー、選択枠、確認ダイアログ）。Mod Menu 設定画面および定番 Mod 互換（Sodium / Reese's Sodium Options / Iris / YACL / Cloth Config / Mod Menu）を同梱 | API（同じバージョン） |
| liquid-glass-test-1.0.0+26.4.jar | F8 で 28 例 + iOS タブバーの操作画面を開閉 | API（同じバージョン） |

通常プレイは API と UI、部品の確認だけなら API と Test を使います。3つを同時に入れることもできます。独自のテクスチャを描く一般的なボタンや HUD は置換対象外です（レシピブックの開閉・フィルターボタンは除く）。クリエイティブインベントリのカテゴリタブと検索欄はバニラのまま残します。

メニューを開いて **F9** を押すと背景の屈折が通常と強で切り替わります。通常は macOS の Clear に合わせた設定です。強では縁からさらに内側まで背景が折り返します。

`liquid-glass-ui` と **Mod Menu** を一緒に導入すると、Mod Menu の設定ボタンから Liquid Glass の設定画面を開けます。設定は「保存」またはリセット確定時に `config/liquid-glass-ui.json` へ保存され、起動時に復元されます。

- **外観**: テーマ（Clear / Light / Dark）、濃さ（Tint）、屈折（Refraction）、影（Shadow）、強い屈折、フォント（標準 / M PLUS 1p / Uniform / Alt、または JSON で任意の `namespace:font` 指定）
- **UI / Mod**: ボタン・操作、レシピブックのスクロール、入力欄・検索、ツールチップ、トースト、Mod 互換の個別 ON/OFF

### レシピブック

カテゴリは左側のタブではなく、パネル下部の `GlassTabBar` で切り替えます。クリック、ドラッグ、左右キーで選択でき、アイコンにカーソルを合わせるとカテゴリ名を表示します。

- 検索はタブバー右側の虫眼鏡ボタン、またはチャットキー（標準は T）で開きます。タブは左の丸いボタンに縮み、入力欄が下部に広がります。検索対象は全カテゴリです。左の丸いボタンか Esc で検索を消去し、元のカテゴリへ戻ります。
- 標準は全レシピを縦にスクロールする表示です。レシピはタブバーの背後を通り、下へスクロールするとタブバーが丸く縮みます。上へ戻すか、丸いボタンを押すと広がります。
- 設定の「レシピブックのスクロール」を OFF にすると、4 行 × 5 列（1 ページ 20 個）のページ切り替えになります。ページ送りはパネル上部にあります。
- 「ボタン・操作」を OFF にすると、タブは左、検索欄は上、ページ送りは下の標準配置に戻ります。タブや検索欄のガラス描画は残ります。

### 確認・警告ダイアログ

ワールドやサーバーの削除、リンクを開く確認、バックアップの確認、実験的機能の警告、マルチプレイの注意、通報の破棄確認などの標準の確認・警告画面は、開いた元の画面を背景に残したモーダルダイアログで表示します（Realms 専用の確認画面は対象外です）。

- 削除や破棄は赤、主な操作は青、キャンセルや詳細はグレーのボタンです。長い本文はダイアログの中でスクロールします。
- Tab / Enter / Esc、ナレーター、ボタンが押せるようになるまでの待ち時間は標準のままです。`ConfirmScreen` などを使うほかの Mod の確認画面にも適用されます。
- 「ボタン・操作」を OFF にすると、標準の全画面表示に戻ります。

定番の 26.4 対応 Mod についても、導入されている場合のみ自動で互換処理が有効になります（未導入でもそのまま動作します）。対象 Mod の更新で一部のフックが適用できなくなった場合はその部分だけ元の表示に戻ります。更新後に表示崩れやエラーが出る場合は、設定から「Mod 互換」を OFF にできます。

- **Sodium / Reese's Sodium Options**: ボタン、サイドバー／タブ、オプション行、検索欄、トグル（緑スイッチ）を Liquid Glass 化
- **Iris**: `GuiUtil` 経由のシェーダー設定ボタンおよびパネルを Liquid Glass 化
- **YACL (YetAnotherConfigLib)**: コントロールボタン矩形および TickBox トグルを Liquid Glass 化
- **Mod Menu / Cloth Config**: バニラウィジェット継承コントロールが自動で Liquid Glass 化されます

## テストギャラリー

F8 で開くテストギャラリーの既定の背景は白です。F7 でクリア → ライト → ダークの順に切り替わります。テーマはテスト画面だけに適用し、開き直すと全体の既定値に戻ります。F6 で格子、Shift + F6 で文字と斜めの道路がある地図に切り替わります。同じキーをもう一度押すと白に戻ります。画面が狭いときは余白でスクロールできます。Esc で戻ります。

- Action button は実行中の回転、成功のチェック、待機への復帰を確認できます。Shift を押してクリックすると失敗を再現でき、通常クリックで再試行できます。実行は 900 ミリ秒、成功から復帰までは 1800 ミリ秒です。
- Menu はボタンから下に広がります。外側のクリックや項目選択で閉じます（サブメニュー内の項目では、そのサブメニューだけが閉じます）。左ボタンを押したまま引っ張るとパネル全体が伸びながら追従し、離すと弾んで元に戻ります。キーボードからの開閉（Esc など）は即時です。Dropdown menu と Select はボタンと一覧のつなぎ目が細くなって離れ、閉じるときは展開中の形状を逆再生して再びつながります。Menu・Dropdown menu・Select はマウスで閉じると、元のボタンが 160 ミリ秒だけホバー時と同じように膨らんで戻ります。Popover・Accordion は静かに戻ります。
- Input は空欄でもガラスを表示します。入力すると右端から消去ボタンが分離し、空欄に戻すと合流します。
- Badge は文字がガラスの縁で屈折します。ポインターを重ねると流れが加速し、長押しで明るくなり、ドラッグ中は光がポインターに追従します。
- Tabs と Lens は押したまま左右に動かし、離した位置で切り替えます。選択中の項目ならすぐに、別の項目なら 100 ミリ秒長押しするか 2 GUI 単位以上動かすと、背景と文字を屈折させるレンズが現れます。別の項目を長押しして横に動かさず、枠の外で離すと元の選択に戻ります。
- Tab bar (iOS) は F8 画面の下部（スクロール先）に配置しています。iOS 26 のフローティングカプセル型タブバーを再現しており、ドラッグ・クリック時にフルカラーの光学拡大レンズが滑らかに追従し、バッジ表示、右端の分離アクション（検索）ボタン、最小化／展開、スクロール連動の自動最小化（`MinimizeBehavior.ON_SCROLL_DOWN` / `ON_SCROLL_UP`）に対応します。
- Slide to confirm は押した丸の周囲でレールと塗りが膨らみ、レンズ越しに文字や塗りの境界が屈折します。右端に達すると押したままでも確定します。90% 以上で離すか、半分を越えて右に素早くフリックしても確定します。途中でゆっくり離すと戻ります。キーボードでは Space または Enter を 0.9 秒長押しします。
- Search はその場で入力し、候補を Tab または右キーで補完、上下キーと Enter で選択できます。Esc で入力を消し、もう一度押すと閉じます。
- Cohesion はマウスを乗せると A と B が近づきます。Date reel は列ごとに上下ドラッグまたはホイールで操作します。
- Toast を押すと右上に通知が表示されます。48 ミリ秒後に画面が通知の中心に寄り始め、360 ミリ秒かけて引き込まれた後、波紋が 1.1 秒かけて外へ広がります。

## 開発環境での起動

Java 25 でプロジェクト直下から次を実行し、タイトル画面で F8 を押します。通常の開発起動では互換確認用に **Mod Menu / Sodium / Reese's Sodium Options / Iris / YACL** も自動で読み込まれます（標準 UI 置換を外す場合は `-PwithoutUi`、開発用 Mod 群を外す場合は `-PwithoutDevMods` を末尾に付けます。配布用 JAR には同梱されません）。

```powershell
[Console]::InputEncoding = [Console]::OutputEncoding = $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
.\gradlew.bat runClient
```

## テーマと描画オプション

API の [GlassStyle](src/main/java/dev/liquidglass/api/GlassStyle.java) は変更不可の設定です。

| プリセット | ボタンとレイヤーの着色 | API の文字 |
| --- | --- | --- |
| `GlassStyle.CLEAR` | 白 15%。ボタン・入力欄・タブ選択は透過し、メニュー・Select・カード等は視認性重視の白フロスト | 通常は白（メニュー・カード上は濃色）。画面が `Glass.LightBackground` なら濃色 |
| `GlassStyle.CLEAR_PANELS` | 白 15%。メニュー・パネル・カードも含め強制透過（`withClearPanels(true)`） | 通常は白。画面が `Glass.LightBackground` なら濃色 |
| `GlassStyle.LIGHT` | 白 60% | 濃色 |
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
implementation files('libs/liquid-glass-api-1.0.0+26.4.jar')
```

fabric.mod.json の depends に `"liquidglass": ">=1.0.0"` を追加し、利用者にも API の JAR を配布先で案内してください。UI と Test への依存は不要です。

公開 API は `dev.liquidglass.api` パッケージだけです。`dev.liquidglass` 直下と `dev.liquidglass.mixin` のクラスは内部実装のため、予告なく変更します。他の Mod からは参照しないでください。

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

- 標準のボタン背景を使う AbstractButton と、AbstractSliderButton のレールとつまみを置き換えます。左クリックは元のボタン範囲内で離したときに確定し、外で離すとキャンセルします。キーボード操作は従来どおりです。
- ボタンは押した位置から光が広がり、ドラッグ中はポインターに追従します。短く押した場合も最低 0.2 秒間は光を維持してから減衰します。キーボードでの決定時は中央が光ります。小さいボタンは押した点から、大きいボタンは枠を越えた分だけ引っ張ることができ、文字やアイコンも一緒に動きます。離すと弾みながら戻ります。
- スライダーのラベルはレールの上に移しています。つまみはつかんだ位置を基準に移動し、押すと膨らみ、移動速度に応じて横に伸びます。レールをクリックするとその位置にジャンプします。値の適用は Minecraft が行います。
- ガラスを描く直前に背景を GPU 上でコピーし、縁に映す画像を 2 段階で縮小します。バニラのぼかしの前後で別々の背景を使い、同じ描画範囲の部品は画像を共有します。タブやスライド確定のレンズ、バッジ、ポップアップ、通知の波紋は文字や部品を描いた後の画面を追加で GPU 上にコピーします。通常の描画中に CPU への画像転送は行いません。
- 初期設定はクリアです。ボタンは clear、白の tint 0.15 で背景を透かし、文字色と影には Minecraft の標準設定を使います。スライダーは light、sm、restFrost 1 で、静止時は白く、操作中は膨らんで透明になります。
- 同じ変換・クリップ・ぼかし区分にある近接面について、CPU から各面につき最大 4 個の隣接形状と光の情報を渡し、GPU で輪郭と反射をつなぎます。融合の登録上限は 1 フレーム 1024 面です。

## ビルドと検証

通常のビルドは Java 25 で `./gradlew build` を実行します。Windows では `.\gradlew.bat build` が使えます。

Minecraft 上の動作検証では専用の開発インスタンス `run/verify` を使用し、検証のたびにそのインスタンスの `options.txt` を初期化します。検証用コードや撮影画像は配布 JAR に含まれません。

```powershell
[Console]::InputEncoding = [Console]::OutputEncoding = $OutputEncoding = [System.Text.UTF8Encoding]::new($false)
.\gradlew.bat runClient -PverifyGlass
.\gradlew.bat runClient -PverifyGlass -PverifyRecipeBook
.\gradlew.bat runClient -PverifyGlass -PverifyGallery -PwithoutUi
```

- `-PverifyGlass` は標準 UI のボタン、スライダー、設定画面、ダイアログなどを検証します。
- `-PverifyRecipeBook` は使い捨てのワールドで全レシピを解禁し、ページ、スクロール、標準の各表示を検証します。
- `-PverifyGallery -PwithoutUi` は UI 置換を外し、タイトルにガラスが描画されないことと、F8 ギャラリーの各部品を操作できることを確認します。

3 つの Mod のアイコンも Minecraft 上（タイトル画面のぼかしパノラマ背景）で撮影します。次のコマンドは各モジュールの `icon.png`（256×256）を上書きし、保存が終わるとゲームを終了します。Minecraft のアップデートでパノラマ背景が変わった場合は、必要に応じて `src/verify/java/dev/liquidglass/IconCaptureScreen.java` のパノラマ角度を調整して再撮影します。

```powershell
.\gradlew.bat runClient -PverifyGlass -PcaptureIcons -PwithoutUi
```
