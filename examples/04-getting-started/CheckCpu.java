public class CheckCpu {
    static FirstCpu run(int... bytes) {
        byte[] program = new byte[bytes.length];
        for (int i = 0; i < bytes.length; i++) {
            program[i] = (byte) bytes[i];
        }

        FirstCpu cpu = new FirstCpu();
        cpu.run(program);
        return cpu;
    }

    static void check(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    public static void main(String[] args) {
        FirstCpu positive = run(0xA9, 0x05, 0x00);
        check(positive.a == 5 && positive.status == 0
                && positive.pc == 3, "LDA 05");

        FirstCpu zero = run(0xA9, 0x00, 0x00);
        check(zero.a == 0 && zero.status == 0x02
                && zero.pc == 3, "LDA 00");

        check(run(0xA9, 0xC0, 0x00).status == 0x80, "LDA C0");
        check(run(0xA9, 0xC0, 0xA9, 0x00, 0x00).status == 0x02,
                "Clear N");
        check(run(0xA9, 0x00, 0xA9, 0x05, 0x00).status == 0,
                "Clear Z");

        FirstCpu copy = new FirstCpu();
        copy.a = 10;
        copy.run(new byte[] {(byte) 0xAA, 0x00});
        check(copy.a == 10 && copy.x == 10 && copy.pc == 2, "TAX");
        check(run(0xAA, 0x00).status == 0x02, "TAX zero");

        FirstCpu whole = run(0xA9, 0xC0, 0xAA, 0xE8, 0x00);
        check(whole.a == 0xC0 && whole.x == 0xC1
                && whole.status == 0x80 && whole.pc == 5, "Full program");

        FirstCpu wrap = run(0xA9, 0xFF, 0xAA, 0xE8, 0x00);
        check(wrap.x == 0 && wrap.status == 0x02, "INX FF");

        FirstCpu twice = new FirstCpu();
        twice.x = 0xFF;
        twice.run(new byte[] {(byte) 0xE8, (byte) 0xE8, 0x00});
        check(twice.x == 1 && twice.status == 0, "INX twice");

        System.out.println("OK");
    }
}
