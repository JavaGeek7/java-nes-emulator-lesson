# 第5回　メモリのアドレッシングモード

第4回の `INX` まで実装し、`java CheckCpu` が `OK` になった状態から続けます。今日の最初の問いは、**`A9 10` と `A5 10` はどちらも `LDA` なのに、なぜAに入る値が違うのか**です。この違いを、CPUが読むアドレスを一つずつ追いながら確かめます。 [原典「Memory addressing modes」](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

| 時間 | 到達目標 |
|---|---|
| 10分 | プログラムをCPUのメモリに置き、PCで命令を読む |
| 10分 | 2バイトのリセットベクタから実行開始位置を決める |
| 20分 | `LDA` のアドレス計算を実装し、即値・ゼロページ・絶対で動作を確かめる |
| 10分 | `STA` でメモリに書き込み、ゼロページの境界を確かめる |
| 10分 | 命令表を使って、オペランドの長さとPCの更新を共通化する |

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

**実行前の予想。** 一つ目の確認の直後、メモリにはプログラムが残っています。そこで `FFFC` の `00` を `04` に変えると、ベクタは `04 80`。リセットで `PC=8004` となり、そこに残っている `00` を読んで停止します。PCを `8000` に固定する実装だと、この確認で違いが出ます。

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

以下の表では、`# 第5回　メモリのアドレッシングモード

第4回の `INX` まで実装し、`java CheckCpu` が `OK` になった状態から続けます。今日の最初の問いは、**`A9 10` と `A5 10` はどちらも `LDA` なのに、なぜAに入る値が違うのか**です。この違いを、CPUが読むアドレスを一つずつ追いながら確かめます。 [原典「Memory addressing modes」](https://bugzmanov.github.io/nes_ebook/chapter_3_2.html)

| 時間 | 到達目標 |
|---|---|
| 10分 | プログラムをCPUのメモリに置き、PCで命令を読む |
| 10分 | 2バイトのリセットベクタから実行開始位置を決める |
| 20分 | `LDA` のアドレス計算を実装し、即値・ゼロページ・絶対で動作を確かめる |
| 10分 | `STA` でメモリに書き込み、ゼロページの境界を確かめる |
| 10分 | 命令表を使って、オペランドの長さとPCの更新を共通化する |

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

**実行前の予想。** 一つ目の確認の直後、メモリにはプログラムが残っています。そこで `FFFC` の `00` を `04` に変えると、ベクタは `04 80`。リセットで `PC=8004` となり、そこに残っている `00` を読んで停止します。PCを `8000` に固定する実装だと、この確認で違いが出ます。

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

 や `0x` を省いた数値も16進数で表します。各行は独立した例です。プログラムを `8000` にロードし、確認用に `memory[0010]=55`、`memory[0300]=C0` をセットしたとします。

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

`FirstCpu` の `x` の近くに `private int y;` を加え、`reset()` の `x = 0;` の次に `y = 0;` を入れます。この段階ではアドレス計算を先に用意し、原典本文の例と同じく `LDA` の基本3形式を命令につなぎます。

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

## 5. 演習　命令表からPCを進める（10分）

原典の最後の課題です。今の `run()` では、`LDA` と `STA` の各分岐にPCの更新を書いています。**オペコードごとに「処理・モード・命令全体の長さ」を表に持てば、PCの更新をどこにまとめられるでしょうか。** まず3分ほど、`A5 10` と `AD 00 03` の2行を表にし、`nextByte()` の後に進めるバイト数を書いてみてください。その後、残りの行を追加し、既存の確認を再実行します。原典の表には実行時間を表すサイクル数もあります。この回ではアドレス計算と命令の進み方に絞り、Javaの表にはPCの更新に使う長さを入れます。 [原典の命令表の図](https://bugzmanov.github.io/nes_ebook/images/ch3.2/image_3_ideal_state.png) · [原典の完成コード](https://github.com/bugzmanov/nes_ebook/tree/master/code/ch3.2)

**ヒント。** `AD` の長さはオペコード込みで3バイトです。`nextByte()` が `AD` を読んだ直後、PCはすでに `8001` にあります。`lda()` がこのPCを使ってアドレスを読み終えた時点で、残りの何バイト分を進めれば `8003` になるかを考えます。

確認コードは各段階で `OK` になりました。命令表の解答でも、既存の確認と末尾の間接参照の確認を実行しています。検証環境はJDK 25で、コンパイルには `javac --release 21` を使用しました。サイクル数や実機の割り込み動作は今回の確認範囲外です。

## 完成版の実行

完成版の [FirstCpu.java](../examples/05-memory-addressing-modes/FirstCpu.java) と [CheckAddressing.java](../examples/05-memory-addressing-modes/CheckAddressing.java) には、末尾の命令表と間接参照の確認まで含まれています。リポジトリのルートから次を実行すると、すべての確認が通った場合に `OK` と表示されます。

```powershell
cd examples/05-memory-addressing-modes
javac --release 21 FirstCpu.java CheckAddressing.java
java CheckAddressing
```

## 演習の解答

<details>
<summary>命令表とPCの更新を見る</summary>

`A5 10` の長さは2なので、オペコードを読んだ後に残り1バイト進めます。`AD 00 03` の長さは3なので、残り2バイトです。共通の式は `命令全体の長さ - 1` です。先にPCを進めると `operandAddress()` が次の命令の位置を見てしまうため、`lda()` または `sta()` の実行後に更新します。

ファイルの先頭に `import java.util.Map;` を追加し、次を `FirstCpu` の中に入れます。`record` は3項目を一組のデータとして持たせるJavaの型です。`Map` では `0xA5` などのオペコードをキーにして、その組を引きます。

```java
private enum Action { LDA, STA }

private record Instruction(Action action, Mode mode, int length) {}

private static final Map<Integer, Instruction> MEMORY_OPS = Map.ofEntries(
        Map.entry(0xA9, new Instruction(Action.LDA, Mode.IMMEDIATE, 2)),
        Map.entry(0xA5, new Instruction(Action.LDA, Mode.ZERO_PAGE, 2)),
        Map.entry(0xB5, new Instruction(Action.LDA, Mode.ZERO_PAGE_X, 2)),
        Map.entry(0xAD, new Instruction(Action.LDA, Mode.ABSOLUTE, 3)),
        Map.entry(0xBD, new Instruction(Action.LDA, Mode.ABSOLUTE_X, 3)),
        Map.entry(0xB9, new Instruction(Action.LDA, Mode.ABSOLUTE_Y, 3)),
        Map.entry(0xA1, new Instruction(Action.LDA, Mode.INDIRECT_X, 2)),
        Map.entry(0xB1, new Instruction(Action.LDA, Mode.INDIRECT_Y, 2)),
        Map.entry(0x85, new Instruction(Action.STA, Mode.ZERO_PAGE, 2)),
        Map.entry(0x95, new Instruction(Action.STA, Mode.ZERO_PAGE_X, 2)),
        Map.entry(0x8D, new Instruction(Action.STA, Mode.ABSOLUTE, 3)),
        Map.entry(0x9D, new Instruction(Action.STA, Mode.ABSOLUTE_X, 3)),
        Map.entry(0x99, new Instruction(Action.STA, Mode.ABSOLUTE_Y, 3)),
        Map.entry(0x81, new Instruction(Action.STA, Mode.INDIRECT_X, 2)),
        Map.entry(0x91, new Instruction(Action.STA, Mode.INDIRECT_Y, 2))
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

次の確認は、`00FF` と `0000` に置いた `00 03` から `0300` を読み出すものです。1本目では `LDA #$01` と `TAX` の直後に `X=01` なので、`FE+01` でポインタの位置が `00FF` になります。2本目では `loadAndRun()` がYを `0` にしてから `B1 FF` を実行するので、`0300+0` から同じ `55` を読みます。2本目で確認するのはポインタの読み出し境界です。

```java
FirstCpu indexed = new FirstCpu();
indexed.writeByte(0x00FF, 0x00);
indexed.writeByte(0x0000, 0x03);
indexed.writeByte(0x0300, 0x55);
indexed.loadAndRun(bytes(0xA9, 0x01, 0xAA, 0xA1, 0xFE, 0x00));
check(indexed.getA() == 0x55 && indexed.getPc() == 0x8006,
        "Indexed indirect pointer wraps in zero page");

indexed.loadAndRun(bytes(0xB1, 0xFF, 0x00));
check(indexed.getA() == 0x55 && indexed.getPc() == 0x8003,
        "Indirect indexed pointer wraps in zero page");
```

境界の理由を確かめるには、`operandAddress()` の `INDIRECT_X` の行だけで `readZeroPageAddress` を `readAddress` に変えて再実行します。最初に失敗するのは `Indexed indirect pointer wraps in zero page` です。上位バイトを `0000` から読むべきところで `0100` の `00` を読み、`0300` の代わりに `0000` に到達して、Aが `55` から `03` に変わるためです。行を元に戻し、同じコマンドで `OK` に戻ることを確認します。

</details>
