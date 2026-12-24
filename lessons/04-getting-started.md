# 第4回 最初の機械語プログラムを動かす

第3回で学んだプログラムカウンタ、レジスタ、オペコードを Java のコードでつなぎます。今日の目標は、5バイトのプログラムを1命令ずつ読み、最後に `X` が `0xC1` になる理由を説明できることです。 [原典「Getting Started」](https://bugzmanov.github.io/nes_ebook/chapter_3_1.html)

| 時間の目安 | 到達目標 |
| --- | --- |
| 0〜8分 | 5バイトを4命令に区切り、紙の上でPCを進める |
| 8〜25分 | LDAとBRKを書き、Aとフラグを確認する |
| 25〜37分 | TAXを加え、AからXへのコピーを確かめる |
| 37〜45分 | フラグ更新を共通化し、それまでの確認をやり直す |
| 45〜60分 | INXを実装し、桁あふれとプログラム全体を確認する |

## 1. 紙の上でCPUを動かす

原典の最初のプログラムは `A9 C0 AA E8 00` です。紙に5つのマスを描き、位置と値を書きましょう。

| 位置 | 0 | 1 | 2 | 3 | 4 |
| --- | --- | --- | --- | --- | --- |
| 値 | A9 | C0 | AA | E8 | 00 |

PCは次に読む位置です。最初は位置0を指します。位置0の `A9` を読んでPCを1に進め、命令表で `A9` を引くと、`LDA` の即値形式だと分かります。**即値**は命令に続く値をそのまま使う形式です。位置1の `C0` を読んでAに入れ、PCを2に進めたところで1命令が終わります。 [6502命令リファレンス](https://www.nesdev.org/obelisk-6502-guide/reference.html)

人が読みやすいアセンブリ表記では次の4命令です。`#` は即値、`$` は16進数を表します。AAとE8が使う値はすでにレジスタにあります。こうした値を暗黙のオペランドと呼びます。命令によってはオペランドが2バイトあり、その場合はオペコードと合わせて3バイトになります。

| バイト | 命令 | 実行すること |
| --- | --- | --- |
| A9 C0 | `LDA #$C0` | AにC0を入れる |
| AA | `TAX` | Aの値をXへコピーする |
| E8 | `INX` | Xを1増やす |
| 00 | `BRK` | この学習用CPUでは実行を終える |

**予想**。列を `A9 00 00` に変えると、どちらの00がBRKでしょうか。2つの00を読み取る直前のPCと、そのときCPUが何を読もうとしているかを書き出してください。

書き出せたら、末尾の[解答「2つの00の読み分け」](#2つの00の読み分け)で確認できます。

## 2. LDAとBRKを実装する

練習用のディレクトリに `FirstCpu.java` を作ります。`a`、`pc`、`status` はCPUが命令をまたいで覚えておく状態です。新しいオブジェクトではすべて0から始まります。`program` は今回読むバイト列で、配列の位置を `pc` で指定します。

```java
public class FirstCpu {
    private int a;
    private int pc;
    private int status;

    public int getA() {
        return a;
    }

    public void setA(int value) {
        requireByteValue(value);
        a = value;
    }

    public int getPc() {
        return pc;
    }

    public int getStatus() {
        return status;
    }

    private static void requireByteValue(int value) {
        if (value < 0 || value > 0xFF) {
            throw new IllegalArgumentException("Register value must be between 0 and 255");
        }
    }

    public void run(byte[] program) {
        pc = 0;
        while (true) {
            int opcode = Byte.toUnsignedInt(program[pc]);
            pc++;

            switch (opcode) {
                case 0xA9 -> {
                    int value = Byte.toUnsignedInt(program[pc]);
                    pc++;
                    a = value;

                    status &= ~(0x02 | 0x80);
                    if (value == 0) {
                        status |= 0x02;
                    }
                    if ((value & 0x80) != 0) {
                        status |= 0x80;
                    }
                }
                case 0x00 -> {
                    return;
                }
                default -> throw new IllegalArgumentException(
                        "Unknown opcode: " + opcode);
            }
        }
    }
}
```

### CPUの状態はアクセッサで扱う

`private` にしたフィールドを操作できるのはクラスの内部です。確認用のコードでは、`getA()`、`getPc()`、`getStatus()` で実行後の値を読みます。フィールドを直接公開せず、操作をメソッドで提供することを**カプセル化**と呼びます。

`setA(int value)` は、演習でAの開始値を設定するために使います。Aは8ビットなので、0〜255の範囲だけを受け付けます。setterは初期値を置くだけで、LDAのようにフラグを更新するのは命令の処理です。PCとPは確認時に読むだけなので、getterを用意します。

### オペコードを読む行と、値を読む行

- **フェッチ**。`program[pc]` でバイトを読み、`pc++` で次の位置に進みます。
- **デコード**。`switch` がオペコードに対応する処理を選びます。
- **実行**。A9なら現在のPCが指すバイトを今度は値として読み、PCを進めてAに格納します。

`A9 C0 AA` の先頭を追うと、ループの先頭でPCが0から1へ進み、A9の分岐で1から2へ進みます。2回目の加算を忘れると、次のループでC0を命令として読んで、`Unknown opcode: 192` が出ます。

Javaの `byte` は符号付きです。たとえばA9のビット列をそのまま数値にすると `-87` です。`Byte.toUnsignedInt` で同じビット列を `169`、つまり `0xA9` として扱えば、分岐が一致します。原典のRustでは `u8` で0〜255を直接扱います。ここではCPUの8ビット値をJavaの `int` の0〜255で表します。

00をオペコードとして読むと、`return` が実行されて呼び出し元に戻ります。こうして呼び出し元でCPUの状態を調べられます。原典と同様の簡略化で、実機のBRKはソフトウェア割り込みを起こします。ここでの入力はBRKで終わる短い配列です。NESのメモリマップ、リセット、命令サイクルは後の単元で扱います。

### Aに入った値からフラグを更新する

`status` はステータスレジスタPです。右端をビット0と数えると、ゼロフラグZはビット1、負フラグNはビット7です。

| Aの値 | ビット列 | Z | N |
| --- | --- | --- | --- |
| 05 | 0000_0101 | 0 | 0 |
| 00 | 0000_0000 | 1 | 0 |
| C0 | 1100_0000 | 0 | 1 |

`0x02` と `0x80` は、それぞれZとNの位置だけが1の値です。このように注目するビットを選ぶ値を**マスク**と呼びます。`0xC0 & 0x80` は `0x80` になるため、C0ではNを立てます。Javaの整数としてC0は192ですが、判定に使うのは8ビット値の最上位ビットです。

`status &= ~(0x02 | 0x80)` は、2つのマスクを合成して反転し、ZとNだけを消します。

先に消すのは、**前の命令で立ったフラグを、今回の結果に合わせて0に戻すため**です。後に続く `|=` は指定したビットを1にする操作です。すでに1のビットは、そのまま残ります。

たとえば、LDAで `0xC0` を読み込むとNが1になります。その直後に `0x00` を読み込むと、今回の結果はゼロで最上位ビットも0なので、`Z = 1`、`N = 0` になるはずです。ところが、古いフラグを消さずに `status |= 0x02` でZを立てるだけだと、前のNが1のまま残ります。

そこでこのJava版では、ZとNをいったん0にし、今回の値に当てはまるビットだけを `|=` で立て直します。Cなど、LDAが更新しないフラグはそのままです。原典は、ZとNそれぞれについて条件に応じて立てるか消すかを選んでいます。

### 予想を実行で確かめる

同じディレクトリに `CheckCpu.java` を作ります。`run` は16進数で書いた入力をバイト配列へ詰め、CPUを作って実行します。確認に失敗すると `check` がラベル付きで停止します。

```java
public class CheckCpu {
    private static FirstCpu run(int... bytes) {
        byte[] program = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            program[i] = (byte) bytes[i];
        }

        FirstCpu cpu = new FirstCpu();
        cpu.run(program);
        return cpu;
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    public static void main(String[] args) {
        FirstCpu positive = run(0xA9, 0x05, 0x00);
        check(positive.getA() == 5 && positive.getStatus() == 0
                && positive.getPc() == 3, "LDA 05");

        FirstCpu zero = run(0xA9, 0x00, 0x00);
        check(zero.getA() == 0 && zero.getStatus() == 0x02
                && zero.getPc() == 3, "LDA 00");

        check(run(0xA9, 0xC0, 0x00).getStatus() == 0x80, "LDA C0");
        check(run(0xA9, 0xC0, 0xA9, 0x00, 0x00).getStatus() == 0x02,
                "Clear N");
        check(run(0xA9, 0x00, 0xA9, 0x05, 0x00).getStatus() == 0,
                "Clear Z");

        System.out.println("OK");
    }
}
```

2つのJavaファイルを置いたディレクトリで次を実行します。全確認が通ると `OK` が表示されます。コードを変えたらコンパイルと実行を繰り返してください。

```sh
javac --release 21 FirstCpu.java CheckCpu.java
java CheckCpu
```

#### なぜPCが3で止まるのか

`LDA 00` のテストにある `A9 00 00` を、位置0から追ってみましょう。

| 読む直前のPC | 読む値 | CPUがすること | 読んだあとのPC |
| --- | --- | --- | --- |
| `0` | `A9` | LDAと判断し、次の1バイトを値として読むことにする | `1` |
| `1` | 最初の `00` | LDAがこの値をAに入れる | `2` |
| `2` | 2つ目の `00` | 次の命令として読み、BRKで止まる | `3` |

コードでは、命令のバイトを読んだら**先に `pc++` し、そのあと `switch` で命令を判定**します。そのため、位置2の `00` がBRKだと分かったときには、PCはすでに3です。位置3を読む前に `return` します。

#### なぜフラグが消えることまで確かめるのか

原典は通常の読み込みとゼロの確認のあと、ほかに何を確認すべきか問いかけます。上のコードでは、Nが立つ例に加え、**同じCPUでLDAを2回続けて実行する**例を用意しました。たとえば `Clear N` はこう進みます。

| 操作 | Aの値 | Z | N |
| --- | --- | --- | --- |
| 1回目のLDAで `0xC0` を読む | `0xC0` | 0 | 1 |
| 2回目のLDAで `0x00` を読む | `0x00` | 1 | 0 |

1回目は `0xC0` の最上位ビットが1なので、Nが立ちます。2回目はゼロを読むので、**Zを立てると同時に、前のNを消す**必要があります。

`status &= ~(0x02 | 0x80)` の行を外すと、2回目のLDAでZは立ちますが、前のNも残ります。期待した `Z = 1、N = 0` が `Z = 1、N = 1` になるため、`Clear N` が失敗します。

`Clear Z` は、`0x00` を読んでZを立てたあと、`0x05` を読んでZが消えるかを確かめます。同じ行を外すとこの確認も失敗する条件になります。上から順に実行すると、先に `Clear N` の失敗で止まります。

この1行を一時的に外してコンパイルと実行を行い、テストが間違いを見つけることを確かめましょう。確認したら行を戻し、再実行して `OK` が出ることを確かめます。

## 3. TAXを加える

`FirstCpu` の `private int a;` の下に `private int x;` を足します。次に、`setA` の下にX用のアクセッサを加えます。

```java
    public int getX() {
        return x;
    }

    public void setX(int value) {
        requireByteValue(value);
        x = value;
    }
```

`switch` のBRKの手前に、次の分岐を加えます。

```java
case 0xAA -> {
    x = a;
    status &= ~(0x02 | 0x80);
    if (x == 0) {
        status |= 0x02;
    }
    if ((x & 0x80) != 0) {
        status |= 0x80;
    }
}
```

`x = a` は右辺の値を左辺へコピーします。Aの値は残ります。ループの先頭でAAを読んだときにPCはすでに次を指しているので、ここではPCを進める行を追加する必要はありません。

`CheckCpu` の `main` の末尾、`OK` の表示の直前に次を加えて実行します。最初の確認は原典と同様、先にAを設定してTAXだけの効果を確かめます。代入を `a = x` と書くと、この確認が失敗します。

```java
        FirstCpu copy = new FirstCpu();
        copy.setA(10);
        copy.run(new byte[] {(byte) 0xAA, 0x00});
        check(copy.getA() == 10 && copy.getX() == 10 && copy.getPc() == 2, "TAX");
        check(run(0xAA, 0x00).getStatus() == 0x02, "TAX zero");
```

## 4. フラグ処理を共通化する

LDAとTAXを見比べてください。代入先は異なりますが、代入後の値からZとNを更新する規則は共通です。`FirstCpu` の `run` メソッドの下、クラスを閉じる波括弧の前に次のメソッドを加えます。

```java
private void loadA(int value) {
    a = value;
    updateFlags(a);
}

private void transferAtoX() {
    x = a;
    updateFlags(x);
}

private void updateFlags(int value) {
    status &= ~(0x02 | 0x80);
    if (value == 0) {
        status |= 0x02;
    }
    if ((value & 0x80) != 0) {
        status |= 0x80;
    }
}
```

次に、`switch` のA9とAAの分岐を次で置き換えます。A9が追加の1バイトを読むことは変わりません。レジスタへの代入とフラグ更新を、命令の処理を表すメソッドへ移しました。

```java
case 0xA9 -> {
    int value = Byte.toUnsignedInt(program[pc]);
    pc++;
    loadA(value);
}
case 0xAA -> transferAtoX();
```

確認コードをそのまま再実行し、`OK` が出ることを確かめます。小さな命令の間違いは、ゲーム全体を動かす段階では原因を見つけにくくなります。原典はゲーム上の不具合の映像を例に、命令単位で確認しておく意味を説明しています。 [原典の共通化とテストの例](https://bugzmanov.github.io/nes_ebook/chapter_3_1.html)

## 5. 演習 INXでXを1増やす

E8の分岐と、Xを増やすメソッドを書いてください。命令が変えるのはXと、その結果に対応するZとNです。手を動かす前に、次の結果を予想します。

1. XがC0のとき、1回実行すると何になるでしょうか。
2. XがFFのとき、1回実行した場合と2回実行した場合で、X、Z、Nはどう変わるでしょうか。
3. `A9 C0 AA E8 00` を通して実行したとき、停止時のA、X、PC、Z、Nはいくつでしょうか。

**ヒント**。Javaの `int` では `0xFF + 1` は `0x100` になります。Xに入れるのはその下位8ビットです。フラグは、8ビットに収めた結果を使って更新します。

## 完成版と次回

完成版は [FirstCpu.java](../examples/04-getting-started/FirstCpu.java) と [CheckCpu.java](../examples/04-getting-started/CheckCpu.java) です。リポジトリのルートから、次のコマンドで実行できます。

```sh
cd examples/04-getting-started
javac --release 21 FirstCpu.java CheckCpu.java
java CheckCpu
```

Java 21でLDAとBRK、TAX追加後、共通化後、INX追加後の4段階をコンパイルして実行し、各段階で `OK` を確認しました。完成版ではFFから00への桁あふれと、さらに1増やしたときのZの解除を確認しています。

次回はLDAで使う値の取得方法を増やします。 [原典「Memory addressing modes」](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

## 演習の解答

### 2つの00の読み分け

<details>
<summary>A9 00 00を先頭から追う</summary>

最初は `PC = 0` です。CPUは命令の先頭として `A9` を読み、PCを1に進めます。A9は「直後の1バイトをAに入れる」という命令です。ここでCPUは、位置1にあるバイトを何のために読むかをすでに決めています。

| 読む直前のPC | 読むバイト | CPUが読もうとしているもの | 読んだあとの動き |
| --- | --- | --- | --- |
| `1` | 最初の `00` | LDAがAに入れる値（オペランド） | Aに0を入れ、PCは2になっている |
| `2` | 2つ目の `00` | 次の命令を表すバイト（オペコード） | BRKと判定し、この学習用CPUでは実行を終える |

**BRKは位置2の00です。** 位置1ではLDAの処理の途中なので、同じ00が読み込む値になります。この実装では、BRKのバイトを読んだ直後にもPCを進めるため、停止時のPCは3です。

</details>

### INX

<details>
<summary>バイト列の読み分けとINXの実装</summary>

最初の問いでは、位置1の00がA9のオペランドなのでAに0を入れます。位置2の00は次の命令のオペコードとして読み、BRKで停止します。

INXは `switch` に `case 0xE8 -> incrementX();` を追加し、次のメソッドを `FirstCpu` に入れます。

```java
private void incrementX() {
    x = (x + 1) & 0xFF;
    updateFlags(x);
}
```

**なぜ `& 0xFF` が必要なのか。** 2桁のカウンターを想像してください。表示が `99` のときに1増やすと、計算上は `100` ですが、2桁しか表示できないので右の2桁が残り、表示は `00` になります。

NESのXも同じように、2進数で右の8桁（8ビット）だけを保持します。Javaの `int` で `0xFF + 1` を計算すると、9ビット目の1まで残って `0x100` になります。`& 0xFF` は右の8ビットをそのまま通し、左にはみ出した桁を消します。

```text
  1_0000_0000   x + 1（0x100）
& 0_1111_1111   マスク（0xFF）
  -----------
  0_0000_0000   Xに残る値（0x00）
```

ここで再現しているのは、**Xが8ビットであるために起こる桁あふれ**です。符号なしとして読むことは、残った8ビットを0〜255の値として扱うことです。`updateFlags(x)` には、8ビットに収めた後の値を渡します。マスクを省くと `x` に256が残るため、Xが0に戻ったときに立つはずのZが立ちません。

C0を1増やすとC1です。FFを1増やすと下位8ビットは00になり、Zは1、Nは0です。さらに1増やすと01で、ZもNも0になります。次の確認を `CheckCpu` の `main` の末尾、`OK` の表示の直前に加えます。

```java
        FirstCpu whole = run(0xA9, 0xC0, 0xAA, 0xE8, 0x00);
        check(whole.getA() == 0xC0 && whole.getX() == 0xC1
                && whole.getStatus() == 0x80 && whole.getPc() == 5, "Full program");

        FirstCpu wrap = run(0xA9, 0xFF, 0xAA, 0xE8, 0x00);
        check(wrap.getX() == 0 && wrap.getStatus() == 0x02, "INX FF");

        FirstCpu twice = new FirstCpu();
        twice.setX(0xFF);
        twice.run(new byte[] {(byte) 0xE8, (byte) 0xE8, 0x00});
        check(twice.getX() == 1 && twice.getStatus() == 0, "INX twice");
```

全体を実行すると、AはC0、XはC1です。最後のBRKを読んだあとのPCは5で、C1のビット7が1なのでZは0、Nは1です。

</details>
