# キャラクターの造形とモーション

![別形態を含む34モデルのゲーム内表示](preview/cast-34.png)

[Paperblight](PAPERBLIGHT_MOTION.md) と [Zombie AU](FPE_ZOMBIE_AU.md) に続いて、従来の33モデルとインサニティ・ミスサークルを調整。身長、当たり判定、陣営、既存技の発生時刻は維持している。

- 33モデルの髪・服・装具に厚みを付けた。目や口の印刷位置を保ちながら頬を絞り、翼、髪束、顎、触角などをそれぞれの関節で動かす。攻撃中は専用の動作が優先される。
- 脚を二つの関節で曲げられる18モデルではかかとからつま先へ体重を移す。待機中の膝の曲がりを歩行に二重加算しない。裾は前に出る膝に合わせて開く。四足、浮遊、枝や爪で移動する形態は元の歩法を残す。
- インサニティ・ミスサークルは膝を分け、腕を10節で巻き上げる。突き、叩きつけ、薙ぎ払い、つかみのタイミングに合わせて巻きをほどく。投げたコンパスの非表示は従来のまま。

## 再生成と検証

Python 3.10 以降と Pillow を使用する。コミット `39ae9ed` の `src/main/resources/assets/fpe/bbmodels` を別のフォルダへ展開し、`python tools/bbgen/cast_detail.py --source <展開先>` を実行する。元データに対する加工なので完成版には重ねて適用しない。

`python -m unittest discover -s tools/bbgen -p 'test_*.py'` で部品、UV、アトラス、ループの継ぎ目を検証する。`./gradlew checkMotion` は実際の描画頂点で足元と触手を測定する。検証用クライアントは `./gradlew runClient -Pshots="miss_thavel:#walk,insanity_circle:tentacle_spear"` で起動できる。
