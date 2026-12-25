# OyasaiChat

Paper のチャンネルチャット、PM、日本語変換を扱い、必要に応じて Velocity 経由でバックエンド間へ転送するプラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-chat/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-chat/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-chat/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiChat:build
```
