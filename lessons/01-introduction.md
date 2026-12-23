# 第1回 はじめに

原典の [Introduction](https://bugzmanov.github.io/nes_ebook/index.html) に対応します。

## なぜNESを題材にするのか

NES（Nintendo Entertainment System）は、ファミリーコンピュータの海外向けゲーム機です。現代のコンピュータと比べると構成が比較的シンプルで、ゲーム機を動かす仕組みを部品ごとに学ぶ題材になります。

エミュレータは、ある機械の動作を別のコンピュータ上で再現するプログラムです。この講義では、NESのCPUがゲームの命令を実行する動作や、画面・入力・音声の仕組みをJavaで表現します。

原典は『パックマン』『ドンキーコング』『アイスクライマー』『スーパーマリオブラザーズ』など、初期のNESゲームを遊べるようにすることを目標にしています。動作を少しずつ追加し、途中で何ができるようになったかを確かめる進め方です。この講義も同じ順序で進めます。

## なぜJavaで学ぶのか

原典がRustを選んだ理由の一つは、NESのCPUで頻繁に登場する符号なし8ビットの計算やビット操作を扱いやすいことです。この講義では、Java SE 21の標準機能である整数型とビット演算を使い、同じ処理を表現します。

たとえば、NESでは8ビットの値がよく登場します。8ビットで表せる組み合わせは256通りで、符号なしの数として見ると0〜255です。Javaの `byte` は符号付きなので、同じビット列でも数値としての見え方に注意が必要です。具体的な扱い方はCPUの実装で学びます。

## 学習に必要な知識

原典は言語の基本構文に加えて、2進数・16進数、ビット演算、真偽値の基本を前提にしています。講義では、これらが必要になる場面で具体例とともに説明します。Javaの変数、条件分岐、繰り返し、メソッドの基本を使います。

今回は導入のため、コードの作成や実行はありません。次回は原典の「NES Platform」に進み、CPUや画面を担当する部品など、NESの構成を見ていきます。

## 参考資料

- [Nesdev Wiki](https://www.nesdev.org/wiki/Nesdev_Wiki) — NESのハードウェアやプログラミングに関する資料集。
- [Nintendo Entertainment System Documentation](https://www.nesdev.org/NESDoc.pdf) — NESの仕組みを概観する資料。
- [Nerdy Nights](https://nerdy-nights.nes.science/) — NES向けプログラミングの教材。
- 『I Am Error』はNESの歴史を知るための参考書です。 [書籍情報](https://www.goodreads.com/book/show/23461364-i-am-error)
- 『The Elements of Computing Systems』は論理回路からコンピュータが動く仕組みを学ぶための参考書です。 [書籍情報](https://www.goodreads.com/book/show/910789-the-elements-of-computing-systems)
