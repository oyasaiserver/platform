# OyasaiBan

Velocity 全体で BAN を管理し、ログイン時に有効な BAN を判定するプラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-ban/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-ban/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-ban/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiBan:build
```
