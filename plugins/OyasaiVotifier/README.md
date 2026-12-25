# OyasaiVotifier

NuVotifier v1/v2 互換の投票受付と、個人・投票パーティ報酬を扱うプラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-votifier/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-votifier/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-votifier/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiVotifier:build
```
