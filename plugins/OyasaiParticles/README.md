# OyasaiParticles

ワールド全体の設定を変更せず、指定範囲に入ったプレイヤー個人にだけパーティクル・疑似天候・個人時間・環境音を表示・再生する Purpur プラグインです。

## ドキュメント

- [技術仕様（PROJECT.md）](../../docs/Projects/oyasai-particles/PROJECT.md)
- [プレイヤー向けの使い方（player.md）](../../docs/Projects/oyasai-particles/player.md)

仕様・既知の制限・注意点などは上記 `docs/Projects/oyasai-particles/` を正本とします。

## ビルド

```sh
nix develop --command gradle :plugins:OyasaiParticles:build
```
