# OyasaiTab

TAB プラグインの本番で使っている機能（ヘッダー・フッター、タブ名、並び順、名前タグの接頭辞、ping 表示）を Paper / Bukkit API で置き換えるプラグインです。Velocity 側では、別サーバーのプレイヤーをタブリストに表示します。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-tab/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-tab/player.md)

仕様・既知の制限・導入時の注意点（TAB 側で無効化する項目など）は上記 `docs/Projects/oyasai-tab/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiTab:build
```
