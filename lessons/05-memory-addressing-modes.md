# 第5回　メモリのアドレッシングモード

第4回の `java CheckCpu` が `OK` になった状態から続けます。まず、前回のプログラム `A9 C0 AA E8 00` の先頭を思い出しましょう。 [原典「Memory addressing modes」](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

## ウォームアップ　同じLDAでも値の取り方が違う（5分）

**`A9 C0` を読むと、Aには何が入ったでしょうか。** 第4回で実装した `LDA #$C0` は、先頭の `A9` で「次のバイトをそのまま使う」と分かり、続く `C0` をAに入れました。このように、使う値が命令の中に書かれている形式を**即値**と呼びます。 [第4回「最初の機械語プログラムを動かす」](https://github.com/JavaGeek7/java-nes-emulator-lesson/blob/main/lessons/04-getting-started.md#1-紙の上でcpuを動かす)

第3回の命令表には、同じ `LDA` に複数の行がありました。Aに値を入れる点は共通で、**値をどこから取るか**が違います。命令表のオペコード欄で、どの形式かを見分けられます。 [第3回「命令表を引く」](https://github.com/JavaGeek7/java-nes-emulator-lesson/blob/main/lessons/03-emulating-cpu.md#4-命令表を引く)

**ゼロページ**は、第3回で扱ったメモリの先頭256バイト（`0x0000`〜`0x00FF`）です。計算の途中結果や回数を数えるカウンタなど、プログラムの作業用の値を置けます。格納する値はプログラム側で決めるもので、最初から用途別の値が入っているわけではありません。今回のJava実装では、メモリ配列を作った直後の各要素は `0` です。たとえば `cpu.writeByte(0x0010, 0x55)` で `0010` 番地に `55` を置くと、下の `A5` の形式でその値を読み出せます。

| オペコード | `LDA` の形式 | 次のバイトの使い方 |
| --- | --- | --- |
| `A9` | 即値 | そのバイトをAに入れる |
| `A5` | ゼロページ | そのバイトをメモリの先頭256バイト内のアドレスとして使い、そこにある値をAに入れる |

口頭で確かめましょう。メモリのアドレス `0x0010` に `0x55` が入っているとします。`A9 10` と `A5 10` をそれぞれ実行したら、Aには何が入るでしょうか。表の「次のバイトの使い方」から予想できます。 [ウォームアップの解答](#演習の解答)

第4回のJava版が実装した `LDA` は即値の形式です。今回はまずCPUが命令とデータを同じメモリから読めるようにし、そのあとでメモリの中身を使う `LDA` も実装します。

| 時間 | 到達目標 |
|---|---|
| 5分 | `LDA` の命令表を見直し、同じ `LDA` で値の取り方が違うことを思い出す |
| 10分 | プログラムをCPUのメモリに置き、PCで命令を読む |
| 10分 | 2バイトのリセットベクタから実行開始位置を決める |
| 20分 | `LDA` のアドレス計算を実装し、即値・ゼロページ・絶対で動作を確かめる |
| 10分 | `STA` でメモリに書き込み、ゼロページの境界を確かめる |
| 7分 | 既存の命令を表に移し、オペランドの長さとPCの更新を共通化する |
| 8分 | 表に残りのLDA・STAを加え、添字と境界で確かめる |

第4回の `FirstCpu.java` を練習用ディレクトリにコピーし、そこに `CheckAddressing.java` を作ります。各段階の確認は、**この2ファイルがあるディレクトリ**で実行します。第4回の `CheckCpu` には、PCが `0` から始まる前提の確認があるため、今回は新しい確認クラスを使います。 [第4回のJavaソース](https://github.com/JavaGeek7/java-nes-emulator-lesson/tree/main/examples/04-getting-started)

```powershell
javac --release 21 FirstCpu.java CheckAddressing.java
java CheckAddressing
```

## 1. 命令とデータを同じメモリに置く（10分）

第4回は `program[pc]` から機械語を読みました。今回は `memory[pc]` から読みます。たとえば `memory[0x8000]` に `0xA9` を置いてPCを `0x8000` にすると、CPUはそのバイトをオペコードとして読みます。同じ配列の `memory[0x0010]` に置いたバイトは、後で `LDA` のデータとして読み出せます。CPUは、**その時点で何を取りにいくか**によって、読んだバイトの意味を決めます。 [原典のCPUとメモリの図](https://bugzmanov.github.io/nes_ebook/images/ch3.2/image_1_von_neuman.png)

CPUが扱うアドレスは16ビットで、`0x0000` から `0xFFFF` までの65,536個です。そこで `new byte[0x10000]` を使います。長さを `0xFFFF` にすると、最後のアドレス `0xFFFF` が配列の範囲から外れます。原典本文の配列宣言は `0xFFFF` ですが、Java版では本文が説明している64 KiBの全域を確保します。実機のNESでは内蔵RAMは2 KiBで、CPUのアドレスによってRAM、カートリッジ、入出力機器などへのアクセスが切り替わります。この回では、そのアドレス空間を一つの読み書き可能な配列で表します。 [原典のメモリ実装](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

`FirstCpu` に次を追加し、前回の `run(byte[] program)` を下の `run()` に置き換えます。既存の `loadA`、`transferAtoX`、`incrementX`、`updateFlags` とアクセッサは引き続き使います。

```java
private static final int PROGRAM_START = 0x8000;
private final byte[] memory = new byte[0x10000];

public int readByte(int address) {
    return Byte.toUnsignedInt(memory[address]);
}

public void writeByte(int address, int value) {
    requireByteValue(value);
    memory[address] = (byte) value;
}

public void load(byte[] program) {
    System.arraycopy(program, 0, memory, PROGRAM_START, program.length);
    pc = PROGRAM_START;
}

public void loadAndRun(byte[] program) {
    load(program);
    run();
}

private int nextByte() {
    int value = readByte(pc);
    pc = (pc + 1) & 0xFFFF;
    return value;
}

public void run() {
    while (true) {
        int opcode = nextByte();
        switch (opcode) {
            case 0xA9 -> loadA(nextByte());
            case 0xAA -> transferAtoX();
            case 0xE8 -> incrementX();
            case 0x00 -> {
                return;
            }
            default -> throw new IllegalArgumentException("Unknown opcode: " + opcode);
        }
    }
}
```

`System.arraycopy` は `program[0]` を `memory[0x8000]` に、`program[1]` を `memory[0x8001]` にコピーします。Javaの `byte` で `0xC0` のビット列を符号付きとして読むと `-64` です。`Byte.toUnsignedInt` で読み出すと、同じビット列を `192` として扱えます。PCはJavaの `int` に保持し、`& 0xFFFF` で16ビットに収めます。たとえば `0xFFFF + 1` はJavaでは `0x10000` になり、マスク後は `0x0000` です。

**実行前の予想。** `load` の直後に `PC=8000`。`A9 C0` を読むと `A=C0`、`PC=8002`。続く `AA` と `E8` で `X=C0 → C1`、`PC=8004`。最後に `00` を読むと、講義用の `BRK` が実行を止め、`PC=8005` になります。`C1` の最上位ビットは1なので、Zは0、Nは1です。今回の `BRK` は停止の目印として使います。実機では割り込み処理へ進みます。

`CheckAddressing.java` に次を書いて実行します。以降の確認コードはすべて、`main` の `System.out.println("OK");` の直前に順に追加します。

```java
public class CheckAddressing {
    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    private static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    public static void main(String[] args) {
        FirstCpu cpu = new FirstCpu();
        cpu.loadAndRun(bytes(0xA9, 0xC0, 0xAA, 0xE8, 0x00));
        check(cpu.readByte(0x8000) == 0xA9 && cpu.getA() == 0xC0
                && cpu.getX() == 0xC1 && cpu.getStatus() == 0x80
                && cpu.getPc() == 0x8005, "Program at 8000");

        System.out.println("OK");
    }
}
```

`Program at 8000` で失敗したら、まずコピー先とPCの初期値を確認します。レジスタだけ合ってPCがずれる場合は、`nextByte()` がオペコードと即値の両方で1回ずつ呼ばれているかを追います。

## 2. リセットベクタからPCを設定する（10分）

**リセットベクタ**は、リセット後に実行する命令のアドレスを格納する場所です。NESのCPUは `0xFFFC` と `0xFFFD` の2バイトを読み、そこからPCを作ります。`0x8000` を格納する場合は、下位バイト `00` が `FFFC`、上位バイト `80` が `FFFD` に入ります。下位バイトから並べる形式を**リトルエンディアン**と呼びます。原典の `AD 00 80` も同じ並びで、`AD` の後ろの `00 80` がアドレス `8000` を表します。 [原典のバイト順とリセットの説明](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

取り出した `high=0x80` を `<< 8` で `0x8000` にし、`| low` で下位バイトを合わせます。シフトを省くと、`0x80 | 0x00` は `0x0080` になり、PCは別の場所を指します。逆に書き込むときは、`0x8000 & 0xFF` が `0x00`、`(0x8000 >>> 8) & 0xFF` が `0x80` です。

`FirstCpu` に `RESET_VECTOR`、`readAddress`、`writeAddress`、`reset` を追加し、`load` と `loadAndRun` を置き換えます。`load` の長さチェックは、練習用プログラムとベクタの領域が重なるのを防ぎます。このCPUでは再現しやすい開始状態を作るため、リセット時にA、X、Pを `0` にします。実機ではAやXがリセットでゼロになるとは限らず、割り込み禁止フラグやスタックポインタにもリセット時の挙動があります。 [NESdevの起動・リセット時の測定](https://www.nesdev.org/wiki/CPU_ALL)

```java
private static final int RESET_VECTOR = 0xFFFC;

private int readAddress(int address) {
    int low = readByte(address);
    int high = readByte((address + 1) & 0xFFFF);
    return (high << 8) | low;
}

private void writeAddress(int address, int value) {
    writeByte(address, value & 0xFF);
    writeByte((address + 1) & 0xFFFF, (value >>> 8) & 0xFF);
}

public void load(byte[] program) {
    if (program.length > RESET_VECTOR - PROGRAM_START) {
        throw new IllegalArgumentException("Program overlaps the reset vector");
    }
    System.arraycopy(program, 0, memory, PROGRAM_START, program.length);
    writeAddress(RESET_VECTOR, PROGRAM_START);
}

public void reset() {
    a = 0;
    x = 0;
    status = 0;
    pc = readAddress(RESET_VECTOR);
}

public void loadAndRun(byte[] program) {
    load(program);
    reset();
    run();
}
```

**この確認の目的。** `reset()` という名前から「プログラムを置いた先頭の `8000` に戻す」と考えるかもしれません。しかし、NESのCPUは、リセット後に実行を始める番地を `FFFC`・`FFFD` の2バイト（リセットベクタ）から読み取ります。`PROGRAM_START` はプログラムを置く位置、リセットベクタはリセット後に実行を始める位置を指定するもので、役割が異なります。

ここまでの `load()` は、プログラムを `8000` から配置し、リセットベクタにも `8000` を書いていました。そのままでは、リセットベクタを読まずに `PC = PROGRAM_START` と固定する間違った実装でも、確認を通ってしまいます。そこで今回は、確認のためにリセットベクタを意図的に `8004` に変えます。`reset()` 直後のPCが `8004` になれば、固定値ではなく、リセットベクタの指定に従っていると確かめられます。通常の開始位置を `8004` に変更するためではありません。

**実行前の予想。** 一つ目の確認を終えた時点では、メモリに `A9 C0 AA E8 00` が残っています。`FFFC` の中身だけを `00` から `04` に書き換え、実行開始位置を最後の `00` がある `8004` に変えます。

図の各列がメモリの1番地です。`…` は途中の番地を省略している印です。

```mermaid
block
    columns 9
    space program["プログラム"]:5 space vector["リセットベクタ"]:2
    addr["番地"] a8000["8000"] a8001["8001"] a8002["8002"] a8003["8003"] a8004["8004"] gap["…"] aFFFC["FFFC"] aFFFD["FFFD"]
    before["書き換え前"] b0["A9"] b1["C0"] b2["AA"] b3["E8"] b4["00"] space loBefore["00"] hiBefore["80"]
    after["書き換え後"] c0["A9"] c1["C0"] c2["AA"] c3["E8"] c4["00"] space loAfter["04"] hiAfter["80"]
    space:5 pc["PC = 8004"] space:3
```

`reset()` は `FFFC` の下位バイト `04` と `FFFD` の上位バイト `80` を組み合わせ、CPU内部の `PC` を `8004` にします。図の最下段は、リセット直後に `PC` が指す番地を示しています。`run()` はそこに元からある `00`（`BRK`）を読み、`PC` を `8005` に進めて終了します。PCを `8000` に固定する実装なら、`reset()` 直後の確認で失敗します。

```java
check(cpu.readByte(0xFFFC) == 0 && cpu.readByte(0xFFFD) == 0x80,
        "Reset vector bytes");
cpu.writeByte(0xFFFC, 0x04);
cpu.reset();
check(cpu.getPc() == 0x8004 && cpu.getA() == 0 && cpu.getX() == 0
        && cpu.getStatus() == 0, "Reset reads vector");
cpu.run();
check(cpu.getPc() == 0x8005, "BRK at reset destination");
```

再実行して `OK` を確認します。`Reset vector bytes` なら書き込み順、`Reset reads vector` なら2バイトの合成かリセット処理を確認します。

## 3. `LDA` が値を取りにいく場所を求める（20分）

**アドレッシングモード**は、命令が使う値をどこから取得するかを決める規則です。オペコードの後ろにある指定用のバイトを、この回では**オペランド**と呼びます。たとえば `A5 10` のオペランドは `10` です。ゼロページはメモリの先頭256バイト、`0000`〜`00FF` で、上位バイトが常に `00` なので1バイトで場所を指定できます。 [原典のLDA命令表](https://bugzmanov.github.io/nes_ebook/images/ch3.2/image_2_opcodes.png) · [Easy 6502のアドレッシングモード解説](https://skilldrick.github.io/easy6502/#addressing)

以下の表では、`#` や `0x` を省いた数値も16進数で表します。各行は独立した例です。プログラムを `8000` にロードし、確認用に `memory[0010]=55`、`memory[0300]=C0` をセットしたとします。

| 命令 | オペコードを読んだ直後 | Aに入れるバイトを探す手順 | LDA直後 |
|---|---|---|---|
| `A9 10` 即値 | `PC=8001` | `8001` に置かれた `10` をそのまま使う | `A=10`、`PC=8002` |
| `A5 10` ゼロページ | `PC=8001` | `8001` の `10` でアドレス `0010` を指定し、そこから `55` を読む | `A=55`、`PC=8002` |
| `AD 00 03` 絶対 | `PC=8001` | `8001` と `8002` の `00 03` から `0300` を組み立て、そこから `C0` を読む | `A=C0`、`PC=8003` |

この3つは「**アドレスを求め、そこから1バイトを読んでAに入れる**」という形にまとめられます。即値のアドレスは、値 `10` が実際に置かれている `8001` です。`A5` でアドレス `0010` を求めたところで処理を止めてしまうと、Aには `55` の代わりに `10` が入ります。

続いて、添字や間接参照を使うときの計算を追います。次の `X=01`、`Y=02` は、それぞれの計算を比べるために紙の上で置く練習条件です。

| モード | アドレスの計算 |
|---|---|
| ゼロページ,X / ,Y | `FF + X(01) = 0100`。下位8ビットを残して `0000`。Yなら `FF + 02` の下位8ビットで `0001` |
| 絶対,X / ,Y | `03FF + X(01) = 0400`。16ビットで扱うのでページをまたげる。Yなら `0401`。`FFFF + 01` は16ビットで `0000` |
| 間接,X | オペランド `FE` にXを足して、まず `FF` を作る。`00FF` と `0000` に置いた `00 03` を読んで `0300` を得る。上位バイトを `0100` から読むと別のアドレスになる |
| 間接,Y | オペランド `FF` から、先に `00FF` と `0000` の `00 03` を読んで `0300` を得る。その後でYを足して `0302` |

ここでいう**間接**は、メモリに格納されたアドレスを経由してデータにたどり着くことです。ゲーム内のデータで考えると、敵ごとのデータの先頭アドレスを一覧にしておき、`間接,X` で読む先頭アドレスを選ぶ使い方ができます。`間接,Y` なら、選んだ敵データの先頭から何バイト目を読むかをYで指定できます。Rustの `wrapping_add` に相当する折り返しを、Javaでは `& 0xFF` と `& 0xFFFF` で表します。ゼロページ,Yは6502にあるモードですが、`LDA` のゼロページ,Y形式に対応するオペコードはありません。 [原典のアドレス計算とLDA命令表](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

### モードの覚え方：基本の場所と、足すタイミング

モードは、**「基本の場所の決め方」と「X・Yを足すタイミング」**に分けると整理できます。これから作る `operandAddress()` は値そのものではなく、**値を読む番地**を返します。ここでの `pc` は、オペコードを読んだ後の、オペランドを指す位置です。

まず基本の3形式を押さえます。

| モード | 覚え方 | 値を読む番地の求め方 |
|---|---|---|
| `IMMEDIATE` | 次のバイトが値そのもの | 値が置かれた位置 `pc` を返す |
| `ZERO_PAGE` | 次の1バイトで番地を指定 | `readByte(pc)` で `0000`〜`00FF` の番地を得る |
| `ABSOLUTE` | 次の2バイトで番地を指定 | `readAddress(pc)` で16ビットの番地を得る |

たとえば `A9 10` は値 `10` そのもの、`A5 10` は `0010` 番地の中身、`AD 10 03` は `0310` 番地の中身をAに入れます。

`ZERO_PAGE_X`・`ZERO_PAGE_Y` と `ABSOLUTE_X`・`ABSOLUTE_Y` は、**基本の番地にXまたはYを足す**と覚えます。ゼロページでは下位8ビットを残す `& 0xFF` で先頭256バイト内に折り返し、絶対では下位16ビットを残す `& 0xFFFF` で `0000`〜`FFFF` に収めます。

`INDIRECT` は「別の番地が書かれた場所を経由する」という意味です。ここでは、ゼロページ内の2バイトに書かれた番地を読み取ります。**間接Xは先にX、間接Yは後からY**と覚えましょう。

| モード | 足すタイミング | 手順 |
|---|---|---|
| `INDIRECT_X` | 番地を読み取る前にXを足す | オペランドにXを足して8ビットに収める → ゼロページのその位置から2バイトの番地を読む |
| `INDIRECT_Y` | 番地を読み取った後にYを足す | オペランドで指定したゼロページの位置から2バイトの番地を読む → その番地にYを足して16ビットに収める |

足す順序だけを比べるため、ここでは独立した練習条件として、オペランドを `20`、`X=04`、`Y=04` とします。`INDIRECT_X` は先に `20 + 04 = 24` とし、`0024`・`0025` に書かれた番地を読みます。`INDIRECT_Y` は先に `0020`・`0021` に書かれた番地を読み、その番地に `04` を足します。どちらも、最後に求めた番地からデータを読みます。2バイトの番地は下位バイト、上位バイトの順で読み、ゼロページの `00FF` の次は `0000` に折り返します。

まとめて覚えるなら、**「即値はそのまま、ゼロページは1バイト、絶対は2バイト、間接は番地を経由。間接Xは先、間接Yは後」**です。次のコードでは、それぞれの式でどこまで番地を求め、どの段階でX・Yを足しているかを対応づけてください。

`FirstCpu` の `x` の近くに `private int y;` を加え、`reset()` の `x = 0;` の次に `y = 0;` を入れます。この段階ではアドレス計算を先に用意し、原典本文の例と同じく `LDA` の基本3形式を命令につなぎます。

`enum` は、選べる値をあらかじめ列挙するJavaの型です。ここでは `Mode.IMMEDIATE` が即値、`Mode.ZERO_PAGE` がゼロページを表します。`lda(Mode.ZERO_PAGE)` と渡すと、`operandAddress()` の `case ZERO_PAGE` が選ばれます。

```java
private enum Mode {
    IMMEDIATE, ZERO_PAGE, ZERO_PAGE_X, ZERO_PAGE_Y,
    ABSOLUTE, ABSOLUTE_X, ABSOLUTE_Y, INDIRECT_X, INDIRECT_Y
}

private int readZeroPageAddress(int address) {
    int low = readByte(address);
    int high = readByte((address + 1) & 0xFF);
    return (high << 8) | low;
}

private int operandAddress(Mode mode) {
    return switch (mode) {
        case IMMEDIATE -> pc;
        case ZERO_PAGE -> readByte(pc);
        case ZERO_PAGE_X -> (readByte(pc) + x) & 0xFF;
        case ZERO_PAGE_Y -> (readByte(pc) + y) & 0xFF;
        case ABSOLUTE -> readAddress(pc);
        case ABSOLUTE_X -> (readAddress(pc) + x) & 0xFFFF;
        case ABSOLUTE_Y -> (readAddress(pc) + y) & 0xFFFF;
        case INDIRECT_X -> readZeroPageAddress((readByte(pc) + x) & 0xFF);
        case INDIRECT_Y -> (readZeroPageAddress(readByte(pc)) + y) & 0xFFFF;
    };
}

private void lda(Mode mode) {
    loadA(readByte(operandAddress(mode)));
}
```

`run()` の `case 0xA9` を、次の3つの分岐に置き換えます。`nextByte()` はオペコードを読んだ時点でPCを1つ進めています。ここでは残りのオペランドの分だけ進めます。たとえば `AD 00 03` で2バイト分進め忘れると、オペランドの `00` を次の `BRK` として誤って実行します。

```java
case 0xA9 -> {
    lda(Mode.IMMEDIATE);
    pc = (pc + 1) & 0xFFFF;
}
case 0xA5 -> {
    lda(Mode.ZERO_PAGE);
    pc = (pc + 1) & 0xFFFF;
}
case 0xAD -> {
    lda(Mode.ABSOLUTE);
    pc = (pc + 2) & 0xFFFF;
}
```

**実行前の予想。** `55` ならZもNも0。`C0` ならZは0、Nは1。最後の確認は `C0` をロードした直後に、まだ書き込んでいない `00FF` を読みます。Javaの新しい `byte[]` の要素は `00` なので、ここでZが1、Nが0になります。マスク `0x02` と `0x80` はPの中でZとNを選ぶ値です。`LDA` はその2ビットを更新し、Pのほかのビットを保持します。

```java
FirstCpu zp = new FirstCpu();
zp.writeByte(0x0010, 0x55);
zp.loadAndRun(bytes(0xA5, 0x10, 0x00));
check(zp.getA() == 0x55 && zp.getStatus() == 0
        && zp.getPc() == 0x8003, "LDA zero page");

FirstCpu absolute = new FirstCpu();
absolute.writeByte(0x0300, 0xC0);
absolute.loadAndRun(bytes(0xAD, 0x00, 0x03, 0x00));
check(absolute.getA() == 0xC0 && absolute.getStatus() == 0x80
        && absolute.getPc() == 0x8004, "LDA absolute");

absolute.loadAndRun(bytes(0xAD, 0x00, 0x03, 0xA5, 0xFF, 0x00));
check(absolute.getA() == 0 && absolute.getStatus() == 0x02
        && absolute.getPc() == 0x8006, "LDA clears N and sets Z");
```

再実行して `OK` を確認します。ゼロページで `A=10` なら、求めたアドレスからの読み出しを確認します。絶対で `A=00` なら、`00 03` を `0300` に組み立てているかを確認します。最後のPが `82` なら、前の命令で立ったNを消す処理を確認します。

## 4. `STA` で計算した場所に書き込む（10分）

`STA` は、Aの1バイトを指定されたアドレスに書き込みます。`LDA` と同じ `operandAddress` を使えます。`STA` 実行後もAとPの値は保持されます。`FirstCpu` に次のメソッドを追加します。 [原典のSTAの例](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

```java
private void sta(Mode mode) {
    writeByte(operandAddress(mode), a);
}
```

`run()` の `switch` に、ゼロページとゼロページ,Xの2形式を加えます。

```java
case 0x85 -> {
    sta(Mode.ZERO_PAGE);
    pc = (pc + 1) & 0xFFFF;
}
case 0x95 -> {
    sta(Mode.ZERO_PAGE_X);
    pc = (pc + 1) & 0xFFFF;
}
```

**実行前の予想。** 次の確認では `LDA #$FF` と `TAX` で `A=FF`、`X=FF` になります。`INX` を2回実行すると `X=00 → 01` となり、2回目の直後はZもNも0です。この状態で `STA $10` は `0010` に、`STA $FF,X` は `FF + 01` の下位8ビットで求めた `0000` に `FF` を書きます。`STA` で誤ってAを使ってフラグを更新すると、Aの `FF` を見てNが1になり、この確認で検出できます。

```java
FirstCpu store = new FirstCpu();
store.loadAndRun(bytes(0xA9, 0xFF, 0xAA, 0xE8, 0xE8,
        0x85, 0x10, 0x95, 0xFF, 0x00));
check(store.readByte(0x0010) == 0xFF && store.readByte(0x0000) == 0xFF
        && store.readByte(0x0100) == 0 && store.getA() == 0xFF
        && store.getX() == 1 && store.getStatus() == 0
        && store.getPc() == 0x800A, "STA keeps flags and wraps in zero page");
```

再実行して `OK` を確認します。`0100` に `FF` が入った場合は、ゼロページ,Xの `& 0xFF` を確認します。

## 5. 演習　命令表からPCを進める（15分）

原典の最後の課題です。オペコードごとに処理・モード・命令全体の長さを表に持てば、PCの更新をどこにまとめられるでしょうか。原典の表にはサイクル数もあります。この回では番地計算と命令の進み方に絞り、Javaの表にはPCの更新に使う長さを入れます。 [原典の命令表の図](https://bugzmanov.github.io/nes_ebook/images/ch3.2/image_3_ideal_state.png) · [原典の完成コード](https://github.com/bugzmanov/nes_ebook/tree/master/code/ch3.2)

1. **既存の5形式を表に移す（7分）。** まず3分ほど、`A5 10` と `AD 00 03` の2行を紙に書き、オペコードを読んだ後に進めるバイト数を考えます。残りの3形式も表に移し、第4節までの確認を再実行して、A・P・PCや書き込み先が従来どおりであることを確かめます。
2. **残りのLDA・STAの形式を表に加える（8分）。** 同じ `lda()`・`sta()` と、第3節で作った番地計算を使います。例えば `BD FF 03` はXが `01` なら `0400` を読みます。命令表で `BD` のモードと長さを調べて1行追加し、データと命令後のPCを予想してから、追加の確認を実行します。

**ヒント。** `AD` はオペコード込みで3バイトです。`nextByte()` が `AD` を読んだ直後、PCはすでに `8001` にあります。`lda()` が番地を読み終えた時点で、残りの何バイト分を進めれば `8003` になるかを考えます。 [命令表とPCの更新の解答](#演習の解答)

第1〜4節、演習の段階1・2、完成版は、JDK 21でコンパイルして実行し、各段階で `OK` を確認しました。サイクル数や実機の割り込み動作は今回の確認範囲外です。

## 完成版の実行

完成版の [FirstCpu.java](../examples/05-memory-addressing-modes/FirstCpu.java) と [CheckAddressing.java](../examples/05-memory-addressing-modes/CheckAddressing.java) には、末尾の命令表と追加形式の確認まで含まれています。リポジトリのルートから次を実行すると、すべての確認が通った場合に `OK` と表示されます。

```powershell
cd examples/05-memory-addressing-modes
javac --release 21 FirstCpu.java CheckAddressing.java
java CheckAddressing
```

## 補足　テストコードからCPUの動きを追う

完成版の `CheckAddressing.java` は、**短い命令列をCPUに実行させ、最後の状態が予想どおりか確かめる**プログラムです。1行にいくつも確認が並んでいますが、最初からすべてを頭の中で動かす必要はありません。「準備 → 実行 → 答え合わせ」に分けて読みましょう。この補足は完成版の復習用です。間接参照の確認は、末尾の命令表の解答まで実装した段階で動きます。

### まずは、CPUの中にある箱とメモリの棚を思い浮かべる

| 名前 | イメージ | このテストで見ること |
|---|---|---|
| メモリ | 番地が付いた、1バイトずつ数値を置ける棚 | プログラムや読み出す値が正しい場所にあるか |
| A | データを読み込む作業用の箱 | `LDA` で期待した値が入ったか |
| X・Y | 番地の計算などに使う別の箱 | 値のコピー、加算、番地への足し算が正しいか |
| PC | 次に読む命令の位置を示すしおり | 命令とオペランドの長さだけ進んだか |
| status（P） | 計算や読み込みの結果などを記録する印の集まり | 結果に合うZ・Nの印に更新されたか |

`0x` は16進数で書いているという印です。たとえば `0xC0` の次の数は `0xC1` です。この補足でも、表の中で `0x` を省いた数値は16進数です。

`check(条件, "テスト名")` は答え合わせです。`&&` は「どちらも正しい」を表すので、つながっている条件がすべて正しければ通ります。一つでも違えば、`check` がテスト名を付けた `AssertionError` を投げ、その時点で止まります。末尾の `OK` が表示されたら、その前の確認はすべて通っています。

教材の完成版はオペコードを数値で書いています。名前付きの定数で読む場合も、次の対応なら動きは同じです。

| 命令や値の名前 | 完成版に書かれている数値 | 意味 |
|---|---|---|
| `OP_LDA_IMMEDIATE` | `0xA9` | 次のバイトをそのままAへ入れる |
| `OP_TAX` | `0xAA` | Aの値をXへコピーする |
| `OP_INX` | `0xE8` | Xを1増やす |
| `OP_LDA_ZERO_PAGE` | `0xA5` | 次の1バイトで指定した番地の中身をAへ入れる |
| `OP_LDA_ABSOLUTE` | `0xAD` | 次の2バイトで指定した番地の中身をAへ入れる |
| `PROGRAM_START` | `0x8000` | プログラムを置く先頭番地 |
| `RESET_VECTOR` | `0xFFFC` | 実行開始番地を格納する2バイトの先頭 |
| `N_MASK` | `0x80` | Pの中のNビットを選ぶマスク |
| `Z_MASK` | `0x02` | Pの中のZビットを選ぶマスク |

マスクは印の位置を選ぶための数値です。Nのフラグ値が1で、ほかのビットがすべて0なら、P全体の値は `0x80` になります。Zだけが1ならP全体は `0x02` です。今回のテストはリセットでPを0にし、その後に実行する命令がZ・N以外を変えないため、P全体をこの値と比較できます。

### 最初のテスト：Aへ入れる → Xへコピーする → 1増やす

**確かめたいことは、メモリに置いた命令を順番に実行し、レジスタ・フラグ・PCを正しく更新できるかです。**

```java
cpu.loadAndRun(bytes(0xA9, 0xC0, 0xAA, 0xE8, 0x00));
```

`bytes(...)` は、渡した数値を順番に並べた `byte[]` を作ります。完成版の `loadAndRun()` は、`load()` でプログラムとリセットベクタを書き、`reset()` でレジスタとPCを準備してから、`run()` で実行します。

| メモリの番地 | 置かれるバイト | 今回の役割 |
|---|---|---|
| `8000` | `A9` | 即値のLDAという命令 |
| `8001` | `C0` | Aに入れるデータ |
| `8002` | `AA` | TAXという命令 |
| `8003` | `E8` | INXという命令 |
| `8004` | `00` | 講義用のBRK。実行を止める目印 |

**命令と、その命令が使うデータは同じメモリに並びます。** `A9` を読むと、次の `C0` は命令ではなく、Aに入れるデータとして扱います。

| 実行したもの | A | X | P | 次に読む位置（PC） |
|---|---|---|---|---|
| リセット直後 | `00` | `00` | `00` | `8000` |
| `A9 C0`：AにC0を入れる | `C0` | `00` | `80` | `8002` |
| `AA`：AからXへコピーする | `C0` | `C0` | `80` | `8003` |
| `E8`：Xを1増やす | `C0` | `C1` | `80` | `8004` |
| `00`：実行を終了する | `C0` | `C1` | `80` | `8005` |

`C0` と `C1` は、どちらも8ビットの最上位ビットが1なのでNが1です。たとえば `C1` は2進数で `1100 0001` です。Nは、その8ビットを符号付きとして読むと負になることを示します。ゼロではないのでZは0です。

最後の `00` も、`nextByte()` が読んでPCを1進めてから終了するため、PCは `8005` になります。`check` は、先頭の `8000` 番地に `A9` が置かれたことと、表の最終行の状態を確認しています。AとXが正しくても、PCの更新やフラグ処理が間違っていれば検出できます。

ここでの `00` は停止の目印であり、実機のBRKが行う割り込み処理は再現していません。また、リセットでA・X・Y・Pを0にするのも、この教材の開始状態をそろえるための仕様です。

### リセットのテスト：開始地点の案内を読めるか

**確かめたいことは、`reset()` がリセットベクタに書かれた番地を読んでPCを設定するかです。**

最初の実行を終えた時点では、`load()` が次の案内を書いています。

```text
FFFC番地の中身：00（下位バイト）
FFFD番地の中身：80（上位バイト）
                     ↓ 組み合わせる
実行開始番地：8000
```

`Reset vector bytes` は、この2バイトの保存が正しいかを確認します。続けて `cpu.writeByte(0xFFFC, 0x04)` で下位バイトだけを書き換えると、案内は `00 80 → 04 80`、つまり `8000 → 8004` に変わります。

その直後に `reset()` を呼び、PCが `8004`、A・X・Pが0かを確認するのが `Reset reads vector` です。**PCを毎回 `8000` にするだけの実装なら、この確認で失敗します。**

リセットしてもメモリのプログラムは残るため、`8004` には最初に置いた `00` があります。`run()` はそこから実行して、すぐに終了します。`BRK at reset destination` は、その `00` を読んだ後のPCが `8005` かを確認しています。

### LDAのテスト：番地と、その番地の中身を区別する

**ゼロページのテストで確かめたいことは、指定された番地の中身をAへ入れるかです。**

```java
zp.writeByte(0x0010, 0x55);                  // 準備
zp.loadAndRun(bytes(0xA5, 0x10, 0x00));    // 実行
```

```text
命令のA5 10 → 「0010番地を読む」
                         ↓
                 0010番地の中身は55
                         ↓
                       A = 55
```

Aに入るのは番地を指定する `10` ではなく、その番地の中身の `55` です。`loadAndRun()` はメモリ全体を消さないので、実行前に置いた `55` を読み出せます。`55` はゼロではなく最上位ビットも0なので、ZもNも0です。`A5 10` の2バイトと終了の `00` の1バイトを読み、最後のPCは `8003` です。

**絶対アドレスのテストでは、2バイトから正しく番地を組み立てられるかも確かめます。** `absolute.writeByte(0x0300, 0xC0)` で値を置き、`AD 00 03` で読みます。

```text
命令のAD 00 03 → 下位00・上位03から0300番地を作る
                                      ↓
                              0300番地の中身はC0
                                      ↓
                                    A = C0
```

この場合はNだけが1なのでPは `80`。LDAが3バイト、終了の `00` が1バイトなのでPCは `8004` です。バイト順を逆にすると `0003` 番地を読んでしまい、期待した `C0` を取得できません。

### フラグのテスト：前の印を消して、新しい結果を記録する

**確かめたいことは、LDAが新しい結果に合わせてZ・Nの両方を更新するかです。**

```java
absolute.loadAndRun(bytes(0xAD, 0x00, 0x03, 0xA5, 0xFF, 0x00));
```

同じ `absolute` を使うため、前に `0300` 番地へ書いた `C0` が残っています。一方、このCPUの `00FF` 番地には一度も書いていないので、配列の初期値 `00` が入っています。

| 実行したもの | 読んだ値とA | Z | N | P | PC |
|---|---|---|---|---|---|
| リセット直後 | Aは`00` | 0 | 0 | `00` | `8000` |
| `AD 00 03` | `0300`番地から`C0` | 0 | 1 | `80` | `8003` |
| `A5 FF` | `00FF`番地から`00` | 1 | 0 | `02` | `8005` |
| 終了の`00` | Aは`00`のまま | 1 | 0 | `02` | `8006` |

リセット直後のPは教材の仕様で0です。Aが0でも、その時点ではLDAによるフラグ更新はまだ行っていません。

2回目のLDAで「Zを1にする」だけでは不十分です。前のNも0に戻す必要があります。Nを消し忘れると、Pは `80 | 02 = 82` になってしまいます。`LDA clears N and sets Z` は、最後のAが0であることに加え、**古いNが消えてZだけが残ったこと**を確認しています。

### 間接参照のテスト：番地が書かれた場所を経由する

**間接Xと間接Yの代表例で、ゼロページの端から2バイトの番地を読み出すときの折り返しと、添字を足す順番を確かめます。** 番地情報が置かれた場所を指すものを、ここではポインタと呼びます。

間接Xの確認では、次の3か所へ値を書きます。

| 番地 | 中身 | 今回の使い方 |
|---|---|---|
| `00FF` | `00` | 行き先の番地の下位バイト |
| `0000` | `03` | 行き先の番地の上位バイト |
| `0300` | `55` | 最後にAへ読み込みたいデータ |

通常の番地の並びで `00FF` の次は `0100` ですが、**この間接参照でゼロページ内の2バイトを読むときは、`00FF` の次を `0000` に戻して読みます。** そのため `00` と `03` を組み合わせて、行き先の番地 `0300` を得られます。

間接Xの `A9 01 AA A1 FE 00` は、次の順番です。

```text
A9 01：Aに01を入れる
AA   ：AをXへコピーし、Xを01にする
A1 FE：先にFE + Xの01を計算する → FF
       00FFの00と、0000の03を読む → 行き先は0300
       0300番地の55をAへ入れる
00   ：終了
```

PCは、`8000 → 8002 → 8003 → 8005 → 8006` と進みます。`Indexed indirect pointer wraps in zero page` は、Aが `55`、最後のPCが `8006` かを確認します。上位バイトを誤って `0100` から読むと、そこは初期値の `00` なので行き先は `0000` になり、Aにはその中身の `03` が入って失敗します。

間接Yの `B1 FF 00` では、新しいCPUにプログラムを置いてリセットしてから、確認用にYを `01` にします。`00FF` に下位バイト `FF`、`0000` に上位バイト `03` を置き、`0400` に読み出す値 `C0` を置きます。

```text
B1 FF：先に00FFのFFと、0000の03を読む → 基準番地は03FF
       その後でYの01を足す → 行き先は0400
       0400番地のC0をAへ入れる
00   ：終了
```

PCは `8000 → 8002 → 8003` と進みます。`LDA indirect Y adds Y` は、Aが `C0`、Pが `80`（Nが1、Zが0）、PCが `8003` になることを確認します。Yを足し忘れると `03FF` の初期値 `00` を読むため、確認に失敗します。

### 読むときの手順

各テストで、まず次の3つを探してください。

1. **準備**：`writeByte()` で、どの番地へ何を置いたか。
2. **実行**：`loadAndRun()` の各命令で、何をどこから読み、どの箱や番地へ入れるか。
3. **答え合わせ**：`check()` のA・X・PC・フラグは、なぜその値になるか。

PCは命令とオペランドを読んだバイト数で追います。たとえばゼロページのLDAは2バイト、絶対のLDAは3バイトです。遠くの `0300` 番地へデータを読みにいっても、そのためにPCが `0300` へ移るわけではありません。

最初は「AにC0 → Xへコピー → XをC1にする」を表で追えれば大丈夫です。その後で、ゼロページ・絶対・間接参照へと、値を取り出す場所の違いを一つずつ加えていきましょう。

## 演習の解答

<details>
<summary>ウォームアップ　A9 10とA5 10</summary>

- `A9 10` は直後の `10` を値として使うので、Aに `0x10` が入ります。
- `A5 10` は直後の `10` をアドレス `0x0010` として使います。そこに置いた値を読むので、Aに `0x55` が入ります。

</details>

<details>
<summary>命令表とPCの更新を見る</summary>

`A5 10` の長さは2なので、オペコードを読んだ後に残り1バイト進めます。`AD 00 03` の長さは3なので、残り2バイトです。共通の式は `命令全体の長さ - 1` です。先にPCを進めると `operandAddress()` が次の命令の位置を見てしまうため、`lda()` または `sta()` の実行後に更新します。

**段階1。既存の5形式で表を作る。** ファイルの先頭に `import java.util.Map;` を追加し、次を `FirstCpu` の中に入れます。

- `Action` は `LDA`・`STA` のどちらを実行するかを表す `enum` です。`Mode` は番地の求め方を表します。
- `record Instruction(Action action, Mode mode, int length)` は、処理・モード・長さを一組にするJavaの型です。宣言した項目は `action()`、`mode()`、`length()` で読み出せます。
- `Map<Integer, Instruction>` は整数のオペコードをキーにして、その命令の設定を引く表です。`Map.entry` はキーと設定の組を1つ作り、`Map.ofEntries` は組を集めて変更できない表を作ります。`get(opcode)` は該当する設定を返します。未登録なら `null` なので、未知の命令として扱います。

```java
private enum Action { LDA, STA }

private record Instruction(Action action, Mode mode, int length) {}

private static final Map<Integer, Instruction> MEMORY_OPS = Map.ofEntries(
        Map.entry(0xA9, new Instruction(Action.LDA, Mode.IMMEDIATE, 2)),
        Map.entry(0xA5, new Instruction(Action.LDA, Mode.ZERO_PAGE, 2)),
        Map.entry(0xAD, new Instruction(Action.LDA, Mode.ABSOLUTE, 3)),
        Map.entry(0x85, new Instruction(Action.STA, Mode.ZERO_PAGE, 2)),
        Map.entry(0x95, new Instruction(Action.STA, Mode.ZERO_PAGE_X, 2))
);

private void executeMemoryInstruction(int opcode) {
    Instruction instruction = MEMORY_OPS.get(opcode);
    if (instruction == null) {
        throw new IllegalArgumentException("Unknown opcode: " + opcode);
    }

    switch (instruction.action()) {
        case LDA -> lda(instruction.mode());
        case STA -> sta(instruction.mode());
    }
    pc = (pc + instruction.length() - 1) & 0xFFFF;
}
```

`run()` の `switch` では、`A9`、`A5`、`AD`、`85`、`95` の個別分岐を取り除き、`default` を `default -> executeMemoryInstruction(opcode);` に置き換えます。`TAX`、`INX`、`BRK` の分岐はそのまま使います。

例として `A5 10 00` を追います。`8000` の `A5` を読むとPCは `8001` です。`get(0xA5)` が返す行の `action()` は `LDA`、`mode()` は `ZERO_PAGE`、`length()` は `2` です。`lda(Mode.ZERO_PAGE)` は `8001` の `10` を番地指定として読み、`0010` の `55` をAに入れます。ZとNはともに0です。その後、`2 - 1` バイト進めるのでPCは `8002` になり、次の `00` で停止して `8003` になります。ここで第4節までの確認を再実行し、`OK` を確認します。

**段階2。残りの形式を追加する。** 表の最後の `0x95` の行にカンマを付け、次の行を加えます。番地計算とPC更新は段階1の処理をそのまま使います。`ZERO_PAGE_Y` は番地計算の候補にありますが、対応するLDA・STAのオペコードがないため、この表からは実行しません。

```java
Map.entry(0xB5, new Instruction(Action.LDA, Mode.ZERO_PAGE_X, 2)),
Map.entry(0xBD, new Instruction(Action.LDA, Mode.ABSOLUTE_X, 3)),
Map.entry(0xB9, new Instruction(Action.LDA, Mode.ABSOLUTE_Y, 3)),
Map.entry(0xA1, new Instruction(Action.LDA, Mode.INDIRECT_X, 2)),
Map.entry(0xB1, new Instruction(Action.LDA, Mode.INDIRECT_Y, 2)),
Map.entry(0x8D, new Instruction(Action.STA, Mode.ABSOLUTE, 3)),
Map.entry(0x9D, new Instruction(Action.STA, Mode.ABSOLUTE_X, 3)),
Map.entry(0x99, new Instruction(Action.STA, Mode.ABSOLUTE_Y, 3)),
Map.entry(0x81, new Instruction(Action.STA, Mode.INDIRECT_X, 2)),
Map.entry(0x91, new Instruction(Action.STA, Mode.INDIRECT_Y, 2))
```

まず間接Xの例を確認します。`LDA #$01` と `TAX` でXを `01` にし、`FE+01` で `00FF` を得ます。`00FF` と `0000` の `00 03` を合成した `0300` から `55` を読みます。次を `main` の `OK` の直前に追加します。

```java
FirstCpu indexed = new FirstCpu();
indexed.writeByte(0x00FF, 0x00);
indexed.writeByte(0x0000, 0x03);
indexed.writeByte(0x0300, 0x55);
indexed.loadAndRun(bytes(0xA9, 0x01, 0xAA, 0xA1, 0xFE, 0x00));
check(indexed.getA() == 0x55 && indexed.getPc() == 0x8006,
        "Indexed indirect pointer wraps in zero page");
```

非ゼロのYでも番地計算を確かめるため、`FirstCpu` の `setX()` の近くに、確認コードからYを指定するための `setY()` を追加します。`requireByteValue()` で8ビットの範囲を守ります。

```java
public void setY(int value) {
    requireByteValue(value);
    y = value;
}
```

次の3つの確認用メソッドを `CheckAddressing` の `main` の外に追加します。`loadAndRun()` は実行前にYを0へ戻すので、ここでは `load()` → `reset()` → XとYに `01` を設定 → `run()` の順に分けます。毎回新しいCPUを使い、間接参照の確認用に `00FF` と `0000` に下位 `FF`・上位 `03` を置いて、基準番地 `03FF` を作ります。LDAでは読み出し先に `C0` を置くので、実行後は `A=C0`、`P=80`（Nが1、Zが0）を期待します。STAではリセット後の `P=00` を保ったまま、Aに直接入れた `C0` が指定先へ書かれることを確認します。

```java
private static FirstCpu prepareIndexed(int... program) {
    FirstCpu cpu = new FirstCpu();
    cpu.load(bytes(program));
    cpu.reset();
    cpu.setX(1);
    cpu.setY(1);
    cpu.writeByte(0x00FF, 0xFF);
    cpu.writeByte(0x0000, 0x03);
    return cpu;
}

private static void checkLoad(String label, int address, int expectedPc, int... program) {
    FirstCpu cpu = prepareIndexed(program);
    cpu.writeByte(address, 0xC0);
    cpu.run();
    check(cpu.getA() == 0xC0 && cpu.getStatus() == 0x80
            && cpu.getPc() == expectedPc, label);
}

private static void checkStore(String label, int address, int expectedPc, int... program) {
    FirstCpu cpu = prepareIndexed(program);
    cpu.setA(0xC0);
    cpu.run();
    check(cpu.readByte(address) == 0xC0 && cpu.getA() == 0xC0
            && cpu.getStatus() == 0 && cpu.getPc() == expectedPc, label);
}
```

次を `main` の `OK` の直前に追加します。`FF+01` のゼロページ指定は `0000` に戻り、絶対指定の `03FF+01` は `0400` に進みます。`FFFF+01` は16ビットで `0000` に戻ります。間接Xは `FE+01` が指す2バイトから `03FF` を得ます。間接Yはその2バイトから先に `03FF` を得て、`01` を足すので `0400` です。最後の `BRK` を読むため、2バイト命令なら最終PCは `8003`、3バイト命令なら `8004` です。

```java
checkLoad("LDA zero page X wraps", 0x0000, 0x8003, 0xB5, 0xFF, 0x00);
checkLoad("LDA absolute X crosses page", 0x0400, 0x8004, 0xBD, 0xFF, 0x03, 0x00);
checkLoad("LDA absolute Y wraps at FFFF", 0x0000, 0x8004, 0xB9, 0xFF, 0xFF, 0x00);
checkLoad("LDA indirect Y adds Y", 0x0400, 0x8003, 0xB1, 0xFF, 0x00);

checkStore("STA absolute", 0x0300, 0x8004, 0x8D, 0x00, 0x03, 0x00);
checkStore("STA absolute X crosses page", 0x0400, 0x8004, 0x9D, 0xFF, 0x03, 0x00);
checkStore("STA absolute Y wraps at FFFF", 0x0000, 0x8004, 0x99, 0xFF, 0xFF, 0x00);
checkStore("STA indirect X wraps pointer read", 0x03FF, 0x8003, 0x81, 0xFE, 0x00);
checkStore("STA indirect Y adds Y", 0x0400, 0x8003, 0x91, 0xFF, 0x00);
```

再実行して `OK` を確認します。値や書き込み先がずれる場合は添字の加算順序とマスク、PCがずれる場合や、オペランドを未知の命令として読んだ場合は、表の命令長を先に調べます。例えば `BD FF 03` の長さを誤って2にすると、オペランドの `03` を次のオペコードとして読んでしまいます。LDAでNが立たない場合はフラグ更新を、STAでPが変わる場合は書き込み時にフラグを更新していないかを調べます。

境界の理由を確かめるには、`operandAddress()` の `INDIRECT_X` の行だけで `readZeroPageAddress` を `readAddress` に変えて再実行します。最初に失敗するのは `Indexed indirect pointer wraps in zero page` です。上位バイトを `0000` から読むべきところで `0100` の `00` を読み、`0300` の代わりに `0000` に到達して、Aが `55` から `03` に変わるためです。行を元に戻し、同じコマンドで `OK` に戻ることを確認します。

</details>
