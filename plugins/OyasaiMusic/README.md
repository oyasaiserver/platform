# OyasaiMusic

ノートブロック録音、楽曲の公開・限定公開、ソーシャル操作、レコード販売、環境 BGM を提供するプラグインです。同一 JAR に Paper 本体と Velocity の通信・統合版パック連携を含みます。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-music/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-music/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-music/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiMusic:build
```
