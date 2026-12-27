# 第6回（前半）　ADCの加算と8つのアドレッシングモード

第5回の命令表まで実装し、`CheckAddressing` が `OK` になったところから始めます。原典は残りの命令を実装する際の注意点を、ADC、SBC、スタックに保存するP、分岐・ジャンプの順で挙げます。この前半で実装するのはADCです。NESのCPUに合わせて2進数で加算します。原典の算術の参考資料は[オーバーフローの数式による説明](https://www.righto.com/2012/12/the-6502-overflow-flag-explained.html)と[回路からの説明](https://www.righto.com/2013/01/a-small-part-of-6502-chip-explained.html)です。[原典の節](https://bugzmanov.github.io/nes_ebook/chapter_3_3.html) · [公式リポジトリの本文](https://github.com/bugzmanov/nes_ebook/blob/master/src/chapter_3_3.md)

| 目安 | 手を動かしてできるようになること |
|---|---|
| 5分 | 命令を読む順番とPCを紙に書く |
| 15分 | 即値ADCを実装し、同じ足し算のCとVを別々に説明する |
| 10分 | 残り7形式を命令表につなぎ、命令長と読み出し先を検証する |
| 5分 | 間接Xと間接Yを実行前に予想し、結果から番地計算を確認する |

## 1. どの段階でAとPCが変わるか

ADCは「Aに、指定した値と入力キャリーを足す」命令です。入力キャリーはPのビット0に記録された前の繰り上がり（0か1）です。下位バイトの繰り上がりを次のバイトに渡せます。以降、番地・バイトの表記は16進数です。

`A9 7F 69 01 00` をロードします。第5回の `load()` がリセットベクタに `00 80` を書き、`reset()` がそれを読んでPCを `8000`、A・X・Y・Pを0にします。各バイトを読んだ時点を区別しましょう。

| 時点 | 読んだもの・計算 | A | P | PC |
|---|---|---|---|---|
| LDA終了 | 8000のA9が即値を指定し、8001の7FをAへ | 7F | 00 | 8002 |
| ADCのオペコード取得直後 | 8002の69を読み、次のバイトを指す | 7F | 00 | 8003 |
| ADC終了 | 8003の01を読み、7F + 01 + 0 | 80 | C0 | 8004 |
| 教材の停止命令取得後 | 8004の00を読む | 80 | C0 | 8005 |

なぜPがC0でしょうか。符号なしで読むと127 + 1 = 128で、255を超えずCは0です。符号付きで読むと127 + 1は上限127を超えるのでVは1です。下位8ビットの結果80は最上位ビットが1、ゼロではないのでN=1、Z=0です。Vの位置を選ぶマスク40とNのマスク80を合わせると、P全体はC0になります。LDAはCを変更せず、この例ではリセット時のC=0がADCに入ります。

逆に `FF + 01 + 0` を予想してください。符号なしなら255 + 1 = 256でC=1、符号付きなら−1 + 1 = 0でV=0。Aに残る00がZを立てるのでPは03です。CとVは同じ結果について別々の問いに答えています。

## 2. 即値の1形式で加算を作る

練習用ディレクトリに[第5回のFirstCpu.javaとCheckAddressing.java](../examples/05-memory-addressing-modes/)をコピーし、[CheckAdc.java](../examples/06-adc/CheckAdc.java)を同じ場所に置きます。次の3点を `FirstCpu` で編集します。

1. `private enum Action { LDA, STA, ADC }` として処理の候補を増やします。
2. `MEMORY_OPS` の先頭に `Map.entry(0x69, new Instruction(Action.ADC, Mode.IMMEDIATE, 2)),` を追加します。
3. `executeMemoryInstruction()` のswitchに `case ADC -> adc(instruction.mode());` を追加します。ADC終了時に既存の共通処理がPCを `length - 1` だけ進めます。

`loadA()` の手前に次を追加します。


```java
private static final int C_MASK = 0x01;
private static final int V_MASK = 0x40;

private void adc(Mode mode) {
    int value = readByte(operandAddress(mode));
    int carryIn = status & C_MASK;
    int sum = a + value + carryIn;
    int signedSum = (byte) a + (byte) value + carryIn;

    status &= ~(C_MASK | V_MASK);
    if (sum > 0xFF) {
        status |= C_MASK;
    }
    if (signedSum < -128 || signedSum > 127) {
        status |= V_MASK;
    }
    loadA(sum & 0xFF);
}
```

`operandAddress(IMMEDIATE)` は値を置いてある番地8003を返し、`readByte` がその中身01を返します。Javaの `int` で持つAとvalueは0〜255です。`(byte)` で下位8ビットを符号付きで読み直し、加算時には再びintに広がるので、途中の128や−129もそのまま比較できます。たとえば80 + FFは符号付きで−128 + (−1) = −129、符号なしで128 + 255 = 383。Aには7Fが残り、CとVが立ってPは41です。

`status & C_MASK` はビット0だけを取り出します。入力Cを保存してから古いC・Vを消し、今回の結果から立て直します。`loadA` は下位8ビットを保存してZ・Nを更新します。ADCが書き換えるのはAとC・V・Z・Nで、他のPのビット、X、Y、メモリは保持されます。

練習用ディレクトリで実行します。

```sh
javac --release 21 FirstCpu.java CheckAddressing.java CheckAdc.java
java CheckAddressing
java CheckAdc
```

期待する出力はそれぞれ `OK` です。確認コードの `carry input` は `FF + 01` でA=00、C=1を作り、続けて `69 02` を実行します。期待値は `00 + 02 + 1 = 03`。02なら古いCを読む順番を調べます。`clear V and N` は加算でVを立て、LDAでAを03にしてから02を足します。最後にP=40なら前のVの消し忘れです。

## 3. 同じ加算に残り7形式をつなぐ

まず演習です（3分）。`0400` に03を置き、`A9 01 AA 7D FF 03 00` を実行します。LDAとTAXでA=X=01、P=00、PC=8003になったところで、7Dが読む番地、加算後のA・P・PC、停止後のPCを予想してください。**ヒント**　第5回のBDと同じ絶対,X形式です。[解答へ](#演習の解答)

`MEMORY_OPS` の69の行の直後に次を追加します。`operandAddress()` は第5回のものを使います。

```java
Map.entry(0x65, new Instruction(Action.ADC, Mode.ZERO_PAGE, 2)),
Map.entry(0x75, new Instruction(Action.ADC, Mode.ZERO_PAGE_X, 2)),
Map.entry(0x6D, new Instruction(Action.ADC, Mode.ABSOLUTE, 3)),
Map.entry(0x7D, new Instruction(Action.ADC, Mode.ABSOLUTE_X, 3)),
Map.entry(0x79, new Instruction(Action.ADC, Mode.ABSOLUTE_Y, 3)),
Map.entry(0x61, new Instruction(Action.ADC, Mode.INDIRECT_X, 2)),
Map.entry(0x71, new Instruction(Action.ADC, Mode.INDIRECT_Y, 2)),
```

[CheckAdcModes.java](../examples/06-adc/CheckAdcModes.java)を練習用ディレクトリに加えます。各確認ではリセット後にA=12、入力C=0を用意します。たとえば7DではX=01、Y=02にし、03FFに05、0400に09を置きます。Xを足せば12 + 09 = 1B、足し忘れれば12 + 05 = 17です。命令長を2と登録すると上位バイト03を次のオペコードとして読んでしまいます。2バイト命令なら停止後のPCは8003、3バイト命令なら8004です。

完成版を直接試す場合はリポジトリの `examples/06-adc` で、組み立てている場合は練習用ディレクトリで次を実行します。各プログラムは全確認を通ると `OK` を1回表示します。

```sh
javac --release 21 FirstCpu.java CheckAddressing.java CheckAdc.java CheckAdcModes.java
java CheckAddressing
java CheckAdc
java CheckAdcModes
```

## 4. 間接Xと間接Yで足す値を予想する（5分）

別々のCPUを同じ状態にして `61 FE 00` と `71 FF 00` を比較します。プログラムの先頭は8000。リセット後にA=12、X=Y=01、P=00とし、00FFにFF、0000に03を置きます。03FFの中身を05、0400の中身を09とします。どちらの命令も、ADC直後のA・P・PCを紙に書いてください。

**ヒント**　間接Xは先にポインタの置き場所にXを足し、間接Yはポインタを読んだ後にYを足します。確認コードでは取り違えも検出できるよう、使用しない方の添字を02にしています。

## 演習の解答

<details><summary>7D FF 03</summary>

7Dを読むとPCは8004。FFと03を下位・上位の順で組み立てて03FF、そこへXの01を足して0400です。中身03と入力C=0を使うので01 + 03 + 0 = 04、P=00。ADCの次は8006の停止命令で、これを読むとPC=8007です。テストの最後にこの命令列を実行します。

</details>

<details><summary>61 FE と 71 FF</summary>

61ではFE + X = FF。ゼロページの00FFにあるFFと、折り返した0000にある03から03FFを得ます。その中身05を使い、A=12 + 05 = 17です。71ではFFの位置から同じ03FFを組み立て、その後でYを足して0400へ進みます。その中身09を使いA=1Bです。どちらもC・V・Z・Nは0、P=00。ADC直後はPC=8002、停止後は8003です。71でA=17なら、基準番地を得た後にYを足しているかを確かめます。

</details>

今回の動作確認は命令の結果とPCが対象です。停止用00は教材の簡略化したBRKです。続きでは今回の加算処理を使い、SBCで入力キャリーと借りがどう対応するかを扱います。
