# DynamicProfile

プレイヤープロフィール GUI、行動統計とレベル、称号、おすすめ建築、全期間・週間リーダーボード、昇格・降格を扱う Paper プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/dynamic-profile/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/dynamic-profile/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/dynamic-profile/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:DynamicProfile:build
```
