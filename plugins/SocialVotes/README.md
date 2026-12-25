# SocialVotes

看板への投票と、投票グループ・結果 GUI を提供する Paper プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/social-votes/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/social-votes/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/social-votes/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:SocialVotes:build
```
