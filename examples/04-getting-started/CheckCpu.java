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

        FirstCpu copy = new FirstCpu();
        copy.setA(10);
        copy.run(new byte[] {(byte) 0xAA, 0x00});
        check(copy.getA() == 10 && copy.getX() == 10 && copy.getPc() == 2, "TAX");
        check(run(0xAA, 0x00).getStatus() == 0x02, "TAX zero");

        FirstCpu whole = run(0xA9, 0xC0, 0xAA, 0xE8, 0x00);
        check(whole.getA() == 0xC0 && whole.getX() == 0xC1
                && whole.getStatus() == 0x80 && whole.getPc() == 5, "Full program");

        FirstCpu wrap = run(0xA9, 0xFF, 0xAA, 0xE8, 0x00);
        check(wrap.getX() == 0 && wrap.getStatus() == 0x02, "INX FF");

        FirstCpu twice = new FirstCpu();
        twice.setX(0xFF);
        twice.run(new byte[] {(byte) 0xE8, (byte) 0xE8, 0x00});
        check(twice.getX() == 1 && twice.getStatus() == 0, "INX twice");

        System.out.println("OK");
    }
}
