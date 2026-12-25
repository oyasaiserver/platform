# CitiesSkyMine

圧縮した建物データの配置と、道路・交差点・外壁・建築部品の生成を行うプラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/cities-sky-mine/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/cities-sky-mine/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/cities-sky-mine/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:CitiesSkyMine:build
```
