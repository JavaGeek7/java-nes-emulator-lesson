public class CheckSbc {
    private static byte[] bytes(int... values) {
        byte[] result = new byte[values.length];
        for (int i = 0; i < values.length; i++) {
            result[i] = (byte) values[i];
        }
        return result;
    }

    private static void check(String label, int a, int p, int pc, int... program) {
        FirstCpu cpu = new FirstCpu();
        cpu.loadAndRun(bytes(program));
        if (cpu.getA() != a || cpu.getStatus() != p || cpu.getPc() != pc) {
            throw new AssertionError(String.format("%s: A=%02X P=%02X PC=%04X",
                    label, cpu.getA(), cpu.getStatus(), cpu.getPc()));
        }
    }

    public static void main(String[] args) {
        check("SEC preserves Z", 0, 3, 0x8004, 0xA9, 0, 0x38, 0);
        check("SEC preserves V and N", 0x80, 0xC1, 0x8006,
                0xA9, 0x7F, 0x69, 1, 0x38, 0);
        check("ordinary", 2, 1, 0x8006, 0x38, 0xA9, 5, 0xE9, 3, 0);
        check("carry input zero", 1, 1, 0x8005, 0xA9, 5, 0xE9, 3, 0);
        check("borrow", 0xFF, 0x80, 0x8006, 0x38, 0xA9, 0, 0xE9, 1, 0);
        check("equal", 0, 3, 0x8006, 0x38, 0xA9, 3, 0xE9, 3, 0);
        check("negative overflow", 0x7F, 0x41, 0x8006,
                0x38, 0xA9, 0x80, 0xE9, 1, 0);
        check("positive overflow", 0x80, 0xC0, 0x8006,
                0x38, 0xA9, 0x7F, 0xE9, 0xFF, 0);
        check("zero operand", 5, 1, 0x8006, 0x38, 0xA9, 5, 0xE9, 0, 0);
        check("full byte", 0, 3, 0x8006, 0x38, 0xA9, 0xFF, 0xE9, 0xFF, 0);
        check("borrow input on zero", 0xFF, 0x80, 0x8005, 0xA9, 0, 0xE9, 0, 0);
        check("clear old V", 4, 1, 0x800A,
                0xA9, 0x7F, 0x69, 1, 0x38, 0xA9, 5, 0xE9, 1, 0);
        check("borrow chain", 3, 1, 0x800A,
                0x38, 0xA9, 0, 0xE9, 1, 0xA9, 5, 0xE9, 1, 0);
        check("restore carry with SEC", 4, 1, 0x800B,
                0x38, 0xA9, 0, 0xE9, 1, 0xA9, 5, 0x38, 0xE9, 1, 0);

        FirstCpu preserved = new FirstCpu();
        preserved.load(bytes(0x38, 0xA9, 5, 0xE9, 3, 0xB9, 0, 3, 0));
        preserved.reset();
        preserved.setX(0x55);
        preserved.setY(0x66);
        preserved.writeByte(0x10, 0x77);
        // Y has no getter at this stage; observe it through the existing LDA absolute,Y.
        preserved.writeByte(0x0366, 0x44);
        preserved.run();
        if (preserved.getX() != 0x55 || preserved.getA() != 0x44
                || preserved.getStatus() != 1 || preserved.getPc() != 0x8009
                || preserved.readByte(0x10) != 0x77 || preserved.readByte(0x8004) != 3) {
            throw new AssertionError("SBC preserves X, Y and memory");
        }
        System.out.println("OK");
    }
}
