# OyasaiEconomy

整数の複数通貨を `config.yml` の定義で共通管理する経済プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-economy/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-economy/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-economy/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiEconomy:build
```
