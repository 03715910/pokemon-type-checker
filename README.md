# POKEMON タイプ相性

全国図鑑からポケモンを名前・図鑑番号で検索し、タイプ相性を確認できるAndroidアプリです。上部の絞り込みボタンや一覧の掲載作品タグから、複数の作品をチェックして「適用」を押せます。選んだ作品のいずれかに掲載されるポケモンが、検索候補と相性結果の一覧に表示されます。

## インストールと更新

[最新版のAPK](https://github.com/03715910/pokemon-type-checker/releases/latest/download/pokemon.apk)を端末で開きます。v1.1以降は起動時に更新を確認します。「更新を確認」から手動でも確認できます。新版を選ぶとAPKのサイズ、SHA-256、パッケージ名、バージョン、署名を確かめてから、Androidのインストール画面を開きます。

## 図鑑データ

アプリは[同梱の全国図鑑](app/src/main/assets/pokedex.json)をオフラインで読み込みます。[PokéAPI](https://github.com/PokeAPI/pokeapi)のデータから再生成するには、`python tools/build_pokedex.py --cache build/pokedex-cache` を実行します。作品フィルターの基準は各作品の図鑑掲載です。相性計算は現行の18タイプに対応します。

`ganbaro.xlsx` の「全国図鑑」で「掲載作品」を編集すると、同じ作品タグを一覧表示と絞り込みに使えます。複数の作品名は ` / ` で区切り、アプリの絞り込みと同じ作品名を入力します。Excelを反映するときは、`openpyxl` の入ったPythonで次を実行してからアプリをビルドします。

```powershell
python tools/build_pokedex.py --workbook "$env:USERPROFILE/Hobby/ganbaro.xlsx"
```

[旧Z-A図鑑](data/ganbaro.json)は、`03715910/virtual-Reality` のコミット `046f03e` から移管したExcel由来のデータです。

## リリース

`app/build.gradle.kts` の `versionCode` と `versionName` を更新し、ソースを main に反映します。WindowsでAndroid SDK Build Tools 35.0.1、GitHub CLI、既存の署名鍵を使い、以下を実行します。署名鍵とWindowsで保護したパスワードは、ユーザーのホームにある `PokemonReleaseSigning` で管理します。

```powershell
.\tools\publish_release.ps1 -NotesFile release-notes.md -Publish
```

スクリプトはビルド・署名後に、APKと更新情報をドラフトのリリースへアップロードします。アップロードしたファイルを取得して一致を確認し、最新版として公開します。`-Publish` を省くと、署名済みAPKと更新情報を `build/distribution` に作成できます。
