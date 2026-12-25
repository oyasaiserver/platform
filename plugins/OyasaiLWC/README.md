# OyasaiLWC

外製 LWC の SQLite データ形式を引き継ぐ、自作のブロック保護プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-lwc/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-lwc/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-lwc/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiLWC:build
```
