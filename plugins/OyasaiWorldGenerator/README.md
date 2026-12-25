# OyasaiWorldGenerator

展示用のボイド・スーパーフラットワールドを管理し、Purpur 26.3 で高さを適用するプラグインです。通常ワールドと範囲ポータルの台帳も扱います。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-world-generator/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-world-generator/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-world-generator/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiWorldGenerator:build
```
