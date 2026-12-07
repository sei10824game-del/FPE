# 動画資料の照合（2026-12-07）

## 確認範囲

ユーザー指定の4本を、YouTubeの再生画面で代表場面を抽出して確認した。全編・全フレームの確認ではない。以下の時刻は再生位置の概数。単一の静止場面から攻撃速度、連続ヒット数、威力は決めない。

| 資料 | 投稿者 / 長さの目安 | 用途 |
| --- | --- | --- |
| [通常版・再投稿](https://www.youtube.com/watch?v=0x7zdgK-FFU) | ra9 / 約4分12秒 | 通常キャラクターの輪郭・表情・武器 |
| [Basics in Behavior RED](https://www.youtube.com/watch?v=LE2g9pnv0w0) | Xenko / 約3分33秒 | Danger AUの資料。通常版と混同しない |
| [GREEN I](https://www.youtube.com/watch?v=u9SOrtkHMOI) | Molly The Rabbit. / 約2分32秒 | GREENの医療装備・顔の違い |
| [GREEN II](https://www.youtube.com/watch?v=yaydPGaRXC8) | Molly The Rabbit. / 約2分56秒 | GREENの人物名表示と外見の照合 |

## 映像で確認できた特徴

- [通常版 0:50](https://www.youtube.com/watch?v=0x7zdgK-FFU&t=50s)：怯えたアビーの前景に、関節と二本の脚を持つコンパス形の腕武器が映る。単なる一本の鉛筆として扱わない。
- [通常版 0:55](https://www.youtube.com/watch?v=0x7zdgK-FFU&t=55s)：アビーは口を開け、汗をかき、拳を上げている。口元を覆うマスクはない。この姿は通常版であり、ゾンビアビーの形状の根拠にはしない。
- [GREEN II 1:45](https://www.youtube.com/watch?v=yaydPGaRXC8&t=105s)：画面の「MISS CIRCLE」表記と人物を照合できる。長い尖った黒髪、角状の頂部、緑系のゴーグル、白い上着、大きく開いた尖った歯の口。口全体を平坦な覆いで隠す解釈は避ける。
- [GREEN I 0:30](https://www.youtube.com/watch?v=u9SOrtkHMOI&t=30s)：同様の長髪・ゴーグル・白衣と、露出した歯の笑顔が見える。Circleとの対応は上記の名前表示がある場面との外見照合による。
- [GREEN I 1:31](https://www.youtube.com/watch?v=u9SOrtkHMOI&t=91s)：短い暗色の髪、丸い橙色のゴーグル、口元の円形フィルター状器具を持つ人物。人物名は未確定。GREENでは実在する装備なので、Zombie AUのマスク修正を理由に一律削除しない。
- [GREEN II 0:35](https://www.youtube.com/watch?v=yaydPGaRXC8&t=35s)：角状の飾り、額のゴーグル、白衣、緑の長手袋、注射器を持つ人物。名前は未確定。
- [RED 1:25](https://www.youtube.com/watch?v=LE2g9pnv0w0&t=85s)：警告三角形の頭部装備、暗色の尖った髪、赤橙色の目／レンズ、角張った明るい下顔面。名前の追加照合が必要。
- [RED 2:51](https://www.youtube.com/watch?v=LE2g9pnv0w0&t=171s)：床付近に長く曲がった爪の手が映る。持ち主を確定できないため、特定キャラクターの指の数や攻撃にはまだ反映しない。

## 現行モデルとの照合と変更方針

`tools/bbgen/chars/green_circle.py` はすでに尖った歯の笑顔とゴーグルを持つ。ユーザー確認済みの `docs/ref/confirmed/green_circle.png` でも頬と笑顔が露出している。一方、モデルには顎の側面を覆う `mask_l` / `mask_r` / `mask_b` があった。これらを顎の下の薄い `scarf_under_chin` に置き換え、首のスカーフは維持した。ゴーグルの色・形、表情、攻撃設定は変更していない。

`green_bloomie.py` は角張った明るいレンズと呼吸器、`green_thavel.py` は額の緑のレンズを持つ。映像の名前未確定の人物へ直ちに対応付け、橙色レンズなどに変更することはしない。名前・装備・形態が一致する場面を追加確認してから判断する。

今回の4本はZombie AUやPaperblight各ホストの直接資料としては使わない。そちらはユーザー提供画像を優先する。通常版／Danger／GREEN／Zombie AU／Paperblightの外見、表情、武器を相互に流用しない。

## 自動解析の取り扱い

全編解析の一部で動画の実尺を超えるイベント時刻が返ったため、そのイベント一覧は実装根拠から除外した。短区間の解析でも人物名が確認できないものは名前を補完しない。この記録の具体的な外見はブラウザ再生画面で確認した場面に限定する。動画・音声のダウンロードや再配布はしていない。

資料照合後の修正はGREENサークルの顎周りの形状に限定した。戦闘数値は変更していない。
