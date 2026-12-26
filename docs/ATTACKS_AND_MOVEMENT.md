# 追加した攻撃と戦闘中の動き（2026-12-25）

`MotionArts.java` の4技は、キャラクターごとの既存技に加えて抽選される。どれも本MODのオリジナルで、原作の場面の再現ではない。
アニメーションは `tools/bbgen/motion_arts.py` が各 `.bbmodel` に書き込む（モデルを再生成したら再実行する）。

| 技ID | 内容 | 使うキャラクター |
|---|---|---|
| `ink_fade` | インクに溶けて消え、相手の背後に現れて斬る | Alice、Danger Alice、Green Alice、Paperblight、Mutant Engel、Mutant Lana、Crazy One |
| `afterimage_rush` | 残像を残しながら左右に切り返して突進する | Miss / Danger / Green Bloomie、Red Circle、Riley、Hansel（少年期）、Mutant Abbie |
| `hanging_cut` | 振った軌跡が空中に残り、少し遅れて裂ける | Miss Circle、Fen、Miss Thavel、Lord Hansel、Infected Bloomie |
| `crater_drop` | 跳び上がって落下し、地面を割る | Danger / Green Thavel、Green Circle、Aiden、Wild Wolf、Daniel、Lord Hansel、Infected Zip、Mutant Claire、Mutant Bubble |

## 戦闘中の動き

- 間合いを保って横へ回る。攻撃を受けると一定の確率で斜め後ろへ跳び退く（幅1.45ブロックを超える体は跳ばない）。
- 標的がいる間は構えを取り、腰を落とす。足の長いキャラクターほど歩調が遅い。
- `FpeEntity.stoop()`：攻撃中、小さい相手を見下ろす角度だけ上体を屈める。Daniel の銃口位置も同じ角度で計算する。形態ごとの係数は `DanielBarrel` と `LordHansel` にある。

## 確認方法

```
./gradlew runGameTestServer
xvfb-run -a ./gradlew runClient -Pshots="fen:hanging_cut,daniel_barrel:rifle_burst,miss_circle:#fight,miss_circle+fen+lord_hansel@2:#line"
```

`#fight` はAIを動かしたまま撮影、`#line` は1ブロックごとの縞の前に並べて身長を比べる。`id@番号` で形態を指定する。
撮影用のワールドと設定は `run/shots` に分けている。画像の保存先や撮影角度は[モデルと動きの確認方法](PAPERBLIGHT_MOTION.md)を参照。
