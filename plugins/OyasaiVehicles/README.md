# OyasaiVehicles

CarBuilder2 と AircraftBuilder で車両・航空機を作成・試乗・購入できる Paper プラグインです。MileagePoint と TimeAttack も含みます。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-vehicles/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-vehicles/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-vehicles/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiVehicles:build
```
