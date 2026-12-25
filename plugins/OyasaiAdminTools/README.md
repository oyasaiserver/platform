# OyasaiAdminTools

運営コマンド、ワールド境界、お知らせ・アンケート、プレイヤー履歴をまとめた Paper プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-admin-tools/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-admin-tools/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-admin-tools/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiAdminTools:build
```
