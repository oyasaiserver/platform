# EntityPose

アーマースタンドなどのエンティティの姿勢・向き・位置・スケールを調整し、範囲内のエンティティをコピー・貼り付け・削除する建築支援プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/entity-pose/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/entity-pose/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/entity-pose/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:EntityPose:build
```
