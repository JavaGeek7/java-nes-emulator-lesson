# 第6回　残りのCPU命令を実装する

第5回の命令表まで実装し、`CheckAddressing` が `OK` になったところから始めます。原典は残りの命令を実装する際の注意点を、ADC、SBC、スタックに保存するP、分岐・ジャンプの順で挙げます。この講義ではADC・SBCの算術、スタックを使うPHP・PLP・RTI、制御の流れを変えるBNE・JMPを実装します。NESのCPUに合わせて2進数で加算します。原典の算術の参考資料は[オーバーフローの数式による説明](https://www.righto.com/2012/12/the-6502-overflow-flag-explained.html)と[回路からの説明](https://www.righto.com/2013/01/a-small-part-of-6502-chip-explained.html)です。[原典の節](https://bugzmanov.github.io/nes_ebook/chapter_3_3.html) · [公式リポジトリの本文](https://github.com/bugzmanov/nes_ebook/blob/master/src/chapter_3_3.md)

| 目安 | 手を動かしてできるようになること |
|---|---|
| 20分 | ADCの8形式で足し算・読み出し先・PCを確認する |
| 12分 | SBCを実装し、入力キャリーと借りを区別する |
| 16分 | スタックにPを保存し、Pと復帰先PCを取り出す |
| 12分 | 条件分岐とジャンプで次に読む番地を決める |

## 1. ADC　値を読み、繰り上がりを含めて足す

### どの段階でAとPCが変わるか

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

### 即値の1形式で加算を作る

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

### 同じ加算に残り7形式をつなぐ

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

### 間接Xと間接Yで足す値を予想する（5分）

別々のCPUを同じ状態にして `61 FE 00` と `71 FF 00` を比較します。プログラムの先頭は8000。リセット後にA=12、X=Y=01、P=00とし、00FFにFF、0000に03を置きます。03FFの中身を05、0400の中身を09とします。どちらの命令も、ADC直後のA・P・PCを紙に書いてください。

**ヒント**　間接Xは先にポインタの置き場所にXを足し、間接Yはポインタを読んだ後にYを足します。確認コードでは取り違えも検出できるよう、使用しない方の添字を02にしています。

## 2. SBC　借りを含めて引く（12分）

8000に `38 A9 05 E9 03 00` をロードします。38（SEC）はCを1にし、続くLDAはAを05にしてCを保持します。8003のE9は即値SBCです。計算式は **A − 値 − (1 − 入力C)**。C=1なら前の桁からの借りは0、C=0ならさらに1を引きます。まず38を入れた場合と省いた場合のAを予想しましょう。

8ビットで03の全ビットを反転するとFCです。05 + FC + 1 = 102（16進数）。Aには02が残り、9ビット目が1なので出力C=1（借りなし）。符号付きの5 − 3も範囲内なのでV=0、Z=N=0でP=01です。SBC直後のPCは8005、停止後は8006。38を省くとリセット時のC=0を使い、05 + FC + 0 = 101でA=01です。00 − 01ならFFが残りC=0（借りあり）になります。ADCと同じ4フラグを更新します。

`FirstCpu.adc(Mode mode)` を `addWithCarry(int value)` に改名し、先頭のvalueの宣言を外します。加算部分はそのままです。`executeMemoryInstruction` のADCの行を次の2行に置き換えます。Javaのintで下位8ビットだけを反転させる式が `value ^ 0xFF` です。

```java
case ADC -> addWithCarry(readByte(operandAddress(instruction.mode())));
case SBC -> addWithCarry(readByte(operandAddress(instruction.mode())) ^ 0xFF);
```

ActionにSBCを加え、MEMORY_OPSに以下を追加します。runのswitchには `case 0x38 -> status |= C_MASK;` を追加します。

```java
Map.entry(0xE9, new Instruction(Action.SBC, Mode.IMMEDIATE, 2)),
Map.entry(0xE5, new Instruction(Action.SBC, Mode.ZERO_PAGE, 2)),
Map.entry(0xF5, new Instruction(Action.SBC, Mode.ZERO_PAGE_X, 2)),
Map.entry(0xED, new Instruction(Action.SBC, Mode.ABSOLUTE, 3)),
Map.entry(0xFD, new Instruction(Action.SBC, Mode.ABSOLUTE_X, 3)),
Map.entry(0xF9, new Instruction(Action.SBC, Mode.ABSOLUTE_Y, 3)),
Map.entry(0xE1, new Instruction(Action.SBC, Mode.INDIRECT_X, 2)),
Map.entry(0xF1, new Instruction(Action.SBC, Mode.INDIRECT_Y, 2)),
```

練習用ディレクトリに [CheckSbc.java](../examples/06-adc/CheckSbc.java) を加え、`javac --release 21 *.java`、`java CheckSbc` を実行します。期待出力はOK。5 − 3が入力Cによらず02になる場合は、反転後に1を固定で足していないか確認してください。
## 3. スタック　PHPで保存し、PLP・RTIで戻す（16分）

スタックは最後に置いた値から取り出すメモリです。6502は0100〜01FFを使い、8ビットのSPが次に書ける位置を示します。この教材ではリセットのたびSP=FDとして開始状態をそろえます。FirstCpuに `private int sp;`、resetに `sp = 0xFD;` を追加します。

8000から `38 08 A9 00 28 00` を追います。SECの直後はP=01、PC=8001。08（PHP）は01FDに **31** を保存し、SPをFCに減らします。PHPが積むコピーではビット5と4が1になります。Bは保存時の理由を表す印で、ハードウェア割り込み時のコピーではビット4が0です。このJava版ではPの実フラグだけをstatusに保持します。[NESdevのBフラグ解説](https://www.nesdev.org/wiki/Status_flags#The_B_flag)

A9 00でA=00、Z=1になりP=03、PC=8004。28（PLP）はSPをFDに増やしてから31を読み、コピー用の2ビットを除いた01を復元します。PCは8005。A=00のままZが0になるのは、保存したPを戻したからです。pushとpopの増減順を逆にすると01FDの確認が失敗します。

次のメソッドをFirstCpuに加え、続くcaseをrunのswitchに追加します。

```java
private void push(int value) {
    writeByte(0x0100 | sp, value);
    sp = (sp - 1) & 0xFF;
}

private int pop() {
    sp = (sp + 1) & 0xFF;
    return readByte(0x0100 | sp);
}

private void pullStatus() {
    status = pop() & ~0x30;
}
```

```java
case 0x08 -> push(status | 0x30);
case 0x28 -> pullStatus();
case 0x40 -> {
    pullStatus();
    int low = pop();
    int high = pop();
    pc = (high << 8) | low;
}
```

40（RTI）は割り込みから復帰する命令です。割り込みの受付は今後の範囲なので、確認では受付後に相当する3バイトを手で用意します。SP=FDから01FEのB1（P）、01FFの34（PC下位）、0100の82（上位）を順に取り出すと、P=81、PC=8234です。8ビットのSPがFFの次で00に戻るため、3バイト目は0100にあります。8234に置いたINXでX=01、P=01となり、次の00でPC=8236。上下を逆に読むと3482へ飛びます。

[CheckStack.java](../examples/06-adc/CheckStack.java) を加え、同じ場所で再コンパイルし、`java CheckStack` がOKか確認します。
## 4. 分岐・ジャンプ　次に読む番地を決める（12分）

BNE（D0）はZ=0なら相対分岐します。8000から `A9 01 D0 01 E8 00` を配置すると、LDAでZ=0、PC=8002。D0と変位01を読み終えたPCは8004です。ここに+1を足して8005へ進み、INXを飛ばしてX=00で停止します。即値を00に変えるとZ=1で分岐せず、8004のINXがXを01にします。両方とも停止後のPCは8006なので、Xも確認します。

JMPの絶対形式（4C）は、後続の下位・上位2バイトで指定された番地をPCに直接入れます。`4C 04 80 00 E8 00` なら8004のINXを実行します。BNEもJMPもフラグは保持します。次のcaseをrunに追加してください。PCを決定した後はそのまま次のオペコードを読むため、命令表の通常のPC加算を通しません。

```java
case 0xD0 -> {
    int offset = (byte) nextByte();
    if ((status & 0x02) == 0) {
        pc = (pc + offset) & 0xFFFF;
    }
}
case 0x4C -> pc = readAddress(pc);
```

**演習（3分）**　8000から `A9 FE AA E8 D0 FD 00`。TAXでX=FEになった後、INXを何回実行して停止するでしょう。ヒントはFDをJavaのbyteとして読むと−3になることです。分岐の基準となるPCを書いてから [CheckFlow.java](../examples/06-adc/CheckFlow.java) を加え、再コンパイルし、`java CheckFlow` でOKを確認します。負の変位を符号なしで足すと別の番地に飛びます。

完成版はリポジトリの `examples/06-adc` で以下を実行します。Java 21で各段階を組み立てて実行し、既習の確認と追加した確認がすべてOKになることを確認しました。対象は命令終了時の状態で、サイクル数と割り込み受付は検証範囲外です。

```sh
javac --release 21 *.java
java CheckAddressing
java CheckAdc
java CheckAdcModes
java CheckSbc
java CheckStack
java CheckFlow
```

## 演習の解答

<details><summary>7D FF 03</summary>

7Dを読むとPCは8004。FFと03を下位・上位の順で組み立てて03FF、そこへXの01を足して0400です。中身03と入力C=0を使うので01 + 03 + 0 = 04、P=00。ADCの次は8006の停止命令で、これを読むとPC=8007です。テストの最後にこの命令列を実行します。

</details>

<details><summary>61 FE と 71 FF</summary>

61ではFE + X = FF。ゼロページの00FFにあるFFと、折り返した0000にある03から03FFを得ます。その中身05を使い、A=12 + 05 = 17です。71ではFFの位置から同じ03FFを組み立て、その後でYを足して0400へ進みます。その中身09を使いA=1Bです。どちらもC・V・Z・Nは0、P=00。ADC直後はPC=8002、停止後は8003です。71でA=17なら、基準番地を得た後にYを足しているかを確かめます。

</details>


<details><summary>BNEで何回戻るか</summary>

8003のINXでXはFEからFFになりZ=0。8004のBNEが変位を読み終えたPCは8006なので、8006 − 3 = 8003へ戻ります。2回目のINXでFFが00に折り返してZ=1。今度は分岐せず8006の00を読み、X=00、PC=8007で停止します。

</details>
