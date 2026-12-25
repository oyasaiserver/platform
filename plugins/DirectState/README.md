# DirectState

ブロックの形・状態・素材をゲーム内で直接編集し、編集後の周辺更新を短時間抑えるプラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/direct-state/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/direct-state/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/direct-state/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:DirectState:build
```
