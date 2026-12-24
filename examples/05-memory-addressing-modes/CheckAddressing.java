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

        check(cpu.readByte(0xFFFC) == 0 && cpu.readByte(0xFFFD) == 0x80,
                "Reset vector bytes");
        cpu.writeByte(0xFFFC, 0x04);
        cpu.reset();
        check(cpu.getPc() == 0x8004 && cpu.getA() == 0 && cpu.getX() == 0
                && cpu.getStatus() == 0, "Reset reads vector");
        cpu.run();
        check(cpu.getPc() == 0x8005, "BRK at reset destination");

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

        FirstCpu store = new FirstCpu();
        store.loadAndRun(bytes(0xA9, 0xFF, 0xAA, 0xE8, 0xE8,
                0x85, 0x10, 0x95, 0xFF, 0x00));
        check(store.readByte(0x0010) == 0xFF && store.readByte(0x0000) == 0xFF
                && store.readByte(0x0100) == 0 && store.getA() == 0xFF
                && store.getX() == 1 && store.getStatus() == 0
                && store.getPc() == 0x800A, "STA keeps flags and wraps in zero page");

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

        System.out.println("OK");
    }
}
