# OyasaiSignShop

外製 SignShop のデータを取り込み、看板やリンクしたコンテナ・レバーで OyasaiEconomy の取引を行う自作プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-sign-shop/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-sign-shop/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-sign-shop/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiSignShop:build
```
